package com.fudoshin.app.service.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.fudoshin.app.MainActivity
import com.fudoshin.app.R
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Fudoshin's few notifications. Nothing here leaves the phone. */
@Singleton
class Notifier @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    private val manager = NotificationManagerCompat.from(context)

    /** Creates the channels. Safe to call more than once. */
    fun createChannels() {
        val system = context.getSystemService(NotificationManager::class.java) ?: return
        system.createNotificationChannels(
            listOf(
                NotificationChannel(CHANNEL_LIMITS, context.getString(R.string.channel_limits), NotificationManager.IMPORTANCE_DEFAULT)
                    .apply { description = context.getString(R.string.channel_limits_body) },
                NotificationChannel(CHANNEL_PROTECTION, context.getString(R.string.channel_protection), NotificationManager.IMPORTANCE_HIGH)
                    .apply { description = context.getString(R.string.channel_protection_body) },
                NotificationChannel(CHANNEL_STATUS, context.getString(R.string.channel_status), NotificationManager.IMPORTANCE_LOW)
                    .apply { description = context.getString(R.string.channel_status_body) },
            ),
        )
    }

    /** "5 minutes left" for a daily limit (spec §3.2). */
    fun limitWarning(ruleId: Long, ruleName: String, leftText: String) {
        post(
            id = ID_LIMIT_BASE + ruleId.toInt(),
            channel = CHANNEL_LIMITS,
            title = context.getString(R.string.notify_limit_title, leftText),
            text = context.getString(R.string.notify_limit_body, ruleName),
        )
    }

    /** The adult filter went off while it's guarded (spec §7.3). Stays until it's fixed. */
    fun filterOff() {
        post(
            id = ID_FILTER_OFF,
            channel = CHANNEL_PROTECTION,
            title = context.getString(R.string.notify_filter_off_title),
            text = context.getString(R.string.notify_filter_off_body),
            ongoing = true,
            priority = NotificationCompat.PRIORITY_HIGH,
            open = MainActivity.openAdultFilter(context),
        )
    }

    fun cancelFilterOff() = manager.cancel(ID_FILTER_OFF)

    /** The 24h turn-off delay ended: the user may now change Private DNS (spec §3.6). */
    fun filterReleased() {
        post(
            id = ID_FILTER_RELEASED,
            channel = CHANNEL_STATUS,
            title = context.getString(R.string.notify_filter_released_title),
            text = context.getString(R.string.notify_filter_released_body),
        )
    }

    /** A cold turkey finished. */
    fun coldTurkeyFinished() {
        post(
            id = ID_COLD_TURKEY_DONE,
            channel = CHANNEL_STATUS,
            title = context.getString(R.string.notify_cold_turkey_done_title),
            text = context.getString(R.string.notify_cold_turkey_done_body),
        )
    }

    private fun post(
        id: Int,
        channel: String,
        title: String,
        text: String,
        ongoing: Boolean = false,
        priority: Int = NotificationCompat.PRIORITY_DEFAULT,
        open: Intent = Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val tap = PendingIntent.getActivity(context, id, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val notification = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_fudoshin_mark)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(tap)
            .setAutoCancel(!ongoing)
            .setOngoing(ongoing)
            .setPriority(priority)
            .setOnlyAlertOnce(true)
            .build()
        manager.notify(id, notification)
    }

    companion object {
        const val CHANNEL_LIMITS = "limits"
        const val CHANNEL_PROTECTION = "protection"
        const val CHANNEL_STATUS = "status"

        private const val ID_FILTER_OFF = 1
        private const val ID_FILTER_RELEASED = 2
        private const val ID_COLD_TURKEY_DONE = 3
        private const val ID_LIMIT_BASE = 1000
    }
}
