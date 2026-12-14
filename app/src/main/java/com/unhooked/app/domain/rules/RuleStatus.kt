package com.unhooked.app.domain.rules

import com.unhooked.app.domain.model.Rule
import com.unhooked.app.domain.model.RuleType
import com.unhooked.app.domain.policy.PolicyEngine
import com.unhooked.app.domain.time.MILLIS_PER_MINUTE
import com.unhooked.app.domain.time.atZone
import com.unhooked.app.domain.time.minuteOfWeek
import com.unhooked.app.domain.time.nextMidnightMillis
import com.unhooked.app.domain.time.startOfMinute
import java.time.ZoneId

/** What a rule is doing right now, for its card (more informative Rules, 2026-12-14). */
sealed interface RuleStatus {
    data object Paused : RuleStatus

    /** A daily limit that doesn't apply today. */
    data object NotToday : RuleStatus

    data class LimitLeft(val usedMs: Long, val limitMs: Long) : RuleStatus {
        val leftMs: Long get() = (limitMs - usedMs).coerceAtLeast(0)
        val fraction: Float get() = if (limitMs <= 0) 1f else (usedMs.toFloat() / limitMs).coerceIn(0f, 1f)
    }

    data class LimitReached(val untilTrusted: Long) : RuleStatus

    /** A schedule or allowed window blocking now. [untilTrusted] is null if it never ends. */
    data class BlockingNow(val untilTrusted: Long?) : RuleStatus

    /** A schedule or allowed window not blocking now. [nextBlockTrusted] is null if it never blocks. */
    data class AllowedNow(val nextBlockTrusted: Long?) : RuleStatus

    companion object {
        fun of(rule: Rule, usageTodayMs: Map<String, Long>, nowTrusted: Long, zone: ZoneId): RuleStatus {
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
