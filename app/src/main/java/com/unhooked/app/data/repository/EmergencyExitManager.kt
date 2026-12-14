package com.unhooked.app.data.repository

import com.unhooked.app.data.settings.SettingsRepository
import com.unhooked.app.domain.exits.EmergencyExits
import com.unhooked.app.domain.time.TrustedClock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/** Exits left and the current pause, for the screens. */
data class ExitState(
    val left: Int,
    /** Trusted time the running pause ends, or null if none is running. */
    val pauseUntilTrusted: Long?,
)

/**
 * Using an emergency exit (spec §3.7): records it with trusted time and pauses time rules for
 * 15 minutes. Cold turkey and the adult filter aren't affected; the policy engine checks those
 * before the pause.
 */
@Singleton
class EmergencyExitManager @Inject constructor(
    private val repository: EmergencyExitRepository,
    private val settings: SettingsRepository,
    private val clock: TrustedClock,
) {
    private val mutex = Mutex()

    /**
     * The pause just started, readable at once. The stored copy reaches the blocking service
     * a moment later; without this the app could be blocked again in between.
     */
    @Volatile
    var latestPauseUntilTrusted: Long? = null
        private set

    /** Re-read when logs or the pause change; callers tick it for the pause running out. */
    val state: Flow<ExitState> = combine(repository.logs, settings.settings) { logs, s ->
        val now = clock.now()
        ExitState(
            left = EmergencyExits.exitsLeft(logs, now, ZoneId.systemDefault()),
            pauseUntilTrusted = s.exitPauseUntilTrusted?.takeIf { it > now },
        )
    }

    /** Uses one. Returns the pause end (trusted time), or null if none are left this month. */
    suspend fun use(): Long? = mutex.withLock {
        val now = clock.now()
        when (val result = EmergencyExits.use(repository.getAll(), now, ZoneId.systemDefault())) {
            EmergencyExits.UseResult.NoneLeft -> null
            is EmergencyExits.UseResult.Used -> {
                latestPauseUntilTrusted = result.pauseUntilTrusted
                repository.add(result.log)
                settings.setExitPauseUntil(result.pauseUntilTrusted)
                result.pauseUntilTrusted
            }
        }
    }
}
