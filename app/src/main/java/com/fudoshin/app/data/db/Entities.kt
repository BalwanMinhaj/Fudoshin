package com.fudoshin.app.data.db

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.fudoshin.app.domain.model.ColdTurkeyMode
import com.fudoshin.app.domain.model.RuleType

/** Columns of a [com.fudoshin.app.domain.time.Countdown]. */
data class CountdownColumns(
    val remainingMs: Long,
    val lastTickTrusted: Long,
    val lastTickElapsed: Long,
    val lastTickBoot: Int,
)

@Entity(tableName = "rules")
data class RuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val type: RuleType,
    /** JSON array of package names. */
    val targetPackages: String,
    val dailyLimitMinutes: Int?,
    val startMinuteOfDay: Int?,
    val endMinuteOfDay: Int?,
    /** Bit (dayOfWeek.value - 1) set for each selected day. */
    val weekdaysMask: Int,
    val enabled: Boolean,
    @Embedded(prefix = "lock_") val lock: CountdownColumns?,
    val createdAt: Long,
)

/** Foreground time per app per local day, for the Today card and daily limits. */
@Entity(tableName = "usage_app", primaryKeys = ["date", "packageName"])
data class UsageAppEntity(
    /** Local date, "YYYY-MM-DD". */
    val date: String,
    val packageName: String,
    val foregroundMs: Long,
)

/** Per-rule daily flags. Used time is summed from [UsageAppEntity] across the rule's apps. */
@Entity(tableName = "usage_day", primaryKeys = ["date", "ruleId"])
data class UsageDayEntity(
    val date: String,
    val ruleId: Long,
    /** The "5 minutes left" warning was shown. */
    val warned: Boolean,
)

@Entity(tableName = "cold_turkey")
data class ColdTurkeyEntity(
    @PrimaryKey val id: Int = SINGLE_ID,
    val mode: ColdTurkeyMode,
    /** JSON array of package names. */
    val packages: String,
    @Embedded(prefix = "countdown_") val countdown: CountdownColumns,
    val startedAt: Long,
) {
    companion object {
        const val SINGLE_ID = 1
    }
}

@Entity(tableName = "emergency_exits")
data class EmergencyExitLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val usedAtTrusted: Long,
    val monthKey: String,
)
