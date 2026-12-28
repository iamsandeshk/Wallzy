package com.the1ux.wallzy.common

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.the1ux.wallzy.glass.Palette
import com.the1ux.wallzy.glass.Type
import com.the1ux.wallzy.glass.glass
import com.the1ux.wallzy.glass.textStyle
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/** A scrolling list as its title sees it. */
class TitleScroll(private val offset: () -> Float, val toTop: suspend () -> Unit) {
    /** Pixels scrolled from the top, or a huge number once the title's own row is gone. */
    val pixels: Float get() = offset()
}

fun LazyListState.forTitle() = TitleScroll(
    { if (firstVisibleItemIndex == 0) firstVisibleItemScrollOffset.toFloat() else FAR },
    { animateScrollToItem(0) },
)

fun LazyGridState.forTitle() = TitleScroll(
    { if (firstVisibleItemIndex == 0) firstVisibleItemScrollOffset.toFloat() else FAR },
    { animateScrollToItem(0) },
)

/**
 * A page's large title. Once the page scrolls it springs into a small glass pill that stays at the
 * top, [besideBack] or in the corner; tapping the pill returns to the top. The page keeps the
 * title's place with a [ScreenTitle].
 */
@Composable
fun CollapsingTitle(text: String, scroll: TitleScroll, modifier: Modifier = Modifier, besideBack: Boolean = false) {
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val scope = rememberCoroutineScope()
    val insets = WindowInsets.safeDrawing.asPaddingValues()
    val top = insets.calculateTopPadding()
    val start = insets.calculateStartPadding(direction)
    val threshold = with(density) { (if (besideBack) 30.dp else 8.dp).toPx() }
    val collapsed by remember(scroll, threshold) { derivedStateOf { scroll.pixels > threshold } }
    val pill by animateFloatAsState(if (collapsed) 1f else 0f, spring(0.72f, 420f), label = "title")
    val glassy by remember { derivedStateOf { pill > 0.02f } }

    BoxWithConstraints(modifier.fillMaxWidth()) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(top + 76.dp)
                .graphicsLayer { alpha = pill.coerceIn(0f, 1f) }
                .background(Brush.verticalGradient(listOf(Palette.Background.copy(alpha = 0.9f), Palette.Background.copy(alpha = 0.55f), Color.Transparent))),
        )
        val measurer = rememberTextMeasurer()
        val full = textStyle(Type.Large)
        val room = with(density) { (maxWidth - start - insets.calculateEndPadding(direction) - 40.dp).toPx() }
        // Long names and large text settings shrink to one line.
        val style = remember(text, full, room, density) {
            val width = measurer.measure(text, full, maxLines = 1, softWrap = false).size.width
            full.copy(fontSize = full.fontSize * (room / width).coerceAtMost(1f))
        }
        val words = remember(text, style, density) { measurer.measure(text, style, maxLines = 1, softWrap = false).size }
        val line = remember(full, density) { measurer.measure("W", full).size.height }

        fun px(dp: Float) = dp * density.density
        val height = px(if (besideBack) 48f else 44f)
        val endWidth = words.width * SMALL + px(34f)
        val endX = with(density) { start.toPx() } + px(if (besideBack) 74f else 20f)
        val endY = with(density) { top.toPx() } + px(if (besideBack) 40f else 36f)
        val restX = with(density) { start.toPx() } + px(20f)

        /** The title's middle when large, moving with the page until it reaches the pill's place. */
        fun restY() = max(with(density) { top.toPx() } + px(if (besideBack) 76f else 20f) + line / 2f - scroll.pixels, endY)

        if (glassy) {
            Box(
                Modifier
                    .layout { measurable, constraints ->
                        val w = lerp(words.width.toFloat(), endWidth, pill)
                        val h = lerp(words.height.toFloat(), height, pill)
                        val placeable = measurable.measure(Constraints.fixed(w.roundToInt().coerceAtLeast(1), h.roundToInt().coerceAtLeast(1)))
                        layout(constraints.maxWidth, (endY + height).roundToInt()) {
                            placeable.placeRelative(lerp(restX, endX, pill).roundToInt(), (lerp(restY(), endY, pill) - h / 2).roundToInt())
                        }
                    }
                    .glass(CircleShape, refraction = 12.dp) { alpha = pill.coerceIn(0f, 1f) }
                    .clickable(null, indication = null, enabled = collapsed) { scope.launch { scroll.toTop() } },
            )
        }
        BasicText(
            text,
            Modifier
                .graphicsLayer {
                    val scale = lerp(1f, SMALL, pill)
                    transformOrigin = TransformOrigin(if (direction == LayoutDirection.Rtl) 1f else 0f, 0.5f)
                    scaleX = scale
                    scaleY = scale
                    val x = lerp(restX, endX + px(17f), pill)
                    translationX = if (direction == LayoutDirection.Rtl) -x else x
                    translationY = lerp(restY(), endY, pill) - size.height / 2
                }
                .semantics {
                    heading()
                    // Drawn last, read first.
                    traversalIndex = -1f
                },
            style = style, maxLines = 1, softWrap = false,
        )
    }
}

private const val FAR = 1e6f

/** The pill's text size as a share of the large title's. */
private const val SMALL = 0.68f
