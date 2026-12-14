package com.unhooked.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.unhooked.app.data.repository.ColdTurkeyManager
import com.unhooked.app.data.repository.EmergencyExitManager
import com.unhooked.app.domain.coldturkey.ColdTurkeyEdits
import com.unhooked.app.domain.model.ColdTurkeyMode
import com.unhooked.app.data.repository.RuleRepository
import com.unhooked.app.data.repository.UsageRepository
import com.unhooked.app.domain.exits.EmergencyExits
import com.unhooked.app.domain.model.FilterStatus
import com.unhooked.app.domain.time.TrustedClock
import com.unhooked.app.domain.time.atZone
import com.unhooked.app.domain.usage.TodaySummary
import com.unhooked.app.service.DnsFilterMonitor
import com.unhooked.app.service.permissions.PermissionChecker
import com.unhooked.app.service.permissions.PermissionKind
import com.unhooked.app.service.permissions.missingRequired
import com.unhooked.app.service.usage.UsageStatsReader
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.ZoneId
import javax.inject.Inject

data class HomeState(
    val protectionMissing: Boolean = false,
    val filterOn: Boolean = false,
    val exitsLeft: Int = EmergencyExits.PER_MONTH,
    /** Trusted time an emergency-exit pause ends, if one is running. */
    val pauseUntilTrusted: Long? = null,
)

/** The running cold turkey, for the hero card. */
data class ColdTurkeyCard(
    val mode: ColdTurkeyMode,
    val appCount: Int,
    val remainingMs: Long,
    val endsAtTrusted: Long,
    val progress: Float,
)

data class TodayState(
    val summary: TodaySummary,
    val usageAccess: Boolean,
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val permissions: PermissionChecker,
    dnsFilterMonitor: DnsFilterMonitor,
    exitManager: EmergencyExitManager,
    rules: RuleRepository,
    private val usage: UsageRepository,
    private val usageStats: UsageStatsReader,
    private val clock: TrustedClock,
    coldTurkeyManager: ColdTurkeyManager,
) : ViewModel() {

    /** Null when no cold turkey is running. */
    val coldTurkey: StateFlow<ColdTurkeyCard?> = combine(coldTurkeyManager.coldTurkey, everyMinute()) { stored, _ -> stored }
        .map { stored ->
            val stamp = clock.stamp()
            val current = stored?.let { it.copy(countdown = it.countdown.advance(stamp)) }?.takeIf { it.isActive }
            current?.let {
                ColdTurkeyCard(
                    mode = it.mode,
                    appCount = it.packages.size,
                    remainingMs = it.countdown.remainingMs,
                    endsAtTrusted = it.countdown.endsAtTrusted(stamp.trusted),
                    progress = ColdTurkeyEdits.progress(it, stamp.trusted),
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val state: StateFlow<HomeState> = combine(
        permissions.statuses,
        dnsFilterMonitor.status,
        exitManager.state,
        everyMinute(),
    ) { statuses, filter, exits, _ ->
        HomeState(
            protectionMissing = statuses.missingRequired.isNotEmpty(),
            filterOn = filter == FilterStatus.ON,
            exitsLeft = exits.left,
            pauseUntilTrusted = exits.pauseUntilTrusted?.takeIf { it > clock.now() },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeState())

    private val refreshes = MutableStateFlow(0)

    private val usageAccess = permissions.statuses
        .map { list -> list.any { it.kind == PermissionKind.USAGE_ACCESS && it.granted } }
        .distinctUntilChanged()

    /** The Today card (spec §5.2). Null until first loaded. */
    val today: StateFlow<TodayState?> = combine(rules.rules, usageAccess, everyMinute(), refreshes) { ruleList, access, _, _ ->
        ruleList to access
    }.map { (ruleList, access) ->
        val zone = ZoneId.systemDefault()
        val now = clock.now().atZone(zone)
        val tracked = usage.getAppUsage(now.toLocalDate())
        val recorded = if (access) usageStats.todayForeground(zone) else emptyMap()
        TodayState(
            summary = TodaySummary.compute(ruleList, TodaySummary.mergeUsage(tracked, recorded), now.dayOfWeek),
            usageAccess = access,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun refresh() {
        permissions.refresh()
        refreshes.value++
    }

    private fun everyMinute() = flow {
        while (true) {
            emit(Unit)
            delay(60_000)
        }
    }
}
