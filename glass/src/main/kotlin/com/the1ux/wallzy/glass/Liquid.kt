package com.the1ux.wallzy.glass

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import kotlin.math.abs

/** Room kept around whatever a liquid thumb refracts, as the thumb swells past its track. */
internal val LiquidMargin = 14.dp

/** Whether a liquid thumb can bend what is under it, or has to make do with clear glass. */
internal val canRefract: Boolean
    @Composable get() = LocalGlassStyle.current.quality == GlassQuality.FULL && !LocalOnGlass.current

/** Close behind the finger, yet slow enough to show momentum. */
internal fun trailing() = spring(dampingRatio = 0.78f, stiffness = 1100f, visibilityThreshold = 0.0005f)

internal fun settling() = spring(dampingRatio = 0.58f, stiffness = 380f, visibilityThreshold = 0.0005f)

/** Rises at once and drains slowly, so that even a quick tap shows the liquid. */
@Composable
internal fun liquidity(active: Boolean): State<Float> = animateFloatAsState(
    if (active) 1f else 0f,
    if (active) spring(0.6f, 700f) else spring(0.75f, Spring.StiffnessLow),
    label = "liquid",
)

/** 0..1 for how fast this is moving. [full] is the speed, in units a second, that counts as 1. */
internal fun Animatable<Float, AnimationVector1D>.rush(full: Float) = (abs(velocity) / full).coerceIn(0f, 1f)

/**
 * A drop of clear glass that bends and magnifies [under]. Invisible at an [amount] of 0. It swells by
 * [grow] of its size, and [rush] pulls it out along its way, thinner but no smaller.
 */
@Composable
internal fun LiquidDrop(
    under: Backdrop,
    amount: () -> Float,
    rush: () -> Float,
    grow: DpOffset,
    modifier: Modifier = Modifier,
    refraction: Dp = 9.dp,
) {
    fun p() = amount().coerceIn(0f, 1f)
    Box(
        modifier.fillMaxSize().drawBackdrop(
            under,
            { CircleShape },
            effects = {
                val p = p()
                if (p > 0.01f) lens(refraction.toPx() * p, refraction.toPx() * 2.2f * p, depthEffect = true, chromaticAberration = true)
            },
            highlight = { Highlight.Default.copy(alpha = p()) },
            shadow = { Shadow(radius = 10.dp, color = Color.Black.copy(alpha = 0.3f * p())) },
            innerShadow = { InnerShadow(radius = 7.dp, color = Color.Black.copy(alpha = 0.22f * p())) },
            layerBlock = {
                alpha = (amount() * 2.5f).coerceIn(0f, 1f)
                scaleX = (1f + grow.x.toPx() / size.width * amount()) * (1f + 0.28f * rush())
                scaleY = (1f + grow.y.toPx() / size.height * amount()) * (1f - 0.2f * rush())
            },
            onDrawSurface = { drawSheen(p()) },
        ),
    )
}

/** Light caught along the top and pooling at the bottom. */
private fun DrawScope.drawSheen(p: Float) {
    drawRect(
        Brush.verticalGradient(
            0f to Color.White.copy(alpha = 0.16f * p), 0.4f to Color.White.copy(alpha = 0.02f * p),
            0.75f to Color.White.copy(alpha = 0.02f * p), 1f to Color.White.copy(alpha = 0.1f * p),
        ),
    )
}

/** The same drop where nothing can be refracted: clear, with a lit rim. */
internal fun DrawScope.drawPlainDrop(p: Float, topLeft: Offset = Offset.Zero, size: Size = this.size) {
    val radius = CornerRadius(size.height / 2)
    drawRoundRect(
        Brush.verticalGradient(
            listOf(Color.White.copy(alpha = 0.34f * p), Color.White.copy(alpha = 0.12f * p), Color.White.copy(alpha = 0.26f * p)),
            topLeft.y, topLeft.y + size.height,
        ),
        topLeft, size, radius,
    )
    drawRoundRect(
        Brush.linearGradient(
            listOf(Color.White.copy(alpha = 0.95f * p), Color.White.copy(alpha = 0.2f * p), Color.White.copy(alpha = 0.7f * p)),
            topLeft, Offset(topLeft.x + size.width, topLeft.y + size.height),
        ),
        topLeft, size, radius, style = Stroke(1.dp.toPx()),
    )
}

/** Reaches [margin] past its place on every side without taking up more room. */
internal fun Modifier.bleed(margin: Dp) = layout { measurable, constraints ->
    val m = margin.roundToPx()
    val placeable = measurable.measure(constraints.offset(2 * m, 2 * m))
    layout(placeable.width - 2 * m, placeable.height - 2 * m) { placeable.place(-m, -m) }
}

/** Fills the height given, [width] pixels wide and [start] pixels in from the start edge. */
internal fun Modifier.slot(inset: Dp, start: () -> Float, width: () -> Float) = layout { measurable, constraints ->
    val gap = inset.roundToPx()
    val placeable = measurable.measure(
        Constraints.fixed(width().toInt().coerceAtLeast(0), (constraints.maxHeight - 2 * gap).coerceAtLeast(0)),
    )
    layout(constraints.maxWidth, constraints.maxHeight) { placeable.placeRelative(start().toInt(), gap) }
}
