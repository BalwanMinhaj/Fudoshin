package com.fudoshin.app

import android.app.Application
import com.fudoshin.app.service.DnsFilterMonitor
import com.fudoshin.app.service.notify.Notifier
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class FudoshinApp : Application() {

    @Inject lateinit var dnsFilterMonitor: DnsFilterMonitor
    @Inject lateinit var notifier: Notifier

    override fun onCreate() {
        super.onCreate()
        dnsFilterMonitor.start()
        notifier.createChannels()
    }
}
