package com.unhooked.app.ui.permissions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.unhooked.app.service.permissions.PermissionChecker
import com.unhooked.app.service.permissions.PermissionKind
import com.unhooked.app.service.permissions.PermissionStatus
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class PermissionsViewModel @Inject constructor(
    private val checker: PermissionChecker,
) : ViewModel() {

    val statuses: StateFlow<List<PermissionStatus>?> = checker.statuses
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun refresh() = checker.refresh()

    fun isGranted(statuses: List<PermissionStatus>?, kind: PermissionKind): Boolean =
        statuses?.firstOrNull { it.kind == kind }?.granted == true
}
