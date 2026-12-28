package com.the1ux.wallzy.editor

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import org.junit.Assert.assertEquals
import org.junit.Test

class ViewportTest {
    private val view = IntSize(1000, 1500)
    private val image = IntSize(1300, 2800)

    @Test
    fun `the spot under the fingers stays put while zooming`() {
        val centroid = Offset(420f, 610f)
        val start = Viewport()
        val zoomed = start.transformed(centroid, Offset.Zero, 2.5f, view, image)
        val before = start.toImage(centroid, view, image)
        val after = zoomed.toImage(centroid, view, image)
        assertEquals(before.x, after.x, 0.5f)
        assertEquals(before.y, after.y, 0.5f)
    }

    @Test
    fun `zoom is limited`() {
        assertEquals(1f, Viewport().transformed(Offset.Zero, Offset.Zero, 0.1f, view, image).zoom, 0f)
        assertEquals(8f, Viewport().transformed(Offset.Zero, Offset.Zero, 99f, view, image).zoom, 0f)
    }
}
