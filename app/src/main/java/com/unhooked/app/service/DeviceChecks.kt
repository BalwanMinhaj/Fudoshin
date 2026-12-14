package com.unhooked.app.service

import android.content.Context
import android.provider.Settings

/** Device settings worth warning about before protection starts (docs/DECISIONS.md D3). */
object DeviceChecks {

    /** USB debugging lets a computer get past protection, so it's mentioned before starting. */
    fun usbDebuggingOn(context: Context): Boolean =
        Settings.Global.getInt(context.contentResolver, Settings.Global.ADB_ENABLED, 0) == 1
}
