package com.the1ux.wallzy.glass

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/** Records a track for a thumb to refract. Opaque, or the real track would show through the glass as well. */
@Composable
private fun rememberTrack(): LayerBackdrop = rememberLayerBackdrop {
    drawRect(Palette.Card)
    drawContent()
}

/**
 * White at rest. As [press] approaches 1 it melts into a larger drop of clear glass that bends the
 * track, and [rush] stretches it.
 */
@Composable
private fun Thumb(track: Backdrop, press: () -> Float, rush: () -> Float, modifier: Modifier) {
    val refracts = canRefract
    val liquid by remember(press) { derivedStateOf { press() > 0.01f } }
    Box(modifier.size(38.dp, 24.dp)) {
        if (refracts && liquid) LiquidDrop(track, press, rush, THUMB_GROWTH)
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val p = press()
                    scaleX = (1f + THUMB_GROWTH.x.toPx() / size.width * p) * (1f + 0.28f * rush())
                    scaleY = (1f + THUMB_GROWTH.y.toPx() / size.height * p) * (1f - 0.2f * rush())
                    shadowElevation = if (p > 0.01f) 0f else 3.dp.toPx()
                    shape = CircleShape
                }
                .drawBehind {
                    val p = press().coerceIn(0f, 1f)
                    val solid = (1f - 1.6f * p).coerceAtLeast(0f)
                    if (!refracts && p > 0f) drawPlainDrop(p)
                    drawRoundRect(Color.White.copy(alpha = solid), cornerRadius = CornerRadius(size.height / 2))
                },
        )
    }
}

private val THUMB_GROWTH = DpOffset(20.dp, 14.dp)

@Composable
fun ToggleRow(
    text: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val haptics = rememberGlassHaptics()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val on by rememberUpdatedState(checked)
    val change by rememberUpdatedState(onChange)
    val scope = rememberCoroutineScope()
    var dragging by remember { mutableStateOf(false) }
    val position = remember { Animatable(if (checked) 1f else 0f) }
    LaunchedEffect(checked, dragging) { if (!dragging) position.animateTo(if (checked) 1f else 0f, settling()) }
    val travelling by remember { derivedStateOf { abs(position.value - position.targetValue) > 0.12f } }
    val press by liquidity(enabled && (pressed || dragging || travelling))
    val track = rememberTrack()
    val rtl by rememberUpdatedState(LocalLayoutDirection.current == LayoutDirection.Rtl)
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .alpha(if (enabled) 1f else 0.4f)
            .toggleable(checked, interaction, null, enabled, Role.Switch) {
                haptics.toggle(it)
                onChange(it)
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Label(text, Modifier.weight(1f).padding(end = 12.dp))
        Box(
            Modifier.size(64.dp, 30.dp).pointerInput(enabled) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val drag = awaitHorizontalTouchSlopOrCancellation(down.id) { c, _ -> c.consume() } ?: return@awaitEachGesture
                    dragging = true
                    var place = if (on) 1f else 0f
                    var last = drag.position.x
                    fun follow(x: Float) {
                        val side = place > 0.5f
                        place += (if (rtl) last - x else x - last) / TOGGLE_TRAVEL.toPx()
                        last = x
                        if (place > 0.5f != side) haptics.toggle(!side)
                        // Pulled past its end, the thumb gives a little.
                        val inside = place.coerceIn(0f, 1f)
                        val target = inside + (place - inside).coerceIn(-1f, 1f) * 0.12f
                        scope.launch { position.animateTo(target, trailing()) }
                    }
                    horizontalDrag(drag.id) {
                        it.consume()
                        follow(it.position.x)
                    }
                    if (place > 0.5f != on) change(!on)
                    dragging = false
                }
            },
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(
                Modifier.fillMaxSize().bleed(LiquidMargin).layerBackdrop(track).padding(LiquidMargin).drawBehind {
                    val color = lerp(OFF, Palette.Accent, position.value.coerceIn(0f, 1f))
                    drawRoundRect(color, cornerRadius = CornerRadius(size.height / 2))
                },
            )
            Thumb(
                track, { press }, { position.rush(9f) },
                Modifier.graphicsLayer {
                    val x = 3.dp.toPx() + TOGGLE_TRAVEL.toPx() * position.value
                    translationX = if (rtl) -x else x
                },
            )
        }
    }
}

