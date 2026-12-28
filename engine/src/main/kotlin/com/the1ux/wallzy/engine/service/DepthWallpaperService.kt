package com.the1ux.wallzy.engine.service

import android.app.KeyguardManager
import android.app.WallpaperColors
import android.app.WallpaperManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.PowerManager
import android.service.wallpaper.WallpaperService
import android.util.Log
import android.view.Choreographer
import android.view.Display
import android.view.SurfaceHolder
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import com.the1ux.wallzy.domain.AppliedWallpaper
import com.the1ux.wallzy.domain.AutoChangeRepository
import com.the1ux.wallzy.domain.SceneSpec
import com.the1ux.wallzy.domain.WallpaperRepository
import com.the1ux.wallzy.domain.isVisibleOn
import com.the1ux.wallzy.domain.nextDue
import com.the1ux.wallzy.domain.nowHere
import com.the1ux.wallzy.domain.resolveSurface
import com.the1ux.wallzy.engine.change.WallpaperRotator
import com.the1ux.wallzy.engine.image.DemoWallpapers
import com.the1ux.wallzy.engine.image.LayerStore
import com.the1ux.wallzy.engine.clock.ClockMoment
import com.the1ux.wallzy.engine.scene.SceneLayers
import com.the1ux.wallzy.engine.scene.SceneRenderer
import com.the1ux.wallzy.engine.scene.TiltFilter
import com.the1ux.wallzy.engine.scene.TiltSensor
import dagger.hilt.android.AndroidEntryPoint
import java.time.Duration
import javax.inject.Inject
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

@AndroidEntryPoint
class DepthWallpaperService : WallpaperService() {
    @Inject lateinit var repository: WallpaperRepository

    @Inject lateinit var store: LayerStore

    @Inject lateinit var demos: DemoWallpapers

    @Inject lateinit var auto: AutoChangeRepository

    @Inject lateinit var rotator: WallpaperRotator

    override fun onCreateEngine(): Engine = DepthEngine()

