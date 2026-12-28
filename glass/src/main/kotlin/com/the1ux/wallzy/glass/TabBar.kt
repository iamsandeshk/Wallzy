package com.the1ux.wallzy.glass

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.highlight.Highlight
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

data class GlassTab(val icon: ImageVector, val label: String)

val TabBarHeight = 60.dp

/** Where each tab sits along the bar, in pixels from its start edge. */
private class TabSlots(val widths: List<Float>, inset: Float) {
    private val starts = widths.runningFold(inset, Float::plus)
    private val centers = widths.indices.map { starts[it] + widths[it] / 2 }

    /** Start and width of a selection at [position], which may lie between or just past the tabs. */
    fun at(position: Float): Pair<Float, Float> {
        val inside = position.coerceIn(0f, widths.size - 1f)
        val i = inside.toInt().coerceAtMost(widths.size - 2).coerceAtLeast(0)
        val f = inside - i
        val next = (i + 1).coerceAtMost(widths.size - 1)
        val width = widths[i] + (widths[next] - widths[i]) * f
        return starts[i] + (starts[next] - starts[i]) * f + (position - inside) * width to width
    }

    fun positionAt(x: Float): Float {
        val i = centers.indexOfLast { it <= x }
        if (i < 0) return 0f
        if (i == centers.lastIndex) return i.toFloat()
        return i + (x - centers[i]) / (centers[i + 1] - centers[i])
    }
}

/** Longer labels get wider tabs, so the selection always covers the whole word. */
private fun tabWidths(labels: List<Float>, available: Float, margin: Float): List<Float> {
    val spare = (available - labels.sum()) / labels.size
    val even = available / labels.size
    val softened = labels.map { 0.6f * (it + spare) + 0.4f * even }
    return if (softened.indices.all { softened[it] >= labels[it] + 2 * margin }) softened else labels.map { it + spare }
}

/**
 * The selection is a second piece of glass sitting on the bar. It stretches as it travels, and can
 * be picked up and dragged, when it swells into a lens. Icons and labels are coloured only where the
 * glass covers them, so the colour moves with it.
 */
