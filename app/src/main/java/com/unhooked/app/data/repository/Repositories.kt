package com.unhooked.app.data.repository

import com.unhooked.app.data.db.ColdTurkeyDao
import com.unhooked.app.data.db.EmergencyExitDao
import com.unhooked.app.data.db.RuleDao
import com.unhooked.app.data.db.UsageDao
import com.unhooked.app.data.db.UsageDayEntity
import com.unhooked.app.data.db.toDomain
import com.unhooked.app.data.db.toEntity
import com.unhooked.app.domain.model.ColdTurkey
import com.unhooked.app.domain.model.EmergencyExitLog
import com.unhooked.app.domain.model.Rule
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Plain storage for rules. Lock and "stricter only" checks happen in the use cases that call
 * this (see RuleValidator), so every path that saves a rule goes through them.
 */
@Singleton
class RuleRepository @Inject constructor(private val dao: RuleDao) {
    val rules: Flow<List<Rule>> = dao.observeAll().map { list -> list.map { it.toDomain() } }

    suspend fun getAll(): List<Rule> = dao.getAll().map { it.toDomain() }

    suspend fun get(id: Long): Rule? = dao.getById(id)?.toDomain()

    suspend fun insert(rule: Rule): Long = dao.insert(rule.toEntity())

    suspend fun update(rule: Rule) = dao.update(rule.toEntity())

    /** Saves advanced lock countdowns for many rules at once. */
    suspend fun updateAll(rules: List<Rule>) = dao.updateAll(rules.map { it.toEntity() })

    suspend fun delete(id: Long) = dao.deleteById(id)
}

@Singleton
class UsageRepository @Inject constructor(private val dao: UsageDao) {
    fun appUsage(date: LocalDate): Flow<Map<String, Long>> =
        dao.observeAppUsage(date.toString()).map { list -> list.associate { it.packageName to it.foregroundMs } }

    suspend fun getAppUsage(date: LocalDate): Map<String, Long> =
        dao.getAppUsage(date.toString()).associate { it.packageName to it.foregroundMs }

    suspend fun addForeground(date: LocalDate, packageName: String, deltaMs: Long) {
        if (deltaMs > 0) dao.addForeground(date.toString(), packageName, deltaMs)
    }

    suspend fun warnedRuleIds(date: LocalDate): Set<Long> = dao.warnedRuleIds(date.toString()).toSet()

    suspend fun markWarned(date: LocalDate, ruleId: Long) =
        dao.upsertDay(UsageDayEntity(date = date.toString(), ruleId = ruleId, warned = true))

    /** Drops usage older than [keepFrom]. */
    suspend fun prune(keepFrom: LocalDate) {
        dao.deleteAppUsageBefore(keepFrom.toString())
        dao.deleteDaysBefore(keepFrom.toString())
    }
}

@Singleton
class ColdTurkeyRepository @Inject constructor(private val dao: ColdTurkeyDao) {
    val coldTurkey: Flow<ColdTurkey?> = dao.observe().map { it?.toDomain() }

    suspend fun get(): ColdTurkey? = dao.get()?.toDomain()

    suspend fun save(coldTurkey: ColdTurkey) = dao.upsert(coldTurkey.toEntity())

    /** Only for a cold turkey that has run out. Running ones can't be stopped. */
    suspend fun clearFinished() {
        val current = dao.get()?.toDomain() ?: return
        if (!current.isActive) dao.clear()
    }
}

@Singleton
class EmergencyExitRepository @Inject constructor(private val dao: EmergencyExitDao) {
    val logs: Flow<List<EmergencyExitLog>> = dao.observeAll().map { list -> list.map { it.toDomain() } }

    suspend fun getAll(): List<EmergencyExitLog> = dao.getAll().map { it.toDomain() }

    suspend fun add(log: EmergencyExitLog): Long = dao.insert(log.toEntity())
}
