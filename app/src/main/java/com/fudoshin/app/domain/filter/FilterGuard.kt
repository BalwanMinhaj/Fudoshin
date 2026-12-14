package com.fudoshin.app.domain.filter

import com.fudoshin.app.domain.model.FilterStatus
import com.fudoshin.app.domain.time.Countdown

/** The adult filter as Fudoshin guards it (spec §3.6, docs/DECISIONS.md D1). */
sealed interface FilterGuard {
    /** Not turned on in Fudoshin. Private DNS may still be set in Android. */
    data object NotEnabled : FilterGuard

    /** On and guarded. It can't be turned off while a cold turkey or locked rule runs. */
    data class On(val canTurnOff: Boolean) : FilterGuard

    /** The 24-hour turn-off delay is running. It can be cancelled. */
    data class TurningOff(val remainingMs: Long) : FilterGuard

    /** The 24 hours are up, but a cold turkey or locked rule keeps it guarded until it ends. */
    data object WaitingForProtection : FilterGuard

    companion object {
        const val TURN_OFF_DELAY_MS = 24L * 60 * 60 * 1000

        /**
         * @param turnOff the turn-off countdown advanced to now, or null.
         * @param strictActive a cold turkey or locked rule is running.
         */
        fun of(enabled: Boolean, turnOff: Countdown?, strictActive: Boolean): FilterGuard = when {
            !enabled -> NotEnabled
            turnOff == null -> On(canTurnOff = !strictActive)
            turnOff.isRunning -> TurningOff(turnOff.remainingMs)
            strictActive -> WaitingForProtection
            // Finished: released on the next countdown save. Show it as almost done.
            else -> TurningOff(0)
        }

        /**
         * A cold turkey or a new lock can start only while the filter works (spec §7.4).
         * Without a network it can't be checked, so that doesn't stop anyone.
         */
        fun allowsStartingProtection(status: FilterStatus): Boolean =
            status == FilterStatus.ON || status == FilterStatus.NO_NETWORK
    }
}
