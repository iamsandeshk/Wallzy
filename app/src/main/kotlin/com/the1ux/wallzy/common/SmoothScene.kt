package com.the1ux.wallzy.common

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import com.the1ux.wallzy.domain.SceneSpec
import com.the1ux.wallzy.engine.clock.ClockMoment
import com.the1ux.wallzy.engine.scene.SceneCache
import com.the1ux.wallzy.engine.scene.SceneLayers
import com.the1ux.wallzy.engine.scene.SceneRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.withContext

/** Shared by every screen, so going back to a page does not draw its clocks again. */
val sceneCache = SceneCache()

private data class Frame(val layers: SceneLayers, val scene: SceneSpec, val moment: ClockMoment)

/**
 * Draws scenes without ever holding up a frame. Until a new clock is finished in the background the
 * previous one stays, or the picture alone when there is none yet.
 */
class SmoothScene internal constructor(private val renderer: SceneRenderer) {
    private var wanted by mutableStateOf<Frame?>(null)
    private var size by mutableStateOf(IntSize.Zero)
    private var finished by mutableIntStateOf(0)
    private var last: Frame? = null
    private val clock = Animatable(1f)

    internal fun want(layers: SceneLayers, scene: SceneSpec, moment: ClockMoment) {
        wanted = Frame(layers, scene, moment)
    }

    /** Goes on the canvas. Knowing the size before the first drawing gives the clock a head start. */
    val measure: Modifier = Modifier.onSizeChanged { size = it }

    private fun isReady(frame: Frame, size: IntSize) =
        renderer.isReady(size.width, size.height, frame.layers, frame.scene, frame.moment)

    internal suspend fun prepareFrames() {
        snapshotFlow { wanted?.takeIf { size.width > 0 && size.height > 0 }?.let { it to size } }
            .filterNotNull()
            .conflate()
            .collect { (frame, size) ->
                if (!isReady(frame, size)) {
                    if (last == null) clock.snapTo(0f)
                    withContext(Dispatchers.Default) {
                        renderer.prepare(size.width, size.height, frame.layers, frame.scene, frame.moment)
                    }
                }
                finished++
                clock.animateTo(1f)
            }
    }

    fun DrawScope.draw(tilt: Offset = Offset.Zero) {
        finished // Read so that a clock finished in the background is drawn at once.
        val size = IntSize(size.width.toInt(), size.height.toInt())
        val next = wanted ?: return
        val ready = isReady(next, size)
        val frame = if (ready) next else last?.takeIf { isReady(it, size) } ?: next
        val showClock = ready || frame !== next
        if (showClock) last = frame
        drawIntoCanvas {
            renderer.draw(
                it.nativeCanvas, size.width, size.height, frame.layers, frame.scene, frame.moment,
                tilt.x, tilt.y, clockAlpha = if (showClock) clock.value else 0f,
            )
        }
    }
}

@Composable
fun rememberSmoothScene(layers: SceneLayers?, scene: SceneSpec, moment: ClockMoment): SmoothScene {
    val context = LocalContext.current
    val smooth = remember { SmoothScene(SceneRenderer(context, sceneCache)) }
    if (layers != null) smooth.want(layers, scene, moment)
    LaunchedEffect(smooth) { smooth.prepareFrames() }
    return smooth
}
