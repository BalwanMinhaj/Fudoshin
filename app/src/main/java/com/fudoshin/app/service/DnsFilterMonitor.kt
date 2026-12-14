package com.fudoshin.app.service

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import com.fudoshin.app.domain.filter.FilterConfig
import com.fudoshin.app.domain.model.FilterStatus
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Watches Android's Private DNS on the default network and reports whether the adult filter is
 * on (spec §7.4). No VPN and no network requests: it only reads what Android reports.
 */
@Singleton
class DnsFilterMonitor @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)
    private val _status = MutableStateFlow(readNow())
    val status: StateFlow<FilterStatus> = _status.asStateFlow()

    private var registered = false

    /**
     * The default network and its properties, as the callback last reported them. Android tells
     * apps without the INTERNET permission (Fudoshin has none) that there's no active network, so
     * [ConnectivityManager.getActiveNetwork] alone would read "no network" every time.
     */
    @Volatile private var defaultNetwork: Network? = null
    @Volatile private var latest: LinkProperties? = null

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            defaultNetwork = network
            _status.value = readNow()
        }

        override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) {
            defaultNetwork = network
            latest = linkProperties
            _status.value = statusOf(linkProperties)
        }

        override fun onLost(network: Network) {
            if (network == defaultNetwork) {
                defaultNetwork = null
                latest = null
            }
            _status.value = readNow()
        }
    }

    /** Starts watching network changes. Safe to call more than once. */
    @Synchronized
    fun start() {
        if (registered) return
        connectivity.registerDefaultNetworkCallback(callback)
        registered = true
        refresh()
    }

    /** Re-reads the current state, e.g. when returning from Settings. */
    fun refresh() {
        _status.value = readNow()
    }

    private fun readNow(): FilterStatus {
        val network = defaultNetwork ?: connectivity.activeNetwork
        val properties = network?.let { connectivity.getLinkProperties(it) } ?: latest
        return properties?.let(::statusOf) ?: FilterStatus.NO_NETWORK
    }

    private fun statusOf(properties: LinkProperties): FilterStatus =
        FilterConfig.statusOf(
            hasNetwork = true,
            privateDnsActive = properties.isPrivateDnsActive,
            privateDnsServerName = properties.privateDnsServerName,
        )
}
