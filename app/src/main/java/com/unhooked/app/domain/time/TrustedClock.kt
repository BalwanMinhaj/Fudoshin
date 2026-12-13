package com.unhooked.app.domain.time

/** Raw time readings from the platform. Abstracted so the clock logic can be unit-tested. */
interface TimeSource {
    /** Milliseconds since boot, including deep sleep. Monotonic; unaffected by clock changes. */
    fun elapsedRealtime(): Long

    /** The device wall clock (epoch millis). The user can change this. */
    fun wallClockMillis(): Long

    /** Network-synced time (epoch millis), or null when unavailable (no sync yet, or API < 33). */
    fun networkTimeMillis(): Long?

    /** Number of boots so far, or -1 if unknown. Lets countdowns tell a reboot from a process restart. */
    fun bootCount(): Int
}

/**
 * Time that resists clock changes (spec §7.6).
 *
 * `now() = elapsedRealtime + base`. The base comes from network time when available and is
 * refreshed every 30 minutes. Because elapsedRealtime is monotonic, a network-backed base stays
 * correct between refreshes even if the user changes the wall clock. Without network time, the
 * wall clock is used as a fallback (re-read about once a minute while network time is retried).
 */
class TrustedClock(private val source: TimeSource) {

    private val lock = Any()
    private var base = 0L
    private var hasBase = false
    private var networkBacked = false
    private var lastAttemptElapsed = 0L

    /** Trusted epoch millis. */
    fun now(): Long = synchronized(lock) { nowAt(source.elapsedRealtime()) }

    /** A consistent reading of trusted time, elapsed time and boot count, for countdowns. */
    fun stamp(): TickStamp = synchronized(lock) {
        val elapsed = source.elapsedRealtime()
        TickStamp(trusted = nowAt(elapsed), elapsed = elapsed, bootCount = source.bootCount())
    }

    /** True when the current base came from network time. */
    val isNetworkBacked: Boolean get() = synchronized(lock) { networkBacked }

    private fun nowAt(elapsed: Long): Long {
        val interval = if (networkBacked) REFRESH_INTERVAL_MS else RETRY_INTERVAL_MS
        if (!hasBase || elapsed - lastAttemptElapsed >= interval) refresh(elapsed)
        return elapsed + base
    }

    private fun refresh(elapsed: Long) {
        lastAttemptElapsed = elapsed
        val network = source.networkTimeMillis()
        when {
            network != null -> {
                base = network - elapsed
                networkBacked = true
            }
            // Keep a network-backed base when a refresh fails: it is still accurate.
            networkBacked -> Unit
            else -> base = source.wallClockMillis() - elapsed
        }
        hasBase = true
    }

    companion object {
        const val REFRESH_INTERVAL_MS = 30 * 60 * 1000L
        const val RETRY_INTERVAL_MS = 60 * 1000L
    }
}
