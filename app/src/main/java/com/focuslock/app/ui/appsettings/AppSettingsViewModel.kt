package com.focuslock.app.ui.appsettings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.focuslock.app.FocusLockApplication
import com.focuslock.app.data.local.entity.AppSettingsEntity
import com.focuslock.app.data.repository.FocusLockRepository
import com.focuslock.app.domain.engine.SessionEngine
import com.focuslock.app.domain.time.TimeProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AppSettingsUiState(
    val packageName: String = "",
    val appName: String = "",
    val durationMinutes: Int = 5,
    val sessionsPerDay: Int = 5,
    val strictMode: Boolean = true,
    val protectionEnabled: Boolean = true,
    val isLoaded: Boolean = false
)

class AppSettingsViewModel(
    private val packageName: String,
    private val repository: FocusLockRepository,
    private val sessionEngine: SessionEngine,
    private val timeProvider: TimeProvider
) : ViewModel() {

    private var originalEntity: AppSettingsEntity? = null
    private val _uiState = MutableStateFlow(AppSettingsUiState(packageName = packageName))
    val uiState: StateFlow<AppSettingsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val entity = repository.getAppSettings(packageName)
            originalEntity = entity
            if (entity != null) {
                _uiState.update {
                    it.copy(
                        appName = entity.appName,
                        durationMinutes = (entity.sessionDurationSeconds / 60).coerceAtLeast(1),
                        sessionsPerDay = entity.sessionsPerDay.coerceAtLeast(1),
                        strictMode = entity.strictMode,
                        protectionEnabled = entity.protectionEnabled,
                        isLoaded = true
                    )
                }
            }
        }
    }

    fun setDurationMinutes(minutes: Int) {
        _uiState.update { it.copy(durationMinutes = minutes.coerceIn(1, 180)) }
    }

    fun setSessionsPerDay(count: Int) {
        _uiState.update { it.copy(sessionsPerDay = count.coerceIn(1, 50)) }
    }

    fun setStrictMode(enabled: Boolean) {
        _uiState.update { it.copy(strictMode = enabled) }
    }

    fun setProtectionEnabled(enabled: Boolean) {
        _uiState.update { it.copy(protectionEnabled = enabled) }
    }

    fun save(onComplete: () -> Unit) {
        val current = _uiState.value
        val base = originalEntity ?: return
        viewModelScope.launch {
            val updated = base.copy(
                sessionDurationSeconds = current.durationMinutes * 60,
                sessionsPerDay = current.sessionsPerDay,
                strictMode = current.strictMode,
                protectionEnabled = current.protectionEnabled,
                updatedAt = timeProvider.currentTimeMillis()
            )
            repository.saveAppSettings(updated)
            sessionEngine.onAppProtectionUpdated(packageName)
            onComplete()
        }
    }

    companion object {
        fun factory(app: FocusLockApplication, packageName: String): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return AppSettingsViewModel(
                        packageName = packageName,
                        repository = app.repository,
                        sessionEngine = app.sessionEngine,
                        timeProvider = app.timeProvider
                    ) as T
                }
            }
    }
}
