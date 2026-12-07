package com.focuslock.app.ui.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.focuslock.app.FocusLockApplication
import com.focuslock.app.data.preferences.AppThemeMode
import com.focuslock.app.data.preferences.FocusLockPreferences
import com.focuslock.app.domain.model.PermissionHealth
import com.focuslock.app.domain.time.TimeProvider
import com.focuslock.app.util.PermissionChecker
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsUiState(
    val permissionHealth: PermissionHealth,
    val themeMode: AppThemeMode = AppThemeMode.DARK,
    val lastResetDate: String = "",
    val timezoneId: String = ""
)

class SettingsViewModel(
    private val appContext: Context,
    private val preferences: FocusLockPreferences,
    private val timeProvider: TimeProvider
) : ViewModel() {

    private val _permissionHealth = MutableStateFlow(PermissionChecker.checkHealth(appContext))

    val uiState: StateFlow<SettingsUiState> = combine(
        _permissionHealth,
        preferences.themeModeFlow,
        preferences.lastResetDateFlow
    ) { health, theme, lastReset ->
        SettingsUiState(
            permissionHealth = health,
            themeMode = theme,
            lastResetDate = lastReset ?: timeProvider.todayDateString(),
            timezoneId = timeProvider.zoneId().id
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = SettingsUiState(
            permissionHealth = _permissionHealth.value,
            timezoneId = timeProvider.zoneId().id
        )
    )

    fun refreshPermissions() {
        _permissionHealth.value = PermissionChecker.checkHealth(appContext)
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch {
            preferences.setThemeMode(mode)
        }
    }

    companion object {
        fun factory(app: FocusLockApplication): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return SettingsViewModel(
                        appContext = app,
                        preferences = app.preferences,
                        timeProvider = app.timeProvider
                    ) as T
                }
            }
    }
}
