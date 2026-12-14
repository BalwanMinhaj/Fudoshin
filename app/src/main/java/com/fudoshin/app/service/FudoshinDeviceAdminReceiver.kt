package com.fudoshin.app.service

import android.app.admin.DeviceAdminReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import com.fudoshin.app.R

/**
 * Device admin with no policies. Being an active admin is what stops uninstalling: Android
 * requires deactivating it first, and that screen is guarded during protection (spec §7.3).
 */
class FudoshinDeviceAdminReceiver : DeviceAdminReceiver() {

    override fun onDisableRequested(context: Context, intent: Intent): CharSequence =
        context.getString(R.string.device_admin_disable_warning)

    companion object {
        fun component(context: Context) = ComponentName(context, FudoshinDeviceAdminReceiver::class.java)
    }
}
