package com.unhooked.app.data.repository

import com.unhooked.app.domain.model.ColdTurkey
import com.unhooked.app.domain.time.TrustedClock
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

    /** The running cold turkey, counted down to now, or null. */
    suspend fun current(): ColdTurkey? = mutex.withLock {
        repository.get()
            ?.let { it.copy(countdown = it.countdown.advance(clock.stamp())) }
            ?.takeIf { it.isActive }
    }
}
