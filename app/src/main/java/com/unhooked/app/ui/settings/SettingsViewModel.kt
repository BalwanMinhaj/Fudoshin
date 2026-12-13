package com.unhooked.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.unhooked.app.domain.model.FilterStatus
import com.unhooked.app.service.DnsFilterMonitor
import com.unhooked.app.service.permissions.PermissionChecker
import com.unhooked.app.service.permissions.missingRequired
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class SettingsState(
    val protectionMissing: Boolean = false,
    val filterOn: Boolean = false,
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val permissions: PermissionChecker,
    dnsFilterMonitor: DnsFilterMonitor,
) : ViewModel() {

    val state: StateFlow<SettingsState> = combine(permissions.statuses, dnsFilterMonitor.status) { statuses, filter ->
        SettingsState(
            protectionMissing = statuses.missingRequired.isNotEmpty(),
            filterOn = filter == FilterStatus.ON,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsState())

    fun refresh() = permissions.refresh()
}
