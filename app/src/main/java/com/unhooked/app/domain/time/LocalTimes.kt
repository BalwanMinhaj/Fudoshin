package com.unhooked.app.domain.time

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

const val MINUTES_PER_DAY = 24 * 60
const val MINUTES_PER_WEEK = 7 * MINUTES_PER_DAY
const val MILLIS_PER_MINUTE = 60_000L

fun Long.atZone(zone: ZoneId): ZonedDateTime = Instant.ofEpochMilli(this).atZone(zone)

/** Minute of the week, Monday 00:00 = 0. */
fun ZonedDateTime.minuteOfWeek(): Int =
    (dayOfWeek.value - 1) * MINUTES_PER_DAY + hour * 60 + minute

/** Trusted millis at the start of the current minute. */
fun Long.startOfMinute(): Long = this - Math.floorMod(this, MILLIS_PER_MINUTE)

/** Trusted millis of the next local midnight. */
fun LocalDate.nextMidnightMillis(zone: ZoneId): Long =
    plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
