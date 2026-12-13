package com.unhooked.app.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** Small app-wide settings (spec §8). Rules, usage and exits live in Room. */
data class AppSettings(
    val onboardingDone: Boolean = false,
    val adultFilterEnabled: Boolean = false,
    /** Trusted time when the 24h filter turn-off countdown ends, or null if no countdown is running. */
    val adultFilterDisableAt: Long? = null,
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
            adultFilterEnabled = prefs[Keys.ADULT_FILTER_ENABLED] ?: false,
            adultFilterDisableAt = prefs[Keys.ADULT_FILTER_DISABLE_AT],
            exitPauseUntilTrusted = prefs[Keys.EXIT_PAUSE_UNTIL_TRUSTED],
            lastTrustedSave = prefs[Keys.LAST_TRUSTED_SAVE],
        )
    }

    suspend fun setOnboardingDone(done: Boolean) {
        dataStore.edit { it[Keys.ONBOARDING_DONE] = done }
    }

    suspend fun setAdultFilterEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.ADULT_FILTER_ENABLED] = enabled }
    }

    suspend fun setAdultFilterDisableAt(trustedMillis: Long?) {
        dataStore.edit { prefs ->
            if (trustedMillis == null) prefs.remove(Keys.ADULT_FILTER_DISABLE_AT)
            else prefs[Keys.ADULT_FILTER_DISABLE_AT] = trustedMillis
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

    private object Keys {
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        val ADULT_FILTER_ENABLED = booleanPreferencesKey("adult_filter_enabled")
        val ADULT_FILTER_DISABLE_AT = longPreferencesKey("adult_filter_disable_at")
        val EXIT_PAUSE_UNTIL_TRUSTED = longPreferencesKey("exit_pause_until_trusted")
        val LAST_TRUSTED_SAVE = longPreferencesKey("last_trusted_save")
    }
}