@Composable
fun GlassTabBar(tabs: List<GlassTab>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    val haptics = rememberGlassHaptics()
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val select by rememberUpdatedState(onSelect)
    val position = remember { Animatable(selected.toFloat()) }
    var dragging by remember { mutableStateOf(false) }
    val press by animateFloatAsState(if (dragging) 1f else 0f, bouncy(), label = "press")
    LaunchedEffect(selected) { if (!dragging) position.animateTo(selected.toFloat(), bouncy()) }

    val lensing = LocalGlassStyle.current.quality == GlassQuality.FULL && LocalBackdrop.current != null
    val bar = rememberLayerBackdrop()
    val lit = rememberLayerBackdrop()
    val underPill = rememberCombinedBackdrop(bar, lit)

    BoxWithConstraints(modifier.height(TabBarHeight)) {
        val measurer = rememberTextMeasurer()
        val density = LocalDensity.current
        val base = textStyle(Type.Tab).copy(fontSize = LABEL_SIZE.sp)
        val (slots, label) = remember(tabs, maxWidth, density, base) {
            with(density) {
                val inset = 3.dp.toPx()
                val margin = 7.dp.toPx()
                val available = maxWidth.toPx() - 2 * inset
                val natural = tabs.map { measurer.measure(it.label, base, maxLines = 1).size.width.toFloat() }
                // Large text settings shrink to what the bar can hold.
                val fit = ((available - 2 * margin * tabs.size) / natural.sum()).coerceAtMost(1f)
                val widths = tabWidths(natural.map { it * fit }, available, margin)
                TabSlots(widths, inset) to base.copy(fontSize = base.fontSize * fit, letterSpacing = base.letterSpacing)
            }
        }
        val stretch = { (abs(position.velocity) / 14f).coerceIn(0f, 1f) }
        val growX = { 1f + 0.16f * stretch() + 0.12f * press }
        val growY = { 1f - 0.1f * stretch() + 0.2f * press }

        /** The selection's outline within the bar, for phones that cannot draw it as a lens. */
        fun pill(size: Size): Path {
            val inset = with(density) { 3.dp.toPx() }
            val (start, width) = slots.at(position.value)
            val centerX = (start + width / 2).let { if (rtl) size.width - it else it }
            val w = width * growX() / 2
            val h = (size.height / 2 - inset) * growY()
            val rect = Rect(centerX - w, size.height / 2 - h, centerX + w, size.height / 2 + h)
            return Path().apply { addRoundRect(RoundRect(rect, CornerRadius(h))) }
        }

        Box(Modifier.fillMaxSize().then(if (lensing) Modifier.layerBackdrop(bar) else Modifier)) {
            Box(Modifier.fillMaxSize().glass(CircleShape, refraction = 22.dp))
        }
        if (lensing) {
            TabRow(tabs, slots, label, Palette.Text)
            // Never seen directly: only the selection's glass shows this coloured copy.
            TabRow(tabs, slots, label, ACTIVE, Modifier.alpha(0f).layerBackdrop(lit))
            Box(
                Modifier
                    .layout { measurable, constraints ->
                        val inset = 3.dp.roundToPx()
                        val (start, width) = slots.at(position.value)
                        val placeable = measurable.measure(
                            Constraints.fixed(width.roundToInt(), constraints.maxHeight - 2 * inset),
                        )
                        layout(constraints.maxWidth, constraints.maxHeight) { placeable.placeRelative(start.roundToInt(), inset) }
                    }
                    .drawBackdrop(
                        underPill,
                        { CircleShape },
                        effects = { if (press > 0.01f) lens(6.dp.toPx() * press, 10.dp.toPx() * press) },
                        highlight = { Highlight.Default.copy(alpha = 0.35f + 0.65f * press.coerceIn(0f, 1f)) },
                        shadow = null,
                        layerBlock = {
                            scaleX = growX()
                            scaleY = growY()
                        },
                        onDrawSurface = { drawRect(Color.White.copy(alpha = (0.15f - 0.08f * press).coerceIn(0f, 1f))) },
                    ),
            )
        } else {
            Box(Modifier.fillMaxSize().drawBehind { drawPath(pill(size), Color(0x2EFFFFFF)) })
            TabRow(
                tabs, slots, label, Palette.Text,
                Modifier.drawWithContent { clipPath(pill(size), ClipOp.Difference) { this@drawWithContent.drawContent() } },
            )
            TabRow(
                tabs, slots, label, ACTIVE,
                Modifier.drawWithContent { clipPath(pill(size)) { this@drawWithContent.drawContent() } },
            )
        }
        Row(
            Modifier
                .fillMaxSize()
                .padding(horizontal = 3.dp)
                .selectableGroup()
                .pointerInput(slots, rtl) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val drag = awaitHorizontalTouchSlopOrCancellation(down.id) { c, _ -> c.consume() }
                            ?: return@awaitEachGesture
                        dragging = true
                        var last = position.value.roundToInt()
                        fun follow(x: Float) {
                            val target = slots.positionAt((if (rtl) size.width - x else x) + 3.dp.toPx())
                            scope.launch { position.animateTo(target, snappy()) }
                            if (target.roundToInt() != last) haptics.tick()
                            last = target.roundToInt()
                        }
                        follow(drag.position.x)
                        horizontalDrag(drag.id) {
                            it.consume()
                            follow(it.position.x)
                        }
                        dragging = false
                        scope.launch { position.animateTo(last.toFloat(), bouncy()) }
                        select(last)
                    }
                },
        ) {
            tabs.forEachIndexed { i, tab ->
                Box(
                    Modifier.width(with(density) { slots.widths[i].toDp() }).fillMaxHeight()
                        .selectable(i == selected, remember { MutableInteractionSource() }, null, role = Role.Tab) {
                            if (i != selected) haptics.tick()
                            select(i)
                        }
                        .describedAs(tab.label),
                )
            }
        }
    }
}

@Composable
private fun TabRow(tabs: List<GlassTab>, slots: TabSlots, label: TextStyle, color: Color, modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    Row(modifier.fillMaxSize().padding(horizontal = 3.dp).clearAndSetSemantics { }) {
        tabs.forEachIndexed { i, tab ->
            Column(
                Modifier.width(with(density) { slots.widths[i].toDp() }).fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(tab.icon, null, tint = color, size = 23.dp)
                BasicText(tab.label, style = label.copy(color = color), maxLines = 1, softWrap = false)
            }
        }
    }
}

private const val LABEL_SIZE = 10.5f
private val ACTIVE = Color(0xFF6FA8FF)
