package com.the1ux.wallzy.engine.scene

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.os.Build
import android.util.LruCache
import com.the1ux.wallzy.domain.ClockSpec
import com.the1ux.wallzy.domain.ClockVisibility
import com.the1ux.wallzy.domain.SceneSpec
import com.the1ux.wallzy.engine.clock.ClockAssets
import com.the1ux.wallzy.engine.clock.ClockFace
import com.the1ux.wallzy.engine.clock.ClockFaceBuilder
import com.the1ux.wallzy.engine.clock.ClockMoment
import com.the1ux.wallzy.engine.clock.LiquidGlass
import com.the1ux.wallzy.engine.clock.LiquidPainter
import java.time.temporal.ChronoUnit
import java.util.WeakHashMap
import kotlin.math.max
import kotlin.math.min

/** The two image layers of a wallpaper. [subject] is null when there is nothing to put in front. */
class SceneLayers(val background: Bitmap, val subject: Bitmap?) {
    internal val kilobytes: Int get() = (background.byteCount + (subject?.byteCount ?: 0)) / 1024
}

/** What a clock looks like, apart from where it is. */
internal data class FaceKey(val spec: ClockSpec, val moment: ClockMoment, val width: Int, val colors: WallpaperColors?)

/** Finished clock faces and picture colours, shared by the app's screens. Safe to use from any thread. */
class SceneCache(kilobytes: Int = 32 * 1024) {
    private val faces = object : LruCache<FaceKey, ClockFace>(kilobytes) {
        override fun sizeOf(key: FaceKey, value: ClockFace) =
            (((value.behind?.byteCount ?: 0) * weight(value.behindGlass) + (value.front?.byteCount ?: 0) * weight(value.frontGlass)) / 1024).toInt() + 1
    }
    private val palettes = WeakHashMap<SceneLayers, WallpaperPalette>()
    private val colors = WeakHashMap<WallpaperPalette, MutableMap<Int, WallpaperColors>>()

    /** The shape of the glass comes on top of its bitmap, at half the size each way. */
    private fun weight(glass: LiquidGlass?) = if (glass == null) 1f else 1.25f

    internal fun face(key: FaceKey): ClockFace? = faces.get(key)

    internal fun put(key: FaceKey, face: ClockFace) {
        faces.put(key, face)
    }

    internal fun colorsIfKnown(layers: SceneLayers, zone: Int): WallpaperColors? =
        synchronized(colors) { palettes[layers]?.let { colors[it]?.get(zone) } }

    internal fun colors(layers: SceneLayers, zone: Int): WallpaperColors {
        colorsIfKnown(layers, zone)?.let { return it }
        val palette = synchronized(colors) { palettes[layers] } ?: WallpaperPalette(layers)
        val found = palette.at((zone + 0.5f) / ZONES)
        synchronized(colors) {
            palettes[layers] = palette
            colors.getOrPut(palette) { mutableMapOf() }[zone] = found
        }
        return found
    }

    fun clear() = faces.evictAll()

    internal companion object {
        /** Colours are worked out per slice of the screen, so they do not flicker as the clock is dragged. */
        const val ZONES = 10
    }
}

/**
 * Draws background, clock and subject. The editor preview and the live wallpaper both use this
 * class, so what you see while editing is what ends up on the screen.
 *
 * Not thread safe, except for [prepare]: use one instance per drawing thread.
 */
