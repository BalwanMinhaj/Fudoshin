package com.fudoshin.app.service.enforcement

import com.fudoshin.app.data.repository.ColdTurkeyManager
import com.fudoshin.app.data.repository.CountdownKeeper
import com.fudoshin.app.data.repository.EmergencyExitManager
import com.fudoshin.app.data.repository.RuleRepository
import com.fudoshin.app.data.repository.UsageRepository
import com.fudoshin.app.data.settings.AppSettings
import com.fudoshin.app.data.settings.SettingsRepository
import com.fudoshin.app.domain.model.ColdTurkey
import com.fudoshin.app.domain.model.ColdTurkeyMode
import com.fudoshin.app.domain.model.FilterStatus
import com.fudoshin.app.domain.model.Rule
import com.fudoshin.app.domain.model.RuleType
import com.fudoshin.app.domain.policy.Decision
import com.fudoshin.app.domain.policy.PolicyEngine
import com.fudoshin.app.domain.policy.PolicyInput
import com.fudoshin.app.domain.policy.ProtectionState
import com.fudoshin.app.domain.policy.SystemPackages
import com.fudoshin.app.domain.rules.RuleEdits.advanced
import com.fudoshin.app.domain.shorts.ShortsTarget
import com.fudoshin.app.domain.time.MILLIS_PER_MINUTE
import com.fudoshin.app.domain.time.TickStamp
import com.fudoshin.app.domain.time.TrustedClock
import com.fudoshin.app.domain.time.atZone
import com.fudoshin.app.domain.usage.TodaySummary
import com.fudoshin.app.domain.usage.UsageCounter
import com.fudoshin.app.service.DnsFilterMonitor
import com.fudoshin.app.service.SystemPackagesResolver
import com.fudoshin.app.service.notify.Notifier
import com.fudoshin.app.service.usage.UsageStatsReader
import com.fudoshin.app.ui.format.Formats
import android.content.Context
import android.os.SystemClock
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The live side of the policy engine (spec §7.1). Keeps rules, the cold turkey and settings in
 * memory, counts foreground time, sends the "5 minutes left" warning, keeps the countdowns
 * saved, and answers "should this app be blocked right now?".
 *
 * Everything here runs on the main thread, called by the accessibility service, so the state
 * needs no locking. Database and system calls switch threads inside suspend functions.
 */
