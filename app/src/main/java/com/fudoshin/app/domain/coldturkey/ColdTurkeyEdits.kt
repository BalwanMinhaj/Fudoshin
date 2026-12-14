package com.fudoshin.app.domain.coldturkey

import com.fudoshin.app.domain.model.ColdTurkey
import com.fudoshin.app.domain.model.ColdTurkeyMode
import com.fudoshin.app.domain.time.Countdown
import com.fudoshin.app.domain.time.TickStamp

enum class ColdTurkeyProblem {
    ALREADY_RUNNING,
    NOT_RUNNING,
    NO_APPS,
    BAD_DURATION,
    /** Extending can't unblock apps. */
    APPS_REMOVED,
    /** Extending "everything except" can't allow more apps. */
    ALLOWED_ADDED,
    /** The adult filter must be on first (spec §7.4). */
    FILTER_OFF,
}

sealed interface ColdTurkeyOutcome {
    data class Ok(val coldTurkey: ColdTurkey) : ColdTurkeyOutcome
    data class Rejected(val problem: ColdTurkeyProblem) : ColdTurkeyOutcome
}

/**
 * Starting and extending a cold turkey (spec §3.5). There is nothing to stop or shorten one:
 * once started, it only ends when its time runs out.
 */
object ColdTurkeyEdits {

    const val MIN_DURATION_MS = 15 * 60_000L
    const val MAX_DURATION_MS = 30L * 24 * 60 * 60_000L

    /** @param current the stored cold turkey, if any, advanced to now. */
    fun start(
        current: ColdTurkey?,
        mode: ColdTurkeyMode,
        packages: Set<String>,
        durationMs: Long,
        now: TickStamp,
    ): ColdTurkeyOutcome {
        if (current?.isActive == true) return ColdTurkeyOutcome.Rejected(ColdTurkeyProblem.ALREADY_RUNNING)
        if (mode == ColdTurkeyMode.SELECTED && packages.isEmpty()) return ColdTurkeyOutcome.Rejected(ColdTurkeyProblem.NO_APPS)
        if (durationMs !in MIN_DURATION_MS..MAX_DURATION_MS) return ColdTurkeyOutcome.Rejected(ColdTurkeyProblem.BAD_DURATION)
        return ColdTurkeyOutcome.Ok(
            ColdTurkey(mode = mode, packages = packages, countdown = Countdown.start(durationMs, now), startedAt = now.trusted),
        )
    }

    /**
     * Adds time and, in "selected apps" mode, more apps to block. In "everything except" mode
     * the allowed apps can only shrink.
     *
     * @param current the stored cold turkey, if any, advanced to now.
     */
    fun extend(current: ColdTurkey?, packages: Set<String>, addMs: Long): ColdTurkeyOutcome {
        if (current == null || !current.isActive) return ColdTurkeyOutcome.Rejected(ColdTurkeyProblem.NOT_RUNNING)
        if (addMs !in 0..MAX_DURATION_MS) return ColdTurkeyOutcome.Rejected(ColdTurkeyProblem.BAD_DURATION)
        when (current.mode) {
            ColdTurkeyMode.SELECTED ->
                if (!packages.containsAll(current.packages)) return ColdTurkeyOutcome.Rejected(ColdTurkeyProblem.APPS_REMOVED)
            ColdTurkeyMode.ALLOWLIST ->
                if (!current.packages.containsAll(packages)) return ColdTurkeyOutcome.Rejected(ColdTurkeyProblem.ALLOWED_ADDED)
        }
        return ColdTurkeyOutcome.Ok(current.copy(packages = packages, countdown = current.countdown.extendBy(addMs)))
    }

    /** How far through the cold turkey is, 0..1, for display. */
    fun progress(coldTurkey: ColdTurkey, nowTrusted: Long): Float {
        val elapsed = (nowTrusted - coldTurkey.startedAt).coerceAtLeast(0)
        val total = elapsed + coldTurkey.countdown.remainingMs
        return if (total <= 0) 1f else (elapsed.toFloat() / total).coerceIn(0f, 1f)
    }
}
