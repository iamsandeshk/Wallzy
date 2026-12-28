package com.the1ux.wallzy.engine.scene

import com.the1ux.wallzy.engine.mask.Mask
import kotlin.math.abs

/** Picks a clock height where the subject overlaps the digits enough to read as depth. */
object ClockPlacement {
    private const val DEFAULT_Y = 0.24f
    private const val IDEAL_OVERLAP = 0.18f
    private val USEFUL = 0.04f..0.38f

    /** Approximate height of a time string relative to its width. */
    private const val TEXT_ASPECT = 0.29f

    fun suggestCenterY(mask: Mask, transform: SceneTransform, clockWidth: Float): Float {
        val candidates = (15..50).map { it / 100f }.map { it to overlap(mask, transform, clockWidth, it) }
        val useful = candidates.filter { it.second in USEFUL }
        if (useful.isNotEmpty()) return useful.minBy { abs(it.second - IDEAL_OVERLAP) }.first
        // No good overlap: stay readable, as close to the usual clock position as possible.
        val clearest = candidates.minOf { it.second }
        return candidates.filter { it.second <= clearest + 0.01f }.minBy { abs(it.first - DEFAULT_Y) }.first
    }

    /** Fraction of the clock's box hidden by the subject when centred at [centerY]. */
    fun overlap(mask: Mask, transform: SceneTransform, clockWidth: Float, centerY: Float): Float {
        val boxWidth = clockWidth * transform.screenWidth
        val boxHeight = boxWidth * TEXT_ASPECT
        val x0 = (transform.screenWidth - boxWidth) / 2f
        val y0 = centerY * transform.screenHeight - boxHeight / 2f
        var sum = 0
        for (iy in 0 until SAMPLES_Y) for (ix in 0 until SAMPLES_X) {
            val imageX = transform.toImageX(x0 + boxWidth * (ix + 0.5f) / SAMPLES_X)
            val imageY = transform.toImageY(y0 + boxHeight * (iy + 0.5f) / SAMPLES_Y)
            val mx = (imageX * mask.width / transform.imageWidth).toInt().coerceIn(0, mask.width - 1)
            val my = (imageY * mask.height / transform.imageHeight).toInt().coerceIn(0, mask.height - 1)
            sum += mask[mx, my]
        }
        return sum / (255f * SAMPLES_X * SAMPLES_Y)
    }

    private const val SAMPLES_X = 48
    private const val SAMPLES_Y = 16
}
