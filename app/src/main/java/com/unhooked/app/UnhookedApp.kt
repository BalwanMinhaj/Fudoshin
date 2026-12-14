package com.unhooked.app

import android.app.Application
import com.unhooked.app.service.DnsFilterMonitor
import com.unhooked.app.service.notify.Notifier
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class UnhookedApp : Application() {

    @Inject lateinit var dnsFilterMonitor: DnsFilterMonitor
    @Inject lateinit var notifier: Notifier

    override fun onCreate() {
        super.onCreate()
        dnsFilterMonitor.start()
        notifier.createChannels()
    }
}