private val TOGGLE_TRAVEL = 20.dp
private val OFF = Color(0x33FFFFFF)

/** A labelled slider over 0..1. [trackBrush] replaces the usual fill, for picking colours. */
@Composable
fun SliderRow(
    text: String,
    value: Float,
    onChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    trackBrush: Brush? = null,
    startLabel: String? = null,
    endLabel: String? = null,
) {
    val current by rememberUpdatedState(value)
    val change by rememberUpdatedState(onChange)
    val rtl by rememberUpdatedState(LocalLayoutDirection.current == LayoutDirection.Rtl)
    val haptics = rememberGlassHaptics()
    var dragging by remember { mutableStateOf(false) }
    val press by liquidity(dragging)
    val position = remember { Animatable(value.coerceIn(0f, 1f)) }
    LaunchedEffect(value) { position.animateTo(value.coerceIn(0f, 1f), trailing()) }
    val track = rememberTrack()
    Row(
        modifier.fillMaxWidth().alpha(if (enabled) 1f else 0.4f),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (startLabel != null) {
            Label(startLabel, Modifier.padding(end = 12.dp), Type.Caption, Palette.SecondaryText)
        } else {
            Label(text, Modifier.weight(0.4f).padding(end = 12.dp))
        }
        BoxWithConstraints(
            Modifier
                .weight(if (startLabel != null) 1f else 0.6f)
                .height(48.dp)
                .semantics {
                    contentDescription = text
                    progressBarRangeInfo = ProgressBarRangeInfo(current.coerceIn(0f, 1f), 0f..1f)
                    if (enabled) {
                        setProgress {
                            change(it.coerceIn(0f, 1f))
                            true
                        }
                    } else {
                        disabled()
                    }
                }
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    val inset = 19.dp.toPx()
                    fun set(x: Float) {
                        val f = ((x - inset) / (size.width - 2 * inset)).coerceIn(0f, 1f)
                        val next = if (rtl) 1f - f else f
                        if ((next == 0f || next == 1f) && next != current) haptics.tick()
                        change(next)
                    }
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        dragging = true
                        // Waiting for horizontal movement leaves vertical drags to a scrolling panel.
                        val drag = awaitHorizontalTouchSlopOrCancellation(down.id) { c, _ -> c.consume() }
                        if (drag != null) {
                            set(drag.position.x)
                            horizontalDrag(drag.id) {
                                it.consume()
                                set(it.position.x)
                            }
                        } else if (currentEvent.changes.none { it.isConsumed }) {
                            set(down.position.x)
                        }
                        dragging = false
                    }
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            val travel = maxWidth - 38.dp
            Box(
                Modifier.fillMaxSize().bleed(LiquidMargin).layerBackdrop(track).padding(LiquidMargin).drawBehind {
                    val h = (if (trackBrush != null) 14.dp else 6.dp).toPx()
                    val top = (size.height - h) / 2
                    val radius = CornerRadius(h / 2)
                    val x = 19.dp.toPx() + (size.width - 38.dp.toPx()) * position.value
                    if (trackBrush != null) {
                        drawRoundRect(trackBrush, Offset(0f, top), Size(size.width, h), radius)
                    } else {
                        drawRoundRect(Color(0x33FFFFFF), Offset(0f, top), Size(size.width, h), radius)
                        val start = if (rtl) size.width - x else 0f
                        drawRoundRect(Palette.Accent, Offset(start, top), Size(x, h), radius)
                    }
                },
            )
            Thumb(
                track, { press }, { position.rush(5f) },
                Modifier.graphicsLayer {
                    val x = travel.toPx() * position.value
                    translationX = if (rtl) -x else x
                },
            )
        }
        endLabel?.let { Label(it, Modifier.padding(start = 12.dp), Type.Caption, Palette.SecondaryText) }
    }
}

