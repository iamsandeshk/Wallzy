package com.the1ux.wallzy.engine.mask

import java.nio.FloatBuffer
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** An 8-bit subject mask: 0 is background, 255 is subject. */
class Mask(val width: Int, val height: Int, val data: ByteArray = ByteArray(width * height)) {
    init {
        require(width > 0 && height > 0 && data.size == width * height)
    }

    operator fun get(x: Int, y: Int): Int = data[y * width + x].toInt() and 0xFF

    fun copy() = Mask(width, height, data.copyOf())

    /** Fraction of the image covered by the subject. */
    fun coverage(): Float {
        var sum = 0L
        for (b in data) sum += b.toInt() and 0xFF
        return sum / (255f * data.size)
    }

    /**
     * Paints a soft round brush from ([x0], [y0]) to ([x1], [y1]), in mask pixels.
     * Repainting the same spot never lowers a brush-add or raises an erase.
     */
    fun paint(x0: Float, y0: Float, x1: Float, y1: Float, radius: Float, erase: Boolean) {
        val left = max(0, floor(min(x0, x1) - radius).toInt())
        val right = min(width - 1, ceil(max(x0, x1) + radius).toInt())
        val top = max(0, floor(min(y0, y1) - radius).toInt())
        val bottom = min(height - 1, ceil(max(y0, y1) + radius).toInt())
        val dx = x1 - x0
        val dy = y1 - y0
        val lengthSquared = dx * dx + dy * dy
        val feather = max(1f, radius * BRUSH_FEATHER)

        for (y in top..bottom) {
            for (x in left..right) {
                val px = x + 0.5f - x0
                val py = y + 0.5f - y0
                val t = if (lengthSquared == 0f) 0f else ((px * dx + py * dy) / lengthSquared).coerceIn(0f, 1f)
                val ex = px - t * dx
                val ey = py - t * dy
                val strength = ((radius - sqrt(ex * ex + ey * ey)) / feather).coerceIn(0f, 1f)
                if (strength == 0f) continue
                val i = y * width + x
                val old = data[i].toInt() and 0xFF
                val painted = (strength * 255f + 0.5f).toInt()
                data[i] = (if (erase) min(old, 255 - painted) else max(old, painted)).toByte()
            }
        }
    }

    /** Area-averaged copy, used where full detail would only cost time. */
    fun scaledTo(w: Int, h: Int): Mask {
        val out = Mask(w, h)
        for (y in 0 until h) {
            val y0 = y * height / h
            val y1 = max(y0 + 1, (y + 1) * height / h)
            for (x in 0 until w) {
                val x0 = x * width / w
                val x1 = max(x0 + 1, (x + 1) * width / w)
                var sum = 0
                for (sy in y0 until y1) for (sx in x0 until x1) sum += this[sx, sy]
                out.data[y * w + x] = (sum / ((y1 - y0) * (x1 - x0))).toByte()
            }
        }
        return out
    }

    /** Grows the subject outwards by [radius] pixels (square neighbourhood, two passes). */
    fun dilated(radius: Int): Mask {
        val pass = Mask(width, height)
        for (y in 0 until height) for (x in 0 until width) {
            var m = 0
            for (sx in max(0, x - radius)..min(width - 1, x + radius)) m = max(m, this[sx, y])
            pass.data[y * width + x] = m.toByte()
        }
        val out = Mask(width, height)
        for (y in 0 until height) for (x in 0 until width) {
            var m = 0
            for (sy in max(0, y - radius)..min(height - 1, y + radius)) m = max(m, pass[x, sy])
            out.data[y * width + x] = m.toByte()
        }
        return out
    }

    companion object {
        private const val BRUSH_FEATHER = 0.3f

        /** Turns model confidence into a mask with a narrow soft edge instead of a wide haze. */
        fun fromConfidence(width: Int, height: Int, confidence: FloatBuffer): Mask {
            confidence.rewind()
            val mask = Mask(width, height)
            for (i in mask.data.indices) {
                val t = ((confidence.get() - 0.35f) / 0.4f).coerceIn(0f, 1f)
                mask.data[i] = (t * t * (3f - 2f * t) * 255f + 0.5f).toInt().toByte()
            }
            return mask
        }
    }
}
