package com.unhooked.app.data.db

import com.unhooked.app.domain.model.ColdTurkey
import com.unhooked.app.domain.model.EmergencyExitLog
import com.unhooked.app.domain.model.Rule
import com.unhooked.app.domain.time.Countdown
import com.unhooked.app.domain.time.TickStamp
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.time.DayOfWeek

private val packageListSerializer = ListSerializer(String.serializer())

internal fun Set<String>.toPackagesJson(): String = Json.encodeToString(packageListSerializer, sorted())

internal fun String.toPackageSet(): Set<String> = Json.decodeFromString(packageListSerializer, this).toSet()

internal fun Set<DayOfWeek>.toMask(): Int = fold(0) { mask, day -> mask or (1 shl (day.value - 1)) }

internal fun Int.toWeekdays(): Set<DayOfWeek> =
    DayOfWeek.entries.filterTo(mutableSetOf()) { this and (1 shl (it.value - 1)) != 0 }

internal fun CountdownColumns.toDomain() = Countdown(
    remainingMs = remainingMs,
    lastTick = TickStamp(trusted = lastTickTrusted, elapsed = lastTickElapsed, bootCount = lastTickBoot),
)

internal fun Countdown.toColumns() = CountdownColumns(
    remainingMs = remainingMs,
    lastTickTrusted = lastTick.trusted,
    lastTickElapsed = lastTick.elapsed,
    lastTickBoot = lastTick.bootCount,
)

internal fun RuleEntity.toDomain() = Rule(
    id = id,
    name = name,
    type = type,
    targetPackages = targetPackages.toPackageSet(),
    dailyLimitMinutes = dailyLimitMinutes,
    startMinuteOfDay = startMinuteOfDay,
    endMinuteOfDay = endMinuteOfDay,
    weekdays = weekdaysMask.toWeekdays(),
    enabled = enabled,
    lock = lock?.toDomain(),
    createdAt = createdAt,
)

internal fun Rule.toEntity() = RuleEntity(
    id = id,
    name = name,
    type = type,
    targetPackages = targetPackages.toPackagesJson(),
    dailyLimitMinutes = dailyLimitMinutes,
    startMinuteOfDay = startMinuteOfDay,
    endMinuteOfDay = endMinuteOfDay,
    weekdaysMask = weekdays.toMask(),
    enabled = enabled,
    lock = lock?.toColumns(),
    createdAt = createdAt,
)

internal fun ColdTurkeyEntity.toDomain() = ColdTurkey(
    mode = mode,
    packages = packages.toPackageSet(),
    countdown = countdown.toDomain(),
    startedAt = startedAt,
)

internal fun ColdTurkey.toEntity() = ColdTurkeyEntity(
    mode = mode,
    packages = packages.toPackagesJson(),
    countdown = countdown.toColumns(),
    startedAt = startedAt,
)

internal fun EmergencyExitLogEntity.toDomain() = EmergencyExitLog(id = id, usedAtTrusted = usedAtTrusted, monthKey = monthKey)

internal fun EmergencyExitLog.toEntity() = EmergencyExitLogEntity(id = id, usedAtTrusted = usedAtTrusted, monthKey = monthKey)
