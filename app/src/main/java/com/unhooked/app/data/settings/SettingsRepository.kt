package com.unhooked.app.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import com.unhooked.app.domain.time.Countdown
import com.unhooked.app.domain.time.TickStamp
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** Small app-wide settings (spec §8). Rules, usage and exits live in Room. */
data class AppSettings(
    val onboardingDone: Boolean = false,
    /** Last onboarding step reached, so setup can resume where it was left. */
    val onboardingStep: Int = 0,
    val adultFilterEnabled: Boolean = false,
    /**
     * The 24h adult-filter turn-off delay, or null if none is running. Stored as a countdown
     * rather than an end time so changing the clock can't skip it (docs/DECISIONS.md D4).
     */
    val filterTurnOff: Countdown? = null,
    /** Trusted time when the current emergency-exit pause ends, or null. */
    val exitPauseUntilTrusted: Long? = null,
    /** Last trusted time persisted, used to account for time the phone was off. */
    val lastTrustedSave: Long? = null,
)

@Singleton
class SettingsRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {
    val settings: Flow<AppSettings> = dataStore.data.map { prefs ->
        AppSettings(
            onboardingDone = prefs[Keys.ONBOARDING_DONE] ?: false,
            onboardingStep = prefs[Keys.ONBOARDING_STEP] ?: 0,
            adultFilterEnabled = prefs[Keys.ADULT_FILTER_ENABLED] ?: false,
            filterTurnOff = prefs.readFilterTurnOff(),
            exitPauseUntilTrusted = prefs[Keys.EXIT_PAUSE_UNTIL_TRUSTED],
            lastTrustedSave = prefs[Keys.LAST_TRUSTED_SAVE],
        )
    }

    suspend fun current(): AppSettings = settings.first()

    suspend fun setOnboardingDone(done: Boolean) {
        dataStore.edit { it[Keys.ONBOARDING_DONE] = done }
    }

    suspend fun setOnboardingStep(step: Int) {
        dataStore.edit { it[Keys.ONBOARDING_STEP] = step }
    }

    suspend fun setAdultFilterEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.ADULT_FILTER_ENABLED] = enabled }
    }

    /** Starts, advances (pass the advanced countdown) or cancels (pass null) the 24h turn-off delay. */
    suspend fun setFilterTurnOff(countdown: Countdown?) {
        dataStore.edit { prefs ->
            if (countdown == null) {
                prefs.remove(Keys.TURN_OFF_REMAINING)
                prefs.remove(Keys.TURN_OFF_TRUSTED)
                prefs.remove(Keys.TURN_OFF_ELAPSED)
                prefs.remove(Keys.TURN_OFF_BOOT)
            } else {
                prefs.writeFilterTurnOff(countdown)
            }
        }
    }

    /**
     * Saves the 24h turn-off delay counted down to [now], if one is running. Returns the
     * advanced countdown, or null if none is running.
     */
    suspend fun advanceFilterTurnOff(now: TickStamp): Countdown? {
        var result: Countdown? = null
        dataStore.edit { prefs ->
            val current = prefs.readFilterTurnOff() ?: return@edit
            val advanced = current.advance(now)
            prefs.writeFilterTurnOff(advanced)
            result = advanced
        }
        return result
    }

    /** The 24h delay has ended: the filter is off and no longer guarded (spec §3.6). */
    suspend fun releaseFilter() {
        dataStore.edit { prefs ->
            prefs[Keys.ADULT_FILTER_ENABLED] = false
            prefs.remove(Keys.TURN_OFF_REMAINING)
            prefs.remove(Keys.TURN_OFF_TRUSTED)
            prefs.remove(Keys.TURN_OFF_ELAPSED)
            prefs.remove(Keys.TURN_OFF_BOOT)
        }
    }

    suspend fun setExitPauseUntil(trustedMillis: Long?) {
        dataStore.edit { prefs ->
            if (trustedMillis == null) prefs.remove(Keys.EXIT_PAUSE_UNTIL_TRUSTED)
            else prefs[Keys.EXIT_PAUSE_UNTIL_TRUSTED] = trustedMillis
        }
    }

    suspend fun setLastTrustedSave(trustedMillis: Long) {
        dataStore.edit { it[Keys.LAST_TRUSTED_SAVE] = trustedMillis }
    }

    private fun Preferences.readFilterTurnOff(): Countdown? {
        val remaining = this[Keys.TURN_OFF_REMAINING] ?: return null
        return Countdown(
            remainingMs = remaining,
            lastTick = TickStamp(
                trusted = this[Keys.TURN_OFF_TRUSTED] ?: return null,
                elapsed = this[Keys.TURN_OFF_ELAPSED] ?: return null,
                bootCount = this[Keys.TURN_OFF_BOOT] ?: return null,
            ),
        )
    }

    private fun MutablePreferences.writeFilterTurnOff(countdown: Countdown) {
        this[Keys.TURN_OFF_REMAINING] = countdown.remainingMs
        this[Keys.TURN_OFF_TRUSTED] = countdown.lastTick.trusted
        this[Keys.TURN_OFF_ELAPSED] = countdown.lastTick.elapsed
        this[Keys.TURN_OFF_BOOT] = countdown.lastTick.bootCount
    }

    private object Keys {
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        val ONBOARDING_STEP = intPreferencesKey("onboarding_step")
        val ADULT_FILTER_ENABLED = booleanPreferencesKey("adult_filter_enabled")
        val TURN_OFF_REMAINING = longPreferencesKey("filter_turn_off_remaining_ms")
        val TURN_OFF_TRUSTED = longPreferencesKey("filter_turn_off_last_trusted")
        val TURN_OFF_ELAPSED = longPreferencesKey("filter_turn_off_last_elapsed")
        val TURN_OFF_BOOT = intPreferencesKey("filter_turn_off_last_boot")
        val EXIT_PAUSE_UNTIL_TRUSTED = longPreferencesKey("exit_pause_until_trusted")
        val LAST_TRUSTED_SAVE = longPreferencesKey("last_trusted_save")
    }
}
