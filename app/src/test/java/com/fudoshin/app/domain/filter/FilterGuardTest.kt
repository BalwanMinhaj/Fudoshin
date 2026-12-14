package com.fudoshin.app.domain.filter

import com.fudoshin.app.domain.TestTime.HOUR
import com.fudoshin.app.domain.model.FilterStatus
import com.fudoshin.app.domain.time.Countdown
import com.fudoshin.app.domain.time.TickStamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FilterGuardTest {

    private val stamp = TickStamp(trusted = 1_000_000, elapsed = 1_000, bootCount = 1)

    @Test
    fun `not enabled in Fudoshin means not guarded`() {
        assertEquals(FilterGuard.NotEnabled, FilterGuard.of(enabled = false, turnOff = null, strictActive = true))
    }

    @Test
    fun `on, and only turnable off without strict protection`() {
        assertEquals(FilterGuard.On(canTurnOff = true), FilterGuard.of(true, null, strictActive = false))
        assertEquals(FilterGuard.On(canTurnOff = false), FilterGuard.of(true, null, strictActive = true))
    }

    @Test
    fun `turning off shows the time left`() {
        val countdown = Countdown.start(FilterGuard.TURN_OFF_DELAY_MS, stamp)
            .advance(stamp.copy(elapsed = stamp.elapsed + HOUR))
        assertEquals(FilterGuard.TurningOff(23 * HOUR), FilterGuard.of(true, countdown, strictActive = false))
    }

    @Test
    fun `finished delay waits for strict protection to end`() {
        val done = Countdown(0, stamp)
        assertEquals(FilterGuard.WaitingForProtection, FilterGuard.of(true, done, strictActive = true))
        assertEquals(FilterGuard.TurningOff(0), FilterGuard.of(true, done, strictActive = false))
    }

    @Test
    fun `protection can start only with the filter working or unknown`() {
        assertTrue(FilterGuard.allowsStartingProtection(FilterStatus.ON))
        assertTrue(FilterGuard.allowsStartingProtection(FilterStatus.NO_NETWORK))
        assertFalse(FilterGuard.allowsStartingProtection(FilterStatus.OFF))
        assertFalse(FilterGuard.allowsStartingProtection(FilterStatus.WRONG_HOST))
    }
}
