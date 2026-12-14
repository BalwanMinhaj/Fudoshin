package com.fudoshin.app.domain.rules

import com.fudoshin.app.domain.TestTime.hm
import com.fudoshin.app.domain.time.MINUTES_PER_DAY
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek

class WeeklyMaskTest {

    private fun minute(day: DayOfWeek, hour: Int, minute: Int = 0) = (day.value - 1) * MINUTES_PER_DAY + hm(hour, minute)

    @Test
    fun `schedule crossing midnight spills into the next day`() {
        val mask = WeeklyMask.schedule(hm(22), hm(7), setOf(DayOfWeek.MONDAY))

        assertFalse(minute(DayOfWeek.MONDAY, 21, 59) in mask)
        assertTrue(minute(DayOfWeek.MONDAY, 22) in mask)
        assertTrue(minute(DayOfWeek.TUESDAY, 6, 59) in mask)
        assertFalse(minute(DayOfWeek.TUESDAY, 7) in mask)
        assertFalse(minute(DayOfWeek.TUESDAY, 23) in mask) // Tuesday not selected
    }

    @Test
    fun `sunday night schedule wraps into monday morning`() {
        val mask = WeeklyMask.schedule(hm(23), hm(6), setOf(DayOfWeek.SUNDAY))

        assertTrue(minute(DayOfWeek.SUNDAY, 23, 30) in mask)
        assertTrue(minute(DayOfWeek.MONDAY, 5, 59) in mask)
        assertFalse(minute(DayOfWeek.MONDAY, 6) in mask)
    }

    @Test
    fun `allowed window blocks the rest of selected days only`() {
        val mask = WeeklyMask.allowedWindow(hm(18), hm(19), setOf(DayOfWeek.WEDNESDAY))

        assertTrue(minute(DayOfWeek.WEDNESDAY, 0) in mask)
        assertTrue(minute(DayOfWeek.WEDNESDAY, 17, 59) in mask)
        assertFalse(minute(DayOfWeek.WEDNESDAY, 18, 30) in mask)
        assertTrue(minute(DayOfWeek.WEDNESDAY, 19) in mask)
        assertFalse(minute(DayOfWeek.THURSDAY, 12) in mask)
    }

    @Test
    fun `minutes until a block ends`() {
        val mask = WeeklyMask.schedule(hm(22), hm(7), setOf(DayOfWeek.MONDAY))
        assertEquals(9 * 60, mask.minutesUntilClear(minute(DayOfWeek.MONDAY, 22)))
        assertEquals(1, mask.minutesUntilClear(minute(DayOfWeek.TUESDAY, 6, 59)))
        assertEquals(0, mask.minutesUntilClear(minute(DayOfWeek.TUESDAY, 8)))
    }

    @Test
    fun `back-to-back daily windows end at the one free minute`() {
        // Blocked 00:00-23:59 every day: the only free minute is 23:59.
        val mask = WeeklyMask.schedule(hm(0), hm(23, 59), DayOfWeek.entries.toSet())
        assertEquals(1, mask.minutesUntilClear(minute(DayOfWeek.MONDAY, 23, 58)))
        assertFalse(minute(DayOfWeek.SUNDAY, 23, 59) in mask)
    }

    @Test
    fun `allowed window with no days blocks nothing`() {
        assertTrue(WeeklyMask.allowedWindow(hm(18), hm(19), emptySet()).isEmpty)
    }

    @Test
    fun `waits wrap around the end of the week`() {
        val sunday = WeeklyMask.schedule(hm(23), hm(6), setOf(DayOfWeek.SUNDAY))
        assertEquals(6 * 60 + 30, sunday.minutesUntilClear(minute(DayOfWeek.SUNDAY, 23, 30)))

        val monday = WeeklyMask.schedule(hm(22), hm(7), setOf(DayOfWeek.MONDAY))
        assertEquals(34 * 60, monday.minutesUntilBlocked(minute(DayOfWeek.SUNDAY, 12)))
        assertEquals(0, monday.minutesUntilBlocked(minute(DayOfWeek.MONDAY, 23)))
    }

    @Test
    fun `waits are null when a mask never changes`() {
        val never = WeeklyMask.allowedWindow(hm(18), hm(19), emptySet())
        assertEquals(null, never.minutesUntilBlocked(minute(DayOfWeek.FRIDAY, 9)))

        // Allowed for zero minutes on every day (refused by validation, but the mask must cope).
        val always = WeeklyMask.allowedWindow(hm(10), hm(10), DayOfWeek.entries.toSet())
        assertEquals(null, always.minutesUntilClear(minute(DayOfWeek.FRIDAY, 9)))
    }

    @Test
    fun `blocked ranges of a day include the spill from the night before`() {
        val mask = WeeklyMask.schedule(hm(22), hm(7), setOf(DayOfWeek.MONDAY))
        assertEquals(listOf(hm(22) until MINUTES_PER_DAY), mask.blockedRangesOn(DayOfWeek.MONDAY))
        assertEquals(listOf(0 until hm(7)), mask.blockedRangesOn(DayOfWeek.TUESDAY))
        assertEquals(emptyList<IntRange>(), mask.blockedRangesOn(DayOfWeek.WEDNESDAY))

        val sunday = WeeklyMask.schedule(hm(23), hm(6), setOf(DayOfWeek.SUNDAY))
        assertEquals(listOf(0 until hm(6)), sunday.blockedRangesOn(DayOfWeek.MONDAY))
    }
}
