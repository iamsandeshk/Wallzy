package com.the1ux.wallzy.domain

import java.time.DayOfWeek
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AutoChangeTest {
    private fun at(text: String) = ZonedDateTime.parse(text)

    // 2026-12-28 is a Monday.
    private val mondayNoon = at("2026-12-28T12:00:00+05:30[Asia/Kolkata]")

    private fun AutoChange.next(from: ZonedDateTime) = nextAfter(from).toLocalDateTime().toString()

    @Test
    fun `minutes and hours count from the last change`() {
        assertEquals("2026-12-28T12:15", AutoChange(every = ChangeEvery.HOURS, minutes = 15).next(mondayNoon))
        assertEquals("2026-12-29T00:00", AutoChange(every = ChangeEvery.HOURS, minutes = 720).next(mondayNoon))
        assertEquals("2026-12-28T12:15", AutoChange(every = ChangeEvery.HOURS, minutes = 0).next(mondayNoon))
    }

    @Test
    fun `daily changes happen at the next such time`() {
        assertEquals("2026-12-28T20:30", AutoChange(minuteOfDay = 20 * 60 + 30).next(mondayNoon))
        assertEquals("2026-12-29T08:00", AutoChange(minuteOfDay = 8 * 60).next(mondayNoon))
        assertEquals("2026-12-29T12:00", AutoChange(minuteOfDay = 12 * 60).next(mondayNoon))
        assertEquals("2027-01-02T08:00", AutoChange(days = 5).next(mondayNoon))
    }

    @Test
    fun `weekdays pick the next chosen day`() {
        val week = AutoChange(every = ChangeEvery.WEEK)
        assertEquals("2027-01-04T08:00", week.next(mondayNoon))
        assertEquals("2026-12-28T18:00", week.copy(minuteOfDay = 18 * 60).next(mondayNoon))
        val busy = week.copy(weekdays = setOf(DayOfWeek.MONDAY, DayOfWeek.THURSDAY))
        assertEquals("2026-12-31T08:00", busy.next(mondayNoon))
    }

    @Test
    fun `daylight saving keeps the time of day`() {
        val before = at("2026-03-28T09:00:00+01:00[Europe/Berlin]")
        assertEquals("2026-03-29T08:00", AutoChange().next(before))
    }

    @Test
    fun `nothing is due while off, and a clock set back does not stall it`() {
        assertNull(AutoChange().nextDue(AutoChangeStatus(), mondayNoon))
        val hourly = AutoChange(enabled = true, every = ChangeEvery.HOURS)
        val future = AutoChangeStatus(lastMillis = mondayNoon.plusYears(1).toInstant().toEpochMilli())
        assertEquals(mondayNoon.plusHours(1), hourly.nextDue(future, mondayNoon))
    }
}
