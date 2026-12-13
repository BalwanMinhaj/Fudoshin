package com.unhooked.app.domain.policy

import com.unhooked.app.domain.model.ColdTurkey
import com.unhooked.app.domain.model.Rule
import com.unhooked.app.domain.time.Countdown

/**
 * Which protection is on (spec §3.8, refined by docs/DECISIONS.md D1).
 *
 * @property strictActive a cold turkey or locked rule is running. Guards everything, including
 *   date & time, and the adult filter can't be turned off.
 * @property filterGuardActive the adult filter is on and its 24h turn-off delay hasn't finished.
 *   Guards Unhooked's own pages, Private DNS, browser secure DNS and Developer options.
 */
data class ProtectionState(
    val strictActive: Boolean,
    val filterGuardActive: Boolean,
) {
    /** Tamper protection and device admin are needed. */
    val tamperGuardActive: Boolean get() = strictActive || filterGuardActive

    /** The adult filter is expected to be ON; if it isn't, browsers are blocked. */
    val filterExpected: Boolean get() = tamperGuardActive

    companion object {
        val NONE = ProtectionState(strictActive = false, filterGuardActive = false)

        /**
         * @param filterTurnOff the 24h turn-off countdown, or null if none is running. Must be
         *   advanced to now. When it has run out the filter guard is released.
         */
        fun compute(
            rules: List<Rule>,
            coldTurkey: ColdTurkey?,
            adultFilterEnabled: Boolean,
            filterTurnOff: Countdown?,
        ): ProtectionState {
            val strict = coldTurkey?.isActive == true || rules.any { it.isLocked }
            val turnOffFinished = filterTurnOff != null && !filterTurnOff.isRunning
            return ProtectionState(
                strictActive = strict,
                filterGuardActive = adultFilterEnabled && !turnOffFinished,
            )
        }
    }
}
