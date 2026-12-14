package com.fudoshin.app.service.usage

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import com.fudoshin.app.domain.usage.ForegroundEvent
import com.fudoshin.app.domain.usage.ForegroundTime
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Reads Android's own usage records (needs Usage access). Used for the Today card and for
 * "recently used" in the app picker. Returns empty results without Usage access.
 */
@Singleton
class UsageStatsReader @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    private val manager: UsageStatsManager? get() = context.getSystemService(UsageStatsManager::class.java)

    /** Foreground time per app since local midnight, by the phone's clock. */
    suspend fun todayForeground(zone: ZoneId = ZoneId.systemDefault()): Map<String, Long> =
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val midnight = LocalDate.now(zone).atStartOfDay(zone).toInstant().toEpochMilli()
            val events = readEvents(midnight, now) ?: return@withContext emptyMap()
            ForegroundTime.fromEvents(events, midnight, now)
        }

    /** Package → last time used, over the past [days] days. */
    suspend fun lastUsed(days: Int = 7): Map<String, Long> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val stats = try {
            manager?.queryAndAggregateUsageStats(now - days * DAY_MS, now)
        } catch (_: SecurityException) {
            null
        } ?: return@withContext emptyMap()
        stats.filterValues { it.totalTimeInForeground > 0 }.mapValues { it.value.lastTimeUsed }
    }

    private fun readEvents(from: Long, to: Long): List<ForegroundEvent>? {
        val result = try {
            manager?.queryEvents(from, to)
        } catch (_: SecurityException) {
            null
        } ?: return null
        val list = ArrayList<ForegroundEvent>()
        val event = UsageEvents.Event()
        while (result.hasNextEvent()) {
            result.getNextEvent(event)
            when (event.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> list += ForegroundEvent(event.packageName, event.timeStamp, resumed = true)
                UsageEvents.Event.ACTIVITY_PAUSED -> list += ForegroundEvent(event.packageName, event.timeStamp, resumed = false)
            }
        }
        return list
    }

    private companion object {
        const val DAY_MS = 24L * 60 * 60 * 1000
    }
}
