package com.unhooked.app.ui.rules

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.unhooked.app.data.apps.AppCatalog
import com.unhooked.app.data.repository.RuleManager
import com.unhooked.app.data.repository.RuleRepository
import com.unhooked.app.domain.model.Rule
import com.unhooked.app.domain.rules.RuleCheck
import com.unhooked.app.domain.rules.RuleEdits.advanced
import com.unhooked.app.domain.rules.RuleProblem
import com.unhooked.app.domain.time.TrustedClock
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class RuleApp(val packageName: String, val label: String)

data class RuleCardState(
    /** With its lock counted down to now. */
    val rule: Rule,
    val apps: List<RuleApp>,
    /** Trusted epoch millis when the lock ends, or null if not locked. */
    val lockEndsAt: Long?,
)

@HiltViewModel
class RulesViewModel @Inject constructor(
    repository: RuleRepository,
    catalog: AppCatalog,
    private val manager: RuleManager,
    private val clock: TrustedClock,
) : ViewModel() {

    /** Null while loading. */
    val cards: StateFlow<List<RuleCardState>?> = combine(repository.rules, catalog.labels, everyMinute()) { rules, labels, _ ->
        val now = clock.stamp()
        rules.map { stored ->
            val rule = stored.advanced(now)
            RuleCardState(
                rule = rule,
                apps = rule.targetPackages
                    .map { RuleApp(it, labels[it] ?: it) }
                    .sortedBy { it.label.lowercase() },
                lockEndsAt = rule.lock?.endsAtTrusted(now.trusted),
            )
        }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _problems = Channel<RuleProblem>(Channel.BUFFERED)
    val problems: Flow<RuleProblem> = _problems.receiveAsFlow()

    fun setEnabled(ruleId: Long, enabled: Boolean) {
        viewModelScope.launch {
            val check = manager.setEnabled(ruleId, enabled)
            if (check is RuleCheck.Rejected) _problems.send(check.problem)
        }
    }

    /** Lock end times and "locked" badges move on as time passes. */
    private fun everyMinute() = flow {
        while (true) {
            emit(Unit)
            delay(60_000)
        }
    }
}