@Singleton
class Enforcer @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val rulesRepository: RuleRepository,
    private val coldTurkeyManager: ColdTurkeyManager,
    private val settingsRepository: SettingsRepository,
    private val usage: UsageRepository,
    private val usageStats: UsageStatsReader,
    private val clock: TrustedClock,
    private val filter: DnsFilterMonitor,
    private val systemResolver: SystemPackagesResolver,
    private val countdowns: CountdownKeeper,
    private val notifier: Notifier,
    private val exits: EmergencyExitManager,
) {
    private var rules: List<Rule> = emptyList()
    private var coldTurkey: ColdTurkey? = null
    private var settings = AppSettings()
    private var system: SystemPackages? = null

    private val counter = UsageCounter()
    /** Android's usage records for today, refreshed every minute while the screen is on. */
    private var recorded: Map<String, Long> = emptyMap()
    private var warned: Set<Long> = emptySet()
    private var loaded = false
    /** Whether the "filter is off" notification is showing; null until first checked. */
    private var filterAlert: Boolean? = null

    private var job: Job? = null

    /** Starts watching state. Call from the service's scope; stops with it. */
    fun start(scope: CoroutineScope) {
        job?.cancel()
        job = scope.launch {
            launch { rulesRepository.rules.collect { rules = it } }
            launch { coldTurkeyManager.coldTurkey.collect { coldTurkey = it } }
            launch { settingsRepository.settings.collect { settings = it } }
            launch {
                while (isActive) {
                    refreshSystemPackages()
                    delay(SYSTEM_REFRESH_MS)
                }
            }
            launch {
                ensureDay()
                loaded = true
                var lastMinuteWork = 0L
                while (isActive) {
                    delay(FLUSH_INTERVAL_MS)
                    savePending()
                    ensureDay()
                    checkWarnings()
                    checkFilterAlert()
                    val elapsed = SystemClock.elapsedRealtime()
                    if (elapsed - lastMinuteWork >= MINUTE_WORK_MS) {
                        lastMinuteWork = elapsed
                        countdowns.advanceAll()
                        refreshRecorded()
                    }
                }
            }
        }
    }

    /** Saves what's pending. Call when the service stops. */
    suspend fun stop() {
        savePending()
        countdowns.advanceAll()
        job?.cancel()
        job = null
    }

    /** Re-reads the never-blocked apps, launcher apps and browsers (apps installed or removed). */
    suspend fun refreshSystemPackages() {
        system = withContext(Dispatchers.IO) { systemResolver.resolve() }
    }

    /**
     * Moves the usage count on. [foreground] is the app in front from now on, or null when
     * nothing should be counted (screen off or locked). [shortsOnScreen]: YouTube Shorts are
     * playing, counted as [ShortsTarget.ID] as well.
     */
    fun onForeground(foreground: String?, shortsOnScreen: Boolean = false) {
        if (!loaded) return
        val shown = setOfNotNull(foreground, ShortsTarget.ID.takeIf { shortsOnScreen })
        val tracked = shown.filterTo(HashSet()) { pkg -> rules.any { pkg in it.targetPackages } }
        counter.advance(SystemClock.elapsedRealtime(), tracked)
    }

    /** Whether [packageName] should be blocked right now. */
    fun decide(packageName: String): Decision {
        val input = input() ?: return Decision.Allow
        return PolicyEngine.decide(input, packageName, clock.now(), ZoneId.systemDefault())
    }

    /**
     * Whether anything needs to know when Shorts are on screen: a rule naming YouTube Shorts,
     * or a cold turkey that blocks them. YouTube's screen isn't read otherwise.
     */
    fun watchesShorts(): Boolean {
        if (rules.any { it.enabled && ShortsTarget.ID in it.targetPackages }) return true
        val current = coldTurkey ?: return false
        return when (current.mode) {
            ColdTurkeyMode.SELECTED -> ShortsTarget.ID in current.packages
            ColdTurkeyMode.ALLOWLIST -> ShortsTarget.ID !in current.packages
        }
    }

    /** Which protection is on now (docs/DECISIONS.md D1). */
    fun protection(): ProtectionState {
        val stamp = clock.stamp()
        return protectionAt(stamp, rules.map { it.advanced(stamp) }, coldTurkey?.advanced(stamp))
    }

    /** Never-blocked and browser packages, once resolved. */
    fun systemPackages(): SystemPackages? = system

    fun filterStatus() = filter.status.value

    private fun input(): PolicyInput? {
        val system = system ?: return null
        val stamp = clock.stamp()
        val rulesNow = rules.map { it.advanced(stamp) }
        val coldTurkeyNow = coldTurkey?.advanced(stamp)
        return PolicyInput(
            rules = rulesNow,
            usageTodayMs = usageToday(),
            coldTurkey = coldTurkeyNow,
            exitPauseUntilTrusted = listOfNotNull(settings.exitPauseUntilTrusted, exits.latestPauseUntilTrusted).maxOrNull(),
            filterStatus = filter.status.value,
            protection = protectionAt(stamp, rulesNow, coldTurkeyNow),
            system = system,
        )
    }

    private fun protectionAt(stamp: TickStamp, rulesNow: List<Rule>, coldTurkeyNow: ColdTurkey?): ProtectionState =
        ProtectionState.compute(
            rules = rulesNow,
            coldTurkey = coldTurkeyNow,
            adultFilterEnabled = settings.adultFilterEnabled,
            filterTurnOff = settings.filterTurnOff?.advance(stamp),
        )

    /** Today's time per app: Fudoshin's own count or Android's, whichever is larger. */
    private fun usageToday(): Map<String, Long> = TodaySummary.mergeUsage(counter.totals(), recorded)

    /** Starts a new day's count at midnight (trusted local date). */
    private suspend fun ensureDay() {
        val today = today()
        if (counter.date == today) return
        savePending()
        counter.startDay(today, usage.getAppUsage(today))
        recorded = emptyMap()
        warned = usage.warnedRuleIds(today)
        refreshRecorded()
        usage.prune(today.minusDays(KEEP_DAYS))
    }

    /** Writes counted time to the day it was counted on. */
    private suspend fun savePending() {
        val date = counter.date ?: return
        for ((pkg, ms) in counter.takePending()) usage.addForeground(date, pkg, ms)
    }

    private suspend fun refreshRecorded() {
        if (!context.isInteractive()) return
        recorded = usageStats.todayForeground(ZoneId.systemDefault())
    }

    /** "5 minutes left" once a day per daily limit (spec §3.2). Limits of 5 minutes or less get none. */
    private suspend fun checkWarnings() {
        val date = counter.date ?: return
        val local = clock.now().atZone(ZoneId.systemDefault())
        val usageNow = usageToday()
        for (rule in rules) {
            if (!rule.enabled || rule.type != RuleType.DAILY_LIMIT || rule.id in warned) continue
            if (local.dayOfWeek !in rule.weekdays) continue
            val limitMs = (rule.dailyLimitMinutes ?: continue) * MILLIS_PER_MINUTE
            if (limitMs <= WARNING_MS) continue
            val left = limitMs - PolicyEngine.usedTodayMs(rule, usageNow)
            if (left in 1..WARNING_MS) {
                warned = warned + rule.id
                usage.markWarned(date, rule.id)
                notifier.limitWarning(rule.id, rule.name, Formats.from(context).remaining(left))
            }
        }
    }

    /**
     * While the filter should be on but Private DNS is off or changed: a high-priority
     * notification until it's fixed (spec §7.3). Browsers are blocked meanwhile by the engine.
     */
    private fun checkFilterAlert() {
        val status = filter.status.value
        val broken = status == FilterStatus.OFF || status == FilterStatus.WRONG_HOST
        val alert = broken && protection().filterExpected
        if (alert == filterAlert) return
        filterAlert = alert
        if (alert) notifier.filterOff() else notifier.cancelFilterOff()
    }

    private fun today(): LocalDate = clock.now().atZone(ZoneId.systemDefault()).toLocalDate()

    private companion object {
        const val FLUSH_INTERVAL_MS = 10_000L
        const val MINUTE_WORK_MS = 60_000L
        const val SYSTEM_REFRESH_MS = 5 * 60_000L
        const val WARNING_MS = 5 * MILLIS_PER_MINUTE
        const val KEEP_DAYS = 30L
    }
}

private fun Context.isInteractive(): Boolean =
    getSystemService(android.os.PowerManager::class.java)?.isInteractive != false
