package com.fudoshin.app.domain.policy

import com.fudoshin.app.domain.TestTime.DAY
import com.fudoshin.app.domain.TestTime.HOUR
import com.fudoshin.app.domain.TestTime.MINUTE
import com.fudoshin.app.domain.TestTime.UTC
import com.fudoshin.app.domain.TestTime.at
import com.fudoshin.app.domain.TestTime.hm
import com.fudoshin.app.domain.model.ColdTurkey
import com.fudoshin.app.domain.model.ColdTurkeyMode
import com.fudoshin.app.domain.model.FilterStatus
import com.fudoshin.app.domain.model.Rule
import com.fudoshin.app.domain.model.RuleType
import com.fudoshin.app.domain.shorts.ShortsTarget
import com.fudoshin.app.domain.time.Countdown
import com.fudoshin.app.domain.time.TickStamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.SATURDAY
import java.time.DayOfWeek.THURSDAY
import java.time.DayOfWeek.TUESDAY
import java.time.DayOfWeek.WEDNESDAY
import java.time.ZoneId

class PolicyEngineTest {

    private val self = "com.fudoshin.app"
    private val system = SystemPackages(
        self = self,
        neverBlock = setOf("com.android.systemui", "launcher", "dialer"),
        allowlistExtras = setOf("sms"),
        launchable = setOf("insta", "yt", "maps", "settings", "sms", "dialer", "launcher", "chrome", self),
        browsers = setOf("chrome"),
    )
    private val weekdays = setOf(MONDAY, TUESDAY, WEDNESDAY, THURSDAY, FRIDAY)

    private fun input(
        rules: List<Rule> = emptyList(),
        usage: Map<String, Long> = emptyMap(),
        coldTurkey: ColdTurkey? = null,
        exitPauseUntil: Long? = null,
        filter: FilterStatus = FilterStatus.ON,
        protection: ProtectionState = ProtectionState.NONE,
    ) = PolicyInput(rules, usage, coldTurkey, exitPauseUntil, filter, protection, system)

    private fun decide(input: PolicyInput, pkg: String, now: Long, zone: ZoneId = UTC) =
        PolicyEngine.decide(input, pkg, now, zone)

    private fun dailyLimit(minutes: Int, vararg apps: String, days: Set<java.time.DayOfWeek> = java.time.DayOfWeek.entries.toSet()) =
        Rule(id = 1, name = "Social", type = RuleType.DAILY_LIMIT, targetPackages = apps.toSet(), dailyLimitMinutes = minutes, weekdays = days)

    private fun schedule(start: Int, end: Int, days: Set<java.time.DayOfWeek>, vararg apps: String) =
        Rule(id = 2, name = "Night", type = RuleType.SCHEDULE, targetPackages = apps.toSet(), startMinuteOfDay = start, endMinuteOfDay = end, weekdays = days)

    private fun window(start: Int, end: Int, days: Set<java.time.DayOfWeek>, vararg apps: String) =
        Rule(id = 3, name = "Evening only", type = RuleType.ALLOWED_WINDOW, targetPackages = apps.toSet(), startMinuteOfDay = start, endMinuteOfDay = end, weekdays = days)

    private fun coldTurkey(mode: ColdTurkeyMode, vararg packages: String, remaining: Long = 3 * DAY) = ColdTurkey(
        mode = mode,
        packages = packages.toSet(),
        countdown = Countdown(remaining, TickStamp(0, 0, 1)),
        startedAt = 0,
    )

    private fun assertBlocked(decision: Decision, exitAllowed: Boolean): BlockReason {
        assertTrue("expected Block but was $decision", decision is Decision.Block)
        decision as Decision.Block
        assertEquals(exitAllowed, decision.exitAllowed)
        return decision.reason
    }

    // --- Basics ---

    @Test
    fun `allows everything with no rules`() {
        assertEquals(Decision.Allow, decide(input(), "insta", at(MONDAY, 12)))
    }