/** One choice out of a few. The selection can be tapped along or dragged, and turns liquid while it moves. */
@Composable
fun <T> Segments(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    val haptics = rememberGlassHaptics()
    val scope = rememberCoroutineScope()
    val index = options.indexOfFirst { it.first == selected }.coerceAtLeast(0)
    val current by rememberUpdatedState(options)
    val select by rememberUpdatedState(onSelect)
    val chosen by rememberUpdatedState(index)
    var dragging by remember { mutableStateOf(false) }
    val position = remember { Animatable(index.toFloat()) }
    LaunchedEffect(index, dragging) { if (!dragging) position.animateTo(index.toFloat(), settling()) }
    val travelling by remember { derivedStateOf { abs(position.value - position.targetValue) > 0.12f } }
    val press by liquidity(dragging || travelling)
    val liquid by remember { derivedStateOf { press > 0.01f } }
    val refracts = canRefract
    val under = rememberTrack()
    val rtl by rememberUpdatedState(LocalLayoutDirection.current == LayoutDirection.Rtl)
    BoxWithConstraints(
        modifier.fillMaxWidth().pointerInput(options.size) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val drag = awaitHorizontalTouchSlopOrCancellation(down.id) { c, _ -> c.consume() } ?: return@awaitEachGesture
                dragging = true
                var last = chosen
                fun follow(x: Float) {
                    val end = options.size - 1f
                    val at = (if (rtl) size.width - x else x) / size.width * options.size - 0.5f
                    val inside = at.coerceIn(0f, end)
                    if (inside.roundToInt() != last) haptics.tick()
                    last = inside.roundToInt()
                    scope.launch { position.animateTo(inside + (at - inside).coerceIn(-1f, 1f) * 0.06f, trailing()) }
                }
                follow(drag.position.x)
                horizontalDrag(drag.id) {
                    it.consume()
                    follow(it.position.x)
                }
                if (last != chosen) select(current[last].first)
                dragging = false
            }
        },
    ) {
        val inset = 3.dp
        val gap = with(LocalDensity.current) { inset.toPx() }
        val slot = constraints.maxWidth.toFloat() / options.size
        Row(
            Modifier
                .bleed(LiquidMargin)
                .layerBackdrop(under)
                .padding(LiquidMargin)
                .fillMaxWidth()
                .clip(CircleShape)
                .background(Palette.Fill)
                .drawBehind {
                    val p = press.coerceIn(0f, 1f)
                    val gap = inset.toPx()
                    val x = if (rtl) size.width - slot * (position.value + 1) else slot * position.value
                    val at = Offset(x + gap, gap)
                    val shape = Size(slot - 2 * gap, size.height - 2 * gap)
                    drawRoundRect(Color.White.copy(alpha = 0.32f * (1f - p)), at, shape, CornerRadius(shape.height / 2))
                    if (!refracts && p > 0f) drawPlainDrop(p, at, shape)
                }
                .selectableGroup(),
        ) {
            for ((value, label) in options) {
                Box(
                    Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .selectable(value == selected, remember { MutableInteractionSource() }, null, role = Role.RadioButton) {
                            if (value != selected) haptics.tick()
                            onSelect(value)
                        }
                        .padding(horizontal = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Label(label, type = Type.Button, maxLines = 1)
                }
            }
        }
        if (refracts && liquid) {
            Box(
                Modifier.matchParentSize()
                    .slot(inset, { slot * position.value + gap }, { slot - 2 * gap }),
            ) {
                LiquidDrop(under, { press }, { position.rush(8f) }, DpOffset(12.dp, 12.dp), refraction = 12.dp)
            }
        }
    }
}
