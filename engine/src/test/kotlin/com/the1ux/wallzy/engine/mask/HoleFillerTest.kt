package com.the1ux.wallzy.engine.mask

import kotlin.math.abs
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HoleFillerTest {
    private val size = 65

    private fun hole() = Mask(size, size).apply { paint(32f, 32f, 32f, 32f, 14f, erase = false) }

    @Test
    fun `the subject's colour does not leak into the fill`() {
        val hole = hole()
        val pixels = IntArray(size * size) { if (hole.data[it].toInt() != 0) RED else BLUE }
        HoleFiller.fill(pixels, hole)
        assertTrue(pixels.all { it == BLUE })
    }

    @Test
    fun `a gradient continues through the hole`() {
        val hole = hole()
        val original = IntArray(size * size) { gray(it % size * 3) }
        val pixels = IntArray(size * size) { if (hole.data[it].toInt() != 0) RED else original[it] }
        HoleFiller.fill(pixels, hole)
        for (i in pixels.indices) {
            if (hole.data[i].toInt() == 0) assertEquals(original[i], pixels[i])
            else assertTrue(abs((pixels[i] and 0xFF) - (original[i] and 0xFF)) < 30)
        }
    }

    @Test
    fun `an image that is all hole is left alone`() {
        val pixels = IntArray(16) { RED }
        HoleFiller.fill(pixels, Mask(4, 4, ByteArray(16) { -1 }))
        assertArrayEquals(IntArray(16) { RED }, pixels)
    }

    private fun gray(v: Int) = (0xFF shl 24) or (v shl 16) or (v shl 8) or v

    private companion object {
        const val RED = 0xFFFF0000.toInt()
        const val BLUE = 0xFF0000FF.toInt()
    }
}
