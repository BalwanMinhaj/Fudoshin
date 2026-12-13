package com.unhooked.app.domain.filter

import com.unhooked.app.domain.model.FilterStatus

/** The adult filter is Android's Private DNS set to CleanBrowsing's free Family filter (spec §7.4). */
object FilterConfig {
    /** Change here to switch filters, e.g. to "adult-filter-dns.cleanbrowsing.org". */
    const val PRIVATE_DNS_HOST = "family-filter-dns.cleanbrowsing.org"

    /**
     * Maps what the default network reports to a [FilterStatus].
     *
     * @param hasNetwork a default network exists.
     * @param privateDnsActive `LinkProperties.isPrivateDnsActive`.
     * @param privateDnsServerName `LinkProperties.privateDnsServerName`: the hostname in
     *   "Private DNS provider hostname" mode, null in automatic mode.
     */
    fun statusOf(hasNetwork: Boolean, privateDnsActive: Boolean, privateDnsServerName: String?): FilterStatus {
        if (!hasNetwork) return FilterStatus.NO_NETWORK
        if (!privateDnsActive || privateDnsServerName.isNullOrBlank()) return FilterStatus.OFF
        val host = privateDnsServerName.trim().trimEnd('.')
        return if (host.equals(PRIVATE_DNS_HOST, ignoreCase = true)) FilterStatus.ON else FilterStatus.WRONG_HOST
    }
}