    @Test
    fun `never blocks fudoshin, system ui, launcher or dialer`() {
        val rules = listOf(dailyLimit(1, self, "dialer", "launcher", "com.android.systemui"))
        val state = input(
            rules = rules,
            usage = mapOf(self to HOUR, "dialer" to HOUR),
            coldTurkey = coldTurkey(ColdTurkeyMode.SELECTED, self, "dialer", "launcher"),
        )
        for (pkg in listOf(self, "dialer", "launcher", "com.android.systemui")) {
            assertEquals(Decision.Allow, decide(state, pkg, at(MONDAY, 12)))
        }
    }

    @Test
    fun `disabled rules are ignored`() {
        val rule = dailyLimit(1, "insta").copy(enabled = false)
        assertEquals(Decision.Allow, decide(input(listOf(rule), mapOf("insta" to HOUR)), "insta", at(MONDAY, 12)))
    }

    // --- Daily limit ---

    @Test
    fun `daily limit blocks once used up, until midnight`() {
        val rule = dailyLimit(30, "insta")
        val now = at(MONDAY, 15)

        assertEquals(Decision.Allow, decide(input(listOf(rule), mapOf("insta" to 29 * MINUTE)), "insta", now))

        val reason = assertBlocked(decide(input(listOf(rule), mapOf("insta" to 30 * MINUTE)), "insta", now), exitAllowed = true)
        assertEquals(BlockReason.DailyLimitReached(1, "Social", at(TUESDAY, 0)), reason)
    }

    @Test
    fun `daily limit is combined across the rule's apps`() {
        val rule = dailyLimit(30, "insta", "yt")
        val usage = mapOf("insta" to 20 * MINUTE, "yt" to 10 * MINUTE)

        assertBlocked(decide(input(listOf(rule), usage), "insta", at(MONDAY, 15)), exitAllowed = true)
        assertBlocked(decide(input(listOf(rule), usage), "yt", at(MONDAY, 15)), exitAllowed = true)
        assertEquals(Decision.Allow, decide(input(listOf(rule), usage), "maps", at(MONDAY, 15)))
    }

    @Test
    fun `daily limit only applies on its days`() {
        val rule = dailyLimit(1, "insta", days = weekdays)
        assertEquals(Decision.Allow, decide(input(listOf(rule), mapOf("insta" to HOUR)), "insta", at(SATURDAY, 12)))
    }

    // --- Schedule ---

    @Test
    fun `schedule crossing midnight blocks until the morning`() {
        val rule = schedule(hm(22), hm(7), setOf(MONDAY), "insta")
        val state = input(listOf(rule))

        assertEquals(Decision.Allow, decide(state, "insta", at(MONDAY, 21, 59)))
        val reason = assertBlocked(decide(state, "insta", at(MONDAY, 23, 30)), exitAllowed = true)
        assertEquals(BlockReason.Scheduled(2, "Night", at(TUESDAY, 7)), reason)
        assertBlocked(decide(state, "insta", at(TUESDAY, 6, 59)), exitAllowed = true)
        assertEquals(Decision.Allow, decide(state, "insta", at(TUESDAY, 7)))
        assertEquals(Decision.Allow, decide(state, "insta", at(TUESDAY, 23)))
    }

    @Test
    fun `block end is exact even mid-minute`() {
        val rule = schedule(hm(22), hm(7), setOf(MONDAY), "insta")
        val reason = assertBlocked(decide(input(listOf(rule)), "insta", at(MONDAY, 23, 30) + 42_000), exitAllowed = true)
        assertEquals(BlockReason.Scheduled(2, "Night", at(TUESDAY, 7)), reason)
    }

    // --- Allowed window ---

    @Test
    fun `allowed window blocks outside the window on its days`() {
        val rule = window(hm(18), hm(19), weekdays, "yt")
        val state = input(listOf(rule))

        val reason = assertBlocked(decide(state, "yt", at(MONDAY, 12)), exitAllowed = true)
        assertEquals(BlockReason.OutsideAllowedWindow(3, "Evening only", at(MONDAY, 18)), reason)
        assertEquals(Decision.Allow, decide(state, "yt", at(MONDAY, 18, 30)))
        assertBlocked(decide(state, "yt", at(MONDAY, 19)), exitAllowed = true)
        assertEquals(Decision.Allow, decide(state, "yt", at(SATURDAY, 12)))
    }

