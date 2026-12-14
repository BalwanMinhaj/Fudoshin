package com.fudoshin.app.data.db

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        AppInfoEntity::class,
        RuleEntity::class,
        UsageAppEntity::class,
        UsageDayEntity::class,
        ColdTurkeyEntity::class,
        EmergencyExitLogEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class FudoshinDatabase : RoomDatabase() {
    abstract fun appInfoDao(): AppInfoDao
    abstract fun ruleDao(): RuleDao
    abstract fun usageDao(): UsageDao
    abstract fun coldTurkeyDao(): ColdTurkeyDao
    abstract fun emergencyExitDao(): EmergencyExitDao

    companion object {
        const val NAME = "fudoshin.db"
    }
}
