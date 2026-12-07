package com.focuslock.app

import android.app.Application
import com.focuslock.app.data.local.FocusLockDatabase
import com.focuslock.app.data.preferences.FocusLockPreferences
import com.focuslock.app.data.repository.FocusLockRepository
import com.focuslock.app.data.repository.InstalledAppsRepository
import com.focuslock.app.data.repository.RoomFocusLockRepository
import com.focuslock.app.domain.engine.DailyResetManager
import com.focuslock.app.domain.engine.SessionEngine
import com.focuslock.app.domain.time.SystemTimeProvider
import com.focuslock.app.domain.time.TimeProvider
import com.focuslock.app.service.FocusMonitorService
import com.focuslock.app.service.UsageStatsFallbackChecker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class FocusLockApplication : Application() {

    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val timeProvider: TimeProvider by lazy { SystemTimeProvider() }

    val database: FocusLockDatabase by lazy { FocusLockDatabase.getInstance(this) }

    val preferences: FocusLockPreferences by lazy { FocusLockPreferences(this) }

    val repository: FocusLockRepository by lazy {
        RoomFocusLockRepository(
            appSettingsDao = database.appSettingsDao(),
            dailyUsageDao = database.dailyUsageDao(),
            sessionRecordDao = database.sessionRecordDao()
        )
    }

    val installedAppsRepository: InstalledAppsRepository by lazy {
        InstalledAppsRepository(this)
    }

    val usageStatsChecker: UsageStatsFallbackChecker by lazy {
        UsageStatsFallbackChecker(this)
    }

    val dailyResetManager: DailyResetManager by lazy {
        DailyResetManager(
            repository = repository,
            preferences = preferences,
            timeProvider = timeProvider
        )
    }

    val sessionEngine: SessionEngine by lazy {
        SessionEngine(
            repository = repository,
            preferences = preferences,
            dailyResetManager = dailyResetManager,
            timeProvider = timeProvider,
            scope = applicationScope,
            ownPackageName = packageName
        )
    }

    override fun onCreate() {
        super.onCreate()
        applicationScope.launch {
            sessionEngine.initialize()
            if (repository.getAllAppSettings().any { it.protectionEnabled }) {
                FocusMonitorService.start(this@FocusLockApplication)
            }
        }
    }
}
