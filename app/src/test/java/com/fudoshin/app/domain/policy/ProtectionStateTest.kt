package com.fudoshin.app.domain.policy

import com.fudoshin.app.domain.TestTime.DAY
import com.fudoshin.app.domain.model.ColdTurkey
import com.fudoshin.app.domain.model.ColdTurkeyMode
import com.fudoshin.app.domain.model.Rule
import com.fudoshin.app.domain.model.RuleType
import com.fudoshin.app.domain.time.Countdown
import com.fudoshin.app.domain.time.TickStamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProtectionStateTest {

    private val stamp = TickStamp(0, 0, 1)
    private val running = Countdown(DAY, stamp)
    private val finished = Countdown(0, stamp)

    private val unlockedRule = Rule(id = 1, name = "r", type = RuleType.DAILY_LIMIT, targetPackages = setOf("a"), dailyLimitMinutes = 30)
    private val lockedRule = unlockedRule.copy(lock = running)
    private val expiredLockRule = unlockedRule.copy(lock = finished)

    private fun ct(countdown: Countdown) = ColdTurkey(ColdTurkeyMode.SELECTED, setOf("a"), countdown, 0)

    @Test
    fun `nothing is on by default`() {
        val state = ProtectionState.compute(listOf(unlockedRule, expiredLockRule), null, adultFilterEnabled = false, filterTurnOff = null)
        assertEquals(ProtectionState.NONE, state)
        assertFalse(state.tamperGuardActive)
    }

    @Test
    fun `cold turkey or a locked rule turns on strict protection`() {
        assertTrue(ProtectionState.compute(emptyList(), ct(running), false, null).strictActive)
        assertTrue(ProtectionState.compute(listOf(lockedRule), null, false, null).strictActive)
        assertFalse(ProtectionState.compute(emptyList(), ct(finished), false, null).strictActive)
    }

    @Test
    fun `the filter is guarded while it's on and its turn-off delay hasn't finished`() {
        val noDelay = ProtectionState.compute(emptyList(), null, adultFilterEnabled = true, filterTurnOff = null)
        assertTrue(noDelay.filterGuardActive)
        assertTrue(noDelay.tamperGuardActive)
        assertFalse(noDelay.strictActive)

        assertTrue(ProtectionState.compute(emptyList(), null, true, running).filterGuardActive)
        assertFalse(ProtectionState.compute(emptyList(), null, true, finished).filterGuardActive)
        assertFalse(ProtectionState.compute(emptyList(), null, false, null).filterGuardActive)
    }
}
