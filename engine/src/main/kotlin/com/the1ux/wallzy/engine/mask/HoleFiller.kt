package com.the1ux.wallzy.engine.mask

import kotlin.math.max
import kotlin.math.min

/**
 * Push-pull fill: average the known pixels down an image pyramid, then fill the unknown ones from
 * the coarser levels on the way back up. The result is a smooth continuation of the surroundings,
 * which is all parallax ever reveals around the edge of a subject.
 */
object HoleFiller {
    private class Level(val w: Int, val h: Int) {
        val rgb = FloatArray(w * h * 3)
        val weight = FloatArray(w * h)
    }

    /** Replaces every pixel where [hole] is non-zero. [pixels] is opaque ARGB, edited in place. */
    fun fill(pixels: IntArray, hole: Mask) {
        val w = hole.width
        val h = hole.height
        require(pixels.size == w * h)

        val base = Level(w, h)
        for (i in pixels.indices) {
            if (hole.data[i].toInt() != 0) continue
            base.weight[i] = 1f
            base.rgb[i * 3] = (pixels[i] shr 16 and 0xFF).toFloat()
            base.rgb[i * 3 + 1] = (pixels[i] shr 8 and 0xFF).toFloat()
            base.rgb[i * 3 + 2] = (pixels[i] and 0xFF).toFloat()
        }
        if (base.weight.none { it > 0f }) return

        val levels = mutableListOf(base)
        while (levels.last().w > 1 || levels.last().h > 1) levels += push(levels.last())
        for (i in levels.size - 2 downTo 0) pull(levels[i], levels[i + 1])

        for (i in pixels.indices) {
            if (hole.data[i].toInt() == 0) continue
            val r = channel(base.rgb[i * 3])
            val g = channel(base.rgb[i * 3 + 1])
            val b = channel(base.rgb[i * 3 + 2])
            pixels[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
    }

    private fun channel(v: Float) = (v + 0.5f).toInt().coerceIn(0, 255)

    private fun push(fine: Level): Level {
        val coarse = Level((fine.w + 1) / 2, (fine.h + 1) / 2)
        for (y in 0 until coarse.h) for (x in 0 until coarse.w) {
            var r = 0f
            var g = 0f
            var b = 0f
            var sum = 0f
            for (sy in y * 2..min(y * 2 + 1, fine.h - 1)) for (sx in x * 2..min(x * 2 + 1, fine.w - 1)) {
                val s = sy * fine.w + sx
                val k = fine.weight[s]
                r += fine.rgb[s * 3] * k
                g += fine.rgb[s * 3 + 1] * k
                b += fine.rgb[s * 3 + 2] * k
                sum += k
            }
            if (sum == 0f) continue
            val d = y * coarse.w + x
            coarse.rgb[d * 3] = r / sum
            coarse.rgb[d * 3 + 1] = g / sum
            coarse.rgb[d * 3 + 2] = b / sum
            coarse.weight[d] = min(1f, sum)
        }
        return coarse
    }

    private fun pull(fine: Level, coarse: Level) {
        for (y in 0 until fine.h) for (x in 0 until fine.w) {
            val d = y * fine.w + x
            val known = fine.weight[d]
            if (known >= 1f) continue
            val cx = ((x + 0.5f) / 2f - 0.5f).coerceIn(0f, coarse.w - 1f)
            val cy = ((y + 0.5f) / 2f - 0.5f).coerceIn(0f, coarse.h - 1f)
            val x0 = cx.toInt()
            val y0 = cy.toInt()
            val x1 = min(x0 + 1, coarse.w - 1)
            val y1 = min(y0 + 1, coarse.h - 1)
            val fx = cx - x0
            val fy = cy - y0
            for (c in 0..2) {
                val top = lerp(coarse.rgb[(y0 * coarse.w + x0) * 3 + c], coarse.rgb[(y0 * coarse.w + x1) * 3 + c], fx)
                val bottom = lerp(coarse.rgb[(y1 * coarse.w + x0) * 3 + c], coarse.rgb[(y1 * coarse.w + x1) * 3 + c], fx)
                fine.rgb[d * 3 + c] = lerp(lerp(top, bottom, fy), fine.rgb[d * 3 + c], max(0f, known))
            }
            fine.weight[d] = 1f
        }
    }

    private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t
}
