package com.fudoshin.app.ui.filter

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fudoshin.app.data.repository.AdultFilterManager
import com.fudoshin.app.data.repository.CountdownKeeper
import com.fudoshin.app.data.settings.SettingsRepository
import com.fudoshin.app.domain.filter.FilterGuard
import com.fudoshin.app.domain.model.FilterStatus
import com.fudoshin.app.service.DnsFilterMonitor
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AdultFilterViewModel @Inject constructor(
    private val monitor: DnsFilterMonitor,
    private val settings: SettingsRepository,
    private val filterManager: AdultFilterManager,
    countdowns: CountdownKeeper,
) : ViewModel() {

    val status: StateFlow<FilterStatus> = monitor.status

    /** Null until loaded. */
    val guard: StateFlow<FilterGuard?> = filterManager.guard
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        // Releases a finished 24-hour delay even if the accessibility service isn't running.
        viewModelScope.launch { countdowns.advanceAll() }
    }

    fun startTurnOff() {
        viewModelScope.launch { filterManager.startTurnOff() }
    }

    fun cancelTurnOff() {
        viewModelScope.launch { filterManager.cancelTurnOff() }
    }

    fun refresh() = monitor.refresh()

    /**
     * The user tapped Done with the filter on, after reading that it's guarded
     * (docs/DECISIONS.md D1). Only then does Fudoshin start guarding it, so just
     * opening this screen never commits anyone to the 24-hour turn-off delay.
     */
    fun confirmOn(then: () -> Unit) {
        viewModelScope.launch {
            if (monitor.status.value == FilterStatus.ON) settings.setAdultFilterEnabled(true)
            then()
        }
    }
}
