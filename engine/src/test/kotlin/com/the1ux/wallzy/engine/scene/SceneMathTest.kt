package com.the1ux.wallzy.engine.scene

import com.the1ux.wallzy.engine.clock.ClockMoment
import com.the1ux.wallzy.engine.mask.Mask
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SceneMathTest {
    @Test
    fun `parallax never uncovers an edge`() {
        for ((w, h) in listOf(1296 to 2808, 4000 to 1000, 500 to 5000, 100 to 100)) {
            for ((sw, sh) in listOf(1080 to 2400, 2400 to 1080, 1800 to 2200)) {
                val t = SceneTransform(w, h, sw, sh)
                assertTrue(t.left <= -t.maxShift + 0.01f && t.top <= -t.maxShift + 0.01f)
                assertTrue(t.left + w * t.scale >= sw + t.maxShift - 0.01f)
                assertTrue(t.top + h * t.scale >= sh + t.maxShift - 0.01f)
            }
        }
    }

    @Test
    fun `screen and image coordinates agree`() {
        val t = SceneTransform(1296, 2808, 1080, 2400)
        assertEquals(648f, t.toImageX(540f), 0.01f)
        assertEquals(1404f, t.toImageY(1200f), 0.01f)
    }

    @Test
    fun `suggested clock overlaps the top of the subject`() {
        // Subject fills the middle third of the width, from 35% of the height down.
        val mask = Mask(100, 200)
        for (y in 70 until 200) for (x in 33 until 66) mask.data[y * 100 + x] = -1
        val t = SceneTransform(1000, 2000, 1000, 2000)
        val y = ClockPlacement.suggestCenterY(mask, t, 0.78f)
        assertTrue(ClockPlacement.overlap(mask, t, 0.78f, y) in 0.04f..0.38f)
    }

    @Test
    fun `suggested clock stays near the usual place when there is no subject`() {
        val y = ClockPlacement.suggestCenterY(Mask(100, 200), SceneTransform(1000, 2000, 1000, 2000), 0.78f)
        assertEquals(0.24f, y, 0.011f)
    }

    @Test
    fun `tilt follows the phone then settles back to centre`() {
        val filter = TiltFilter()
        filter.onGravity(0.1f, 0.7f, 0.02f)
        filter.onFrame(0.016f)
        assertEquals("the first pose is the resting pose", 0f, filter.x, 0f)

        repeat(20) {
            filter.onGravity(0.4f, 0.7f, 0.02f)
            filter.onFrame(0.02f)
        }
        assertTrue(filter.x > 0.4f && filter.x < 1f)
        assertEquals(0f, filter.y, 0.01f)

        repeat(2000) {
            filter.onGravity(0.4f, 0.7f, 0.02f)
            filter.onFrame(0.02f)
        }
        assertTrue(abs(filter.x) < 0.01f)
        assertTrue(filter.isSettled)
    }

    @Test
    fun `next minute is never zero away`() {
        assertEquals(60_000L, ClockMoment.millisToNextMinute(120_000L))
        assertEquals(1L, ClockMoment.millisToNextMinute(119_999L))
    }
}
