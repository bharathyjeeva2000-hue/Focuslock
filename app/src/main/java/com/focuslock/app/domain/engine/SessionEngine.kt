package com.focuslock.app.domain.engine

import com.focuslock.app.data.local.entity.AppSettingsEntity
import com.focuslock.app.data.local.entity.SessionRecordEntity
import com.focuslock.app.data.preferences.FocusLockPreferences
import com.focuslock.app.data.preferences.PersistedSessionSnapshot
import com.focuslock.app.data.repository.FocusLockRepository
import com.focuslock.app.domain.model.ActiveSessionState
import com.focuslock.app.domain.model.BlockEvent
import com.focuslock.app.domain.model.SessionRunState
import com.focuslock.app.domain.time.TimeProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class SessionEngine(
    private val repository: FocusLockRepository,
    private val preferences: FocusLockPreferences,
    private val dailyResetManager: DailyResetManager,
    private val timeProvider: TimeProvider,
    private val scope: CoroutineScope,
    private val ownPackageName: String = "com.focuslock.app"
) {
    private val stateMutex = Mutex()

    private val _activeSession = MutableStateFlow(ActiveSessionState())
    val activeSession: StateFlow<ActiveSessionState> = _activeSession.asStateFlow()

    private val _blockEvents = MutableSharedFlow<BlockEvent>(extraBufferCapacity = 16)
    val blockEvents: SharedFlow<BlockEvent> = _blockEvents.asSharedFlow()

    private var currentForegroundPackage: String? = null
    private var lastMonotonicTick: Long = 0L
    private var sessionWallStartMillis: Long = 0L
    private var tickerJob: Job? = null

    private var postExpirationLockedPackage: String? = null

    suspend fun initialize() {
        stateMutex.withLock {
            dailyResetManager.ensureDailyStateCurrent()
            val today = timeProvider.todayDateString()
            val snapshot = preferences.getSessionSnapshot()
            if (snapshot != null && snapshot.date == today && snapshot.remainingMillis > 0L) {
                val appSettings = repository.getAppSettings(snapshot.packageName)
                if (appSettings != null && appSettings.protectionEnabled) {
                    val usage = repository.getOrCreateDailyUsage(snapshot.packageName, today)
                    if (usage.sessionsUsed < appSettings.sessionsPerDay) {
                        sessionWallStartMillis = snapshot.sessionStartWallMillis
                        _activeSession.value = ActiveSessionState(
                            packageName = snapshot.packageName,
                            appName = appSettings.appName,
                            totalDurationSeconds = snapshot.totalDurationSeconds,
                            remainingMillis = snapshot.remainingMillis,
                            sessionNumberToday = usage.sessionsUsed + 1,
                            sessionsAllowedToday = appSettings.sessionsPerDay,
                            state = SessionRunState.PAUSED
                        )
                        return@withLock
                    }
                }
            }
            preferences.saveSessionSnapshot(null)
        }
    }

    suspend fun onForegroundAppChanged(newPackageName: String) {
        if (newPackageName.isBlank()) return

        stateMutex.withLock {
            val rolledOver = dailyResetManager.ensureDailyStateCurrent()
            if (rolledOver) {
                handleMidnightRolloverInternal()
            }

            if (newPackageName == ownPackageName) {
                pauseCurrentRunningSessionLocked()
                currentForegroundPackage = newPackageName
                return@withLock
            }

            currentForegroundPackage = newPackageName

            if (postExpirationLockedPackage != null && postExpirationLockedPackage != newPackageName) {
                postExpirationLockedPackage = null
            }

            val appSettings = repository.getAppSettings(newPackageName)
            if (appSettings == null || !appSettings.protectionEnabled) {
                pauseCurrentRunningSessionLocked()
                return@withLock
            }

            val today = timeProvider.todayDateString()
            val usage = repository.getOrCreateDailyUsage(newPackageName, today)
            val remainingSessions = (appSettings.sessionsPerDay - usage.sessionsUsed).coerceAtLeast(0)

            if (postExpirationLockedPackage == newPackageName && appSettings.strictMode) {
                emitBlockEventLocked(
                    appSettings = appSettings,
                    sessionsRemaining = remainingSessions,
                    isExpiredImmediate = true
                )
                return@withLock
            }

            if (remainingSessions <= 0) {
                pauseCurrentRunningSessionLocked()
                emitBlockEventLocked(
                    appSettings = appSettings,
                    sessionsRemaining = 0,
                    isExpiredImmediate = false
                )
                return@withLock
            }

            val existing = _activeSession.value
            if (existing.state != SessionRunState.IDLE && existing.packageName == newPackageName) {
                if (existing.remainingMillis > 0L) {
                    resumeSessionLocked()
                    return@withLock
                }
            }

            if (existing.state != SessionRunState.IDLE && existing.packageName != newPackageName) {
                finalizeInterruptedSessionLocked(existing)
            }

            startNewSessionLocked(
                appSettings = appSettings,
                sessionNumber = usage.sessionsUsed + 1
            )
        }
    }

    suspend fun onAppProtectionUpdated(packageName: String) {
        stateMutex.withLock {
            if (postExpirationLockedPackage == packageName) {
                postExpirationLockedPackage = null
            }
            val current = _activeSession.value
            if (current.state != SessionRunState.IDLE && current.packageName == packageName) {
                val updated = repository.getAppSettings(packageName)
                if (updated == null || !updated.protectionEnabled) {
                    stopTickerLocked()
                    _activeSession.value = ActiveSessionState()
                    preferences.saveSessionSnapshot(null)
                }
            }
        }
    }

    suspend fun onTimeOrDateChanged() {
        stateMutex.withLock {
            val rolledOver = dailyResetManager.ensureDailyStateCurrent()
            if (rolledOver) {
                handleMidnightRolloverInternal()
            }
        }
    }

    suspend fun tickNow() {
        stateMutex.withLock {
            val session = _activeSession.value
            if (session.state != SessionRunState.RUNNING) return@withLock

            val rolledOver = dailyResetManager.ensureDailyStateCurrent()
            if (rolledOver) {
                handleMidnightRolloverInternal()
                val fg = currentForegroundPackage
                if (fg != null) {
                    val settings = repository.getAppSettings(fg)
                    if (settings != null && settings.protectionEnabled) {
                        startNewSessionLocked(settings, sessionNumber = 1)
                    }
                }
                return@withLock
            }

            val nowMono = timeProvider.elapsedRealtime()
            val delta = (nowMono - lastMonotonicTick).coerceAtLeast(0L)
            lastMonotonicTick = nowMono

            val updatedRemaining = (session.remainingMillis - delta).coerceAtLeast(0L)
            if (updatedRemaining > 0L) {
                val updatedState = session.copy(remainingMillis = updatedRemaining)
                _activeSession.value = updatedState
                persistSnapshotLocked(updatedState)
            } else {
                completeExpiredSessionLocked(session)
            }
        }
    }

    private suspend fun startNewSessionLocked(
        appSettings: AppSettingsEntity,
        sessionNumber: Int
    ) {
        val durationMillis = appSettings.sessionDurationSeconds * 1000L
        lastMonotonicTick = timeProvider.elapsedRealtime()
        sessionWallStartMillis = timeProvider.currentTimeMillis()

        val newSession = ActiveSessionState(
            packageName = appSettings.packageName,
            appName = appSettings.appName,
            totalDurationSeconds = appSettings.sessionDurationSeconds,
            remainingMillis = durationMillis,
            sessionNumberToday = sessionNumber,
            sessionsAllowedToday = appSettings.sessionsPerDay,
            state = SessionRunState.RUNNING
        )
        _activeSession.value = newSession
        persistSnapshotLocked(newSession)
        startTickerLocked()
    }

    private suspend fun resumeSessionLocked() {
        val current = _activeSession.value
        if (current.state == SessionRunState.RUNNING) return
        lastMonotonicTick = timeProvider.elapsedRealtime()
        val resumed = current.copy(state = SessionRunState.RUNNING)
        _activeSession.value = resumed
        persistSnapshotLocked(resumed)
        startTickerLocked()
    }

    private suspend fun pauseCurrentRunningSessionLocked() {
        val current = _activeSession.value
        if (current.state != SessionRunState.RUNNING) return

        val nowMono = timeProvider.elapsedRealtime()
        val delta = (nowMono - lastMonotonicTick).coerceAtLeast(0L)
        lastMonotonicTick = nowMono

        val remaining = (current.remainingMillis - delta).coerceAtLeast(0L)
        stopTickerLocked()

        if (remaining <= 0L) {
            completeExpiredSessionLocked(current)
        } else {
            val paused = current.copy(
                remainingMillis = remaining,
                state = SessionRunState.PAUSED
            )
            _activeSession.value = paused
            persistSnapshotLocked(paused)
        }
    }

    private suspend fun finalizeInterruptedSessionLocked(session: ActiveSessionState) {
        stopTickerLocked()
        val usedSeconds = (session.totalDurationSeconds - session.remainingSeconds)
            .coerceIn(0, session.totalDurationSeconds)
        val today = timeProvider.todayDateString()

        if (usedSeconds >= 1) {
            repository.recordSession(
                SessionRecordEntity(
                    packageName = session.packageName,
                    startTime = sessionWallStartMillis,
                    endTime = timeProvider.currentTimeMillis(),
                    durationUsed = usedSeconds,
                    sessionStatus = "COMPLETED",
                    date = today
                )
            )
            val usage = repository.getOrCreateDailyUsage(session.packageName, today)
            repository.saveDailyUsage(
                usage.copy(
                    sessionsUsed = usage.sessionsUsed + 1,
                    totalUsageSeconds = usage.totalUsageSeconds + usedSeconds
                )
            )
        }
        _activeSession.value = ActiveSessionState()
        preferences.saveSessionSnapshot(null)
    }

    private suspend fun completeExpiredSessionLocked(session: ActiveSessionState) {
        stopTickerLocked()
        val today = timeProvider.todayDateString()
        val usedSeconds = session.totalDurationSeconds

        repository.recordSession(
            SessionRecordEntity(
                packageName = session.packageName,
                startTime = sessionWallStartMillis,
                endTime = timeProvider.currentTimeMillis(),
                durationUsed = usedSeconds,
                sessionStatus = "COMPLETED",
                date = today
            )
        )

        val usage = repository.getOrCreateDailyUsage(session.packageName, today)
        val newSessionsUsed = usage.sessionsUsed + 1
        repository.saveDailyUsage(
            usage.copy(
                sessionsUsed = newSessionsUsed,
                totalUsageSeconds = usage.totalUsageSeconds + usedSeconds
            )
        )

        _activeSession.value = ActiveSessionState()
        preferences.saveSessionSnapshot(null)

        val appSettings = repository.getAppSettings(session.packageName)
        if (appSettings != null && appSettings.protectionEnabled) {
            val remaining = (appSettings.sessionsPerDay - newSessionsUsed).coerceAtLeast(0)
            postExpirationLockedPackage = session.packageName
            emitBlockEventLocked(
                appSettings = appSettings,
                sessionsRemaining = remaining,
                isExpiredImmediate = true
            )
        }
    }

    private suspend fun handleMidnightRolloverInternal() {
        stopTickerLocked()
        postExpirationLockedPackage = null
        _activeSession.value = ActiveSessionState()
        preferences.saveSessionSnapshot(null)
    }

    private fun emitBlockEventLocked(
        appSettings: AppSettingsEntity,
        sessionsRemaining: Int,
        isExpiredImmediate: Boolean
    ) {
        val exhausted = sessionsRemaining <= 0
        val title = if (exhausted) {
            "Daily sessions completed. Come back tomorrow."
        } else {
            "Your session has ended."
        }
        val subtitle = if (exhausted) {
            "All ${appSettings.sessionsPerDay} daily sessions for ${appSettings.appName} have been used. Resets at midnight."
        } else {
            "$sessionsRemaining of ${appSettings.sessionsPerDay} sessions remaining today for ${appSettings.appName}."
        }
        _blockEvents.tryEmit(
            BlockEvent(
                packageName = appSettings.packageName,
                appName = appSettings.appName,
                titleMessage = title,
                subtitleMessage = subtitle,
                sessionsRemainingToday = sessionsRemaining,
                sessionsAllowedToday = appSettings.sessionsPerDay,
                isDailyLimitExhausted = exhausted,
                timestampMillis = timeProvider.currentTimeMillis()
            )
        )
    }

    private suspend fun persistSnapshotLocked(session: ActiveSessionState) {
        if (session.state == SessionRunState.IDLE || session.remainingMillis <= 0L) {
            preferences.saveSessionSnapshot(null)
        } else {
            preferences.saveSessionSnapshot(
                PersistedSessionSnapshot(
                    packageName = session.packageName,
                    appName = session.appName,
                    remainingMillis = session.remainingMillis,
                    totalDurationSeconds = session.totalDurationSeconds,
                    sessionStartWallMillis = sessionWallStartMillis,
                    date = timeProvider.todayDateString()
                )
            )
        }
    }

    private fun startTickerLocked() {
        if (tickerJob?.isActive == true) return
        tickerJob = scope.launch {
            while (isActive && _activeSession.value.state == SessionRunState.RUNNING) {
                delay(500L)
                tickNow()
            }
        }
    }

    private fun stopTickerLocked() {
        tickerJob?.cancel()
        tickerJob = null
    }
}
