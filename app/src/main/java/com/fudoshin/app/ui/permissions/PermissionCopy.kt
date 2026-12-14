package com.fudoshin.app.ui.permissions

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccessibilityNew
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.FilterAlt
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.QueryStats
import androidx.compose.ui.graphics.vector.ImageVector
import com.fudoshin.app.R
import com.fudoshin.app.service.permissions.PermissionKind

/** The words and icon for each permission, on the checklist and its disclosure screen. */
data class PermissionCopy(
    @param:StringRes val name: Int,
    @param:StringRes val short: Int,
    val icon: ImageVector,
    @param:StringRes val title: Int = 0,
    @param:StringRes val uses: Int = 0,
    @param:StringRes val why: Int = 0,
    @param:StringRes val next: Int = 0,
)

val PermissionKind.copy: PermissionCopy
    get() = when (this) {
        PermissionKind.ACCESSIBILITY -> PermissionCopy(
            R.string.perm_accessibility_name, R.string.perm_accessibility_short, Icons.Outlined.AccessibilityNew,
            R.string.disclosure_accessibility_title, R.string.disclosure_accessibility_uses,
            R.string.disclosure_accessibility_why, R.string.disclosure_accessibility_next,
        )
        PermissionKind.USAGE_ACCESS -> PermissionCopy(
            R.string.perm_usage_name, R.string.perm_usage_short, Icons.Outlined.QueryStats,
            R.string.disclosure_usage_title, R.string.disclosure_usage_uses,
            R.string.disclosure_usage_why, R.string.disclosure_usage_next,
        )
        PermissionKind.DEVICE_ADMIN -> PermissionCopy(
            R.string.perm_admin_name, R.string.perm_admin_short, Icons.Outlined.AdminPanelSettings,
            R.string.disclosure_admin_title, R.string.disclosure_admin_uses,
            R.string.disclosure_admin_why, R.string.disclosure_admin_next,
        )
        // Has its own setup screen instead of a disclosure.
        PermissionKind.ADULT_FILTER -> PermissionCopy(
            R.string.perm_filter_name, R.string.perm_filter_short, Icons.Outlined.FilterAlt,
        )
        PermissionKind.NOTIFICATIONS -> PermissionCopy(
            R.string.perm_notifications_name, R.string.perm_notifications_short, Icons.Outlined.Notifications,
            R.string.disclosure_notifications_title, R.string.disclosure_notifications_uses,
            R.string.disclosure_notifications_why, R.string.disclosure_notifications_next,
        )
        PermissionKind.BATTERY -> PermissionCopy(
            R.string.perm_battery_name, R.string.perm_battery_short, Icons.Outlined.BatteryChargingFull,
            R.string.disclosure_battery_title, R.string.disclosure_battery_uses,
            R.string.disclosure_battery_why, R.string.disclosure_battery_next,
        )
    }
