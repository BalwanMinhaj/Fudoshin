package com.unhooked.app.domain.usage

import java.time.LocalDate

/**
 * Counts today's foreground time per app from the accessibility service's ticks
 * (spec §7.1 UsageTracker). Pure: the caller passes the date and elapsedRealtime.
 *
 * Time between two calls goes to the app that was in front during it. One step never counts
 * more than [maxStepMs], so a gap (the service paused, the phone asleep) isn't counted as use.
 * Counted time also collects in a pending map until it's saved.
 */
class UsageCounter(private val maxStepMs: Long = DEFAULT_MAX_STEP_MS) {

    var date: LocalDate? = null
        private set

    private val totals = HashMap<String, Long>()
    private val pending = HashMap<String, Long>()
    private var current: String? = null
    private var lastElapsed: Long? = null

    /**
     * Starts counting [date] from its saved totals. Take the pending time of the previous day
     * first: it's dropped here.
     */
    fun startDay(date: LocalDate, saved: Map<String, Long>) {
        this.date = date
        totals.clear()
        totals.putAll(saved)
        pending.clear()
    }

    /**
     * Moves time on to [elapsed]. The app in front until now gets the time since the last call,
     * then [foreground] is the app in front from now on (null: nothing to count, e.g. the screen
     * is off or the app isn't tracked).
     */
    fun advance(elapsed: Long, foreground: String?) {
        val previous = current
        val last = lastElapsed
        if (previous != null && last != null && elapsed > last) {
            val step = (elapsed - last).coerceAtMost(maxStepMs)
            totals[previous] = (totals[previous] ?: 0L) + step
            pending[previous] = (pending[previous] ?: 0L) + step
        }
        current = foreground
        lastElapsed = elapsed
    }

    fun totals(): Map<String, Long> = HashMap(totals)

    /** Counted time not saved yet. Clears it: the caller saves it. */
    fun takePending(): Map<String, Long> {
        val out = HashMap(pending)
        pending.clear()
        return out
    }

    companion object {
        const val DEFAULT_MAX_STEP_MS = 5_000L
    }
}
