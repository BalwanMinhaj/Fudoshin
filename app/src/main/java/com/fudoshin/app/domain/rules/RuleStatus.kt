package com.fudoshin.app.domain.rules

import com.fudoshin.app.domain.model.Rule
import com.fudoshin.app.domain.model.RuleType
import com.fudoshin.app.domain.policy.PolicyEngine
import com.fudoshin.app.domain.time.MILLIS_PER_MINUTE
import com.fudoshin.app.domain.time.atZone
import com.fudoshin.app.domain.time.minuteOfWeek
import com.fudoshin.app.domain.time.nextMidnightMillis
import com.fudoshin.app.domain.time.startOfMinute
import com.fudoshin.app.domain.usage.LimitUse
import java.time.ZoneId

/** What a rule is doing right now, for its card (more informative Rules, 2026-12-14). */
sealed interface RuleStatus {
    data object Paused : RuleStatus

    /** A daily limit that doesn't apply today. */
    data object NotToday : RuleStatus

    data class LimitLeft(override val usedMs: Long, override val limitMs: Long) : RuleStatus, LimitUse

    data class LimitReached(val untilTrusted: Long) : RuleStatus

    /** A schedule or allowed window blocking now. [untilTrusted] is null if it never ends. */
    data class BlockingNow(val untilTrusted: Long?) : RuleStatus

    /** A schedule or allowed window not blocking now. [nextBlockTrusted] is null if it never blocks. */
    data class AllowedNow(val nextBlockTrusted: Long?) : RuleStatus

    /** Would be blocking, but an emergency exit pauses time rules until [untilTrusted]. */
    data class ExitPause(val untilTrusted: Long) : RuleStatus

    companion object {
        /** @param exitPauseUntilTrusted when a running emergency-exit pause ends, or null. */
        fun of(
            rule: Rule,
            usageTodayMs: Map<String, Long>,
            nowTrusted: Long,
            zone: ZoneId,
            exitPauseUntilTrusted: Long? = null,
        ): RuleStatus {
            val status = withoutPause(rule, usageTodayMs, nowTrusted, zone)
            val paused = exitPauseUntilTrusted != null && nowTrusted < exitPauseUntilTrusted
            return if (paused && (status is BlockingNow || status is LimitReached)) ExitPause(exitPauseUntilTrusted) else status
        }

        private fun withoutPause(rule: Rule, usageTodayMs: Map<String, Long>, nowTrusted: Long, zone: ZoneId): RuleStatus {
            if (!rule.enabled) return Paused
            val local = nowTrusted.atZone(zone)
            return when (rule.type) {
                RuleType.DAILY_LIMIT -> {
                    if (local.dayOfWeek !in rule.weekdays) return NotToday
                    val limitMs = (rule.dailyLimitMinutes ?: 0) * MILLIS_PER_MINUTE
                    val used = PolicyEngine.usedTodayMs(rule, usageTodayMs)
                    if (used >= limitMs) LimitReached(local.toLocalDate().nextMidnightMillis(zone)) else LimitLeft(used, limitMs)
                }
                RuleType.SCHEDULE, RuleType.ALLOWED_WINDOW -> {
                    val mask = WeeklyMask.of(rule) ?: return AllowedNow(null)
                    val minute = local.minuteOfWeek()
                    val minuteStart = nowTrusted.startOfMinute()
                    if (minute in mask) {
                        BlockingNow(mask.minutesUntilClear(minute)?.let { minuteStart + it * MILLIS_PER_MINUTE })
                    } else {
                        AllowedNow(mask.minutesUntilBlocked(minute)?.let { minuteStart + it * MILLIS_PER_MINUTE })
                    }
                }
            }
        }
    }
}
