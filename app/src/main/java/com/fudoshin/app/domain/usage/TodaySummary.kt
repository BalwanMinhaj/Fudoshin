package com.fudoshin.app.domain.usage

import com.fudoshin.app.domain.model.Rule
import com.fudoshin.app.domain.model.RuleType
import com.fudoshin.app.domain.policy.PolicyEngine
import com.fudoshin.app.domain.time.MILLIS_PER_MINUTE
import java.time.DayOfWeek

/** Time used against a daily limit: the Today card and the rule cards both show it. */
interface LimitUse {
    val usedMs: Long
    val limitMs: Long
    val leftMs: Long get() = (limitMs - usedMs).coerceAtLeast(0)
    val fraction: Float get() = if (limitMs <= 0) 1f else (usedMs.toFloat() / limitMs).coerceIn(0f, 1f)
}

/** One daily-limit rule on the Today card. */
data class LimitProgress(
    val ruleId: Long,
    val name: String,
    override val limitMs: Long,
    override val usedMs: Long,
) : LimitUse

/** The Home "Today" card (spec §5.2). */
data class TodaySummary(
    val hasRules: Boolean,
    /** Foreground time today across every app that is in an active rule. */
    val totalMs: Long,
    val limits: List<LimitProgress>,
) {
    companion object {
        val EMPTY = TodaySummary(hasRules = false, totalMs = 0, limits = emptyList())

        fun compute(rules: List<Rule>, usageMs: Map<String, Long>, today: DayOfWeek): TodaySummary {
            val active = rules.filter { it.enabled }
            if (active.isEmpty()) return EMPTY
            val packages = active.flatMapTo(HashSet()) { it.targetPackages }
            val limits = active
                .filter { it.type == RuleType.DAILY_LIMIT && today in it.weekdays && it.dailyLimitMinutes != null }
                .map { rule ->
                    LimitProgress(
                        ruleId = rule.id,
                        name = rule.name,
                        limitMs = rule.dailyLimitMinutes!! * MILLIS_PER_MINUTE,
                        usedMs = PolicyEngine.usedTodayMs(rule, usageMs),
                    )
                }
            return TodaySummary(
                hasRules = true,
                totalMs = packages.sumOf { usageMs[it] ?: 0L },
                limits = limits,
            )
        }

        /**
         * Combines Fudoshin's own count with Android's usage records, taking the larger value
         * per app: either can miss time (the service off, or records cleared), neither adds time.
         */
        fun mergeUsage(a: Map<String, Long>, b: Map<String, Long>): Map<String, Long> {
            val merged = HashMap(a)
            for ((pkg, ms) in b) merged[pkg] = maxOf(merged[pkg] ?: 0L, ms)
            return merged
        }
    }
}
