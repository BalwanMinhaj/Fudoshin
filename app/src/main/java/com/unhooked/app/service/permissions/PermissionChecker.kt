package com.unhooked.app.service.permissions

import android.Manifest
import android.app.AppOpsManager
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.unhooked.app.domain.model.FilterStatus
import com.unhooked.app.service.BlockerAccessibilityService
import com.unhooked.app.service.DnsFilterMonitor
import com.unhooked.app.service.UnhookedDeviceAdminReceiver
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Reads whether each permission is granted. Android doesn't announce most of these changes, so
 * screens call [refresh] when they resume (e.g. after returning from Settings). The adult filter
 * updates live from [DnsFilterMonitor].
 */
@Singleton
class PermissionChecker @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val dnsFilterMonitor: DnsFilterMonitor,
) {
    private val polled = MutableStateFlow(readPolled())

    val statuses: Flow<List<PermissionStatus>> = combine(polled, dnsFilterMonitor.status) { granted, filter ->
        PermissionKind.entries.map { kind ->
            val isGranted = if (kind == PermissionKind.ADULT_FILTER) filter == FilterStatus.ON else granted.getValue(kind)
            PermissionStatus(kind, isGranted)
        }
    }

    fun refresh() {
        dnsFilterMonitor.refresh()
        polled.value = readPolled()
    }

    /** Permissions Android reports as not granted right now (the filter excluded). */
    fun missingNow(): Set<PermissionKind> = readPolled().filterValues { !it }.keys

    private fun readPolled(): Map<PermissionKind, Boolean> = mapOf(
        PermissionKind.ACCESSIBILITY to isAccessibilityEnabled(),
        PermissionKind.USAGE_ACCESS to hasUsageAccess(),
        PermissionKind.DEVICE_ADMIN to isDeviceAdminActive(),
        PermissionKind.NOTIFICATIONS to notificationsAllowed(),
        PermissionKind.BATTERY to ignoresBatteryOptimizations(),
    )

    private fun isAccessibilityEnabled(): Boolean {
        val enabled = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
        ) ?: return false
        val ours = ComponentName(context, BlockerAccessibilityService::class.java)
        return enabled.split(':').any { ComponentName.unflattenFromString(it) == ours }
    }

    // Still the only check that works from Android 10 up; deprecated on newer SDKs without a
    // replacement that covers minSdk 29.
    @Suppress("DEPRECATION")
    private fun hasUsageAccess(): Boolean {
        val appOps = context.getSystemService(AppOpsManager::class.java)
        val mode = appOps.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        return if (mode == AppOpsManager.MODE_DEFAULT) {
            context.checkCallingOrSelfPermission(Manifest.permission.PACKAGE_USAGE_STATS) == PackageManager.PERMISSION_GRANTED
        } else {
            mode == AppOpsManager.MODE_ALLOWED
        }
    }

    private fun isDeviceAdminActive(): Boolean {
        val dpm = context.getSystemService(DevicePolicyManager::class.java)
        return dpm.isAdminActive(UnhookedDeviceAdminReceiver.component(context))
    }

    private fun notificationsAllowed(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }

    private fun ignoresBatteryOptimizations(): Boolean =
        context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)
}
