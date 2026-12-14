package com.fudoshin.app.ui.permissions

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fudoshin.app.service.permissions.PermissionChecker
import com.fudoshin.app.service.permissions.PermissionIntents
import com.fudoshin.app.service.permissions.PermissionKind
import com.fudoshin.app.service.permissions.PermissionStatus
import com.fudoshin.app.service.tamper.AppInfoPass
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class PermissionsViewModel @Inject constructor(
    private val checker: PermissionChecker,
    private val appInfoPass: AppInfoPass,
) : ViewModel() {

    val statuses: StateFlow<List<PermissionStatus>?> = checker.statuses
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun refresh() = checker.refresh()

    /** App info for "Allow restricted settings"; it stays open for a while even during protection. */
    fun openAppInfo(context: Context, kind: PermissionKind) {
        appInfoPass.open(kind)
        PermissionIntents.openAppInfo(context)
    }

    fun isGranted(statuses: List<PermissionStatus>?, kind: PermissionKind): Boolean =
        statuses?.firstOrNull { it.kind == kind }?.granted == true
}
