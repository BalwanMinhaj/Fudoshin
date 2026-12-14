package com.fudoshin.app.domain.usage

import com.fudoshin.app.domain.TestTime.MINUTE
import com.fudoshin.app.domain.TestTime.hm
import com.fudoshin.app.domain.model.Rule
import com.fudoshin.app.domain.model.RuleType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.SATURDAY
import java.time.DayOfWeek.SUNDAY

class TodaySummaryTest {

    private val social = Rule(
        id = 1, name = "Social", type = RuleType.DAILY_LIMIT,
        targetPackages = setOf("insta", "tiktok"), dailyLimitMinutes = 30,
    )
    private val night = Rule(
        id = 2, name = "Night", type = RuleType.SCHEDULE,
        targetPackages = setOf("youtube", "insta"), startMinuteOfDay = hm(22), endMinuteOfDay = hm(7),
    )
    private val usage = mapOf("insta" to 10 * MINUTE, "tiktok" to 5 * MINUTE, "youtube" to 20 * MINUTE, "maps" to 60 * MINUTE)

    @Test
    fun `no rules, nothing to show`() {
        assertFalse(TodaySummary.compute(emptyList(), usage, MONDAY).hasRules)
        assertFalse(TodaySummary.compute(listOf(social.copy(enabled = false)), usage, MONDAY).hasRules)
    }

    @Test
    fun `total counts each app with a rule once`() {
        val summary = TodaySummary.compute(listOf(social, night), usage, MONDAY)
        // insta is in both rules but counted once; maps has no rule.
        assertEquals(35 * MINUTE, summary.totalMs)
    }

    @Test
    fun `daily limits show time left, combined across the rule's apps`() {
        val limit = TodaySummary.compute(listOf(social, night), usage, MONDAY).limits.single()
        assertEquals(15 * MINUTE, limit.usedMs)
        assertEquals(15 * MINUTE, limit.leftMs)
        assertEquals(0.5f, limit.fraction)
    }

    @Test
    fun `limit used up shows zero left`() {
        val limit = TodaySummary.compute(listOf(social.copy(dailyLimitMinutes = 10)), usage, MONDAY).limits.single()
        assertEquals(0L, limit.leftMs)
        assertEquals(1f, limit.fraction)
    }

    @Test
    fun `limits that don't apply today are left out`() {
        val weekendOnly = social.copy(weekdays = setOf(SATURDAY, SUNDAY))
        assertEquals(emptyList<LimitProgress>(), TodaySummary.compute(listOf(weekendOnly), usage, MONDAY).limits)
    }

    @Test
    fun `merge takes the larger count per app`() {
        val merged = TodaySummary.mergeUsage(mapOf("a" to 5L, "b" to 9L), mapOf("a" to 7L, "c" to 1L))
        assertEquals(mapOf("a" to 7L, "b" to 9L, "c" to 1L), merged)
    }
}
