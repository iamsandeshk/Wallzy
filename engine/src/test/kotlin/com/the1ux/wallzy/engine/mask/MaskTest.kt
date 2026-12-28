package com.the1ux.wallzy.engine.mask

import java.nio.FloatBuffer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MaskTest {
    @Test
    fun `painting then erasing the same stroke clears it`() {
        val mask = Mask(100, 80)
        mask.paint(20f, 40f, 80f, 40f, 10f, erase = false)
        assertEquals(255, mask[50, 40])
        assertEquals(0, mask[50, 60])
        mask.paint(20f, 40f, 80f, 40f, 16f, erase = true)
        assertEquals(0f, mask.coverage(), 0f)
    }

    @Test
    fun `strokes may leave the image`() {
        val mask = Mask(20, 20)
        mask.paint(-50f, -50f, 60f, 60f, 5f, erase = false)
        assertEquals(255, mask[10, 10])
        mask.paint(-500f, -500f, -400f, -400f, 5f, erase = false)
    }

    @Test
    fun `confidence becomes a mask with a firm middle`() {
        val mask = Mask.fromConfidence(3, 1, FloatBuffer.wrap(floatArrayOf(0.2f, 0.55f, 0.9f)))
        assertEquals(0, mask[0, 0])
        assertTrue(mask[1, 0] in 100..155)
        assertEquals(255, mask[2, 0])
    }

    @Test
    fun `undo restores the mask before the stroke and history is bounded`() {
        val history = MaskHistory(Mask(10, 10), limit = 2)
        assertFalse(history.canUndo)
        val snapshots = mutableListOf<ByteArray>()
        repeat(3) {
            snapshots += history.current.data.copyOf()
            history.beginStroke()
            history.current.paint(it * 3f, 5f, it * 3f, 5f, 2f, erase = false)
        }
        history.undo()
        assertArrayEquals(snapshots[2], history.current.data)
        history.undo()
        assertArrayEquals(snapshots[1], history.current.data)
        assertFalse(history.canUndo)
    }
}
