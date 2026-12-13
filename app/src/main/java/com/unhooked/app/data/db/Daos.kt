package com.unhooked.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface RuleDao {
    @Query("SELECT * FROM rules ORDER BY createdAt")
    fun observeAll(): Flow<List<RuleEntity>>

    @Query("SELECT * FROM rules ORDER BY createdAt")
    suspend fun getAll(): List<RuleEntity>

    @Query("SELECT * FROM rules WHERE id = :id")
    suspend fun getById(id: Long): RuleEntity?

    @Insert
    suspend fun insert(rule: RuleEntity): Long

    @Update
    suspend fun update(rule: RuleEntity)

    @Update
    suspend fun updateAll(rules: List<RuleEntity>)

    @Query("DELETE FROM rules WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
abstract class UsageDao {
    @Query("SELECT * FROM usage_app WHERE date = :date")
    abstract fun observeAppUsage(date: String): Flow<List<UsageAppEntity>>

    @Query("SELECT * FROM usage_app WHERE date = :date")
    abstract suspend fun getAppUsage(date: String): List<UsageAppEntity>

    @Query("UPDATE usage_app SET foregroundMs = foregroundMs + :deltaMs WHERE date = :date AND packageName = :packageName")
    abstract suspend fun incrementForeground(date: String, packageName: String, deltaMs: Long): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insertAppUsage(entity: UsageAppEntity)

    /** Adds foreground time. Update-then-insert, because SQLite on Android 10 has no UPSERT clause. */
    @Transaction
    open suspend fun addForeground(date: String, packageName: String, deltaMs: Long) {
        if (incrementForeground(date, packageName, deltaMs) == 0) {
            insertAppUsage(UsageAppEntity(date, packageName, deltaMs))
        }
    }

    @Query("SELECT ruleId FROM usage_day WHERE date = :date AND warned = 1")
    abstract suspend fun warnedRuleIds(date: String): List<Long>

    @Upsert
    abstract suspend fun upsertDay(entity: UsageDayEntity)

    @Query("DELETE FROM usage_app WHERE date < :beforeDate")
    abstract suspend fun deleteAppUsageBefore(beforeDate: String)

    @Query("DELETE FROM usage_day WHERE date < :beforeDate")
    abstract suspend fun deleteDaysBefore(beforeDate: String)
}

@Dao
interface ColdTurkeyDao {
    @Query("SELECT * FROM cold_turkey WHERE id = ${ColdTurkeyEntity.SINGLE_ID}")
    fun observe(): Flow<ColdTurkeyEntity?>

    @Query("SELECT * FROM cold_turkey WHERE id = ${ColdTurkeyEntity.SINGLE_ID}")
    suspend fun get(): ColdTurkeyEntity?

    @Upsert
    suspend fun upsert(entity: ColdTurkeyEntity)

    @Query("DELETE FROM cold_turkey")
    suspend fun clear()
}

@Dao
interface EmergencyExitDao {
    @Query("SELECT * FROM emergency_exits ORDER BY usedAtTrusted")
    fun observeAll(): Flow<List<EmergencyExitLogEntity>>

    @Query("SELECT * FROM emergency_exits ORDER BY usedAtTrusted")
    suspend fun getAll(): List<EmergencyExitLogEntity>

    @Insert
    suspend fun insert(entity: EmergencyExitLogEntity): Long
}
