package com.fudoshin.app.domain.rules

import com.fudoshin.app.domain.model.Rule
import com.fudoshin.app.domain.time.Countdown
import com.fudoshin.app.domain.time.TickStamp

sealed interface EditOutcome {
    /** The rule to store, with its lock advanced to now. */
    data class Ok(val rule: Rule) : EditOutcome
    data class Rejected(val problem: RuleProblem) : EditOutcome
}

/**
 * Turns a user's change into the rule to store, or refuses it (spec §3.1). Every save, pause
 * and delete goes through here, against the rule as currently stored, so the UI can't be used
 * to loosen a locked rule.
 */
object RuleEdits {

    const val MAX_LOCK_DAYS = 30
    const val DAY_MS = 24L * 60 * 60 * 1000

    /**
     * @param stored the rule as saved now, or null for a new rule.
     * @param edited the user's version. Its id, createdAt and lock are ignored.
     * @param addLockMs time to lock a new or unlocked rule for, or to add to a running lock.
     */
    fun save(stored: Rule?, edited: Rule, addLockMs: Long, now: TickStamp): EditOutcome {
        val current = stored?.advanced(now)
        val runningLock = current?.lock?.takeIf { it.isRunning }
        val extra = addLockMs.coerceIn(0, MAX_LOCK_DAYS * DAY_MS)
        val lock = when {
            runningLock != null -> runningLock.extendBy(extra)
            extra > 0 -> Countdown.start(extra, now)
            else -> null
        }
        val candidate = edited.copy(
            id = current?.id ?: 0,
            createdAt = current?.createdAt ?: now.trusted,
            lock = lock,
        )
        val check = if (current == null) RuleValidator.validate(candidate) else RuleValidator.validateEdit(current, candidate)
        return check.toOutcome(candidate)
    }

    fun setEnabled(stored: Rule, enabled: Boolean, now: TickStamp): EditOutcome {
        val current = stored.advanced(now)
        return RuleValidator.validateEdit(current, current.copy(enabled = enabled)).toOutcome(current.copy(enabled = enabled))
    }

    fun delete(stored: Rule, now: TickStamp): RuleCheck = RuleValidator.canDelete(stored.advanced(now))

    /** The rule with its lock counted down to [now]. An ended lock is dropped. */
    fun Rule.advanced(now: TickStamp): Rule {
        val advancedLock = lock?.advance(now)?.takeIf { it.isRunning }
        return copy(lock = advancedLock)
    }

    private fun RuleCheck.toOutcome(rule: Rule): EditOutcome = when (this) {
        RuleCheck.Ok -> EditOutcome.Ok(rule)
        is RuleCheck.Rejected -> EditOutcome.Rejected(problem)
    }
}