    @Test
    fun `allowed window evening block ends at midnight before an unrestricted day`() {
        val rule = window(hm(18), hm(19), weekdays, "yt")
        val reason = assertBlocked(decide(input(listOf(rule)), "yt", at(FRIDAY, 20)), exitAllowed = true)
        assertEquals(BlockReason.OutsideAllowedWindow(3, "Evening only", at(SATURDAY, 0)), reason)
    }

    @Test
    fun `the longest-lasting rule block is reported`() {
        val rules = listOf(dailyLimit(1, "insta"), schedule(hm(22), hm(7), setOf(MONDAY), "insta"))
        val reason = assertBlocked(decide(input(rules, mapOf("insta" to HOUR)), "insta", at(MONDAY, 23)), exitAllowed = true)
        assertEquals(BlockReason.Scheduled(2, "Night", at(TUESDAY, 7)), reason)
    }

    @Test
    fun `schedules follow the local time zone`() {
        val rule = schedule(hm(22), hm(7), setOf(MONDAY), "insta")
        val now = at(MONDAY, 21) // 21:00 UTC
        assertEquals(Decision.Allow, decide(input(listOf(rule)), "insta", now, UTC))
        assertBlocked(decide(input(listOf(rule)), "insta", now, ZoneId.of("Europe/Berlin")), exitAllowed = true)
    }

    // --- Cold turkey ---

    @Test
    fun `cold turkey selected mode blocks only its apps, with no exit`() {
        val state = input(coldTurkey = coldTurkey(ColdTurkeyMode.SELECTED, "insta", remaining = 2 * HOUR))
        val reason = assertBlocked(decide(state, "insta", at(MONDAY, 12)), exitAllowed = false)
        assertEquals(BlockReason.ColdTurkeyActive(2 * HOUR), reason)
        assertEquals(Decision.Allow, decide(state, "maps", at(MONDAY, 12)))
    }

    @Test
    fun `cold turkey allowlist mode blocks every other launchable app`() {
        val state = input(coldTurkey = coldTurkey(ColdTurkeyMode.ALLOWLIST, "maps"))
        val now = at(MONDAY, 12)

        assertBlocked(decide(state, "insta", now), exitAllowed = false)
        assertBlocked(decide(state, "settings", now), exitAllowed = false)
        assertBlocked(decide(state, "chrome", now), exitAllowed = false)
        assertEquals(Decision.Allow, decide(state, "maps", now))
        assertEquals(Decision.Allow, decide(state, "sms", now))
        assertEquals(Decision.Allow, decide(state, "dialer", now))
        assertEquals(Decision.Allow, decide(state, "launcher", now))
        assertEquals(Decision.Allow, decide(state, "com.google.android.gms", now)) // no launcher icon
    }

    @Test
    fun `finished cold turkey no longer blocks`() {
        val state = input(coldTurkey = coldTurkey(ColdTurkeyMode.SELECTED, "insta", remaining = 0))
        assertEquals(Decision.Allow, decide(state, "insta", at(MONDAY, 12)))
    }

    @Test
    fun `cold turkey wins over a rule, so no exit is offered`() {
        val state = input(
            rules = listOf(dailyLimit(1, "insta")),
            usage = mapOf("insta" to HOUR),
            coldTurkey = coldTurkey(ColdTurkeyMode.SELECTED, "insta"),
        )
        val reason = assertBlocked(decide(state, "insta", at(MONDAY, 12)), exitAllowed = false)
        assertTrue(reason is BlockReason.ColdTurkeyActive)
    }

    // --- Emergency exit pause ---

