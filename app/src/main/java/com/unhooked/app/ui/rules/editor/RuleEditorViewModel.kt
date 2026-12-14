package com.unhooked.app.ui.rules.editor

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.unhooked.app.data.apps.AppCatalog
import com.unhooked.app.data.apps.InstalledApp
import com.unhooked.app.data.repository.RuleManager
import com.unhooked.app.data.repository.RuleRepository
import com.unhooked.app.domain.filter.FilterGuard
import com.unhooked.app.domain.model.ALL_WEEKDAYS
import com.unhooked.app.domain.model.Rule
import com.unhooked.app.domain.model.RuleType
import com.unhooked.app.domain.rules.EditOutcome
import com.unhooked.app.domain.rules.RuleCheck
import com.unhooked.app.domain.rules.RuleEdits
import com.unhooked.app.domain.rules.RuleEdits.advanced
import com.unhooked.app.domain.rules.RuleProblem
import com.unhooked.app.domain.time.TrustedClock
import com.unhooked.app.service.DnsFilterMonitor
import com.unhooked.app.service.usage.UsageStatsReader
import com.unhooked.app.ui.format.Formats
import com.unhooked.app.ui.navigation.RuleEditorRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import javax.inject.Inject

/** The editor's steps, in order (spec §5.2: type → apps → configure → lock → save). */
enum class EditorStep { TYPE, APPS, CONFIGURE, FINISH }

/** What the user is building. Turned into a [Rule] for checking and saving. */
data class RuleDraft(
    val type: RuleType? = null,
    val packages: Set<String> = emptySet(),
    val limitMinutes: Int = DEFAULT_LIMIT,
    val startMinute: Int = 22 * 60,
    val endMinute: Int = 7 * 60,
    val weekdays: Set<DayOfWeek> = ALL_WEEKDAYS,
    /** Empty means "use the apps' names". */
    val name: String = "",
    val lockOn: Boolean = false,
    val lockDays: Int = DEFAULT_LOCK_DAYS,
) {
    val addLockMs: Long get() = if (lockOn) lockDays * RuleEdits.DAY_MS else 0

    fun toRule(name: String, enabled: Boolean): Rule {
        val type = requireNotNull(type)
        val timed = type != RuleType.DAILY_LIMIT
        return Rule(
            name = name,
            type = type,
            targetPackages = packages,
            dailyLimitMinutes = if (timed) null else limitMinutes,
            startMinuteOfDay = if (timed) startMinute else null,
            endMinuteOfDay = if (timed) endMinute else null,
            weekdays = weekdays,
            enabled = enabled,
        )
    }

    companion object {
        const val DEFAULT_LIMIT = 30
        const val DEFAULT_LOCK_DAYS = 7

        fun from(rule: Rule, nameIsAuto: Boolean) = RuleDraft(
            type = rule.type,
            packages = rule.targetPackages,
            limitMinutes = rule.dailyLimitMinutes ?: DEFAULT_LIMIT,
            startMinute = rule.startMinuteOfDay ?: (22 * 60),
            endMinute = rule.endMinuteOfDay ?: (7 * 60),
            weekdays = rule.weekdays,
            name = if (nameIsAuto) "" else rule.name,
        )
    }
}

data class EditorState(
    val loading: Boolean = true,
    val ruleId: Long = 0,
    val step: EditorStep = EditorStep.TYPE,
    val draft: RuleDraft = RuleDraft(),
    /** The rule as stored, lock counted down to when the editor opened. Null for a new rule. */
    val stored: Rule? = null,
    /** Trusted millis when the current lock ends, or null. */
    val lockEndsAt: Long? = null,
    /** Trusted millis the lock would end at if saved now, when adding or extending a lock. */
    val newLockEndsAt: Long? = null,
    val apps: List<InstalledApp>? = null,
    val lastUsed: Map<String, Long> = emptyMap(),
    /** The first thing that would stop this rule from saving, or null. */
    val problem: RuleProblem? = null,
    val saving: Boolean = false,
    /** Saved or deleted: close the editor. */
    val done: Boolean = false,
    /** The adult filter works (or can't be checked), so a new lock may start (spec §7.4). */
    val filterOk: Boolean = true,
    /** USB debugging is on, which can get past protection (D3). */
    val adbOn: Boolean = false,
) {
    /** A lock can be turned on: the rule is already locked (extending), or the filter is on. */
    val canLock: Boolean get() = isLocked || filterOk

    val isNew: Boolean get() = ruleId == 0L
    val isLocked: Boolean get() = lockEndsAt != null

    /** App names for [packages], sorted, for plain-words descriptions. */
    fun labelsOf(packages: Set<String>): List<String> {
        val byPackage = apps.orEmpty().associate { it.packageName to it.label }
        return packages.map { byPackage[it] ?: it }.sortedBy { it.lowercase() }
    }

    /** The problem to show on [step], if it belongs to this step or an earlier one. */
    val stepProblem: RuleProblem? get() = problem?.takeIf { it.step <= step }

    val canGoNext: Boolean
        get() = when (step) {
            EditorStep.TYPE -> draft.type != null && stepProblem == null
            else -> stepProblem == null && !saving
        }
}

