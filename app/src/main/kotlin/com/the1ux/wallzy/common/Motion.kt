package com.the1ux.wallzy.common

import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.FrameRateCategory
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.preferredFrameRate
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp

/** How one page replaces another. */
enum class PageMotion {
    /** Pushed in from the side. */
    SLIDE,

    /** Grows out of the wallpaper that was tapped, and shrinks back into it. */
    ZOOM,

    /** The same wallpaper stays put and only the controls change. */
    BLEND,

    /** Rises from the bottom. */
    RISE,
}

/** False while a page is still moving into place. Heavy or attention-grabbing work can wait for it. */
val LocalPageSettled = staticCompositionLocalOf { true }

/** Remembers where the last opened wallpaper was, so that its page can grow out of it. */
class Hero {
    var origin: Rect? = null
}

val LocalHero = staticCompositionLocalOf { Hero() }

private const val DURATION = 450

/** A new page is built in the first frame or two. Starting just after keeps that out of the movement. */
private const val HEAD_START = 40

/** Gives the arriving page a moment to draw the same picture before it starts to show. */
private const val BLEND_DELAY = 90
private val Settle: Easing = CubicBezierEasing(0.28f, 0.5f, 0.1f, 1f)

/** Close to even, because a held back swipe runs through it by hand. */
private val Return: Easing = CubicBezierEasing(0.4f, 0.2f, 0.5f, 1f)

private fun <T> move(easing: Easing = Settle): FiniteAnimationSpec<T> =
    tween(DURATION, if (easing === Settle) HEAD_START else 0, easing)

/**
 * Transitions between pages. [direction] is 1 when a new page comes from the right, -1 from the left.
 * While a back swipe is held, [easing] is linear so that the page stays under the finger.
 */
class PageTransitions(private val direction: Int, private val easing: Easing = Settle) {
    /** The new page arriving on top. */
    fun arrive(motion: PageMotion): EnterTransition = when (motion) {
        PageMotion.SLIDE -> slideInHorizontally(move(easing)) { it * direction }
        PageMotion.ZOOM -> EnterTransition.None
        PageMotion.BLEND -> fadeIn(tween(260, BLEND_DELAY))
        PageMotion.RISE -> slideInVertically(move(easing)) { it }
    }

    /** The old page while another one covers it. */
    fun recede(motion: PageMotion): ExitTransition = when (motion) {
        PageMotion.SLIDE -> slideOutHorizontally(move(easing)) { -it * direction / 4 } + fadeOut(move(easing), 0.5f)
        PageMotion.ZOOM -> fadeOut(move(easing), 0.35f)
        // Barely fades: it only has to stay until the new page is fully opaque.
        PageMotion.BLEND -> fadeOut(tween(260 + BLEND_DELAY), 0.99f)
        PageMotion.RISE -> fadeOut(move(easing), 0.4f) + scaleOut(move(easing), 0.94f)
    }

    /** The old page coming back into view. */
    fun reveal(motion: PageMotion): EnterTransition = when (motion) {
        PageMotion.SLIDE -> slideInHorizontally(move(easing)) { -it * direction / 4 } + fadeIn(move(easing), 0.5f)
        PageMotion.ZOOM -> fadeIn(move(easing), 0.35f)
        PageMotion.BLEND -> fadeIn(tween(260), 0.99f)
        PageMotion.RISE -> fadeIn(move(easing), 0.4f) + scaleIn(move(easing), 0.94f)
    }

    /** The top page going away. */
    fun leave(motion: PageMotion): ExitTransition = when (motion) {
        PageMotion.SLIDE -> slideOutHorizontally(move(easing)) { it * direction }
        PageMotion.ZOOM -> ExitTransition.None
        PageMotion.BLEND -> fadeOut(tween(260))
        PageMotion.RISE -> slideOutVertically(move(easing)) { it }
    }

    companion object {
        val HeldEasing: Easing = LinearEasing
    }
}

/**
 * Wraps a page so that its corners are rounded while it moves. With [zoom] it also grows out of the
 * tapped wallpaper. [isCovered] says whether the page is leaving because another was opened on top.
 */
@Composable
fun AnimatedContentScope.Page(zoom: Boolean, isCovered: () -> Boolean, content: @Composable () -> Unit) {
    val showing = transition.targetState == EnterExitState.Visible
    var opened by rememberSaveable { mutableStateOf(false) }
    // Underneath, the page keeps its shape: the one on top does the moving.
    val underneath = remember(showing) { if (showing) opened else isCovered() }
    LaunchedEffect(transition.currentState) { if (transition.currentState == EnterExitState.Visible) opened = true }
    val progress by transition.animateFloat(
        { move(if (targetState == EnterExitState.Visible) Settle else Return) },
        label = "page",
    ) { if (it == EnterExitState.Visible) 1f else 0f }
    val settled = underneath || transition.currentState == EnterExitState.Visible
    val hero = LocalHero.current
    val origin = remember { if (zoom) hero.origin else null }

    Box(
        Modifier.fillMaxSize().preferredFrameRate(FrameRateCategory.High).graphicsLayer {
            val p = progress
            if (underneath || p >= 1f || size.width == 0f) return@graphicsLayer
            clip = true
            val radius = 40.dp.toPx()
            if (!zoom) {
                shape = Window(0f, radius * ((1f - p) * 12f).coerceAtMost(1f))
                return@graphicsLayer
            }
            // Opened by some other route: a gentle rise from the middle of the screen.
            val from = origin ?: Rect(size.width * 0.1f, size.height * 0.1f, size.width * 0.9f, size.height * 0.9f)
            val scale = lerp(from.width / size.width, 1f, p)
            val height = lerp(from.height / scale, size.height, p).coerceAtMost(size.height)
            val crop = (size.height - height) / 2
            transformOrigin = TransformOrigin(0f, 0f)
            scaleX = scale
            scaleY = scale
            translationX = lerp(from.left, 0f, p)
            translationY = lerp(from.top, 0f, p) - crop * scale
            shape = Window(crop, lerp(28.dp.toPx() / scale, radius, p) * ((1f - p) * 12f).coerceAtMost(1f))
            alpha = (p * 8f).coerceIn(0f, 1f)
        },
    ) { CompositionLocalProvider(LocalPageSettled provides settled) { content() } }
}

/** The full width of a page, less [crop] at the top and bottom. */
private data class Window(val crop: Float, val radius: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density) =
        Outline.Rounded(RoundRect(0f, crop, size.width, size.height - crop, CornerRadius(radius)))
}

/** Tabs: the new one drifts in from the side it sits on, over a very quick fade. */
fun tabTransition(forward: Boolean) =
    (fadeIn(tween(200, 40)) + slideInHorizontally(tween(320, easing = Settle)) { (if (forward) it else -it) / 14 }) to
        fadeOut(tween(90))
