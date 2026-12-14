package com.fudoshin.app.domain.rules

import com.fudoshin.app.domain.TestTime.MINUTE
import com.fudoshin.app.domain.TestTime.UTC
import com.fudoshin.app.domain.TestTime.at
import com.fudoshin.app.domain.TestTime.hm
import com.fudoshin.app.domain.model.Rule
import com.fudoshin.app.domain.model.RuleType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.DayOfWeek

class RuleStatusTest {

    private val everyDay = DayOfWeek.entries.toSet()

    private fun schedule(start: Int, end: Int, days: Set<DayOfWeek> = everyDay) = Rule(
        id = 1, name = "Night", type = RuleType.SCHEDULE, targetPackages = setOf("a"),
        startMinuteOfDay = start, endMinuteOfDay = end, weekdays = days,
    )

    private fun limit(minutes: Int, days: Set<DayOfWeek> = everyDay) = Rule(
        id = 2, name = "Limit", type = RuleType.DAILY_LIMIT, targetPackages = setOf("a", "b"),
        dailyLimitMinutes = minutes, weekdays = days,
    )

    @Test
    fun `schedule blocking now ends at its end time`() {
        val now = at(DayOfWeek.MONDAY, 23, 10)
        val status = RuleStatus.of(schedule(hm(22), hm(7)), emptyMap(), now, UTC)
        assertEquals(RuleStatus.BlockingNow(at(DayOfWeek.TUESDAY, 7)), status)
    }

    @Test
    fun `schedule not blocking says when the next block starts`() {
        val now = at(DayOfWeek.MONDAY, 12, 0)
        val status = RuleStatus.of(schedule(hm(22), hm(7)), emptyMap(), now, UTC)
        assertEquals(RuleStatus.AllowedNow(at(DayOfWeek.MONDAY, 22)), status)
    }

    @Test
    fun `seconds into the minute are dropped`() {
        val now = at(DayOfWeek.MONDAY, 12, 0) + 30_000
        val status = RuleStatus.of(schedule(hm(22), hm(7)), emptyMap(), now, UTC)
        assertEquals(RuleStatus.AllowedNow(at(DayOfWeek.MONDAY, 22)), status)
    }

    @Test
    fun `allowed window blocks outside it and opens at its start`() {
        val rule = Rule(
            id = 3, name = "Games", type = RuleType.ALLOWED_WINDOW, targetPackages = setOf("g"),
            startMinuteOfDay = hm(18), endMinuteOfDay = hm(19), weekdays = everyDay,
        )
        assertEquals(RuleStatus.BlockingNow(at(DayOfWeek.MONDAY, 18)), RuleStatus.of(rule, emptyMap(), at(DayOfWeek.MONDAY, 9), UTC))
        assertEquals(RuleStatus.AllowedNow(at(DayOfWeek.MONDAY, 19)), RuleStatus.of(rule, emptyMap(), at(DayOfWeek.MONDAY, 18, 30), UTC))
    }

    @Test
    fun `daily limit counts all its apps together`() {
        val usage = mapOf("a" to 10 * MINUTE, "b" to 5 * MINUTE, "other" to 60 * MINUTE)
        val status = RuleStatus.of(limit(30), usage, at(DayOfWeek.MONDAY, 12), UTC)
        assertEquals(RuleStatus.LimitLeft(usedMs = 15 * MINUTE, limitMs = 30 * MINUTE), status)
        assertEquals(15 * MINUTE, (status as RuleStatus.LimitLeft).leftMs)
        assertEquals(0.5f, status.fraction)
    }

    @Test
    fun `daily limit reached is blocked until midnight`() {
        val usage = mapOf("a" to 31 * MINUTE)
        val status = RuleStatus.of(limit(30), usage, at(DayOfWeek.MONDAY, 12), UTC)
        assertEquals(RuleStatus.LimitReached(at(DayOfWeek.TUESDAY, 0)), status)
    }

    @Test
    fun `daily limit off today and paused rules`() {
        val weekendOnly = limit(30, setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY))
        assertEquals(RuleStatus.NotToday, RuleStatus.of(weekendOnly, emptyMap(), at(DayOfWeek.MONDAY, 12), UTC))
        assertEquals(RuleStatus.Paused, RuleStatus.of(schedule(hm(22), hm(7)).copy(enabled = false), emptyMap(), at(DayOfWeek.MONDAY, 23), UTC))
    }

    @Test
    fun `blocked ranges of one day include spill-over from the day before`() {
        val mask = WeeklyMask.schedule(hm(22), hm(7), everyDay)
        assertEquals(listOf(0 until hm(7), hm(22) until hm(24)), mask.blockedRangesOn(DayOfWeek.WEDNESDAY))
        val mondayOnly = WeeklyMask.schedule(hm(22), hm(7), setOf(DayOfWeek.MONDAY))
        assertEquals(listOf(hm(22) until hm(24)), mondayOnly.blockedRangesOn(DayOfWeek.MONDAY))
        assertEquals(listOf(0 until hm(7)), mondayOnly.blockedRangesOn(DayOfWeek.TUESDAY))
        assertEquals(emptyList<IntRange>(), mondayOnly.blockedRangesOn(DayOfWeek.WEDNESDAY))
    }

    @Test
    fun `next block can be days away`() {
        val sundayOnly = schedule(hm(9), hm(10), setOf(DayOfWeek.SUNDAY))
        assertEquals(RuleStatus.AllowedNow(at(DayOfWeek.SUNDAY, 9)), RuleStatus.of(sundayOnly, emptyMap(), at(DayOfWeek.MONDAY, 12), UTC))
        val mask = WeeklyMask.schedule(hm(9), hm(10), setOf(DayOfWeek.SUNDAY))
        assertNull(WeeklyMask.schedule(hm(9), hm(10), emptySet()).minutesUntilBlocked(0))
        assertEquals(0, mask.minutesUntilBlocked(6 * 24 * 60 + hm(9, 30)))
    }

    @Test
    fun `an emergency exit pause replaces blocking statuses only`() {
        val pauseEnds = at(DayOfWeek.MONDAY, 23, 25)
        val blocking = RuleStatus.of(schedule(hm(22), hm(7)), emptyMap(), at(DayOfWeek.MONDAY, 23, 10), UTC, pauseEnds)
        assertEquals(RuleStatus.ExitPause(pauseEnds), blocking)

        val allowed = RuleStatus.of(schedule(hm(22), hm(7)), emptyMap(), at(DayOfWeek.MONDAY, 12), UTC, at(DayOfWeek.MONDAY, 12, 15))
        assertEquals(RuleStatus.AllowedNow(at(DayOfWeek.MONDAY, 22)), allowed)

        val ended = RuleStatus.of(schedule(hm(22), hm(7)), emptyMap(), at(DayOfWeek.MONDAY, 23, 30), UTC, pauseEnds)
        assertEquals(RuleStatus.BlockingNow(at(DayOfWeek.TUESDAY, 7)), ended)
    }
}