    /**
     * Engine callbacks arrive on the main thread. All drawing state lives on [render], and the only
     * thing shared between them is the surface, guarded by [surfaceLock].
     */
    private inner class DepthEngine : Engine() {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        private val thread = HandlerThread("wallzy-render").apply { start() }
        private val render = Handler(thread.looper)

        private val surfaceLock = Any()
        private var surfaceReady = false
        private var width = 0
        private var height = 0

        // Render thread only.
        private val renderer by lazy { SceneRenderer(this@DepthWallpaperService) }
        private val tilt = TiltFilter()
        private lateinit var tiltSensor: TiltSensor
        private var layers: SceneLayers? = null
        private var scene = SceneSpec()

        /** The wallpaper being replaced, and how much of it still shows. */
        private var old: Pair<SceneLayers, SceneSpec>? = null
        private var oldAlpha = 0f
        private val oldRenderer by lazy { SceneRenderer(this@DepthWallpaperService) }
        private var moment: ClockMoment? = null
        private var clockAlpha = 1f
        private var clockTarget = 1f
        private var visible = false
        private var framePending = false
        private var lastFrameNanos = 0L

        // Main thread only.
        private var colors: WallpaperColors? = null
        private var loadedId: String? = null
        private var receiverRegistered = false

        private val display: Display? =
            getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
        private val keyguard = getSystemService(KeyguardManager::class.java)
        private val power = getSystemService(PowerManager::class.java)

        private val frame = Choreographer.FrameCallback { now -> onFrame(now) }

        private val minuteTick = object : Runnable {
            override fun run() {
                moment = ClockMoment.now(this@DepthWallpaperService)
                requestFrame()
                render.removeCallbacks(this)
                render.postDelayed(this, ClockMoment.millisToNextMinute(System.currentTimeMillis()))
            }
        }

        private val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                when (intent.action) {
                    Intent.ACTION_USER_PRESENT, Intent.ACTION_SCREEN_OFF -> {
                        updateSurface(animate = true)
                        // Best done with the screen off, so the new picture is simply there next time.
                        if (intent.action == Intent.ACTION_SCREEN_OFF) changeIfDue()
                    }
                    PowerManager.ACTION_POWER_SAVE_MODE_CHANGED -> render.post(::updateSensor)
                    else -> {
                        render.post(minuteTick)
                        changeIfDue()
                    }
                }
            }
        }

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            render.post {
                tiltSensor = TiltSensor(
                    this@DepthWallpaperService,
                    tilt,
                    render,
                    rotation = { display?.rotation ?: 0 },
                    onChange = ::requestFrame,
                )
            }
            scope.launch { repository.applied.collectLatest(::show) }
            if (!isPreview) scope.launch { followSchedule() }
        }

        private suspend fun followSchedule() {
            combine(auto.config, auto.status, ::Pair).collectLatest { (config, status) ->
                val due = config.nextDue(status, nowHere()) ?: return@collectLatest
                // Does not run while the phone sleeps; becoming visible catches up.
                delay(Duration.between(nowHere(), due).toMillis().coerceAtLeast(0))
                changeIfDue()
            }
        }

        /** Runs on its own, because finishing a change restarts [followSchedule]. */
        private fun changeIfDue() {
            if (!isPreview) scope.launch { rotator.changeIfDue() }
        }

        private suspend fun show(applied: AppliedWallpaper?) {
            val key = applied?.id ?: DEFAULT_DEMO
            val newScene = applied?.scene ?: SceneSpec()
            var newLayers: SceneLayers? = null
            if (key != loadedId) {
                val loaded = applied?.let { store.load(it.id, it.hasSubject) } ?: demos.layers(DEFAULT_DEMO)
                loadedId = key
                newLayers = loaded
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                    colors = WallpaperColors.fromBitmap(loaded.background)
                    notifyColorsChanged()
                }
            }
            render.post {
                newLayers?.let {
                    old = layers?.takeIf { visible }?.let { shown -> shown to scene }
                    oldAlpha = if (old == null) 0f else 1f
                    layers = it
                }
                scene = newScene
                updateSensor()
                requestFrame()
            }
            updateSurface(animate = true, spec = newScene)
        }

        @RequiresApi(Build.VERSION_CODES.O_MR1)
        override fun onComputeColors(): WallpaperColors? = colors

        override fun onVisibilityChanged(visible: Boolean) {
            if (visible) registerReceiver() else unregisterReceiver()
            if (visible) {
                updateSurface(animate = false)
                changeIfDue()
            }
            render.post {
                this.visible = visible
                updateSensor()
                if (visible) {
                    lastFrameNanos = 0L
                    minuteTick.run()
                } else {
                    render.removeCallbacks(minuteTick)
                    Choreographer.getInstance().removeFrameCallback(frame)
                    framePending = false
                }
            }
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            synchronized(surfaceLock) {
                this.width = width
                this.height = height
                surfaceReady = true
            }
            render.post(::requestFrame)
        }

        override fun onSurfaceRedrawNeeded(holder: SurfaceHolder) {
            render.post(::drawFrame)
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            // Waits for a frame in progress, because the surface is gone once this returns.
            synchronized(surfaceLock) { surfaceReady = false }
        }

        override fun onDestroy() {
            scope.cancel()
            unregisterReceiver()
            render.post {
                visible = false
                tiltSensor.stop()
                Choreographer.getInstance().removeFrameCallback(frame)
                render.removeCallbacksAndMessages(null)
                thread.quitSafely()
            }
            super.onDestroy()
        }

        /** Works out which screen this engine is on, and shows or hides the clock to match. */
        private fun updateSurface(animate: Boolean, spec: SceneSpec? = null) {
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) wallpaperFlags else 0
            val surface = resolveSurface(
                isPreview = isPreview,
                homeFlag = flags and WallpaperManager.FLAG_SYSTEM != 0,
                lockFlag = flags and WallpaperManager.FLAG_LOCK != 0,
                keyguardLocked = keyguard.isKeyguardLocked,
            )
            render.post {
                clockTarget = if ((spec ?: scene).clock.visibility.isVisibleOn(surface)) 1f else 0f
                if (!animate) clockAlpha = clockTarget
                requestFrame()
            }
        }

        private fun updateSensor() {
            if (visible && scene.tilt.enabled && scene.tilt.strength > 0f && !power.isPowerSaveMode) {
                tiltSensor.start()
            } else {
                tiltSensor.stop()
            }
        }

        private fun requestFrame() {
            if (framePending || !visible) return
            framePending = true
            Choreographer.getInstance().postFrameCallback(frame)
        }

        private fun onFrame(now: Long) {
            framePending = false
            val dt = if (lastFrameNanos == 0L) 0f else ((now - lastFrameNanos) / 1e9f).coerceAtMost(MAX_FRAME_GAP)
            tilt.onFrame(dt)
            val step = dt / CLOCK_FADE_SECONDS
            clockAlpha = if (abs(clockTarget - clockAlpha) <= step) {
                clockTarget
            } else {
                clockAlpha + if (clockTarget > clockAlpha) step else -step
            }
            oldAlpha = (oldAlpha - dt / CHANGE_SECONDS).coerceAtLeast(0f)
            if (oldAlpha == 0f) old = null
            drawFrame()
            if (!tilt.isSettled || clockAlpha != clockTarget || old != null) {
                lastFrameNanos = now
                requestFrame()
            } else {
                lastFrameNanos = 0L // Idle: nothing is drawn until the next tilt or minute.
            }
        }

        private fun drawFrame() {
            val current = layers ?: return
            val now = moment ?: return
            synchronized(surfaceLock) {
                if (!surfaceReady || width == 0 || height == 0) return
                try {
                    val canvas = surfaceHolder.surface.lockHardwareCanvas()
                    try {
                        renderer.draw(canvas, width, height, current, scene, now, tilt.x, tilt.y, clockAlpha)
                        old?.let { (oldLayers, oldScene) ->
                            canvas.saveLayerAlpha(0f, 0f, width.toFloat(), height.toFloat(), (255 * oldAlpha).toInt())
                            oldRenderer.draw(canvas, width, height, oldLayers, oldScene, now, tilt.x, tilt.y, clockAlpha)
                            canvas.restore()
                        }
                    } finally {
                        surfaceHolder.surface.unlockCanvasAndPost(canvas)
                    }
                } catch (e: IllegalStateException) {
                    Log.w(TAG, "Skipped a frame: surface not available", e)
                } catch (e: IllegalArgumentException) {
                    Log.w(TAG, "Skipped a frame: surface not available", e)
                }
            }
        }

        private fun registerReceiver() {
            if (receiverRegistered) return
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_USER_PRESENT)
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_TIME_CHANGED)
                addAction(Intent.ACTION_TIMEZONE_CHANGED)
                addAction(Intent.ACTION_LOCALE_CHANGED)
                addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
            }
            ContextCompat.registerReceiver(
                this@DepthWallpaperService,
                receiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
            receiverRegistered = true
        }

        private fun unregisterReceiver() {
            if (!receiverRegistered) return
            this@DepthWallpaperService.unregisterReceiver(receiver)
            receiverRegistered = false
        }
    }

    private companion object {
        const val TAG = "DepthWallpaper"
        const val DEFAULT_DEMO = "peak"
        const val CLOCK_FADE_SECONDS = 0.25f
        const val CHANGE_SECONDS = 0.7f
        const val MAX_FRAME_GAP = 0.05f
    }
}
