package com.unhooked.app.ui.coldturkey

import android.content.Context
import android.provider.Settings
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.unhooked.app.data.apps.AppCatalog
import com.unhooked.app.data.apps.InstalledApp
import com.unhooked.app.data.repository.ColdTurkeyManager
import com.unhooked.app.domain.coldturkey.ColdTurkeyEdits
import com.unhooked.app.domain.coldturkey.ColdTurkeyOutcome
import com.unhooked.app.domain.coldturkey.ColdTurkeyProblem
import com.unhooked.app.domain.filter.FilterGuard
import com.unhooked.app.domain.model.ColdTurkey
import com.unhooked.app.domain.model.ColdTurkeyMode
import com.unhooked.app.domain.time.TrustedClock
import com.unhooked.app.service.DnsFilterMonitor
import com.unhooked.app.service.usage.UsageStatsReader
import com.unhooked.app.ui.navigation.ColdTurkeyRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class ColdTurkeyStep { MODE, APPS, DURATION, REVIEW }

/** Duration presets (spec §5.2), in minutes. */
val START_PRESETS = listOf(60, 3 * 60, 24 * 60, 3 * 24 * 60, 7 * 24 * 60, 30 * 24 * 60)

/** Time that can be added to a running one. 0 = only add apps. */
val EXTEND_PRESETS = listOf(0, 60, 3 * 60, 24 * 60, 3 * 24 * 60, 7 * 24 * 60)

data class ColdTurkeyState(
    val loading: Boolean = true,
    val extending: Boolean = false,
    /** The running one, when extending. Counted down to when the screen opened. */
    val current: ColdTurkey? = null,
    val step: ColdTurkeyStep = ColdTurkeyStep.MODE,
    val mode: ColdTurkeyMode = ColdTurkeyMode.SELECTED,
    val packages: Set<String> = emptySet(),
    /** A preset in minutes, or null for a custom duration. */
    val presetMinutes: Int? = 60,
    val customDays: Int = 0,
    val customHours: Int = 2,
    val apps: List<InstalledApp>? = null,
    val lastUsed: Map<String, Long> = emptyMap(),
    /** USB debugging is on, which can get past protection (D3). */
    val adbOn: Boolean = false,
    /** The adult filter works (or can't be checked), so a cold turkey may start (spec §7.4). */
    val filterOk: Boolean = true,
    val problem: ColdTurkeyProblem? = null,
    val working: Boolean = false,
    val done: Boolean = false,
) {
    /** Steps shown: extending skips the mode, which can't change. */
    val steps: List<ColdTurkeyStep>
        get() = if (extending) listOf(ColdTurkeyStep.APPS, ColdTurkeyStep.DURATION, ColdTurkeyStep.REVIEW) else ColdTurkeyStep.entries

    /** The duration to start with, or the time to add when extending. */
    val durationMs: Long
        get() = (presetMinutes?.toLong() ?: (customDays * 24L * 60 + customHours * 60L)) * 60_000L

    /** Apps the picker can't untick: when extending "selected apps", the ones already blocked. */
    val lockedApps: Set<String>
        get() = if (extending && mode == ColdTurkeyMode.SELECTED) current?.packages.orEmpty() else emptySet()

    /** The picker's list. Extending "everything except" can only remove allowed apps. */
    val pickerApps: List<InstalledApp>?
        get() = if (extending && mode == ColdTurkeyMode.ALLOWLIST) {
            apps?.filter { it.packageName in current?.packages.orEmpty() }
        } else {
            apps
        }

    /** The first thing wrong with the choices so far, up to [step]. */
    val stepProblem: ColdTurkeyProblem?
        get() {
            if (!extending && !filterOk) return ColdTurkeyProblem.FILTER_OFF
            val index = steps.indexOf(step)
            fun reached(s: ColdTurkeyStep) = steps.indexOf(s).let { it in 0..index }
            if (reached(ColdTurkeyStep.APPS) && !extending && mode == ColdTurkeyMode.SELECTED && packages.isEmpty()) {
                return ColdTurkeyProblem.NO_APPS
            }
            if (reached(ColdTurkeyStep.DURATION)) {
                val range = if (extending) 0L..ColdTurkeyEdits.MAX_DURATION_MS else ColdTurkeyEdits.MIN_DURATION_MS..ColdTurkeyEdits.MAX_DURATION_MS
                if (durationMs !in range) return ColdTurkeyProblem.BAD_DURATION
            }
            return problem?.takeIf { step == ColdTurkeyStep.REVIEW }
        }

    /** Extending with no time and no apps added changes nothing. */
    val nothingToAdd: Boolean
        get() = extending && durationMs == 0L && packages == current?.packages

    val canGoNext: Boolean get() = !loading && !working && stepProblem == null && !(step == ColdTurkeyStep.REVIEW && nothingToAdd)
}

