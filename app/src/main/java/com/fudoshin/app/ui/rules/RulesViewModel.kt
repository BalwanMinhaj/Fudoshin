package com.fudoshin.app.ui.rules

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fudoshin.app.data.apps.AppCatalog
import com.fudoshin.app.data.repository.EmergencyExitManager
import com.fudoshin.app.data.repository.RuleManager
import com.fudoshin.app.data.repository.RuleRepository
import com.fudoshin.app.data.repository.TodayUsage
import com.fudoshin.app.domain.model.Rule
import com.fudoshin.app.domain.rules.RuleCheck
import com.fudoshin.app.domain.rules.RuleEdits.advanced
import com.fudoshin.app.domain.rules.RuleProblem
import com.fudoshin.app.domain.rules.RuleStatus
import com.fudoshin.app.domain.rules.WeeklyMask
import com.fudoshin.app.domain.time.TrustedClock
import com.fudoshin.app.domain.time.atZone
import com.fudoshin.app.domain.time.everyMinute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.ZoneId
import javax.inject.Inject

data class RuleApp(val packageName: String, val label: String)

data class RuleCardState(
    /** With its lock counted down to now. */
    val rule: Rule,
    val apps: List<RuleApp>,
    /** What the rule is doing right now. */
    val status: RuleStatus,
    /** Trusted epoch millis when the lock ends, or null if not locked. */
    val lockEndsAt: Long?,
    val lockLeftMs: Long?,
    /** Schedules and allowed windows: today's blocked stretches (minutes of the day). */
    val todayBlocked: List<IntRange>?,
    val nowMinuteOfDay: Int,
    val nowTrusted: Long,
)

@HiltViewModel
class RulesViewModel @Inject constructor(
    repository: RuleRepository,
    catalog: AppCatalog,
    exitManager: EmergencyExitManager,
    private val todayUsage: TodayUsage,
    private val manager: RuleManager,
    private val clock: TrustedClock,
) : ViewModel() {

    private val refreshes = MutableStateFlow(0)

    /** Null while loading. */
    val cards: StateFlow<List<RuleCardState>?> = combine(
        repository.rules,
        catalog.labels,
        exitManager.state,
        everyMinute(),
        refreshes,
    ) { rules, labels, exits, _, _ -> Triple(rules, labels, exits.pauseUntilTrusted) }
        .map { (rules, labels, pauseUntil) -> buildCards(rules, labels, pauseUntil) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _problems = Channel<RuleProblem>(Channel.BUFFERED)
    val problems: Flow<RuleProblem> = _problems.receiveAsFlow()

    fun refresh() {
        refreshes.value++
    }

    fun setEnabled(ruleId: Long, enabled: Boolean) {
        viewModelScope.launch {
            val check = manager.setEnabled(ruleId, enabled)
            if (check is RuleCheck.Rejected) _problems.send(check.problem)
        }
    }

    private suspend fun buildCards(rules: List<Rule>, labels: Map<String, String>, pauseUntil: Long?): List<RuleCardState> {
        if (rules.isEmpty()) return emptyList()
        val zone = ZoneId.systemDefault()
        val usage = todayUsage.get(zone)
        val now = clock.stamp()
        val local = now.trusted.atZone(zone)
        return rules.map { stored ->
            val rule = stored.advanced(now)
            RuleCardState(
                rule = rule,
                apps = rule.targetPackages
                    .map { RuleApp(it, labels[it] ?: it) }
                    .sortedBy { it.label.lowercase() },
                status = RuleStatus.of(rule, usage, now.trusted, zone, pauseUntil),
                lockEndsAt = rule.lock?.endsAtTrusted(now.trusted),
                lockLeftMs = rule.lock?.remainingMs,
                todayBlocked = WeeklyMask.of(rule)?.blockedRangesOn(local.dayOfWeek),
                nowMinuteOfDay = local.hour * 60 + local.minute,
                nowTrusted = now.trusted,
            )
        }
    }
}
