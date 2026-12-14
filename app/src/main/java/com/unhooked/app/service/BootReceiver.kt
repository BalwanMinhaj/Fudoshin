package com.unhooked.app.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.unhooked.app.data.repository.CountdownKeeper
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * After a reboot or an app update, counts down locks, the cold turkey and the filter delay by
 * the time that passed (spec §7.1, §7.7, §9). The accessibility service restarts by itself.
 */
@AndroidEntryPoint
class BootReceiver : BroadcastReceiver() {

    @Inject lateinit var countdowns: CountdownKeeper

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                countdowns.advanceAll()
            } finally {
                pending.finish()
            }
        }
    }
}