    @Test
    fun `exit pause lifts time rules for its duration`() {
        val now = at(MONDAY, 12)
        val rules = listOf(dailyLimit(1, "insta"))
        val usage = mapOf("insta" to HOUR)

        assertEquals(Decision.Allow, decide(input(rules, usage, exitPauseUntil = now + 15 * MINUTE), "insta", now))
        assertBlocked(decide(input(rules, usage, exitPauseUntil = now), "insta", now), exitAllowed = true)
    }

    @Test
    fun `exit pause never lifts cold turkey or the filter block`() {
        val now = at(MONDAY, 12)
        val pause = now + 15 * MINUTE

        val ct = input(coldTurkey = coldTurkey(ColdTurkeyMode.SELECTED, "insta"), exitPauseUntil = pause)
        assertBlocked(decide(ct, "insta", now), exitAllowed = false)

        val strict = ProtectionState(strictActive = true, filterGuardActive = false)
        val filter = input(filter = FilterStatus.OFF, protection = strict, exitPauseUntil = pause)
        assertBlocked(decide(filter, "chrome", now), exitAllowed = false)
    }

    // --- Adult filter ---

    @Test
    fun `browsers are blocked while the filter is expected but off`() {
        val now = at(MONDAY, 12)
        val guarded = ProtectionState(strictActive = false, filterGuardActive = true)

        assertEquals(BlockReason.AdultFilterOff, assertBlocked(decide(input(filter = FilterStatus.OFF, protection = guarded), "chrome", now), false))
        assertBlocked(decide(input(filter = FilterStatus.WRONG_HOST, protection = guarded), "chrome", now), false)
        assertEquals(Decision.Allow, decide(input(filter = FilterStatus.OFF, protection = guarded), "insta", now))
        assertEquals(Decision.Allow, decide(input(filter = FilterStatus.ON, protection = guarded), "chrome", now))
        assertEquals(Decision.Allow, decide(input(filter = FilterStatus.NO_NETWORK, protection = guarded), "chrome", now))
        assertEquals(Decision.Allow, decide(input(filter = FilterStatus.OFF, protection = ProtectionState.NONE), "chrome", now))
    }

    // --- YouTube Shorts as an item in rules and cold turkeys ---

    private val shorts = ShortsTarget.ID

    @Test
    fun `a selected cold turkey can block only Shorts`() {
        val state = input(coldTurkey = coldTurkey(ColdTurkeyMode.SELECTED, shorts))
        val now = at(MONDAY, 12)
        assertBlocked(decide(state, shorts, now), exitAllowed = false)
        assertEquals(Decision.Allow, decide(state, "yt", now))
    }

    @Test
    fun `an everything-except cold turkey blocks Shorts unless they're allowed too`() {
        val now = at(MONDAY, 12)
        val ytOnly = input(coldTurkey = coldTurkey(ColdTurkeyMode.ALLOWLIST, "yt"))
        assertEquals(Decision.Allow, decide(ytOnly, "yt", now))
        assertBlocked(decide(ytOnly, shorts, now), exitAllowed = false)

        val ytAndShorts = input(coldTurkey = coldTurkey(ColdTurkeyMode.ALLOWLIST, "yt", shorts))
        assertEquals(Decision.Allow, decide(ytAndShorts, shorts, now))
    }

    @Test
    fun `a daily limit on Shorts counts only Shorts time and leaves YouTube open`() {
        val rule = dailyLimit(20, shorts)
        val now = at(MONDAY, 12)
        val under = input(rules = listOf(rule), usage = mapOf("yt" to 3 * HOUR, shorts to 10 * MINUTE))
        assertEquals(Decision.Allow, decide(under, shorts, now))

        val over = input(rules = listOf(rule), usage = mapOf("yt" to 3 * HOUR, shorts to 20 * MINUTE))
        val reason = assertBlocked(decide(over, shorts, now), exitAllowed = true)
        assertTrue(reason is BlockReason.DailyLimitReached)
        assertEquals(Decision.Allow, decide(over, "yt", now))
    }
}
