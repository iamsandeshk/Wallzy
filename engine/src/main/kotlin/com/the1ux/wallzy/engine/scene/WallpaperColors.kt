package com.the1ux.wallzy.engine.scene

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** Clock colours taken from a picture, all readable against the part of it the clock covers. */
data class WallpaperColors(
    /** The typical colour behind the clock. */
    val background: Int,
    /** Near white or near black, warmed or cooled to suit the picture. */
    val neutral: Int,
    /** The picture's strongest colour. */
    val vivid: Int,
    /** Hour and minute colours that suit this picture, best first. */
    val pairs: List<Pair<Int, Int>>,
) {
    companion object {
        fun of(layers: SceneLayers, centerY: Float) = WallpaperPalette(layers).at(centerY)

        fun contrast(a: Int, b: Int) = contrast(luminance(a), luminance(b))

        internal fun contrast(a: Float, b: Float) = (max(a, b) + 0.05f) / (min(a, b) + 0.05f)

        internal fun luminance(color: Int): Float {
            fun linear(v: Int) = (v / 255f).let { if (it <= 0.04045f) it / 12.92f else ((it + 0.055f) / 1.055f).pow(2.4f) }
            return 0.2126f * linear(Color.red(color)) + 0.7152f * linear(Color.green(color)) + 0.0722f * linear(Color.blue(color))
        }
    }
}

/** A picture reduced to a handful of pixels, from which clock colours for any height are quickly found. */
class WallpaperPalette(layers: SceneLayers) {
    private val back = shrink(layers.background, null)
    private val all = if (layers.subject == null) back else shrink(layers.background, layers.subject)

