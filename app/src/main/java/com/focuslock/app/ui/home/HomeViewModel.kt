package com.focuslock.app.ui.home

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.focuslock.app.FocusLockApplication
import com.focuslock.app.data.local.entity.AppSettingsEntity
import com.focuslock.app.data.repository.FocusLockRepository
import com.focuslock.app.domain.engine.DailyResetManager
import com.focuslock.app.domain.engine.SessionEngine
import com.focuslock.app.domain.model.ActiveSessionState
import com.focuslock.app.domain.model.PermissionHealth
import com.focuslock.app.domain.time.TimeProvider
import com.focuslock.app.util.PermissionChecker
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ProtectedAppSummary(
    val settings: AppSettingsEntity,
    val sessionsUsedToday: Int,
    val sessionsRemainingToday: Int,
    val totalSecondsUsedToday: Int
)

data class HomeUiState(
    val activeSession: ActiveSessionState = ActiveSessionState(),
    val protectedApps: List<ProtectedAppSummary> = emptyList(),
    val totalSessionsRemainingToday: Int = 0,
    val permissionHealth: PermissionHealth = PermissionHealth(
        accessibilityEnabled = false,
        usageStatsEnabled = false,
        notificationsEnabled = false,
        batteryOptimizationIgnored = false
    )
)

class HomeViewModel(
    private val appContext: Context,
    private val repository: FocusLockRepository,
    private val sessionEngine: SessionEngine,
    private val dailyResetManager: DailyResetManager,
    private val timeProvider: TimeProvider
) : ViewModel() {

    private val _permissionHealth = MutableStateFlow(PermissionChecker.checkHealth(appContext))
    private val today = timeProvider.todayDateString()

    val uiState: StateFlow<HomeUiState> = combine(
        sessionEngine.activeSession,
        repository.observeAllAppSettings(),
        repository.observeDailyUsage(today),
        _permissionHealth
    ) { activeSession, apps, dailyUsages, permissions ->
        val usageByPkg = dailyUsages.associateBy { it.packageName }
        val summaries = apps.map { app ->
            val usage = usageByPkg[app.packageName]
            val used = usage?.sessionsUsed ?: 0
            val remaining = (app.sessionsPerDay - used).coerceAtLeast(0)
            ProtectedAppSummary(
                settings = app,
                sessionsUsedToday = used,
                sessionsRemainingToday = remaining,
                totalSecondsUsedToday = usage?.totalUsageSeconds ?: 0
            )
        }
        val enabledSummaries = summaries.filter { it.settings.protectionEnabled }
        HomeUiState(
            activeSession = activeSession,
            protectedApps = summaries,
            totalSessionsRemainingToday = enabledSummaries.sumOf { it.sessionsRemainingToday },
            permissionHealth = permissions
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = HomeUiState(permissionHealth = _permissionHealth.value)
    )

    fun refreshState() {
        _permissionHealth.value = PermissionChecker.checkHealth(appContext)
        viewModelScope.launch {
            dailyResetManager.ensureDailyStateCurrent()
        }
    }

    companion object {
        fun factory(app: FocusLockApplication): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return HomeViewModel(
                        appContext = app,
                        repository = app.repository,
                        sessionEngine = app.sessionEngine,
                        dailyResetManager = app.dailyResetManager,
                        timeProvider = app.timeProvider
                    ) as T
                }
            }
    }
}