/** The step where the user can fix each problem. */
val RuleProblem.step: EditorStep
    get() = when (this) {
        RuleProblem.LOCKED_TYPE_CHANGED -> EditorStep.TYPE
        RuleProblem.NO_APPS, RuleProblem.LOCKED_APPS_REMOVED -> EditorStep.APPS
        RuleProblem.LOCKED_LOCK_SHORTENED, RuleProblem.LOCKED_CANNOT_DELETE, RuleProblem.FILTER_OFF -> EditorStep.FINISH
        else -> EditorStep.CONFIGURE
    }

@HiltViewModel
class RuleEditorViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    @param:ApplicationContext private val context: Context,
    private val repository: RuleRepository,
    private val manager: RuleManager,
    private val catalog: AppCatalog,
    private val usage: UsageStatsReader,
    private val clock: TrustedClock,
    filter: DnsFilterMonitor,
) : ViewModel() {

    private val ruleId = savedStateHandle.toRoute<RuleEditorRoute>().ruleId
    private val _state = MutableStateFlow(EditorState(ruleId = ruleId))
    val state: StateFlow<EditorState> = _state.asStateFlow()

    init {
        viewModelScope.launch { load() }
        viewModelScope.launch {
            filter.status.collect { status ->
                val ok = FilterGuard.allowsStartingProtection(status)
                _state.update { it.copy(filterOk = ok) }
                if (!ok && !_state.value.isLocked && _state.value.draft.lockOn) setLockOn(false)
            }
        }
    }

    private suspend fun load() {
        val apps = catalog.installedApps()
        val lastUsed = usage.lastUsed()
        val now = clock.stamp()
        val stored = if (ruleId != 0L) repository.get(ruleId)?.advanced(now) else null
        if (ruleId != 0L && stored == null) {
            _state.update { it.copy(done = true) }
            return
        }
        val draft = stored?.let { RuleDraft.from(it, nameIsAuto = it.name == defaultName(it.targetPackages, apps)) } ?: RuleDraft()
        _state.update {
            it.copy(
                loading = false,
                stored = stored,
                lockEndsAt = stored?.lock?.endsAtTrusted(now.trusted),
                apps = apps,
                lastUsed = lastUsed,
            )
        }
        setDraft(draft)
    }

    fun selectType(type: RuleType) {
        val current = _state.value
        if (current.isLocked && type != current.stored?.type) return
        val draft = current.draft
        if (draft.type == type) return
        val stored = current.stored
        val next = when {
            // Back to the rule's own type: restore its times.
            stored?.type == type -> draft.copy(
                type = type,
                limitMinutes = stored.dailyLimitMinutes ?: RuleDraft.DEFAULT_LIMIT,
                startMinute = stored.startMinuteOfDay ?: draft.startMinute,
                endMinute = stored.endMinuteOfDay ?: draft.endMinute,
            )
            type == RuleType.SCHEDULE -> draft.copy(type = type, startMinute = 22 * 60, endMinute = 7 * 60)
            type == RuleType.ALLOWED_WINDOW -> draft.copy(type = type, startMinute = 18 * 60, endMinute = 19 * 60)
            else -> draft.copy(type = type)
        }
        setDraft(next)
    }

    fun toggleApp(packageName: String, checked: Boolean) = editDraft {
        // A locked rule's apps can't be removed; the picker greys them out too.
        if (!checked && packageName in lockedApps()) it else it.copy(packages = if (checked) it.packages + packageName else it.packages - packageName)
    }

    fun setLimit(minutes: Int) = editDraft { it.copy(limitMinutes = minutes) }

    fun setStart(minute: Int) = editDraft { it.copy(startMinute = minute) }

    fun setEnd(minute: Int) = editDraft { it.copy(endMinute = minute) }

    fun toggleDay(day: DayOfWeek) = editDraft {
        val locked = _state.value.stored?.takeIf { _state.value.isLocked }?.weekdays.orEmpty()
        when {
            day !in it.weekdays -> it.copy(weekdays = it.weekdays + day)
            day in locked -> it
            else -> it.copy(weekdays = it.weekdays - day)
        }
    }

    fun setName(name: String) = editDraft { it.copy(name = name.take(MAX_NAME)) }

    fun setLockOn(on: Boolean) {
        if (on && !_state.value.canLock) return
        if (on) _state.update { it.copy(adbOn = adbOn()) }
        editDraft { it.copy(lockOn = on) }
    }

    private fun adbOn(): Boolean =
        android.provider.Settings.Global.getInt(context.contentResolver, android.provider.Settings.Global.ADB_ENABLED, 0) == 1

    fun setLockDays(days: Int) = editDraft { it.copy(lockDays = days.coerceIn(1, RuleEdits.MAX_LOCK_DAYS)) }

    fun next() {
        val current = _state.value
        if (!current.canGoNext) return
        if (current.step == EditorStep.FINISH) save() else _state.update { it.copy(step = EditorStep.entries[it.step.ordinal + 1]) }
    }

    /** @return false when already on the first step, so the screen should close. */
    fun back(): Boolean {
        val step = _state.value.step
        if (step == EditorStep.TYPE) return false
        _state.update { it.copy(step = EditorStep.entries[step.ordinal - 1]) }
        return true
    }

    fun save() {
        val current = _state.value
        val type = current.draft.type ?: return
        if (current.saving) return
        _state.update { it.copy(saving = true) }
        viewModelScope.launch {
            val rule = current.draft.copy(type = type).toRule(nameFor(current.draft), enabled = current.stored?.enabled ?: true)
            when (val result = manager.save(ruleId, rule, current.draft.addLockMs)) {
                is RuleManager.SaveResult.Saved -> _state.update { it.copy(saving = false, done = true) }
                is RuleManager.SaveResult.Rejected -> _state.update { it.copy(saving = false, problem = result.problem) }
            }
        }
    }

    fun delete() {
        if (ruleId == 0L) return
        viewModelScope.launch {
            when (val check = manager.delete(ruleId)) {
                RuleCheck.Ok -> _state.update { it.copy(done = true) }
                is RuleCheck.Rejected -> _state.update { it.copy(problem = check.problem) }
            }
        }
    }

    /** The name a rule gets when the user leaves the field empty. */
    fun defaultName(packages: Set<String>, apps: List<InstalledApp>? = _state.value.apps): String {
        val labels = apps.orEmpty().associate { it.packageName to it.label }
        return Formats.from(context).ruleName(packages.map { labels[it] ?: it }.sortedBy { it.lowercase() })
    }

    private fun nameFor(draft: RuleDraft): String = draft.name.trim().ifEmpty { defaultName(draft.packages) }

    private fun lockedApps(): Set<String> {
        val current = _state.value
        return if (current.isLocked) current.stored?.targetPackages.orEmpty() else emptySet()
    }

    private inline fun editDraft(change: (RuleDraft) -> RuleDraft) = setDraft(change(_state.value.draft))

    /** Applies a change and re-checks it, the same way saving will. */
    private fun setDraft(draft: RuleDraft) {
        val current = _state.value
        val type = draft.type
        if (type == null) {
            _state.update { it.copy(draft = draft, problem = null, newLockEndsAt = null) }
            return
        }
        val now = clock.stamp()
        val outcome = RuleEdits.save(
            stored = current.stored,
            edited = draft.toRule(nameFor(draft), enabled = current.stored?.enabled ?: true),
            addLockMs = draft.addLockMs,
            now = now,
        )
        val problem = (outcome as? EditOutcome.Rejected)?.problem
        val newLockEndsAt = if (draft.lockOn) (outcome as? EditOutcome.Ok)?.rule?.lock?.endsAtTrusted(now.trusted) else null
        _state.update { it.copy(draft = draft, problem = problem, newLockEndsAt = newLockEndsAt) }
    }

    private companion object {
        const val MAX_NAME = 60
    }
}