    /** [centerY] is the clock's height on the screen, 0..1. */
    fun at(centerY: Float): WallpaperColors {
        val from = ((centerY - 0.13f) * HEIGHT).toInt().coerceIn(0, HEIGHT - 10)
        val to = ((centerY + 0.13f) * HEIGHT).toInt().coerceIn(from + 8, HEIGHT)
        val zone = back.copyOfRange(from * WIDTH, to * WIDTH)
        val behind = average(zone)
        // Digits must stand out from the bright and dark parts of the area, not only from its average.
        val levels = zone.map { WallpaperColors.luminance(it) }.sorted()
        val dark = levels[levels.size / 6]
        val bright = levels[levels.size * 5 / 6]
        fun legibility(color: Int) = min(WallpaperColors.contrast(WallpaperColors.luminance(color), dark), WallpaperColors.contrast(WallpaperColors.luminance(color), bright))
        val goLight = WallpaperColors.contrast(1f, bright) * LIGHT_BIAS >= WallpaperColors.contrast(0f, dark)

        val hsv = FloatArray(3)
        val behindHsv = FloatArray(3).also { Color.colorToHSV(behind, it) }
        fun gap(a: Float, b: Float) = abs(a - b).let { min(it, 360 - it) }

        fun readable(hue: Float, saturation: Float): Int {
            var best = 0
            var score = -1f
            for (i in 0..24) {
                // Starts from the purest version of the colour and gives up strength only as needed.
                val t = i / 24f
                val c = if (goLight) {
                    Color.HSVToColor(floatArrayOf(hue, saturation * (1 - t * 0.85f), 1f))
                } else {
                    Color.HSVToColor(floatArrayOf(hue, min(1f, saturation * 1.15f), 0.85f - t * 0.7f))
                }
                Color.colorToHSV(c, hsv)
                // Opposite hues stand apart even at a similar brightness, as amber does on blue.
                val opposition = max(0f, gap(hue, behindHsv[0]) - 70f) / 110f * hsv[1] * min(1f, behindHsv[1] * 2)
                val s = legibility(c) * (1 + opposition)
                if (s > score) { best = c; score = s }
                if (s >= (if (goLight) 2.5f else 3.1f)) return c
            }
            return best
        }

        val weights = FloatArray(HUES)
        val saturations = FloatArray(HUES)
        all.forEachIndexed { i, c ->
            Color.colorToHSV(c, hsv)
            val chroma = hsv[1] * hsv[2]
            if (chroma < 0.12f) return@forEachIndexed
            // The subject is what the eye goes to, so its colours count for more.
            val weight = chroma * chroma * if (c != back[i]) 2.2f else 1f
            val bin = (hsv[0] / 360f * HUES).toInt() % HUES
            weights[bin] += weight
            saturations[bin] += weight * hsv[1]
        }
        val total = weights.sum()
        val hues = ArrayList<Pair<Float, Float>>()
        val order = weights.indices.sortedByDescending { bin ->
            val hue = (bin + 0.5f) * 360 / HUES
            // A colour like the background's disappears into it however strong it is.
            val apart = if (behindHsv[1] * behindHsv[2] < 0.12f) 1f else 0.25f + 0.75f * min(1f, gap(hue, behindHsv[0]) / 70f)
            weights[bin] * apart
        }
        for (bin in order) {
            if (weights[bin] < total * 0.015f || total < 1f) break
            val hue = (bin + 0.5f) * 360 / HUES
            if (hues.all { gap(it.first, hue) > 32 }) hues += hue to max(0.55f, saturations[bin] / weights[bin])
            if (hues.size == 4) break
        }

        val tintHue = hues.firstOrNull()?.first ?: 40f
        val neutral = if (goLight) {
            Color.HSVToColor(floatArrayOf(tintHue, 0.07f, 1f))
        } else {
            Color.HSVToColor(floatArrayOf(behindHsv[0], 0.45f, 0.13f))
        }
        // Colours that had to be washed out to be readable go last.
        val found = hues.map { readable(it.first, it.second) }
        val washedOut = found.none { Color.colorToHSV(it, hsv); hsv[1] > 0.32f }
        // The background's opposite stays strong where none of the picture's own colours can.
        val opposite = if (goLight && washedOut && behindHsv[1] > 0.15f) listOf(readable((behindHsv[0] + 180) % 360, 0.65f)) else emptyList()
        val vivids = (found + opposite).filter { WallpaperColors.contrast(it, behind) >= MIN_CONTRAST }.withIndex().sortedByDescending { (rank, color) ->
            Color.colorToHSV(color, hsv)
            (if (goLight) hsv[1] else hsv[1] * hsv[2] * 1.4f) - rank * 0.16f
        }.map { it.value }
        val vivid = vivids.firstOrNull() ?: neutral
        val pairs = buildList {
            for (v in vivids) {
                add(neutral to v)
                add(v to neutral)
            }
            for (i in 0 until vivids.size - 1) add(vivids[i] to vivids[i + 1])
            add(neutral to neutral)
        }.distinct().sortedBy { it.first == it.second }
        return WallpaperColors(behind, neutral, vivid, pairs)
    }

    private companion object {
        private const val WIDTH = 48
        private const val HEIGHT = 96
        private const val HUES = 24

        /** A colour closer than this to what is behind it is not worth offering. */
        private const val MIN_CONTRAST = 1.6f

        /** Light clocks are what people expect; dark ones are for pictures that really are pale. */
        private const val LIGHT_BIAS = 3.2f

        private fun average(colors: IntArray) = Color.rgb(
            colors.sumOf { Color.red(it) } / colors.size, colors.sumOf { Color.green(it) } / colors.size, colors.sumOf { Color.blue(it) } / colors.size,
        )

        private fun shrink(background: Bitmap, subject: Bitmap?): IntArray {
            val small = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(small)
            for (layer in listOfNotNull(background, subject)) {
                // Halving in steps averages the picture; one big jump would pick stray pixels.
                var from = layer
                while (from.width > WIDTH * 4) {
                    val half = Bitmap.createScaledBitmap(from, max(1, from.width / 2), max(1, from.height / 2), true)
                    if (from !== layer) from.recycle()
                    from = half
                }
                canvas.drawBitmap(from, null, Rect(0, 0, WIDTH, HEIGHT), Paint(Paint.FILTER_BITMAP_FLAG))
                if (from !== layer) from.recycle()
            }
            return IntArray(WIDTH * HEIGHT).also {
                small.getPixels(it, 0, WIDTH, 0, 0, WIDTH, HEIGHT)
                small.recycle()
            }
        }
    }
}
