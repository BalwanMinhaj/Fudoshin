package com.fudoshin.app.domain.coldturkey

import com.fudoshin.app.domain.TestTime.DAY
import com.fudoshin.app.domain.TestTime.HOUR
import com.fudoshin.app.domain.model.ColdTurkey
import com.fudoshin.app.domain.model.ColdTurkeyMode
import com.fudoshin.app.domain.time.Countdown
import com.fudoshin.app.domain.time.TickStamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ColdTurkeyEditsTest {

    private val now = TickStamp(trusted = 1_000_000_000L, elapsed = 50_000L, bootCount = 3)

    private fun running(mode: ColdTurkeyMode, packages: Set<String>, remaining: Long = DAY) =
        ColdTurkey(mode, packages, Countdown.start(remaining, now), startedAt = now.trusted)

    private fun rejected(outcome: ColdTurkeyOutcome) = (outcome as ColdTurkeyOutcome.Rejected).problem

    @Test
    fun `starts with a countdown from now`() {
        val outcome = ColdTurkeyEdits.start(null, ColdTurkeyMode.SELECTED, setOf("insta"), 3 * HOUR, now)
        val started = (outcome as ColdTurkeyOutcome.Ok).coldTurkey
        assertEquals(3 * HOUR, started.countdown.remainingMs)
        assertEquals(now.trusted, started.startedAt)
        assertTrue(started.isActive)
    }

    @Test
    fun `only one at a time`() {
        val current = running(ColdTurkeyMode.SELECTED, setOf("insta"))
        assertEquals(ColdTurkeyProblem.ALREADY_RUNNING, rejected(ColdTurkeyEdits.start(current, ColdTurkeyMode.SELECTED, setOf("yt"), HOUR, now)))
    }

    @Test
    fun `a finished one doesn't stop a new start`() {
        val finished = running(ColdTurkeyMode.SELECTED, setOf("insta"), remaining = 0)
        assertTrue(ColdTurkeyEdits.start(finished, ColdTurkeyMode.SELECTED, setOf("yt"), HOUR, now) is ColdTurkeyOutcome.Ok)
    }

    @Test
    fun `selected mode needs apps, everything-except mode doesn't`() {
        assertEquals(ColdTurkeyProblem.NO_APPS, rejected(ColdTurkeyEdits.start(null, ColdTurkeyMode.SELECTED, emptySet(), HOUR, now)))
        assertTrue(ColdTurkeyEdits.start(null, ColdTurkeyMode.ALLOWLIST, emptySet(), HOUR, now) is ColdTurkeyOutcome.Ok)
    }

    @Test
    fun `duration must be 15 minutes to 30 days`() {
        assertEquals(ColdTurkeyProblem.BAD_DURATION, rejected(ColdTurkeyEdits.start(null, ColdTurkeyMode.SELECTED, setOf("a"), 60_000, now)))
        assertEquals(ColdTurkeyProblem.BAD_DURATION, rejected(ColdTurkeyEdits.start(null, ColdTurkeyMode.SELECTED, setOf("a"), 31 * DAY, now)))
        assertTrue(ColdTurkeyEdits.start(null, ColdTurkeyMode.SELECTED, setOf("a"), 30 * DAY, now) is ColdTurkeyOutcome.Ok)
    }

    @Test
    fun `extending adds time and apps`() {
        val current = running(ColdTurkeyMode.SELECTED, setOf("insta"))
        val outcome = ColdTurkeyEdits.extend(current, setOf("insta", "yt"), 2 * HOUR)
        val extended = (outcome as ColdTurkeyOutcome.Ok).coldTurkey
        assertEquals(DAY + 2 * HOUR, extended.countdown.remainingMs)
        assertEquals(setOf("insta", "yt"), extended.packages)
    }

    @Test
    fun `extending can't unblock apps or shorten`() {
        val selected = running(ColdTurkeyMode.SELECTED, setOf("insta", "yt"))
        assertEquals(ColdTurkeyProblem.APPS_REMOVED, rejected(ColdTurkeyEdits.extend(selected, setOf("insta"), HOUR)))
        assertEquals(ColdTurkeyProblem.BAD_DURATION, rejected(ColdTurkeyEdits.extend(selected, setOf("insta", "yt"), -HOUR)))

        val allowlist = running(ColdTurkeyMode.ALLOWLIST, setOf("maps"))
        assertEquals(ColdTurkeyProblem.ALLOWED_ADDED, rejected(ColdTurkeyEdits.extend(allowlist, setOf("maps", "insta"), HOUR)))
        assertTrue(ColdTurkeyEdits.extend(allowlist, emptySet(), HOUR) is ColdTurkeyOutcome.Ok)
    }

    @Test
    fun `nothing to extend when not running`() {
        assertEquals(ColdTurkeyProblem.NOT_RUNNING, rejected(ColdTurkeyEdits.extend(null, setOf("a"), HOUR)))
    }

    @Test
    fun `progress is the share of time passed`() {
        val current = ColdTurkey(ColdTurkeyMode.SELECTED, setOf("a"), Countdown.start(3 * HOUR, now), startedAt = now.trusted - HOUR)
        assertEquals(0.25f, ColdTurkeyEdits.progress(current, now.trusted), 0.001f)
    }
}
