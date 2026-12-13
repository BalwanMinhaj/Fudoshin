package com.unhooked.app.domain.usage

import com.unhooked.app.domain.model.Rule
import com.unhooked.app.domain.model.RuleType
import com.unhooked.app.domain.time.MILLIS_PER_MINUTE
import java.time.DayOfWeek

/** One daily-limit rule on the Today card. */
data class LimitProgress(
    val ruleId: Long,
    val name: String,
    val limitMs: Long,
    val usedMs: Long,
) {
    val leftMs: Long get() = (limitMs - usedMs).coerceAtLeast(0)
    val fraction: Float get() = if (limitMs <= 0) 1f else (usedMs.toFloat() / limitMs).coerceIn(0f, 1f)
}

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
                        usedMs = rule.targetPackages.sumOf { usageMs[it] ?: 0L },
                    )
                }
            return TodaySummary(
                hasRules = true,
                totalMs = packages.sumOf { usageMs[it] ?: 0L },
                limits = limits,
            )
        }

        /**
         * Combines Unhooked's own count with Android's usage records, taking the larger value
         * per app: either can miss time (the service off, or records cleared), neither adds time.
         */
        fun mergeUsage(a: Map<String, Long>, b: Map<String, Long>): Map<String, Long> {
            val merged = HashMap(a)
            for ((pkg, ms) in b) merged[pkg] = maxOf(merged[pkg] ?: 0L, ms)
            return merged
        }
    }
}
