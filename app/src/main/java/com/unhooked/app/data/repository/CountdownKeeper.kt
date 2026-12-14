package com.unhooked.app.data.repository

import com.unhooked.app.data.settings.SettingsRepository
import com.unhooked.app.domain.time.TrustedClock
import com.unhooked.app.service.notify.Notifier
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Counts down and saves every countdown: rule locks, the cold turkey and the adult filter's 24h
 * turn-off delay (spec §7.6). Runs every minute from the accessibility service and once after
 * a reboot or app update.
 */
@Singleton
class CountdownKeeper @Inject constructor(
    private val rules: RuleManager,
    private val ruleRepository: RuleRepository,
    private val coldTurkey: ColdTurkeyManager,
    private val settings: SettingsRepository,
    private val clock: TrustedClock,
    private val notifier: Notifier,
) {
    suspend fun advanceAll() {
        rules.advanceLocks()
        if (coldTurkey.advance()) notifier.coldTurkeyFinished()

        val turnOff = settings.advanceFilterTurnOff(clock.stamp())
        // The guard is released only once no cold turkey or locked rule is running (D1).
        if (turnOff != null && !turnOff.isRunning && !strictActive()) {
            settings.releaseFilter()
            notifier.filterReleased()
        }
        settings.setLastTrustedSave(clock.now())
    }

    private suspend fun strictActive(): Boolean =
        coldTurkey.current() != null || ruleRepository.getAll().any { it.isLocked }
}
