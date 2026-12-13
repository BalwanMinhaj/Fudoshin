package com.unhooked.app.data.time

import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import com.unhooked.app.domain.time.TimeSource
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.DateTimeException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AndroidTimeSource @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : TimeSource {

    // The boot count can't change while this process is alive.
    private val bootCount: Int by lazy {
        try {
            Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT)
        } catch (_: Settings.SettingNotFoundException) {
            -1
        }
    }

    override fun elapsedRealtime(): Long = SystemClock.elapsedRealtime()

    override fun wallClockMillis(): Long = System.currentTimeMillis()

    override fun networkTimeMillis(): Long? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        return try {
            SystemClock.currentNetworkTimeClock().millis()
        } catch (_: DateTimeException) {
            null // no network time fix yet
        }
    }

    override fun bootCount(): Int = bootCount
}
