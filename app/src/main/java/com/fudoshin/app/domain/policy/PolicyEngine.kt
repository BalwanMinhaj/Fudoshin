package com.fudoshin.app.domain.policy

import com.fudoshin.app.domain.model.ColdTurkey
import com.fudoshin.app.domain.model.ColdTurkeyMode
import com.fudoshin.app.domain.model.FilterStatus
import com.fudoshin.app.domain.model.Rule
import com.fudoshin.app.domain.model.RuleType
import com.fudoshin.app.domain.rules.WeeklyMask
import com.fudoshin.app.domain.shorts.ShortsTarget
import com.fudoshin.app.domain.time.MILLIS_PER_MINUTE
import com.fudoshin.app.domain.time.atZone
import com.fudoshin.app.domain.time.minuteOfWeek
import com.fudoshin.app.domain.time.nextMidnightMillis
import com.fudoshin.app.domain.time.startOfMinute
import java.time.ZoneId

/** Packages the platform layer resolves for the engine. */
data class SystemPackages(
    /** Fudoshin itself. Never blocked. */
    val self: String,
    /** System UI, the default launcher, the current keyboard, the dialer, emergency and in-call UI. */
    val neverBlock: Set<String>,
    /** Extra apps always allowed in "everything except" cold turkey, e.g. the default SMS app. */
    val allowlistExtras: Set<String>,
    /** Apps with a launcher icon. Only these are blocked by "everything except" mode. */
    val launchable: Set<String>,
    /** Installed browsers, blocked while the adult filter is expected but off. */
    val browsers: Set<String>,
)

/** Everything the engine needs to decide, read at one moment. */
data class PolicyInput(
    val rules: List<Rule>,
    /** Foreground time today per package, in ms. */
    val usageTodayMs: Map<String, Long>,
    /** Must be advanced to now. */
    val coldTurkey: ColdTurkey?,
    /** Trusted time when the current emergency-exit pause ends, or null. */
    val exitPauseUntilTrusted: Long?,
    val filterStatus: FilterStatus,
    val protection: ProtectionState,
    val system: SystemPackages,
)

sealed interface BlockReason {
    data class ColdTurkeyActive(val remainingMs: Long) : BlockReason
    data class DailyLimitReached(val ruleId: Long, val ruleName: String, val untilTrusted: Long) : BlockReason
    data class Scheduled(val ruleId: Long, val ruleName: String, val untilTrusted: Long?) : BlockReason
    data class OutsideAllowedWindow(val ruleId: Long, val ruleName: String, val untilTrusted: Long?) : BlockReason
    data object AdultFilterOff : BlockReason
}

sealed interface Decision {
    data object Allow : Decision

    /** @property exitAllowed the block comes only from time rules, so an emergency exit can lift it. */
    data class Block(val reason: BlockReason, val exitAllowed: Boolean) : Decision
}

/** Pure decision logic (spec §7.1): state + trusted time + foreground app → allow or block. */
object PolicyEngine {

    private val FILTER_BROKEN = setOf(FilterStatus.OFF, FilterStatus.WRONG_HOST)

    fun decide(input: PolicyInput, foregroundPackage: String, nowTrusted: Long, zone: ZoneId): Decision {
        val system = input.system
        if (foregroundPackage == system.self || foregroundPackage in system.neverBlock) return Decision.Allow

        // 1. Cold turkey: emergency exits never lift it.
        val coldTurkey = input.coldTurkey?.takeIf { it.isActive }
        if (coldTurkey != null && blockedByColdTurkey(coldTurkey, foregroundPackage, system)) {
            return Decision.Block(BlockReason.ColdTurkeyActive(coldTurkey.countdown.remainingMs), exitAllowed = false)
        }

        // 2. Adult filter expected but off: block browsers until it's fixed (spec §7.3).
        if (input.protection.filterExpected &&
            input.filterStatus in FILTER_BROKEN &&
            foregroundPackage in system.browsers
        ) {
            return Decision.Block(BlockReason.AdultFilterOff, exitAllowed = false)
        }

        // 3. Time rules, unless an emergency exit pause is running.
        val paused = input.exitPauseUntilTrusted?.let { nowTrusted < it } == true
        if (paused) return Decision.Allow

        val reason = strongestRuleBlock(input, foregroundPackage, nowTrusted, zone) ?: return Decision.Allow
        return Decision.Block(reason, exitAllowed = true)
    }

    private fun blockedByColdTurkey(coldTurkey: ColdTurkey, pkg: String, system: SystemPackages): Boolean =
        when (coldTurkey.mode) {
            ColdTurkeyMode.SELECTED -> pkg in coldTurkey.packages
            // Shorts are blocked unless allowed too, so allowing YouTube can leave Shorts out.
            ColdTurkeyMode.ALLOWLIST -> if (pkg == ShortsTarget.ID) {
                pkg !in coldTurkey.packages
            } else {
                pkg in system.launchable && pkg !in coldTurkey.packages && pkg !in system.allowlistExtras
            }
        }

    /** The time-rule block lasting longest, or null if no rule blocks [pkg] now. */
    private fun strongestRuleBlock(input: PolicyInput, pkg: String, nowTrusted: Long, zone: ZoneId): BlockReason? {
        val local = nowTrusted.atZone(zone)
        val minuteOfWeek = local.minuteOfWeek()
        val minuteStart = nowTrusted.startOfMinute()

        var best: BlockReason? = null
        var bestUntil = Long.MIN_VALUE
        fun consider(reason: BlockReason, until: Long?) {
            val effective = until ?: Long.MAX_VALUE
            if (effective > bestUntil) {
                best = reason
                bestUntil = effective
            }
        }

        for (rule in input.rules) {
            if (!rule.enabled || pkg !in rule.targetPackages) continue
            when (rule.type) {
                RuleType.DAILY_LIMIT -> {
                    if (local.dayOfWeek !in rule.weekdays) continue
                    val limitMs = (rule.dailyLimitMinutes ?: continue) * MILLIS_PER_MINUTE
                    if (usedTodayMs(rule, input.usageTodayMs) >= limitMs) {
                        val until = local.toLocalDate().nextMidnightMillis(zone)
                        consider(BlockReason.DailyLimitReached(rule.id, rule.name, until), until)
                    }
                }
                RuleType.SCHEDULE, RuleType.ALLOWED_WINDOW -> {
                    val mask = WeeklyMask.of(rule) ?: continue
                    if (minuteOfWeek !in mask) continue
                    val until = mask.minutesUntilClear(minuteOfWeek)?.let { minuteStart + it * MILLIS_PER_MINUTE }
                    val reason = if (rule.type == RuleType.SCHEDULE) {
                        BlockReason.Scheduled(rule.id, rule.name, until)
                    } else {
                        BlockReason.OutsideAllowedWindow(rule.id, rule.name, until)
                    }
                    consider(reason, until)
                }
            }
        }
        return best
    }

    /** Foreground time today across all of a rule's apps. */
    fun usedTodayMs(rule: Rule, usageTodayMs: Map<String, Long>): Long =
        rule.targetPackages.sumOf { usageTodayMs[it] ?: 0L }
}
