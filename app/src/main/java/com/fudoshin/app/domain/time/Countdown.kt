package com.fudoshin.app.domain.time

/** One reading of the clocks, saved with every countdown tick. */
data class TickStamp(
    /** Trusted epoch millis. */
    val trusted: Long,
    /** elapsedRealtime at the tick. */
    val elapsed: Long,
    /** Boot count at the tick, or -1 if unknown. */
    val bootCount: Int,
)

/**
 * A countdown that clock changes can't speed up (spec §7.6). Used for rule locks, cold turkey
 * and the adult filter's 24h turn-off delay.
 *
 * It stores the time remaining, not an end time. Each tick subtracts the time that really
 * passed: the elapsedRealtime difference when still in the same boot, or the trusted-time gap
 * (clamped to 0..60 days) after a reboot, so time the phone was off still counts.
 */
data class Countdown(
    val remainingMs: Long,
    val lastTick: TickStamp,
) {
    val isRunning: Boolean get() = remainingMs > 0

    fun advance(now: TickStamp): Countdown =
        copy(remainingMs = (remainingMs - timePassed(lastTick, now)).coerceAtLeast(0), lastTick = now)

    fun extendBy(ms: Long): Countdown = copy(remainingMs = remainingMs + ms.coerceAtLeast(0))

    /** Trusted end time, assuming this countdown was just advanced to [nowTrusted]. For display only. */
    fun endsAtTrusted(nowTrusted: Long): Long = nowTrusted + remainingMs

    companion object {
        const val MAX_OFF_GAP_MS = 60L * 24 * 60 * 60 * 1000

        fun start(durationMs: Long, now: TickStamp) = Countdown(durationMs.coerceAtLeast(0), now)

        fun timePassed(from: TickStamp, to: TickStamp): Long {
            val sameBoot = from.bootCount == to.bootCount && to.elapsed >= from.elapsed
            return if (sameBoot) {
                to.elapsed - from.elapsed
            } else {
                (to.trusted - from.trusted).coerceIn(0, MAX_OFF_GAP_MS)
            }
        }
    }
}
