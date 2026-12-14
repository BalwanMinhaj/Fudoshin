package com.fudoshin.app.data.repository

import com.fudoshin.app.domain.time.TrustedClock
import com.fudoshin.app.domain.time.atZone
import com.fudoshin.app.domain.usage.TodaySummary
import com.fudoshin.app.service.usage.UsageStatsReader
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Foreground time per app today, for the screens: Fudoshin's own count merged with Android's
 * usage records (larger value per app, docs/DECISIONS.md Phase 4 notes). The accessibility
 * service applies the same merge for blocking, so the screens and the blocks agree.
 */
@Singleton
class TodayUsage @Inject constructor(
    private val usage: UsageRepository,
    private val usageStats: UsageStatsReader,
    private val clock: TrustedClock,
) {
    suspend fun get(zone: ZoneId = ZoneId.systemDefault()): Map<String, Long> {
        val today = clock.now().atZone(zone).toLocalDate()
        val tracked = usage.getAppUsage(today)
        val recorded = usageStats.todayForeground(zone)
        return TodaySummary.mergeUsage(tracked, recorded)
    }
}
