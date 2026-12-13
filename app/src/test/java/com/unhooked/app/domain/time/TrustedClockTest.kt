package com.unhooked.app.domain.time

import com.unhooked.app.domain.FakeTimeSource
import com.unhooked.app.domain.TestTime.DAY
import com.unhooked.app.domain.TestTime.MINUTE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TrustedClockTest {

    private val realNow = 1_800_000_000_000L

    @Test
    fun `uses network time when available`() {
        val source = FakeTimeSource(elapsed = 5_000, wall = realNow + 3 * DAY, network = realNow)
        val clock = TrustedClock(source)

        assertEquals(realNow, clock.now())
        assertTrue(clock.isNetworkBacked)
    }

    @Test
    fun `wall clock changes don't move network-backed time`() {
        val source = FakeTimeSource(elapsed = 5_000, wall = realNow, network = realNow)
        val clock = TrustedClock(source)
        clock.now()

        source.advance(10 * MINUTE)
        source.wall += 5 * DAY // user moves the clock forward

        assertEquals(realNow + 10 * MINUTE, clock.now())
    }

    @Test
    fun `refreshes from network every 30 minutes, not on every call`() {
        val source = FakeTimeSource(elapsed = 0, network = realNow)
        val clock = TrustedClock(source)
        clock.now()
        val readsAfterFirst = source.networkReads

        source.advance(29 * MINUTE)
        clock.now()
        assertEquals(readsAfterFirst, source.networkReads)

        source.advance(1 * MINUTE)
        source.network = source.network!! + 2_000 // network corrected slightly
        assertEquals(realNow + 30 * MINUTE + 2_000, clock.now())
        assertEquals(readsAfterFirst + 1, source.networkReads)
    }

    @Test
    fun `keeps network-backed base when network time goes away`() {
        val source = FakeTimeSource(elapsed = 0, wall = realNow, network = realNow)
        val clock = TrustedClock(source)
        clock.now()

        source.advance(31 * MINUTE)
        source.network = null
        source.wall -= 2 * DAY // user moves the clock back

        assertEquals(realNow + 31 * MINUTE, clock.now())
        assertTrue(clock.isNetworkBacked)
    }

    @Test
    fun `falls back to the wall clock without network time`() {
        val source = FakeTimeSource(elapsed = 1_000, wall = realNow, network = null)
        val clock = TrustedClock(source)

        assertEquals(realNow, clock.now())
        assertFalse(clock.isNetworkBacked)
    }

    @Test
    fun `switches to network time once it becomes available`() {
        val source = FakeTimeSource(elapsed = 0, wall = realNow + DAY, network = null)
        val clock = TrustedClock(source)
        assertEquals(realNow + DAY, clock.now())

        source.advance(TrustedClock.RETRY_INTERVAL_MS)
        source.network = realNow + TrustedClock.RETRY_INTERVAL_MS

        assertEquals(realNow + TrustedClock.RETRY_INTERVAL_MS, clock.now())
        assertTrue(clock.isNetworkBacked)
    }

    @Test
    fun `stamp reads trusted time, elapsed time and boot count together`() {
        val source = FakeTimeSource(elapsed = 42_000, network = realNow, boot = 7)
        val stamp = TrustedClock(source).stamp()

        assertEquals(TickStamp(trusted = realNow, elapsed = 42_000, bootCount = 7), stamp)
    }
}
