package com.the1ux.wallzy.editor

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.the1ux.wallzy.R
import com.the1ux.wallzy.domain.SceneSpec
import com.the1ux.wallzy.engine.scene.ClockText
import com.the1ux.wallzy.engine.scene.SceneLayers
import com.the1ux.wallzy.engine.scene.SceneRenderer
import com.the1ux.wallzy.engine.scene.TiltFilter
import com.the1ux.wallzy.engine.scene.TiltSensor
import kotlin.math.abs
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay

/** The wallpaper exactly as the live wallpaper service draws it. Dragging moves the clock. */
@Composable
fun ScenePreview(
    layers: SceneLayers,
    scene: SceneSpec,
    onMoveClock: (x: Float, y: Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val renderer = remember { SceneRenderer(context) }
    val text by clockText(context)
    val tilt by rememberTilt(scene.tilt.enabled && scene.tilt.strength > 0f)
    val current by rememberUpdatedState(scene)
    val move by rememberUpdatedState(onMoveClock)
    val description = stringResource(R.string.preview_description)

    Canvas(
        modifier
            .semantics { contentDescription = description }
            .pointerInput(Unit) {
                var x = 0f
                var y = 0f
                detectDragGestures(
                    onDragStart = {
                        x = current.clock.centerX
                        y = current.clock.centerY
                    },
                ) { change, drag ->
                    change.consume()
                    x += drag.x / size.width
                    y += drag.y / size.height
                    val snapped = if (abs(x - 0.5f) < CENTER_SNAP) 0.5f else x
                    move(snapped.coerceIn(0.1f, 0.9f), y.coerceIn(0.08f, 0.92f))
                }
            },
    ) {
        drawIntoCanvas {
            renderer.draw(
                it.nativeCanvas, size.width.toInt(), size.height.toInt(), layers, scene, text, tilt.x, tilt.y,
            )
        }
    }
}

private const val CENTER_SNAP = 0.025f

@Composable
private fun clockText(context: Context): State<ClockText> {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    return produceState(ClockText.now(context), lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                value = ClockText.now(context)
                delay(ClockText.millisToNextMinute(System.currentTimeMillis()))
            }
        }
    }
}

/** Current tilt, updated once per display frame and only while something is moving. */
@Composable
private fun rememberTilt(enabled: Boolean): State<Offset> {
    val context = LocalContext.current
    val view = LocalView.current
    val filter = remember { TiltFilter() }
    val wake = remember { Channel<Unit>(Channel.CONFLATED) }
    val sensor = remember {
        TiltSensor(
            context,
            filter,
            Handler(Looper.getMainLooper()),
            rotation = { view.display?.rotation ?: 0 },
            onChange = { wake.trySend(Unit) },
        )
    }
    val tilt = remember { mutableStateOf(Offset.Zero) }

    LifecycleResumeEffect(enabled) {
        if (enabled) sensor.start()
        onPauseOrDispose { sensor.stop() }
    }
    LaunchedEffect(Unit) {
        for (signal in wake) {
            var last = withFrameNanos { it }
            while (!filter.isSettled) {
                withFrameNanos { now ->
                    filter.onFrame((now - last) / 1e9f)
                    last = now
                    tilt.value = Offset(filter.x, filter.y)
                }
            }
        }
    }
    return tilt
}
