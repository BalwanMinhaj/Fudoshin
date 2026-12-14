package com.fudoshin.app.domain.rules

import com.fudoshin.app.domain.TestTime.DAY
import com.fudoshin.app.domain.TestTime.hm
import com.fudoshin.app.domain.model.ALL_WEEKDAYS
import com.fudoshin.app.domain.model.Rule
import com.fudoshin.app.domain.model.RuleType
import com.fudoshin.app.domain.time.Countdown
import com.fudoshin.app.domain.time.TickStamp
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.SATURDAY
import java.time.DayOfWeek.SUNDAY
import java.time.DayOfWeek.THURSDAY
import java.time.DayOfWeek.TUESDAY
import java.time.DayOfWeek.WEDNESDAY

class RuleValidatorTest {

    private val stamp = TickStamp(trusted = 1_800_000_000_000L, elapsed = 0, bootCount = 1)
    private val lock7Days = Countdown.start(7 * DAY, stamp)
    private val weekdays = setOf(MONDAY, TUESDAY, WEDNESDAY, THURSDAY, FRIDAY)

    private fun limit(minutes: Int, apps: Set<String> = setOf("a"), days: Set<java.time.DayOfWeek> = ALL_WEEKDAYS, lock: Countdown? = lock7Days) =
        Rule(name = "r", type = RuleType.DAILY_LIMIT, targetPackages = apps, dailyLimitMinutes = minutes, weekdays = days, lock = lock)

    private fun schedule(start: Int, end: Int, days: Set<java.time.DayOfWeek> = ALL_WEEKDAYS, lock: Countdown? = lock7Days) =
        Rule(name = "r", type = RuleType.SCHEDULE, targetPackages = setOf("a"), startMinuteOfDay = start, endMinuteOfDay = end, weekdays = days, lock = lock)

    private fun window(start: Int, end: Int, days: Set<java.time.DayOfWeek> = weekdays, lock: Countdown? = lock7Days) =
        Rule(name = "r", type = RuleType.ALLOWED_WINDOW, targetPackages = setOf("a"), startMinuteOfDay = start, endMinuteOfDay = end, weekdays = days, lock = lock)

    private fun assertOk(check: RuleCheck) = assertEquals(RuleCheck.Ok, check)
    private fun assertRejected(problem: RuleProblem, check: RuleCheck) = assertEquals(RuleCheck.Rejected(problem), check)

    // --- Basic validation ---

    @Test
    fun `rejects incomplete rules`() {
        assertRejected(RuleProblem.NO_APPS, RuleValidator.validate(limit(30, apps = emptySet())))
        assertRejected(RuleProblem.NO_WEEKDAYS, RuleValidator.validate(limit(30, days = emptySet())))
        assertRejected(RuleProblem.LIMIT_OUT_OF_RANGE, RuleValidator.validate(limit(0)))
        assertRejected(RuleProblem.START_EQUALS_END, RuleValidator.validate(schedule(hm(9), hm(9))))
        assertRejected(RuleProblem.TIME_OUT_OF_RANGE, RuleValidator.validate(schedule(hm(9), 1440)))
        assertRejected(
            RuleProblem.MISSING_TIMES,
            RuleValidator.validate(Rule(name = "r", type = RuleType.SCHEDULE, targetPackages = setOf("a"))),
        )
        assertOk(RuleValidator.validate(schedule(hm(22), hm(7))))
    }

    @Test
    fun `unlocked rules can change freely`() {
        val old = schedule(hm(22), hm(7), lock = null)
        assertOk(RuleValidator.validateEdit(old, schedule(hm(8), hm(9), lock = null)))
        assertOk(RuleValidator.validateEdit(old, old.copy(enabled = false)))
        assertOk(RuleValidator.canDelete(old))
    }

    // --- Locked rules: general ---

    @Test
    fun `locked rules can't be deleted, paused or change type`() {
        val old = limit(30)
        assertRejected(RuleProblem.LOCKED_CANNOT_DELETE, RuleValidator.canDelete(old))
        assertRejected(RuleProblem.LOCKED_CANNOT_PAUSE, RuleValidator.validateEdit(old, old.copy(enabled = false)))
        assertRejected(
            RuleProblem.LOCKED_TYPE_CHANGED,
            RuleValidator.validateEdit(old, schedule(hm(22), hm(7))),
        )
    }

    @Test
    fun `locked rules can gain apps but not lose them`() {
        val old = limit(30, apps = setOf("a", "b"))
        assertOk(RuleValidator.validateEdit(old, old.copy(targetPackages = setOf("a", "b", "c"))))
        assertRejected(RuleProblem.LOCKED_APPS_REMOVED, RuleValidator.validateEdit(old, old.copy(targetPackages = setOf("a", "c"))))
    }