class SceneRenderer(context: Context, private val cache: SceneCache = SceneCache(kilobytes = 1)) {
    private val imagePaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val matrix = Matrix()
    private val clockPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val builder = ClockFaceBuilder(ClockAssets.get(context))
    private val liquid by lazy { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) LiquidPainter() else null }
    private val otherMatrix = Matrix()
    private var cached: Pair<FaceKey, ClockFace>? = null

    /** Kept here too, as the shared cache may drop a face before it is drawn, or be too small for it. */
    @Volatile private var prepared: Pair<FaceKey, ClockFace>? = null

    /** Whether [draw] can show this at once, without first having to work out its clock. */
    fun isReady(width: Int, height: Int, layers: SceneLayers, scene: SceneSpec, moment: ClockMoment): Boolean {
        val spec = scene.clock
        val colors = if (spec.matchWallpaper) cache.colorsIfKnown(layers, zone(spec)) ?: return false else null
        val key = key(spec, moment, width, height, colors)
        // The face on screen stays usable even after the shared cache has let go of it.
        return cached?.first == key || prepared?.first == key || cache.face(key) != null
    }

    /** Does the slow part of [draw] ahead of time. Safe to call from any thread. */
    fun prepare(width: Int, height: Int, layers: SceneLayers, scene: SceneSpec, moment: ClockMoment) {
        val spec = scene.clock
        val colors = if (spec.matchWallpaper) cache.colors(layers, zone(spec)) else null
        val key = key(spec, moment, width, height, colors)
        cache.face(key)?.let {
            prepared = key to it
            return
        }
        val face = builder.build(spec, moment, key.width, colors, looseGlass = true)
        // Sends the pictures to the graphics chip now instead of in the middle of a frame.
        face.behind?.prepareToDraw()
        face.front?.prepareToDraw()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            face.behindGlass?.lens?.prepareToDraw()
            face.frontGlass?.lens?.prepareToDraw()
        }
        cache.put(key, face)
        prepared = key to face
    }

    fun draw(
        canvas: Canvas,
        width: Int,
        height: Int,
        layers: SceneLayers,
        scene: SceneSpec,
        moment: ClockMoment,
        tiltX: Float = 0f,
        tiltY: Float = 0f,
        clockAlpha: Float = 1f,
    ) {
        val t = SceneTransform(layers.background.width, layers.background.height, width, height)
        val travel = if (scene.tilt.enabled) t.maxShift * scene.tilt.strength.coerceIn(0f, 1f) else 0f
        val dx = tiltX.coerceIn(-1f, 1f) * travel
        val dy = tiltY.coerceIn(-1f, 1f) * travel
        val depth = scene.depth && layers.subject != null

        drawImage(canvas, layers.background, t, -dx, -dy)
        if (clockAlpha <= 0f) {
            layers.subject?.let {
                if (depth) drawImage(canvas, it, t, dx * SUBJECT_TRAVEL, dy * SUBJECT_TRAVEL) else drawImage(canvas, it, t, -dx, -dy)
            }
            return
        }
        val face = face(scene.clock, moment, width, height, layers)
        fun at(direction: Float) = Offset(
            scene.clock.centerX * width - face.anchorX + dx * CLOCK_TRAVEL * direction,
            max(scene.clock.centerY * height - face.anchorY, height * TOP_LIMIT - face.top) + dy * CLOCK_TRAVEL * direction,
        )
        if (depth) {
            drawClock(canvas, face.behind, at(-1f), clockAlpha)
            matrix.place(t, -dx, -dy)
            drawGlass(canvas, face.behindGlass, at(-1f), clockAlpha, layers.background, null, tiltX, tiltY)
            drawImage(canvas, layers.subject, t, dx * SUBJECT_TRAVEL, dy * SUBJECT_TRAVEL)
            // Both halves move together, or the time would come apart as the phone tilts.
            drawClock(canvas, face.front, at(-1f), clockAlpha)
            matrix.place(t, -dx, -dy)
            otherMatrix.place(t, dx * SUBJECT_TRAVEL, dy * SUBJECT_TRAVEL)
            drawGlass(canvas, face.frontGlass, at(-1f), clockAlpha, layers.background, layers.subject, tiltX, tiltY)
        } else {
            layers.subject?.let { drawImage(canvas, it, t, -dx, -dy) }
            drawClock(canvas, face.behind, at(1f), clockAlpha)
            drawClock(canvas, face.front, at(1f), clockAlpha)
            matrix.place(t, -dx, -dy)
            otherMatrix.place(t, -dx, -dy)
            drawGlass(canvas, face.behindGlass, at(1f), clockAlpha, layers.background, layers.subject, tiltX, tiltY)
            drawGlass(canvas, face.frontGlass, at(1f), clockAlpha, layers.background, layers.subject, tiltX, tiltY)
        }
    }

    private fun drawImage(canvas: Canvas, bitmap: Bitmap, t: SceneTransform, dx: Float, dy: Float) {
        matrix.place(t, dx, dy)
        canvas.drawBitmap(bitmap, matrix, imagePaint)
    }

    private fun Matrix.place(t: SceneTransform, dx: Float, dy: Float) {
        setScale(t.scale, t.scale)
        postTranslate(t.left + dx, t.top + dy)
    }

    /** Draws glass over a picture placed by [matrix] and, in front of it, a [subject] placed by [otherMatrix]. */
    private fun drawGlass(
        canvas: Canvas, glass: LiquidGlass?, at: Offset, alpha: Float, background: Bitmap, subject: Bitmap?, tiltX: Float, tiltY: Float,
    ) {
        if (glass == null || alpha <= 0f) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && canvas.isHardwareAccelerated) {
            liquid?.draw(canvas, glass, at.x, at.y, alpha, background, matrix, subject, otherMatrix, tiltX, tiltY)
        } else {
            clockPaint.alpha = (255 * alpha).toInt().coerceIn(0, 255)
            glass.drawSheen(canvas, at.x, at.y, clockPaint)
        }
    }

    private fun drawClock(canvas: Canvas, bitmap: Bitmap?, at: Offset, alpha: Float) {
        if (bitmap == null || alpha <= 0f) return
        clockPaint.alpha = (255 * alpha).toInt().coerceIn(0, 255)
        canvas.drawBitmap(bitmap, at.x, at.y, clockPaint)
    }

    private fun face(spec: ClockSpec, moment: ClockMoment, width: Int, height: Int, layers: SceneLayers): ClockFace {
        val colors = if (spec.matchWallpaper) cache.colors(layers, zone(spec)) else null
        val key = key(spec, moment, width, height, colors)
        cached?.let { (cachedKey, face) -> if (cachedKey == key) return face }
        val face = prepared?.takeIf { it.first == key }?.second ?: cache.face(key) ?: builder.build(spec, moment, key.width, colors, looseGlass = true).also { cache.put(key, it) }
        cached = key to face
        return face
    }

    private fun key(spec: ClockSpec, moment: ClockMoment, width: Int, height: Int, colors: WallpaperColors?) = FaceKey(
        // Moving the clock does not change how it is drawn.
        spec.copy(centerX = 0f, centerY = 0f, visibility = ClockVisibility.BOTH),
        moment.copy(time = moment.time.truncatedTo(ChronoUnit.MINUTES)),
        (spec.width * min(width, height)).toInt(),
        colors,
    )

    private fun zone(spec: ClockSpec) = (spec.centerY * SceneCache.ZONES).toInt().coerceIn(0, SceneCache.ZONES - 1)

    private class Offset(val x: Float, val y: Float)

    private companion object {
        /** Tall clocks placed high stop here rather than run under the status bar. */
        const val TOP_LIMIT = 0.045f
        const val CLOCK_TRAVEL = 0.35f
        const val SUBJECT_TRAVEL = 0.4f
    }
}
