package com.fudoshin.app.domain.filter

import com.fudoshin.app.domain.model.FilterStatus
import org.junit.Assert.assertEquals
import org.junit.Test

class FilterConfigTest {

    @Test
    fun `no network means the status can't be checked`() {
        assertEquals(FilterStatus.NO_NETWORK, FilterConfig.statusOf(hasNetwork = false, privateDnsActive = true, privateDnsServerName = FilterConfig.PRIVATE_DNS_HOST))
    }

    @Test
    fun `private dns off or automatic is OFF`() {
        assertEquals(FilterStatus.OFF, FilterConfig.statusOf(true, privateDnsActive = false, privateDnsServerName = null))
        // Automatic mode: active, but no hostname.
        assertEquals(FilterStatus.OFF, FilterConfig.statusOf(true, privateDnsActive = true, privateDnsServerName = null))
        assertEquals(FilterStatus.OFF, FilterConfig.statusOf(true, privateDnsActive = true, privateDnsServerName = "  "))
        // Hostname typed but not active (e.g. it couldn't be validated).
        assertEquals(FilterStatus.OFF, FilterConfig.statusOf(true, privateDnsActive = false, privateDnsServerName = FilterConfig.PRIVATE_DNS_HOST))
    }

    @Test
    fun `the cleanbrowsing family hostname is ON`() {
        assertEquals(FilterStatus.ON, FilterConfig.statusOf(true, true, "family-filter-dns.cleanbrowsing.org"))
        assertEquals(FilterStatus.ON, FilterConfig.statusOf(true, true, "Family-Filter-DNS.CleanBrowsing.org"))
        assertEquals(FilterStatus.ON, FilterConfig.statusOf(true, true, "family-filter-dns.cleanbrowsing.org."))
    }

    @Test
    fun `any other hostname is WRONG_HOST`() {
        assertEquals(FilterStatus.WRONG_HOST, FilterConfig.statusOf(true, true, "dns.google"))
        assertEquals(FilterStatus.WRONG_HOST, FilterConfig.statusOf(true, true, "adult-filter-dns.cleanbrowsing.org"))
        assertEquals(FilterStatus.WRONG_HOST, FilterConfig.statusOf(true, true, "family-filter-dns.cleanbrowsing.org.evil.example"))
    }
}
