package com.the1ux.wallzy.studio

import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.the1ux.wallzy.R
import com.the1ux.wallzy.engine.image.toAlphaBitmap
import com.the1ux.wallzy.engine.image.writeTo
import com.the1ux.wallzy.engine.mask.MaskHistory
import com.the1ux.wallzy.glass.Label
import com.the1ux.wallzy.glass.Palette
import com.the1ux.wallzy.glass.GlassButton
import com.the1ux.wallzy.glass.Segments
import com.the1ux.wallzy.glass.SliderRow
import com.the1ux.wallzy.glass.Type
import kotlin.math.min

/** Where the photo sits on screen: fitted, then zoomed and panned by the user. */
internal data class Viewport(val zoom: Float = 1f, val pan: Offset = Offset.Zero) {
    fun scale(view: IntSize, image: IntSize): Float =
        min(view.width.toFloat() / image.width, view.height.toFloat() / image.height) * zoom

    fun origin(view: IntSize, image: IntSize): Offset {
        val s = scale(view, image)
        return Offset((view.width - image.width * s) / 2f, (view.height - image.height * s) / 2f) + pan
    }

    fun toImage(point: Offset, view: IntSize, image: IntSize): Offset =
        (point - origin(view, image)) / scale(view, image)

    /** Zooms about [centroid] so the spot under the fingers stays there. */
    fun transformed(centroid: Offset, panBy: Offset, zoomBy: Float, view: IntSize, image: IntSize): Viewport {
        val newZoom = (zoom * zoomBy).coerceIn(1f, 8f)
        val k = newZoom / zoom
        val fromCenter = centroid - Offset(view.width / 2f, view.height / 2f)
        val moved = fromCenter - (fromCenter - pan) * k + panBy
        val s = copy(zoom = newZoom).scale(view, image)
        val limitX = image.width * s / 2f
        val limitY = image.height * s / 2f
        return Viewport(newZoom, Offset(moved.x.coerceIn(-limitX, limitX), moved.y.coerceIn(-limitY, limitY)))
    }
}

@Composable
fun MaskEditor(photo: Bitmap, history: MaskHistory, onCancel: () -> Unit, onDone: () -> Unit) {
    var erase by remember { mutableStateOf(false) }
    var brush by remember { mutableFloatStateOf(0.4f) }
    // The mask changes in place, so this counter is what tells Compose to redraw.
    var version by remember { mutableIntStateOf(0) }
    val overlay = remember(history) { history.current.toAlphaBitmap() }

    BackHandler(onBack = onCancel)
    Column(Modifier.fillMaxSize().background(Palette.Background).safeDrawingPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassButton(stringResource(R.string.cancel), onCancel)
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                GlassButton(
                    stringResource(R.string.undo),
                    {
                        history.undo()
                        history.current.writeTo(overlay)
                        version++
                    },
                    enabled = version >= 0 && history.canUndo,
                )
            }
            GlassButton(stringResource(R.string.done), onDone, color = Palette.Accent)
        }
        MaskCanvas(
            photo, history, overlay, version, erase, brush,
            onChanged = {
                history.current.writeTo(overlay)
                version++
            },
            modifier = Modifier.weight(1f).fillMaxWidth(),
        )
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Label(
                stringResource(R.string.mask_help),
                Modifier.fillMaxWidth(),
                type = Type.Caption,
                color = Palette.SecondaryText,
                align = TextAlign.Center,
            )
            Segments(
                listOf(false to stringResource(R.string.mask_add), true to stringResource(R.string.mask_erase)),
                erase,
                { erase = it },
            )
            SliderRow(stringResource(R.string.brush_size), brush, { brush = it })
        }
    }
}

@Composable
private fun MaskCanvas(
    photo: Bitmap,
    history: MaskHistory,
    overlay: Bitmap,
    version: Int,
    erase: Boolean,
    brush: Float,
    onChanged: () -> Unit,
    modifier: Modifier,
) {
    var viewport by remember { mutableStateOf(Viewport()) }
    var finger by remember { mutableStateOf<Offset?>(null) }
    val image = IntSize(photo.width, photo.height)
    val matrix = remember { Matrix() }
    val photoPaint = remember { Paint(Paint.FILTER_BITMAP_FLAG) }
    val overlayPaint = remember {
        Paint(Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = PorterDuffColorFilter(Palette.Mask.toArgb(), PorterDuff.Mode.SRC_IN)
            alpha = 135
        }
    }

    Canvas(
        modifier
            .clipToBounds()
            .pointerInput(history, erase, brush) {
                val radius = (6 + 54 * brush).dp.toPx()
                awaitEachGesture {
                    val first = awaitFirstDown()
                    var last = first.position
                    var painting = false
                    var pinching = false

                    // Brush size is fixed on screen, so zooming in paints finer detail.
                    fun stroke(to: Offset) {
                        val mask = history.current
                        val k = mask.width.toFloat() / image.width
                        val a = viewport.toImage(last, size, image) * k
                        val b = viewport.toImage(to, size, image) * k
                        mask.paint(a.x, a.y, b.x, b.y, radius / viewport.scale(size, image) * k, erase)
                        last = to
                        onChanged()
                    }

                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.isEmpty()) break
                        if (pressed.size > 1 && !pinching) {
                            pinching = true
                            finger = null
                            // The second finger means the first was never meant to paint.
                            if (painting) {
                                history.undo()
                                onChanged()
                            }
                        }
                        if (pinching) {
                            if (pressed.size > 1) {
                                viewport = viewport.transformed(
                                    event.calculateCentroid(useCurrent = false),
                                    event.calculatePan(),
                                    event.calculateZoom(),
                                    size,
                                    image,
                                )
                            }
                        } else {
                            val change = pressed.first()
                            if (change.positionChanged()) {
                                if (!painting) {
                                    painting = true
                                    history.beginStroke()
                                }
                                finger = change.position
                                stroke(change.position)
                            }
                        }
                        event.changes.forEach { it.consume() }
                    }
                    if (!painting && !pinching) {
                        history.beginStroke()
                        stroke(first.position)
                    }
                    finger = null
                }
            },
    ) {
        if (version < 0) return@Canvas // Reading the counter subscribes this drawing to mask changes.
        val view = IntSize(size.width.toInt(), size.height.toInt())
        val scale = viewport.scale(view, image)
        val origin = viewport.origin(view, image)
        drawIntoCanvas {
            matrix.setScale(scale, scale)
            matrix.postTranslate(origin.x, origin.y)
            it.nativeCanvas.drawBitmap(photo, matrix, photoPaint)
            val k = scale * image.width / overlay.width
            matrix.setScale(k, scale * image.height / overlay.height)
            matrix.postTranslate(origin.x, origin.y)
            it.nativeCanvas.drawBitmap(overlay, matrix, overlayPaint)
        }
        finger?.let { drawCircle(Color.White, (6 + 54 * brush).dp.toPx(), it, style = Stroke(1.5.dp.toPx())) }
    }
}
