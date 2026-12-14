package com.fudoshin.app.data.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface AppInfoDao {
    @Query("SELECT * FROM app_info ORDER BY label COLLATE NOCASE")
    fun observeAll(): Flow<List<AppInfoEntity>>

    @Upsert
    suspend fun upsertAll(apps: List<AppInfoEntity>)

    @Query("DELETE FROM app_info WHERE packageName NOT IN (:installed)")
    suspend fun deleteMissing(installed: List<String>)
}
