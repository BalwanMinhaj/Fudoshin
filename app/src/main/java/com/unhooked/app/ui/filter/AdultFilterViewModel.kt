package com.unhooked.app.ui.filter

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.unhooked.app.data.settings.SettingsRepository
import com.unhooked.app.domain.model.FilterStatus
import com.unhooked.app.service.DnsFilterMonitor
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AdultFilterViewModel @Inject constructor(
    private val monitor: DnsFilterMonitor,
    private val settings: SettingsRepository,
) : ViewModel() {

    val status: StateFlow<FilterStatus> = monitor.status

    fun refresh() = monitor.refresh()

    /**
     * The user tapped Done with the filter on, after reading that it's guarded
     * (docs/DECISIONS.md D1). Only then does Unhooked start guarding it, so just
     * opening this screen never commits anyone to the 24-hour turn-off delay.
     */
    fun confirmOn(then: () -> Unit) {
        viewModelScope.launch {
            if (monitor.status.value == FilterStatus.ON) settings.setAdultFilterEnabled(true)
            then()
        }
    }
}