    @Test
    fun `lock can be extended but not shortened or removed`() {
        val old = limit(30)
        assertOk(RuleValidator.validateEdit(old, old.copy(lock = lock7Days.extendBy(DAY))))
        assertRejected(
            RuleProblem.LOCKED_LOCK_SHORTENED,
            RuleValidator.validateEdit(old, old.copy(lock = Countdown.start(6 * DAY, stamp))),
        )
        assertRejected(RuleProblem.LOCKED_LOCK_SHORTENED, RuleValidator.validateEdit(old, old.copy(lock = null)))
    }

    @Test
    fun `an expired lock no longer restricts edits`() {
        val old = limit(30, lock = Countdown(remainingMs = 0, lastTick = stamp))
        assertOk(RuleValidator.validateEdit(old, old.copy(dailyLimitMinutes = 120, lock = null)))
        assertOk(RuleValidator.canDelete(old))
    }

    // --- Daily limit ---

    @Test
    fun `locked daily limit can go down, not up`() {
        val old = limit(30)
        assertOk(RuleValidator.validateEdit(old, old.copy(dailyLimitMinutes = 20)))
        assertOk(RuleValidator.validateEdit(old, old.copy(dailyLimitMinutes = 30)))
        assertRejected(RuleProblem.LOCKED_LIMIT_RAISED, RuleValidator.validateEdit(old, old.copy(dailyLimitMinutes = 31)))
    }

    @Test
    fun `locked daily limit can add days, not remove them`() {
        val old = limit(30, days = weekdays)
        assertOk(RuleValidator.validateEdit(old, old.copy(weekdays = ALL_WEEKDAYS)))
        assertRejected(RuleProblem.LOCKED_DAYS_REMOVED, RuleValidator.validateEdit(old, old.copy(weekdays = setOf(MONDAY))))
    }

    // --- Schedule ---

    @Test
    fun `locked schedule can grow around the old window`() {
        val old = schedule(hm(22), hm(7))
        assertOk(RuleValidator.validateEdit(old, schedule(hm(21), hm(7))))
        assertOk(RuleValidator.validateEdit(old, schedule(hm(22), hm(8))))
        assertOk(RuleValidator.validateEdit(old, schedule(hm(20), hm(9))))
    }

    @Test
    fun `a longer schedule at a different time is not stricter`() {
        // 10 hours instead of 9, but it frees up the night.
        val old = schedule(hm(22), hm(7))
        assertRejected(RuleProblem.LOCKED_TIME_LOOSENED, RuleValidator.validateEdit(old, schedule(hm(8), hm(18))))
        assertRejected(RuleProblem.LOCKED_TIME_LOOSENED, RuleValidator.validateEdit(old, schedule(hm(23), hm(7))))
        assertRejected(RuleProblem.LOCKED_TIME_LOOSENED, RuleValidator.validateEdit(old, schedule(hm(22), hm(6, 59))))
    }

    @Test
    fun `locked schedule can add weekdays, not remove them`() {
        val old = schedule(hm(22), hm(7), days = weekdays)
        assertOk(RuleValidator.validateEdit(old, schedule(hm(22), hm(7), days = weekdays + SUNDAY)))
        assertRejected(
            RuleProblem.LOCKED_TIME_LOOSENED,
            RuleValidator.validateEdit(old, schedule(hm(22), hm(7), days = weekdays - FRIDAY)),
        )
    }

    // --- Allowed window ---

    @Test
    fun `locked allowed window can shrink, not grow or move`() {
        val old = window(hm(18), hm(19))
        assertOk(RuleValidator.validateEdit(old, window(hm(18, 15), hm(19))))
        assertOk(RuleValidator.validateEdit(old, window(hm(18, 15), hm(18, 45))))
        assertRejected(RuleProblem.LOCKED_TIME_LOOSENED, RuleValidator.validateEdit(old, window(hm(17), hm(19))))
        assertRejected(RuleProblem.LOCKED_TIME_LOOSENED, RuleValidator.validateEdit(old, window(hm(18, 30), hm(19, 30))))
    }

    @Test
    fun `locked allowed window can add restricted days, not remove them`() {
        val old = window(hm(18), hm(19), days = weekdays)
        assertOk(RuleValidator.validateEdit(old, window(hm(18), hm(19), days = ALL_WEEKDAYS)))
        assertRejected(
            RuleProblem.LOCKED_TIME_LOOSENED,
            RuleValidator.validateEdit(old, window(hm(18), hm(19), days = weekdays - MONDAY)),
        )
    }

    @Test
    fun `allowed window crossing midnight can shrink inside itself`() {
        val old = window(hm(23), hm(1), days = setOf(SATURDAY))
        assertOk(RuleValidator.validateEdit(old, window(hm(23, 30), hm(0, 30), days = setOf(SATURDAY))))
        assertRejected(
            RuleProblem.LOCKED_TIME_LOOSENED,
            RuleValidator.validateEdit(old, window(hm(22), hm(1), days = setOf(SATURDAY))),
        )
    }
}
