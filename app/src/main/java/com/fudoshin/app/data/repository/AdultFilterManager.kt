package com.fudoshin.app.data.repository

import com.fudoshin.app.data.settings.AppSettings
import com.fudoshin.app.data.settings.SettingsRepository
import com.fudoshin.app.domain.filter.FilterGuard
import com.fudoshin.app.domain.model.ColdTurkey
import com.fudoshin.app.domain.model.Rule
import com.fudoshin.app.domain.rules.RuleEdits.advanced
import com.fudoshin.app.domain.time.Countdown
import com.fudoshin.app.domain.time.TrustedClock
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/** Turning the adult filter off: a 24-hour delay that can be cancelled (spec §3.6, D1). */
@Singleton
class AdultFilterManager @Inject constructor(
    private val settings: SettingsRepository,
    private val coldTurkey: ColdTurkeyManager,
    private val rules: RuleRepository,
    private val clock: TrustedClock,
) {
    private val mutex = Mutex()

    /** Updated each minute so the time left moves on. */
    val guard: Flow<FilterGuard> = combine(settings.settings, coldTurkey.coldTurkey, rules.rules, everyMinute()) { s, ct, r, _ ->
        guardOf(s, ct, r)
    }

    /** Starts the 24-hour countdown. Refused (false) while a cold turkey or locked rule runs. */
    suspend fun startTurnOff(): Boolean = mutex.withLock {
        val now = guardOf(settings.current(), coldTurkey.coldTurkey.first(), rules.getAll())
        if (now != FilterGuard.On(canTurnOff = true)) return@withLock false
        settings.setFilterTurnOff(Countdown.start(FilterGuard.TURN_OFF_DELAY_MS, clock.stamp()))
        true
    }

    /** Keeps the filter on: stops the countdown. */
    suspend fun cancelTurnOff() = mutex.withLock { settings.setFilterTurnOff(null) }

    private fun guardOf(s: AppSettings, ct: ColdTurkey?, r: List<Rule>): FilterGuard {
        val stamp = clock.stamp()
        val strict = ct?.countdown?.advance(stamp)?.isRunning == true || r.any { it.advanced(stamp).isLocked }
        return FilterGuard.of(s.adultFilterEnabled, s.filterTurnOff?.advance(stamp), strict)
    }

    private fun everyMinute() = flow {
        while (true) {
            emit(Unit)
            delay(60_000)
        }
    }
}
