package com.unhooked.app.ui.rules

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.unhooked.app.data.apps.AppCatalog
import com.unhooked.app.data.repository.RuleManager
import com.unhooked.app.data.repository.RuleRepository
import com.unhooked.app.data.repository.TodayUsage
import com.unhooked.app.domain.model.Rule
import com.unhooked.app.domain.rules.RuleCheck
import com.unhooked.app.domain.rules.RuleEdits.advanced
import com.unhooked.app.domain.rules.RuleProblem
import com.unhooked.app.domain.rules.RuleStatus
import com.unhooked.app.domain.rules.WeeklyMask
import com.unhooked.app.domain.time.TrustedClock
import com.unhooked.app.domain.time.atZone
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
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
    private val todayUsage: TodayUsage,
    private val manager: RuleManager,
    private val clock: TrustedClock,
) : ViewModel() {

    private val refreshes = MutableStateFlow(0)

    /** Null while loading. */
    val cards: StateFlow<List<RuleCardState>?> = combine(
        repository.rules,
        catalog.labels,
        everyMinute(),
        refreshes,
    ) { rules, labels, _, _ -> rules to labels }
        .map { (rules, labels) -> buildCards(rules, labels) }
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

    private suspend fun buildCards(rules: List<Rule>, labels: Map<String, String>): List<RuleCardState> {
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
                status = RuleStatus.of(rule, usage, now.trusted, zone),
                lockEndsAt = rule.lock?.endsAtTrusted(now.trusted),
                lockLeftMs = rule.lock?.remainingMs,
                todayBlocked = WeeklyMask.of(rule)?.blockedRangesOn(local.dayOfWeek),
                nowMinuteOfDay = local.hour * 60 + local.minute,
                nowTrusted = now.trusted,
            )
        }
    }

    /** Statuses, lock times and usage move on as time passes. */
    private fun everyMinute() = flow {
        while (true) {
            emit(Unit)
            delay(60_000)
        }
    }
}
