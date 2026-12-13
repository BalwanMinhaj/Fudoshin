package com.unhooked.app.domain.rules

import com.unhooked.app.domain.TestTime.DAY
import com.unhooked.app.domain.TestTime.HOUR
import com.unhooked.app.domain.TestTime.hm
import com.unhooked.app.domain.model.Rule
import com.unhooked.app.domain.model.RuleType
import com.unhooked.app.domain.time.TickStamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RuleEditsTest {

    private val t0 = TickStamp(trusted = 1_800_000_000_000L, elapsed = 10_000, bootCount = 1)

    /** [ms] later in the same boot. */
    private fun later(ms: Long) = TickStamp(t0.trusted + ms, t0.elapsed + ms, t0.bootCount)

    private fun limit(minutes: Int, apps: Set<String> = setOf("a")) =
        Rule(name = "r", type = RuleType.DAILY_LIMIT, targetPackages = apps, dailyLimitMinutes = minutes)

    private fun ok(outcome: EditOutcome): Rule = (outcome as EditOutcome.Ok).rule

    private fun rejected(outcome: EditOutcome): RuleProblem = (outcome as EditOutcome.Rejected).problem

    /** A rule saved at [t0] with an id, as the repository would return it. */
    private fun stored(rule: Rule, lockDays: Int = 0): Rule =
        ok(RuleEdits.save(null, rule, lockDays * DAY, t0)).copy(id = 1)

    @Test
    fun `new rule without a lock`() {
        val rule = ok(RuleEdits.save(null, limit(30), 0, t0))
        assertNull(rule.lock)
        assertEquals(t0.trusted, rule.createdAt)
    }

    @Test
    fun `new rule locked for 7 days`() {
        val rule = ok(RuleEdits.save(null, limit(30), 7 * DAY, t0))
        assertTrue(rule.isLocked)
        assertEquals(7 * DAY, rule.lock!!.remainingMs)
        assertEquals(t0.trusted + 7 * DAY, rule.lock.endsAtTrusted(t0.trusted))
    }

    @Test
    fun `lock length is capped`() {
        val rule = ok(RuleEdits.save(null, limit(30), 365 * DAY, t0))
        assertEquals(RuleEdits.MAX_LOCK_DAYS * DAY, rule.lock!!.remainingMs)
    }

    @Test
    fun `incomplete new rule is refused`() {
        assertEquals(RuleProblem.NO_APPS, rejected(RuleEdits.save(null, limit(30, apps = emptySet()), 0, t0)))
    }

    @Test
    fun `unlocked rule changes freely and keeps its id and creation time`() {
        val old = stored(limit(30))
        val edited = Rule(name = "night", type = RuleType.SCHEDULE, targetPackages = setOf("b"), startMinuteOfDay = hm(22), endMinuteOfDay = hm(7))
        val saved = ok(RuleEdits.save(old, edited, 0, later(HOUR)))
        assertEquals(1, saved.id)
        assertEquals(t0.trusted, saved.createdAt)
        assertEquals(RuleType.SCHEDULE, saved.type)
    }

    @Test
    fun `locked rule can be made stricter`() {
        val old = stored(limit(30), lockDays = 7)
        val saved = ok(RuleEdits.save(old, limit(15, apps = setOf("a", "b")), 0, later(HOUR)))
        assertEquals(15, saved.dailyLimitMinutes)
        // The lock kept counting down and wasn't reset.
        assertEquals(7 * DAY - HOUR, saved.lock!!.remainingMs)
    }

    @Test
    fun `locked rule can't be loosened`() {
        val old = stored(limit(30), lockDays = 7)
        assertEquals(RuleProblem.LOCKED_LIMIT_RAISED, rejected(RuleEdits.save(old, limit(45), 0, later(HOUR))))
        assertEquals(RuleProblem.LOCKED_APPS_REMOVED, rejected(RuleEdits.save(old, limit(30, apps = setOf("b")), 0, later(HOUR))))
    }

    @Test
    fun `locked rule's lock can be extended`() {
        val old = stored(limit(30), lockDays = 7)
        val saved = ok(RuleEdits.save(old, limit(30), 3 * DAY, later(DAY)))
        assertEquals(9 * DAY, saved.lock!!.remainingMs)
    }

    @Test
    fun `locked rule can't be paused or deleted`() {
        val old = stored(limit(30), lockDays = 7)
        assertEquals(RuleProblem.LOCKED_CANNOT_PAUSE, rejected(RuleEdits.setEnabled(old, false, later(HOUR))))
        assertEquals(RuleCheck.Rejected(RuleProblem.LOCKED_CANNOT_DELETE), RuleEdits.delete(old, later(HOUR)))
    }

    @Test
    fun `when the lock ends the rule is free again`() {
        val old = stored(limit(30), lockDays = 1)
        val afterLock = later(DAY + 1)
        val saved = ok(RuleEdits.save(old, limit(90), 0, afterLock))
        assertNull(saved.lock)
        assertEquals(RuleCheck.Ok, RuleEdits.delete(old, afterLock))
        assertFalse(ok(RuleEdits.setEnabled(old, false, afterLock)).enabled)
    }

    @Test
    fun `time the phone was off counts against the lock`() {
        val old = stored(limit(30), lockDays = 1)
        // Rebooted; a day and a half of trusted time has passed.
        val afterReboot = TickStamp(trusted = t0.trusted + DAY + 12 * HOUR, elapsed = 5_000, bootCount = 2)
        assertEquals(RuleCheck.Ok, RuleEdits.delete(old, afterReboot))
    }

    @Test
    fun `adding a lock to an unlocked rule starts it now`() {
        val old = stored(limit(30))
        val saved = ok(RuleEdits.save(old, limit(30), 2 * DAY, later(HOUR)))
        assertEquals(2 * DAY, saved.lock!!.remainingMs)
        assertEquals(later(HOUR), saved.lock.lastTick)
    }

    @Test
    fun `pausing an unlocked rule works`() {
        val old = stored(limit(30))
        assertFalse(ok(RuleEdits.setEnabled(old, false, later(HOUR))).enabled)
        assertTrue(ok(RuleEdits.setEnabled(old.copy(enabled = false), true, later(HOUR))).enabled)
    }
}
