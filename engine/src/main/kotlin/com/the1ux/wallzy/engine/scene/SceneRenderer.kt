package com.the1ux.wallzy.engine.scene

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Typeface
import com.the1ux.wallzy.domain.ClockSpec
import com.the1ux.wallzy.domain.SceneSpec

/** The two image layers of a wallpaper. [subject] is null when there is nothing to put in front. */
class SceneLayers(val background: Bitmap, val subject: Bitmap?)

/**
 * Draws background, clock and subject. The editor preview and the live wallpaper both use this
 * class, so what you see while editing is what ends up on the screen.
 *
 * Not thread safe: use one instance per drawing thread.
 */
class SceneRenderer(context: Context) {
    private val imagePaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val matrix = Matrix()
    private val timePaint = textPaint(context, weight = 700)
    private val datePaint = textPaint(context, weight = 600)

    fun draw(
        canvas: Canvas,
        width: Int,
        height: Int,
        layers: SceneLayers,
        scene: SceneSpec,
        text: ClockText,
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
        if (depth) {
            drawClock(canvas, width, height, scene.clock, text, -dx * CLOCK_TRAVEL, -dy * CLOCK_TRAVEL, clockAlpha)
            drawImage(canvas, layers.subject, t, dx * SUBJECT_TRAVEL, dy * SUBJECT_TRAVEL)
        } else {
            layers.subject?.let { drawImage(canvas, it, t, -dx, -dy) }
            drawClock(canvas, width, height, scene.clock, text, dx * CLOCK_TRAVEL, dy * CLOCK_TRAVEL, clockAlpha)
        }
    }

    private fun drawImage(canvas: Canvas, bitmap: Bitmap, t: SceneTransform, dx: Float, dy: Float) {
        matrix.setScale(t.scale, t.scale)
        matrix.postTranslate(t.left + dx, t.top + dy)
        canvas.drawBitmap(bitmap, matrix, imagePaint)
    }

    private fun drawClock(
        canvas: Canvas,
        width: Int,
        height: Int,
        clock: ClockSpec,
        text: ClockText,
        dx: Float,
        dy: Float,
        alpha: Float,
    ) {
        if (alpha <= 0f) return
        // Sized from a fixed string so the clock does not change size as the digits do.
        timePaint.textSize = 100f
        timePaint.textSize = 100f * clock.width * width / timePaint.measureText(REFERENCE_TIME)
        datePaint.textSize = timePaint.textSize * DATE_SCALE
        style(timePaint, clock.color, alpha)
        style(datePaint, clock.color, alpha)

        val x = clock.centerX * width + dx
        val capHeight = timePaint.textSize * CAP_HEIGHT
        val baseline = clock.centerY * height + capHeight / 2f + dy
        canvas.drawText(text.time, x, baseline, timePaint)
        canvas.drawText(text.date, x, baseline - capHeight - datePaint.textSize * 0.75f, datePaint)
    }

    private fun style(paint: Paint, color: Int, alpha: Float) {
        paint.color = color
        paint.alpha = (Color.alpha(color) * alpha).toInt().coerceIn(0, 255)
        paint.setShadowLayer(paint.textSize * 0.12f, 0f, paint.textSize * 0.02f, Color.argb((56 * alpha).toInt(), 0, 0, 0))
    }

    private fun textPaint(context: Context, weight: Int) = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        textAlign = Paint.Align.CENTER
        fontFeatureSettings = "'tnum'"
        typeface = Typeface.Builder(context.assets, INTER_ASSET)
            .setFontVariationSettings("'wght' $weight, 'opsz' 32")
            .build()
    }

    companion object {
        const val INTER_ASSET = "fonts/Inter.ttf"
        private const val REFERENCE_TIME = "00:00"
        private const val CAP_HEIGHT = 0.727f
        private const val DATE_SCALE = 0.17f
        private const val CLOCK_TRAVEL = 0.35f
        private const val SUBJECT_TRAVEL = 0.4f
    }
}