@HiltViewModel
class ColdTurkeyViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    @param:ApplicationContext private val context: Context,
    private val manager: ColdTurkeyManager,
    private val catalog: AppCatalog,
    private val usage: UsageStatsReader,
    private val clock: TrustedClock,
    filter: DnsFilterMonitor,
) : ViewModel() {

    private val extend = savedStateHandle.toRoute<ColdTurkeyRoute>().extend
    private val _state = MutableStateFlow(ColdTurkeyState(extending = extend))
    val state: StateFlow<ColdTurkeyState> = _state.asStateFlow()

    init {
        viewModelScope.launch { load() }
        viewModelScope.launch {
            filter.status.collect { status -> _state.update { it.copy(filterOk = FilterGuard.allowsStartingProtection(status)) } }
        }
    }

    private suspend fun load() {
        val apps = catalog.installedApps()
        val lastUsed = usage.lastUsed()
        val current = manager.current()
        if (extend && current == null) {
            _state.update { it.copy(done = true) }
            return
        }
        _state.update {
            if (current != null && extend) {
                it.copy(
                    loading = false,
                    current = current,
                    mode = current.mode,
                    packages = current.packages,
                    step = ColdTurkeyStep.APPS,
                    presetMinutes = 0,
                    apps = apps,
                    lastUsed = lastUsed,
                    adbOn = adbOn(),
                )
            } else {
                it.copy(loading = false, apps = apps, lastUsed = lastUsed, adbOn = adbOn())
            }
        }
    }

    fun setMode(mode: ColdTurkeyMode) {
        if (_state.value.extending) return
        _state.update { if (it.mode == mode) it else it.copy(mode = mode, packages = emptySet(), problem = null) }
    }

    fun toggleApp(packageName: String, checked: Boolean) {
        _state.update { state ->
            if (packageName in state.lockedApps && !checked) return@update state
            // Extending "everything except" can only remove allowed apps, not add.
            if (state.extending && state.mode == ColdTurkeyMode.ALLOWLIST && checked && packageName !in state.current?.packages.orEmpty()) {
                return@update state
            }
            state.copy(packages = if (checked) state.packages + packageName else state.packages - packageName, problem = null)
        }
    }

    fun setPreset(minutes: Int?) = _state.update { it.copy(presetMinutes = minutes, problem = null) }

    fun setCustom(days: Int, hours: Int) = _state.update { it.copy(customDays = days.coerceIn(0, 30), customHours = hours.coerceIn(0, 23), problem = null) }

    fun next() {
        val state = _state.value
        if (!state.canGoNext) return
        val index = state.steps.indexOf(state.step)
        if (index < state.steps.lastIndex) {
            _state.update { it.copy(step = state.steps[index + 1], adbOn = adbOn()) }
        }
    }

    /** Returns false when already on the first step. */
    fun back(): Boolean {
        val state = _state.value
        val index = state.steps.indexOf(state.step)
        if (index <= 0) return false
        _state.update { it.copy(step = state.steps[index - 1], problem = null) }
        return true
    }

    /** Called after the 5-second hold. */
    fun confirm() {
        val state = _state.value
        if (state.working || state.stepProblem != null) return
        _state.update { it.copy(working = true) }
        viewModelScope.launch {
            val outcome = if (state.extending) {
                manager.extend(state.packages, state.durationMs)
            } else {
                manager.start(state.mode, state.packages, state.durationMs)
            }
            _state.update {
                when (outcome) {
                    is ColdTurkeyOutcome.Ok -> it.copy(working = false, done = true)
                    is ColdTurkeyOutcome.Rejected -> it.copy(working = false, problem = outcome.problem)
                }
            }
        }
    }

    /** Trusted time the cold turkey would end if confirmed now. */
    fun endsAt(): Long {
        val state = _state.value
        val now = clock.now()
        val remaining = if (state.extending) state.current?.countdown?.remainingMs ?: 0 else 0
        return now + remaining + state.durationMs
    }

    fun labelsOf(packages: Set<String>): List<String> {
        val byPackage = _state.value.apps.orEmpty().associate { it.packageName to it.label }
        return packages.map { byPackage[it] ?: it }.sortedBy { it.lowercase() }
    }

    private fun adbOn(): Boolean =
        Settings.Global.getInt(context.contentResolver, Settings.Global.ADB_ENABLED, 0) == 1
}
