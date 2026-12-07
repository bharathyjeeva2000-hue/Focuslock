package com.focuslock.app.domain.engine

import com.focuslock.app.data.preferences.FocusLockPreferences
import com.focuslock.app.data.repository.FocusLockRepository
import com.focuslock.app.domain.time.TimeProvider
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class DailyResetManager(
    private val repository: FocusLockRepository,
    private val preferences: FocusLockPreferences,
    private val timeProvider: TimeProvider
) {
    private val mutex = Mutex()

    suspend fun ensureDailyStateCurrent(): Boolean = mutex.withLock {
        val today = timeProvider.todayDateString()
        val lastRecordedDate = preferences.getLastResetDate()

        val apps = repository.getAllAppSettings()
        for (app in apps) {
            val usage = repository.getOrCreateDailyUsage(app.packageName, today)
            if (usage.resetDate != today) {
                repository.saveDailyUsage(
                    usage.copy(
                        sessionsUsed = 0,
                        totalUsageSeconds = 0,
                        resetDate = today
                    )
                )
            }
        }

        if (lastRecordedDate != today) {
            preferences.setLastResetDate(today)
            return@withLock lastRecordedDate != null
        }
        return@withLock false
    }
}
