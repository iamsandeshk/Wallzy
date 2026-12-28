package com.the1ux.wallzy.engine.image

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import com.the1ux.wallzy.engine.mask.HoleFiller
import com.the1ux.wallzy.engine.mask.Mask
import com.the1ux.wallzy.engine.scene.SceneLayers
import java.nio.ByteBuffer
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Size with the same shape whose longer side is at most [longSide]. */
fun fitted(width: Int, height: Int, longSide: Int): Pair<Int, Int> {
    val k = longSide.toFloat() / max(width, height)
    if (k >= 1f) return width to height
    return max(1, (width * k).roundToInt()) to max(1, (height * k).roundToInt())
}

fun Mask.writeTo(alpha8: Bitmap) {
    require(alpha8.config == Bitmap.Config.ALPHA_8 && alpha8.width == width && alpha8.height == height)
    if (alpha8.rowBytes == width) {
        alpha8.copyPixelsFromBuffer(ByteBuffer.wrap(data))
    } else {
        val padded = ByteArray(alpha8.rowBytes * height)
        for (y in 0 until height) data.copyInto(padded, y * alpha8.rowBytes, y * width, (y + 1) * width)
        alpha8.copyPixelsFromBuffer(ByteBuffer.wrap(padded))
    }
}

fun Mask.toAlphaBitmap(): Bitmap =
    Bitmap.createBitmap(width, height, Bitmap.Config.ALPHA_8).also(::writeTo)

/** Reads the alpha channel of [bitmap], scaled to [width] x [height]. */
fun maskFromAlpha(bitmap: Bitmap, width: Int, height: Int): Mask {
    val scaled = Bitmap.createScaledBitmap(bitmap, width, height, true)
    val pixels = IntArray(width * height)
    scaled.getPixels(pixels, 0, width, 0, 0, width, height)
    return Mask(width, height, ByteArray(pixels.size) { (pixels[it] ushr 24).toByte() })
}

/** The picture as a single opaque image, subject included. */
fun SceneLayers.flatten(): Bitmap {
    val out = background.copy(Bitmap.Config.ARGB_8888, true)
    subject?.let { Canvas(out).drawBitmap(it, 0f, 0f, null) }
    return out
}

/** Splits a photo into a filled-in background and a cut-out subject. */
object LayerBuilder {
    /** Long side of the mask. The full photo is sharper than any mask needs to be. */
    const val MASK_LONG_SIDE = 1536
    private const val FILL_LONG_SIDE = 512
    private const val FILL_MARGIN = 5
    private const val ALPHA_BITS = 0xFF shl 24

    fun build(source: Bitmap, mask: Mask): SceneLayers = SceneLayers(fillBackground(source, mask), cutOut(source, mask))

    /** Multiplies alpha directly: blending with an ALPHA_8 bitmap proved unreliable. */
    private fun cutOut(source: Bitmap, mask: Mask): Bitmap {
        val w = source.width
        val h = source.height
        val alphaOnly = IntArray(mask.data.size) { (mask.data[it].toInt() and 0xFF) shl 24 }
        val small = Bitmap.createBitmap(alphaOnly, mask.width, mask.height, Bitmap.Config.ARGB_8888)
        val alpha = Bitmap.createScaledBitmap(small, w, h, true)
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val colours = IntArray(w)
        val alphas = IntArray(w)
        for (y in 0 until h) {
            source.getPixels(colours, 0, w, 0, y, w, 1)
            alpha.getPixels(alphas, 0, w, 0, y, w, 1)
            for (x in 0 until w) colours[x] = (colours[x] and 0xFFFFFF) or (alphas[x] and ALPHA_BITS)
            out.setPixels(colours, 0, w, 0, y, w, 1)
        }
        return out
    }

    private fun fillBackground(source: Bitmap, mask: Mask): Bitmap {
        val (w, h) = fitted(source.width, source.height, FILL_LONG_SIDE)
        val hole = mask.scaledTo(w, h).dilated(FILL_MARGIN)
        val pixels = IntArray(w * h)
        Bitmap.createScaledBitmap(source, w, h, true).getPixels(pixels, 0, w, 0, 0, w, h)
        HoleFiller.fill(pixels, hole)
        // The patch fades out across the margin, so the join with the real photo is soft.
        // Boosting it keeps thin details, which average to a low value, from showing through.
        for (i in pixels.indices) {
            pixels[i] = (pixels[i] and 0xFFFFFF) or (min(255, (hole.data[i].toInt() and 0xFF) * 4) shl 24)
        }
        val patch = Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
        val out = source.copy(Bitmap.Config.ARGB_8888, true)
        val bounds = RectF(0f, 0f, out.width.toFloat(), out.height.toFloat())
        Canvas(out).drawBitmap(patch, null, bounds, Paint(Paint.FILTER_BITMAP_FLAG))
        return out
    }
}
