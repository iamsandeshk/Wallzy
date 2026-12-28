package com.the1ux.wallzy.engine.scene

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import com.the1ux.wallzy.domain.ClockSpec
import com.the1ux.wallzy.domain.ClockVisibility
import com.the1ux.wallzy.domain.SceneSpec
import com.the1ux.wallzy.engine.clock.ClockAssets
import com.the1ux.wallzy.engine.clock.ClockFace
import com.the1ux.wallzy.engine.clock.ClockFaceBuilder
import com.the1ux.wallzy.engine.clock.ClockMoment
import kotlin.math.max
import kotlin.math.min

/** The two image layers of a wallpaper. [subject] is null when there is nothing to put in front. */
class SceneLayers(val background: Bitmap, val subject: Bitmap?) {
    internal val kilobytes: Int get() = (background.byteCount + (subject?.byteCount ?: 0)) / 1024
}

/**
 * Draws background, clock and subject. The editor preview and the live wallpaper both use this
 * class, so what you see while editing is what ends up on the screen.
 *
 * Not thread safe: use one instance per drawing thread.
 */
class SceneRenderer(context: Context) {
    private val imagePaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val matrix = Matrix()
    private val clockPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val builder = ClockFaceBuilder(ClockAssets.get(context))
    private var palette: Pair<SceneLayers, WallpaperPalette>? = null
    private var matched: Pair<Int, WallpaperColors>? = null
    private var cached: Pair<FaceKey, ClockFace>? = null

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
            drawImage(canvas, layers.subject, t, dx * SUBJECT_TRAVEL, dy * SUBJECT_TRAVEL)
            // Both halves move together, or the time would come apart as the phone tilts.
            drawClock(canvas, face.front, at(-1f), clockAlpha)
        } else {
            layers.subject?.let { drawImage(canvas, it, t, -dx, -dy) }
            drawClock(canvas, face.behind, at(1f), clockAlpha)
            drawClock(canvas, face.front, at(1f), clockAlpha)
        }
    }

    private fun drawImage(canvas: Canvas, bitmap: Bitmap, t: SceneTransform, dx: Float, dy: Float) {
        matrix.setScale(t.scale, t.scale)
        matrix.postTranslate(t.left + dx, t.top + dy)
        canvas.drawBitmap(bitmap, matrix, imagePaint)
    }

    private fun drawClock(canvas: Canvas, bitmap: Bitmap?, at: Offset, alpha: Float) {
        if (bitmap == null || alpha <= 0f) return
        clockPaint.alpha = (255 * alpha).toInt().coerceIn(0, 255)
        canvas.drawBitmap(bitmap, at.x, at.y, clockPaint)
    }

    private fun face(spec: ClockSpec, moment: ClockMoment, width: Int, height: Int, layers: SceneLayers): ClockFace {
        // Moving the clock does not change how it is drawn.
        val look = spec.copy(centerX = 0f, centerY = 0f, visibility = ClockVisibility.BOTH)
        val colors = if (spec.matchWallpaper) colors(layers, spec.centerY) else null
        val key = FaceKey(look, moment, (spec.width * min(width, height)).toInt(), colors)
        cached?.let { (cachedKey, face) -> if (cachedKey == key) return face }
        return builder.build(spec, moment, key.width, colors).also { cached = key to it }
    }

    /** Worked out per slice of the screen, so colours do not flicker as the clock is dragged. */
    private fun colors(layers: SceneLayers, centerY: Float): WallpaperColors {
        val zone = (centerY * ZONES).toInt().coerceIn(0, ZONES - 1)
        if (palette?.first !== layers) {
            palette = layers to WallpaperPalette(layers)
            matched = null
        }
        matched?.let { (at, colors) -> if (at == zone) return colors }
        return checkNotNull(palette).second.at((zone + 0.5f) / ZONES).also { matched = zone to it }
    }

    private data class FaceKey(val spec: ClockSpec, val moment: ClockMoment, val width: Int, val colors: WallpaperColors?)

    private class Offset(val x: Float, val y: Float)

    private companion object {
        const val ZONES = 10

        /** Tall clocks placed high stop here rather than run under the status bar. */
        const val TOP_LIMIT = 0.045f
        const val CLOCK_TRAVEL = 0.35f
        const val SUBJECT_TRAVEL = 0.4f
    }
}
