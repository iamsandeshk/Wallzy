package com.the1ux.wallzy.engine.scene

import kotlin.math.max
import kotlin.math.min

/**
 * Maps image pixels to screen pixels. The image is centre-cropped and drawn slightly larger than
 * the screen, so parallax never uncovers an edge.
 */
data class SceneTransform(
    val imageWidth: Int,
    val imageHeight: Int,
    val screenWidth: Int,
    val screenHeight: Int,
) {
    /** Furthest any layer travels from rest, in screen pixels. */
    val maxShift: Float = min(screenWidth, screenHeight) * MAX_SHIFT

    val scale: Float = max(
        (screenWidth + 2 * maxShift) / imageWidth,
        (screenHeight + 2 * maxShift) / imageHeight,
    )
    val left: Float = (screenWidth - imageWidth * scale) / 2f
    val top: Float = (screenHeight - imageHeight * scale) / 2f

    fun toImageX(screenX: Float) = (screenX - left) / scale

    fun toImageY(screenY: Float) = (screenY - top) / scale

    companion object {
        const val MAX_SHIFT = 0.035f
    }
}
