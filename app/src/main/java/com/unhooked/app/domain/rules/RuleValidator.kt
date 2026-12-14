package com.unhooked.app.domain.rules

import com.unhooked.app.domain.model.Rule
import com.unhooked.app.domain.model.RuleType
import com.unhooked.app.domain.time.MINUTES_PER_DAY

/** Why a rule or an edit was refused. The UI maps each to a short, calm message. */
enum class RuleProblem {
    NO_APPS,
    NO_WEEKDAYS,
    MISSING_LIMIT,
    LIMIT_OUT_OF_RANGE,
    MISSING_TIMES,
    TIME_OUT_OF_RANGE,
    START_EQUALS_END,

    // Locked rules (spec §3.1, docs/DECISIONS.md D2)
    LOCKED_CANNOT_DELETE,
    LOCKED_CANNOT_PAUSE,
    LOCKED_TYPE_CHANGED,
    LOCKED_APPS_REMOVED,
    LOCKED_LIMIT_RAISED,
    LOCKED_DAYS_REMOVED,
    LOCKED_TIME_LOOSENED,
    LOCKED_LOCK_SHORTENED,

    /** A new lock needs the adult filter on (spec §7.4). */
    FILTER_OFF,
}

sealed interface RuleCheck {
    data object Ok : RuleCheck
    data class Rejected(val problem: RuleProblem) : RuleCheck
}

object RuleValidator {

    const val MAX_DAILY_LIMIT_MINUTES = MINUTES_PER_DAY

    /** Checks that a rule is complete and makes sense on its own. */
    fun validate(rule: Rule): RuleCheck {
        if (rule.targetPackages.isEmpty()) return reject(RuleProblem.NO_APPS)
        if (rule.weekdays.isEmpty()) return reject(RuleProblem.NO_WEEKDAYS)
        if (rule.isLocked && !rule.enabled) return reject(RuleProblem.LOCKED_CANNOT_PAUSE)
        when (rule.type) {
            RuleType.DAILY_LIMIT -> {
                val limit = rule.dailyLimitMinutes ?: return reject(RuleProblem.MISSING_LIMIT)
                if (limit !in 1..MAX_DAILY_LIMIT_MINUTES) return reject(RuleProblem.LIMIT_OUT_OF_RANGE)
            }
            RuleType.SCHEDULE, RuleType.ALLOWED_WINDOW -> {
                val start = rule.startMinuteOfDay ?: return reject(RuleProblem.MISSING_TIMES)
                val end = rule.endMinuteOfDay ?: return reject(RuleProblem.MISSING_TIMES)
                val valid = 0 until MINUTES_PER_DAY
                if (start !in valid || end !in valid) return reject(RuleProblem.TIME_OUT_OF_RANGE)
                if (start == end) return reject(RuleProblem.START_EQUALS_END)
            }
        }
        return RuleCheck.Ok
    }

    /**
     * Checks an edit. Unlocked rules may change freely. A locked rule may only get stricter:
     * the new rule must block at least everything the old one blocked, and the lock can only
     * get longer. Both rules' locks must be advanced to the same moment before calling this.
     */
    fun validateEdit(old: Rule, new: Rule): RuleCheck {
        val basic = validate(new)
        if (basic != RuleCheck.Ok) return basic
        if (!old.isLocked) return RuleCheck.Ok

        if (new.type != old.type) return reject(RuleProblem.LOCKED_TYPE_CHANGED)
        if (!new.enabled) return reject(RuleProblem.LOCKED_CANNOT_PAUSE)
        if (!new.targetPackages.containsAll(old.targetPackages)) return reject(RuleProblem.LOCKED_APPS_REMOVED)

        when (old.type) {
            RuleType.DAILY_LIMIT -> {
                if (new.dailyLimitMinutes!! > old.dailyLimitMinutes!!) return reject(RuleProblem.LOCKED_LIMIT_RAISED)
                if (!new.weekdays.containsAll(old.weekdays)) return reject(RuleProblem.LOCKED_DAYS_REMOVED)
            }
            RuleType.SCHEDULE, RuleType.ALLOWED_WINDOW -> {
                val oldMask = WeeklyMask.of(old) ?: return RuleCheck.Ok
                val newMask = WeeklyMask.of(new)!!
                if (!newMask.containsAll(oldMask)) return reject(RuleProblem.LOCKED_TIME_LOOSENED)
            }
        }

        val oldRemaining = old.lock!!.remainingMs
        val newRemaining = new.lock?.remainingMs ?: 0
        if (newRemaining < oldRemaining) return reject(RuleProblem.LOCKED_LOCK_SHORTENED)

        return RuleCheck.Ok
    }

    fun canDelete(rule: Rule): RuleCheck =
        if (rule.isLocked) reject(RuleProblem.LOCKED_CANNOT_DELETE) else RuleCheck.Ok

    private fun reject(problem: RuleProblem) = RuleCheck.Rejected(problem)
}
