package com.fudoshin.app.service.permissions

import android.annotation.SuppressLint
import android.app.Activity
import android.app.admin.DevicePolicyManager
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import com.fudoshin.app.R
import com.fudoshin.app.domain.filter.FilterConfig
import com.fudoshin.app.service.BlockerAccessibilityService
import com.fudoshin.app.service.FudoshinDeviceAdminReceiver

/** Opens the system screen where each permission is granted. Notifications use the runtime prompt instead. */
object PermissionIntents {

    fun open(context: Context, kind: PermissionKind) {
        when (kind) {
            PermissionKind.ACCESSIBILITY -> openAccessibility(context)
            PermissionKind.USAGE_ACCESS -> startFirst(
                context,
                Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, packageUri(context)),
                Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS),
            )
            PermissionKind.DEVICE_ADMIN -> startFirst(
                context,
                Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                    .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, FudoshinDeviceAdminReceiver.component(context))
                    .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, context.getString(R.string.device_admin_explanation)),
            )
            PermissionKind.ADULT_FILTER -> openNetworkSettings(context)
            PermissionKind.NOTIFICATIONS -> startFirst(
                context,
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
            )
            PermissionKind.BATTERY -> requestIgnoreBatteryOptimizations(context)
        }
    }

    /** Network & internet, where Private DNS lives (spec §7.4). */
    fun openNetworkSettings(context: Context) {
        startFirst(context, Intent(Settings.ACTION_WIRELESS_SETTINGS), Intent(Settings.ACTION_SETTINGS))
    }

    /** App info, for "Allow restricted settings" on sideloaded installs (spec §6). */
    fun openAppInfo(context: Context) {
        startFirst(context, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri(context)))
    }

    fun copyFilterHostname(context: Context) {
        val clipboard = context.getSystemService(ClipboardManager::class.java)
        clipboard.setPrimaryClip(ClipData.newPlainText(FilterConfig.PRIVATE_DNS_HOST, FilterConfig.PRIVATE_DNS_HOST))
    }

    /**
     * The Accessibility list. The fragment-args extras make Pixel and AOSP Settings scroll to and
     * highlight Fudoshin's row; other phones ignore them.
     */
    private fun openAccessibility(context: Context) {
        val component = ComponentName(context, BlockerAccessibilityService::class.java).flattenToString()
        val highlight = Bundle().apply { putString(SETTINGS_FRAGMENT_ARGS_KEY, component) }
        startFirst(
            context,
            Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                .putExtra(SETTINGS_FRAGMENT_ARGS_KEY, component)
                .putExtra(SETTINGS_SHOW_FRAGMENT_ARGS, highlight),
        )
    }

    private const val SETTINGS_FRAGMENT_ARGS_KEY = ":settings:fragment_args_key"
    private const val SETTINGS_SHOW_FRAGMENT_ARGS = ":settings:show_fragment_args"

    // Fudoshin's core function (blocking) stops if Android kills it; spec §6 asks for this exemption.
    @SuppressLint("BatteryLife")
    private fun requestIgnoreBatteryOptimizations(context: Context) {
        startFirst(
            context,
            Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, packageUri(context)),
            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
        )
    }

    private fun packageUri(context: Context): Uri = Uri.fromParts("package", context.packageName, null)

    /**
     * Starts the first intent a screen exists for. Phone makers sometimes remove or rename screens.
     *
     * From a screen, the intent opens in Fudoshin's own task. Android's device admin prompt closes
     * itself at once, with no message, when it's started as a new task, so only callers that aren't
     * screens (such as a ViewModel's application context) get FLAG_ACTIVITY_NEW_TASK.
     */
    private fun startFirst(context: Context, vararg intents: Intent) {
        val activity = context.findActivity()
        for (intent in intents) {
            try {
                if (activity != null) {
                    activity.startActivity(intent)
                } else {
                    context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
                return
            } catch (_: ActivityNotFoundException) {
                // try the next one
            } catch (_: SecurityException) {
                // try the next one
            }
        }
    }

    private tailrec fun Context.findActivity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }
}
