package com.focuslock.app.data.repository

import com.focuslock.app.data.local.dao.AppSettingsDao
import com.focuslock.app.data.local.dao.DailyUsageDao
import com.focuslock.app.data.local.dao.SessionRecordDao
import com.focuslock.app.data.local.entity.AppSettingsEntity
import com.focuslock.app.data.local.entity.DailyUsageEntity
import com.focuslock.app.data.local.entity.SessionRecordEntity
import kotlinx.coroutines.flow.Flow

interface FocusLockRepository {
    fun observeAllAppSettings(): Flow<List<AppSettingsEntity>>
    suspend fun getAllAppSettings(): List<AppSettingsEntity>
    suspend fun getAppSettings(packageName: String): AppSettingsEntity?
    fun observeAppSettings(packageName: String): Flow<AppSettingsEntity?>
    suspend fun saveAppSettings(entity: AppSettingsEntity)
    suspend fun addAppsWithDefaults(apps: List<Pair<String, String>>, nowMillis: Long)
    suspend fun removeApp(packageName: String)

    fun observeDailyUsage(date: String): Flow<List<DailyUsageEntity>>
    suspend fun getDailyUsageList(date: String): List<DailyUsageEntity>
    suspend fun getOrCreateDailyUsage(packageName: String, date: String): DailyUsageEntity
    suspend fun saveDailyUsage(usage: DailyUsageEntity)
    fun observeUsageFromDate(startDate: String): Flow<List<DailyUsageEntity>>

    suspend fun recordSession(record: SessionRecordEntity)
    fun observeRecentSessions(limit: Int = 50): Flow<List<SessionRecordEntity>>
}

class RoomFocusLockRepository(
    private val appSettingsDao: AppSettingsDao,
    private val dailyUsageDao: DailyUsageDao,
    private val sessionRecordDao: SessionRecordDao
) : FocusLockRepository {

    override fun observeAllAppSettings(): Flow<List<AppSettingsEntity>> = appSettingsDao.observeAll()

    override suspend fun getAllAppSettings(): List<AppSettingsEntity> = appSettingsDao.getAll()

    override suspend fun getAppSettings(packageName: String): AppSettingsEntity? =
        appSettingsDao.getByPackage(packageName)

    override fun observeAppSettings(packageName: String): Flow<AppSettingsEntity?> =
        appSettingsDao.observeByPackage(packageName)

    override suspend fun saveAppSettings(entity: AppSettingsEntity) {
        appSettingsDao.upsert(entity)
    }

    override suspend fun addAppsWithDefaults(apps: List<Pair<String, String>>, nowMillis: Long) {
        val entities = apps.map { (pkg, name) ->
            AppSettingsEntity(
                packageName = pkg,
                appName = name,
                sessionDurationSeconds = 300,
                sessionsPerDay = 5,
                strictMode = true,
                protectionEnabled = true,
                createdAt = nowMillis,
                updatedAt = nowMillis
            )
        }
        appSettingsDao.insertAllIgnore(entities)
    }

    override suspend fun removeApp(packageName: String) {
        appSettingsDao.deleteByPackage(packageName)
    }

    override fun observeDailyUsage(date: String): Flow<List<DailyUsageEntity>> =
        dailyUsageDao.observeByDate(date)

    override suspend fun getDailyUsageList(date: String): List<DailyUsageEntity> =
        dailyUsageDao.getByDate(date)

    override suspend fun getOrCreateDailyUsage(packageName: String, date: String): DailyUsageEntity {
        val existing = dailyUsageDao.getForPackageAndDate(packageName, date)
        if (existing != null) return existing
        val created = DailyUsageEntity(
            packageName = packageName,
            date = date,
            sessionsUsed = 0,
            totalUsageSeconds = 0,
            resetDate = date
        )
        dailyUsageDao.upsert(created)
        return created
    }

    override suspend fun saveDailyUsage(usage: DailyUsageEntity) {
        dailyUsageDao.upsert(usage)
    }

    override fun observeUsageFromDate(startDate: String): Flow<List<DailyUsageEntity>> =
        dailyUsageDao.observeFromDate(startDate)

    override suspend fun recordSession(record: SessionRecordEntity) {
        sessionRecordDao.insert(record)
    }

    override fun observeRecentSessions(limit: Int): Flow<List<SessionRecordEntity>> =
        sessionRecordDao.observeRecent(limit)
}
