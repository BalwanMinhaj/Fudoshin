package com.fudoshin.app.domain.exits

import com.fudoshin.app.domain.model.EmergencyExitLog
import com.fudoshin.app.domain.time.atZone
import java.time.YearMonth
import java.time.ZoneId

/**
 * Emergency exits (spec §3.7): 2 per calendar month, each pausing time rules for 15 minutes.
 * They never touch cold turkey or the adult filter; [com.fudoshin.app.domain.policy.PolicyEngine]
 * checks those before looking at the pause.
 */
object EmergencyExits {

    const val PER_MONTH = 2
    const val PAUSE_MS = 15 * 60 * 1000L

    sealed interface UseResult {
        data class Used(val log: EmergencyExitLog, val pauseUntilTrusted: Long) : UseResult
        data object NoneLeft : UseResult
    }

    /** "YYYY-MM" for [nowTrusted] in local time. */
    fun monthKey(nowTrusted: Long, zone: ZoneId): String = YearMonth.from(nowTrusted.atZone(zone)).toString()

    /**
     * Exits left this month. Logs dated in a later month also count against the current one:
     * if the clock was moved forward to get fresh exits, moving it back doesn't give them again.
     */
    fun exitsLeft(logs: List<EmergencyExitLog>, nowTrusted: Long, zone: ZoneId): Int {
        val current = monthKey(nowTrusted, zone)
        val used = logs.count { it.monthKey >= current }
        return (PER_MONTH - used).coerceAtLeast(0)
    }

    fun use(logs: List<EmergencyExitLog>, nowTrusted: Long, zone: ZoneId): UseResult {
        if (exitsLeft(logs, nowTrusted, zone) == 0) return UseResult.NoneLeft
        return UseResult.Used(
            log = EmergencyExitLog(usedAtTrusted = nowTrusted, monthKey = monthKey(nowTrusted, zone)),
            pauseUntilTrusted = nowTrusted + PAUSE_MS,
        )
    }
}
