package com.unhooked.app.data.repository

import com.unhooked.app.domain.coldturkey.ColdTurkeyEdits
import com.unhooked.app.domain.coldturkey.ColdTurkeyOutcome
import com.unhooked.app.domain.coldturkey.ColdTurkeyProblem
import com.unhooked.app.domain.filter.FilterGuard
import com.unhooked.app.domain.model.ColdTurkey
import com.unhooked.app.domain.model.ColdTurkeyMode
import com.unhooked.app.domain.time.TrustedClock
import com.unhooked.app.service.DnsFilterMonitor
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The only way the cold turkey changes (spec §3.5): count it down, start one, extend it.
 * It can't be stopped or shortened, so there is no call for that.
 */
@Singleton
class ColdTurkeyManager @Inject constructor(
    private val repository: ColdTurkeyRepository,
    private val clock: TrustedClock,
    private val filter: DnsFilterMonitor,
) {
    private val mutex = Mutex()

    val coldTurkey: Flow<ColdTurkey?> = repository.coldTurkey

    /**
     * Saves the countdown advanced to now (spec §7.6). Returns true if a cold turkey was running
     * and has just finished; it's then removed.
     */
    suspend fun advance(): Boolean = mutex.withLock {
        val current = repository.get() ?: return@withLock false
        val advanced = current.copy(countdown = current.countdown.advance(clock.stamp()))
        repository.save(advanced)
        if (advanced.isActive) return@withLock false
        repository.clearFinished()
        true
    }

    /** Starts one (spec §3.5). Checked against what's stored now, under the lock. */
    suspend fun start(mode: ColdTurkeyMode, packages: Set<String>, durationMs: Long): ColdTurkeyOutcome = mutex.withLock {
        if (!FilterGuard.allowsStartingProtection(filter.status.value)) {
            return@withLock ColdTurkeyOutcome.Rejected(ColdTurkeyProblem.FILTER_OFF)
        }
        val stamp = clock.stamp()
        val current = repository.get()?.let { it.copy(countdown = it.countdown.advance(stamp)) }
        val outcome = ColdTurkeyEdits.start(current, mode, packages, durationMs, stamp)
        if (outcome is ColdTurkeyOutcome.Ok) repository.save(outcome.coldTurkey)
        outcome
    }

    /** Adds time and apps to the running one. */
    suspend fun extend(packages: Set<String>, addMs: Long): ColdTurkeyOutcome = mutex.withLock {
        val stamp = clock.stamp()
        val current = repository.get()?.let { it.copy(countdown = it.countdown.advance(stamp)) }
        val outcome = ColdTurkeyEdits.extend(current, packages, addMs)
        if (outcome is ColdTurkeyOutcome.Ok) repository.save(outcome.coldTurkey)
        outcome
    }

    /** The running cold turkey, counted down to now, or null. */
    suspend fun current(): ColdTurkey? = mutex.withLock {
        repository.get()
            ?.let { it.copy(countdown = it.countdown.advance(clock.stamp())) }
            ?.takeIf { it.isActive }
    }
}
