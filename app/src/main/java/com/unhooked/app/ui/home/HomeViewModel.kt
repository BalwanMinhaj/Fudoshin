package com.unhooked.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.unhooked.app.data.repository.EmergencyExitRepository
import com.unhooked.app.domain.exits.EmergencyExits
import com.unhooked.app.domain.model.FilterStatus
import com.unhooked.app.domain.time.TrustedClock
import com.unhooked.app.service.DnsFilterMonitor
import com.unhooked.app.service.permissions.PermissionChecker
import com.unhooked.app.service.permissions.missingRequired
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.ZoneId
import javax.inject.Inject

data class HomeState(
    val protectionMissing: Boolean = false,
    val filterOn: Boolean = false,
    val exitsLeft: Int = EmergencyExits.PER_MONTH,
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val permissions: PermissionChecker,
    dnsFilterMonitor: DnsFilterMonitor,
    exitRepository: EmergencyExitRepository,
    clock: TrustedClock,
) : ViewModel() {

    val state: StateFlow<HomeState> = combine(
        permissions.statuses,
        dnsFilterMonitor.status,
        exitRepository.logs,
    ) { statuses, filter, logs ->
        HomeState(
            protectionMissing = statuses.missingRequired.isNotEmpty(),
            filterOn = filter == FilterStatus.ON,
            exitsLeft = EmergencyExits.exitsLeft(logs, clock.now(), ZoneId.systemDefault()),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeState())

    fun refresh() = permissions.refresh()
}
