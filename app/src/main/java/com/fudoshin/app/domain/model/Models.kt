package com.fudoshin.app.domain.model

import com.fudoshin.app.domain.time.Countdown
import com.fudoshin.app.domain.time.TickStamp
import java.time.DayOfWeek

enum class RuleType { DAILY_LIMIT, SCHEDULE, ALLOWED_WINDOW }

val ALL_WEEKDAYS: Set<DayOfWeek> = DayOfWeek.entries.toSet()

/** A time rule on one or more apps (spec §3.1–3.4). */
data class Rule(
    val id: Long = 0,
    val name: String,
    val type: RuleType,
    val targetPackages: Set<String>,
    /** DAILY_LIMIT only. Combined across all target apps. */
    val dailyLimitMinutes: Int? = null,
    /** SCHEDULE: block window. ALLOWED_WINDOW: allowed window. Minutes after midnight. */
    val startMinuteOfDay: Int? = null,
    val endMinuteOfDay: Int? = null,
    /** Days the rule applies on. A window that crosses midnight starts on one of these days. */
    val weekdays: Set<DayOfWeek> = ALL_WEEKDAYS,
    val enabled: Boolean = true,
    /** Set while the rule is locked. */
    val lock: Countdown? = null,
    val createdAt: Long = 0,
) {
    val isLocked: Boolean get() = lock?.isRunning == true
}

enum class ColdTurkeyMode { SELECTED, ALLOWLIST }

/** An unstoppable block (spec §3.5). Only one can exist. */
data class ColdTurkey(
    val mode: ColdTurkeyMode,
    /** SELECTED: the blocked apps. ALLOWLIST: the extra apps the user allowed. */
    val packages: Set<String>,
    val countdown: Countdown,
    val startedAt: Long,
) {
    val isActive: Boolean get() = countdown.isRunning

    /** With its countdown moved on to [now]. */
    fun advanced(now: TickStamp): ColdTurkey = copy(countdown = countdown.advance(now))
}

data class EmergencyExitLog(
    val id: Long = 0,
    val usedAtTrusted: Long,
    /** "YYYY-MM" in local time when it was used. */
    val monthKey: String,
)

/** Whether Android's Private DNS is set to the filter hostname (spec §7.4). */
enum class FilterStatus { ON, OFF, WRONG_HOST, NO_NETWORK }
