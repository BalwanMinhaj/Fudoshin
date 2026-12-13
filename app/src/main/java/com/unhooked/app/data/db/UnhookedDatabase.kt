package com.unhooked.app.data.db

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [AppInfoEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class UnhookedDatabase : RoomDatabase() {
    abstract fun appInfoDao(): AppInfoDao

    companion object {
        const val NAME = "unhooked.db"
    }
}
