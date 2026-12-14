package com.fudoshin.app.ui.settings

import com.fudoshin.app.domain.exits.EmergencyExits
import com.fudoshin.app.data.repository.ExitState
import com.fudoshin.app.data.repository.EmergencyExitManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fudoshin.app.data.repository.AdultFilterManager
import com.fudoshin.app.domain.filter.FilterGuard
import com.fudoshin.app.domain.model.FilterStatus
import com.fudoshin.app.service.DnsFilterMonitor
import com.fudoshin.app.service.permissions.PermissionChecker
import com.fudoshin.app.service.permissions.missingRequired
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class SettingsState(
    val protectionMissing: Boolean = false,
    val filterOn: Boolean = false,
    val filterGuard: FilterGuard = FilterGuard.NotEnabled,
    val exits: ExitState = ExitState(left = EmergencyExits.PER_MONTH, pauseUntilTrusted = null),
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val permissions: PermissionChecker,
    dnsFilterMonitor: DnsFilterMonitor,
    filterManager: AdultFilterManager,
    exitManager: EmergencyExitManager,
) : ViewModel() {

    val state: StateFlow<SettingsState> = combine(
        permissions.statuses,
        dnsFilterMonitor.status,
        filterManager.guard,
        exitManager.state,
    ) { statuses, filter, guard, exits ->
        SettingsState(
            protectionMissing = statuses.missingRequired.isNotEmpty(),
            filterOn = filter == FilterStatus.ON,
            filterGuard = guard,
            exits = exits,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsState())

    fun refresh() = permissions.refresh()
}
