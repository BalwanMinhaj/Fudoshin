package com.unhooked.app.domain.exits

import com.unhooked.app.domain.TestTime.MINUTE
import com.unhooked.app.domain.TestTime.UTC
import com.unhooked.app.domain.TestTime.date
import com.unhooked.app.domain.model.EmergencyExitLog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

class EmergencyExitsTest {

    private fun useAll(times: List<Long>, zone: ZoneId = UTC): List<EmergencyExitLog> =
        times.fold(emptyList()) { logs, now ->
            val result = EmergencyExits.use(logs, now, zone)
            if (result is EmergencyExits.UseResult.Used) logs + result.log else logs
        }

    @Test
    fun `two exits per month`() {
        val dec5 = date(2026, 12, 5)
        assertEquals(2, EmergencyExits.exitsLeft(emptyList(), dec5, UTC))

        val logs = useAll(listOf(dec5, date(2026, 12, 9)))
        assertEquals(2, logs.size)
        assertEquals(0, EmergencyExits.exitsLeft(logs, date(2026, 12, 20), UTC))
        assertEquals(EmergencyExits.UseResult.NoneLeft, EmergencyExits.use(logs, date(2026, 12, 20), UTC))
    }

    @Test
    fun `an exit pauses rules for 15 minutes`() {
        val now = date(2026, 12, 5)
        val result = EmergencyExits.use(emptyList(), now, UTC)
        assertTrue(result is EmergencyExits.UseResult.Used)
        result as EmergencyExits.UseResult.Used
        assertEquals(now + 15 * MINUTE, result.pauseUntilTrusted)
        assertEquals(EmergencyExitLog(usedAtTrusted = now, monthKey = "2026-12"), result.log)
    }

    @Test
    fun `exits reset on the 1st and unused ones don't carry over`() {
        val logs = useAll(listOf(date(2026, 11, 3), date(2026, 11, 20)))
        assertEquals(0, EmergencyExits.exitsLeft(logs, date(2026, 11, 30, 23, 59), UTC))
        assertEquals(2, EmergencyExits.exitsLeft(logs, date(2026, 12, 1, 0, 0), UTC))

        // One unused exit in December doesn't add to January.
        val december = useAll(listOf(date(2026, 12, 15)))
        assertEquals(2, EmergencyExits.exitsLeft(december, date(2027, 1, 2), UTC))
    }

    @Test
    fun `month follows local time`() {
        val tokyo = ZoneId.of("Asia/Tokyo")
        // 2026-11-30 20:00 UTC is already December 1st in Tokyo.
        val instant = date(2026, 11, 30, 20, 0)
        assertEquals("2026-11", EmergencyExits.monthKey(instant, UTC))
        assertEquals("2026-12", EmergencyExits.monthKey(instant, tokyo))
    }

    @Test
    fun `moving the clock back doesn't refill exits`() {
        // Clock moved forward to January to get fresh exits, both used...
        val logs = useAll(listOf(date(2027, 1, 10), date(2027, 1, 11)))
        // ...then moved back to December: those future-dated exits still count.
        assertEquals(0, EmergencyExits.exitsLeft(logs, date(2026, 12, 20), UTC))
    }
}
