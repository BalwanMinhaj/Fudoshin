package com.unhooked.app.data.repository

import com.unhooked.app.domain.filter.FilterGuard
import com.unhooked.app.domain.model.Rule
import com.unhooked.app.service.DnsFilterMonitor
import com.unhooked.app.domain.rules.EditOutcome
import com.unhooked.app.domain.rules.RuleCheck
import com.unhooked.app.domain.rules.RuleEdits
import com.unhooked.app.domain.rules.RuleEdits.advanced
import com.unhooked.app.domain.rules.RuleProblem
import com.unhooked.app.domain.time.TrustedClock
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The only way the UI changes rules. Each change is checked against the rule as stored right
 * now (not the copy the screen loaded), with trusted time, under one lock.
 */
@Singleton
class RuleManager @Inject constructor(
    private val repository: RuleRepository,
    private val clock: TrustedClock,
    private val filter: DnsFilterMonitor,
) {
    private val mutex = Mutex()

    /** Saves a new rule ([ruleId] 0) or an edit. Returns the saved id, or why it was refused. */
    suspend fun save(ruleId: Long, edited: Rule, addLockMs: Long): SaveResult = mutex.withLock {
        val stored = if (ruleId != 0L) repository.get(ruleId) else null
        // Starting a lock needs the adult filter on; extending a running one doesn't (spec §7.4).
        val startsLock = addLockMs > 0 && stored?.advanced(clock.stamp())?.isLocked != true
        if (startsLock && !FilterGuard.allowsStartingProtection(filter.status.value)) {
            return SaveResult.Rejected(RuleProblem.FILTER_OFF)
        }
        when (val outcome = RuleEdits.save(stored, edited, addLockMs, clock.stamp())) {
            is EditOutcome.Rejected -> SaveResult.Rejected(outcome.problem)
            is EditOutcome.Ok -> {
                val rule = outcome.rule
                val id = if (stored == null) repository.insert(rule) else rule.id.also { repository.update(rule) }
                SaveResult.Saved(id)
            }
        }
    }

    suspend fun setEnabled(ruleId: Long, enabled: Boolean): RuleCheck = mutex.withLock {
        val stored = repository.get(ruleId) ?: return RuleCheck.Ok
        when (val outcome = RuleEdits.setEnabled(stored, enabled, clock.stamp())) {
            is EditOutcome.Rejected -> RuleCheck.Rejected(outcome.problem)
            is EditOutcome.Ok -> {
                repository.update(outcome.rule)
                RuleCheck.Ok
            }
        }
    }

    suspend fun delete(ruleId: Long): RuleCheck = mutex.withLock {
        val stored = repository.get(ruleId) ?: return RuleCheck.Ok
        val check = RuleEdits.delete(stored, clock.stamp())
        if (check == RuleCheck.Ok) repository.delete(ruleId)
        check
    }

    /**
     * Saves every lock counted down to now and drops the ones that ended (spec §7.6). Called
     * regularly while the phone is on, so a reboot or clock change loses as little as possible.
     */
    suspend fun advanceLocks() = mutex.withLock {
        val stamp = clock.stamp()
        val locked = repository.getAll().filter { it.lock != null }
        if (locked.isNotEmpty()) repository.updateAll(locked.map { it.advanced(stamp) })
    }

    sealed interface SaveResult {
        data class Saved(val id: Long) : SaveResult
        data class Rejected(val problem: RuleProblem) : SaveResult
    }
}
