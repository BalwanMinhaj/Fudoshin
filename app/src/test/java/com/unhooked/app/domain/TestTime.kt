package com.unhooked.app.domain

import com.unhooked.app.domain.time.TimeSource
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/** Fixed dates and times for tests. */
object TestTime {
    val UTC: ZoneId = ZoneId.of("UTC")

    /** A Monday, so `at(DayOfWeek.X, ...)` lands in one known week. */
    val MONDAY: LocalDate = LocalDate.of(2026, 12, 7).with(TemporalAdjusters.nextOrSame(DayOfWeek.MONDAY))

    fun at(day: DayOfWeek, hour: Int, minute: Int = 0, zone: ZoneId = UTC, weekOffset: Long = 0): Long =
        MONDAY.plusWeeks(weekOffset).plusDays((day.value - 1).toLong())
            .atTime(hour, minute)
            .atZone(zone)
            .toInstant()
            .toEpochMilli()

    fun date(year: Int, month: Int, day: Int, hour: Int = 12, minute: Int = 0, zone: ZoneId = UTC): Long =
        LocalDate.of(year, month, day).atTime(hour, minute).atZone(zone).toInstant().toEpochMilli()

    /** Minutes after midnight. */
    fun hm(hour: Int, minute: Int = 0) = hour * 60 + minute

    const val MINUTE = 60_000L
    const val HOUR = 60 * MINUTE
    const val DAY = 24 * HOUR
}

class FakeTimeSource(
    var elapsed: Long = 0,
    var wall: Long = 0,
    var network: Long? = null,
    var boot: Int = 1,
) : TimeSource {
    var networkReads = 0
        private set

    override fun elapsedRealtime() = elapsed
    override fun wallClockMillis() = wall
    override fun networkTimeMillis(): Long? {
        networkReads++
        return network
    }
    override fun bootCount() = boot

    /** Moves real time forward: elapsed, wall and network all advance together. */
    fun advance(ms: Long) {
        elapsed += ms
        wall += ms
        network = network?.plus(ms)
    }
}
