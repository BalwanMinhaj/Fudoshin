package com.unhooked.app.domain.time

import com.unhooked.app.domain.TestTime.DAY
import com.unhooked.app.domain.TestTime.HOUR
import com.unhooked.app.domain.TestTime.MINUTE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CountdownTest {

    private val t0 = 1_800_000_000_000L
    private val start = TickStamp(trusted = t0, elapsed = 10_000, bootCount = 3)

    @Test
    fun `same boot counts real elapsed time even if the clock jumps forward`() {
        val countdown = Countdown.start(2 * HOUR, start)
        val later = TickStamp(trusted = t0 + 5 * DAY, elapsed = start.elapsed + 10 * MINUTE, bootCount = 3)

        assertEquals(2 * HOUR - 10 * MINUTE, countdown.advance(later).remainingMs)
    }

    @Test
    fun `same boot counts real elapsed time even if the clock jumps back`() {
        val countdown = Countdown.start(2 * HOUR, start)
        val later = TickStamp(trusted = t0 - 5 * DAY, elapsed = start.elapsed + 30 * MINUTE, bootCount = 3)

        assertEquals(2 * HOUR - 30 * MINUTE, countdown.advance(later).remainingMs)
    }

    @Test
    fun `after a reboot the time the phone was off still counts`() {
        val countdown = Countdown.start(3 * DAY, start)
        val afterReboot = TickStamp(trusted = t0 + 8 * HOUR, elapsed = 20_000, bootCount = 4)

        assertEquals(3 * DAY - 8 * HOUR, countdown.advance(afterReboot).remainingMs)
    }

    @Test
    fun `reboot gap is clamped to 60 days and never negative`() {
        val countdown = Countdown.start(90 * DAY, start)

        val farFuture = TickStamp(trusted = t0 + 365 * DAY, elapsed = 1_000, bootCount = 4)
        assertEquals(30 * DAY, countdown.advance(farFuture).remainingMs)

        val past = TickStamp(trusted = t0 - 365 * DAY, elapsed = 1_000, bootCount = 4)
        assertEquals(90 * DAY, countdown.advance(past).remainingMs)
    }

    @Test
    fun `runs out at zero and stays there`() {
        val countdown = Countdown.start(1 * MINUTE, start)
        val later = TickStamp(trusted = t0 + HOUR, elapsed = start.elapsed + HOUR, bootCount = 3)

        val advanced = countdown.advance(later)
        assertEquals(0, advanced.remainingMs)
        assertFalse(advanced.isRunning)
        assertEquals(later, advanced.lastTick)
    }

    @Test
    fun `can be extended`() {
        val countdown = Countdown.start(1 * HOUR, start).extendBy(2 * HOUR)
        assertEquals(3 * HOUR, countdown.remainingMs)
        assertTrue(countdown.isRunning)
        assertEquals(3 * HOUR, countdown.extendBy(-5 * HOUR).remainingMs)
    }

    @Test
    fun `repeated ticks add up exactly`() {
        var countdown = Countdown.start(10 * MINUTE, start)
        var stamp = start
        repeat(150) {
            stamp = stamp.copy(trusted = stamp.trusted + 2_000, elapsed = stamp.elapsed + 2_000)
            countdown = countdown.advance(stamp)
        }
        assertEquals(5 * MINUTE, countdown.remainingMs)
    }
}
