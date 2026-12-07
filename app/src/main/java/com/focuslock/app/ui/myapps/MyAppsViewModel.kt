package com.focuslock.app.ui.myapps

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.focuslock.app.FocusLockApplication
import com.focuslock.app.data.repository.FocusLockRepository
import com.focuslock.app.data.repository.InstalledAppsRepository
import com.focuslock.app.domain.engine.SessionEngine
import com.focuslock.app.domain.model.InstalledAppInfo
import com.focuslock.app.domain.time.TimeProvider
import com.focuslock.app.service.FocusMonitorService
import com.focuslock.app.ui.home.ProtectedAppSummary
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class MyAppsUiState(
    val searchQuery: String = "",
    val selectedApps: List<ProtectedAppSummary> = emptyList(),
    val isPickerOpen: Boolean = false,
    val pickerSearchQuery: String = "",
    val installedApps: List<InstalledAppInfo> = emptyList(),
    val pendingPickerSelection: Set<String> = emptySet(),
    val isLoadingInstalledApps: Boolean = false
)

class MyAppsViewModel(
    private val appContext: Context,
    private val repository: FocusLockRepository,
    private val installedAppsRepository: InstalledAppsRepository,
    private val sessionEngine: SessionEngine,
    private val timeProvider: TimeProvider
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    private val _isPickerOpen = MutableStateFlow(false)
    private val _pickerSearchQuery = MutableStateFlow("")
    private val _installedApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    private val _pendingSelection = MutableStateFlow<Set<String>>(emptySet())
    private val _isLoading = MutableStateFlow(false)

    private val today = timeProvider.todayDateString()

    val uiState: StateFlow<MyAppsUiState> = combine(
        _searchQuery,
        repository.observeAllAppSettings(),
        repository.observeDailyUsage(today),
        _isPickerOpen,
        _pickerSearchQuery,
        _installedApps,
        _pendingSelection,
        _isLoading
    ) { values ->
        val query = values[0] as String
        @Suppress("UNCHECKED_CAST")
        val apps = values[1] as List<com.focuslock.app.data.local.entity.AppSettingsEntity>
        @Suppress("UNCHECKED_CAST")
        val usages = values[2] as List<com.focuslock.app.data.local.entity.DailyUsageEntity>
        val pickerOpen = values[3] as Boolean
        val pickerQuery = values[4] as String
        @Suppress("UNCHECKED_CAST")
        val installed = values[5] as List<InstalledAppInfo>
        @Suppress("UNCHECKED_CAST")
        val pending = values[6] as Set<String>
        val loading = values[7] as Boolean

        val usageMap = usages.associateBy { it.packageName }
        val filteredSelected = apps
            .filter { query.isBlank() || it.appName.contains(query, ignoreCase = true) }
            .map { app ->
                val used = usageMap[app.packageName]?.sessionsUsed ?: 0
                ProtectedAppSummary(
                    settings = app,
                    sessionsUsedToday = used,
                    sessionsRemainingToday = (app.sessionsPerDay - used).coerceAtLeast(0),
                    totalSecondsUsedToday = usageMap[app.packageName]?.totalUsageSeconds ?: 0
                )
            }

        val filteredInstalled = installed.filter {
            pickerQuery.isBlank() || it.appName.contains(pickerQuery, ignoreCase = true)
        }

        MyAppsUiState(
            searchQuery = query,
            selectedApps = filteredSelected,
            isPickerOpen = pickerOpen,
            pickerSearchQuery = pickerQuery,
            installedApps = filteredInstalled,
            pendingPickerSelection = pending,
            isLoadingInstalledApps = loading
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = MyAppsUiState()
    )

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun openAppPicker() {
        _isPickerOpen.value = true
        _pickerSearchQuery.value = ""
        _pendingSelection.value = emptySet()
        viewModelScope.launch {
            _isLoading.value = true
            val protectedPkgs = repository.getAllAppSettings().map { it.packageName }.toSet()
            _installedApps.value = installedAppsRepository.getSelectableInstalledApps(protectedPkgs)
            _isLoading.value = false
        }
    }

    fun closeAppPicker() {
        _isPickerOpen.value = false
        _pendingSelection.value = emptySet()
    }

    fun updatePickerSearch(query: String) {
        _pickerSearchQuery.value = query
    }

    fun toggleCandidateSelection(packageName: String) {
        val current = _pendingSelection.value.toMutableSet()
        if (!current.add(packageName)) {
            current.remove(packageName)
        }
        _pendingSelection.value = current
    }

    fun confirmAddSelectedApps() {
        val chosen = _pendingSelection.value
        if (chosen.isEmpty()) {
            closeAppPicker()
            return
        }
        viewModelScope.launch {
            val mapByPkg = _installedApps.value.associateBy { it.packageName }
            val pairs = chosen.mapNotNull { pkg ->
                mapByPkg[pkg]?.let { it.packageName to it.appName }
            }
            repository.addAppsWithDefaults(pairs, timeProvider.currentTimeMillis())
            FocusMonitorService.start(appContext)
            closeAppPicker()
        }
    }

    fun removeProtectedApp(packageName: String) {
        viewModelScope.launch {
            repository.removeApp(packageName)
            sessionEngine.onAppProtectionUpdated(packageName)
        }
    }

    companion object {
        fun factory(app: FocusLockApplication): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return MyAppsViewModel(
                        appContext = app,
                        repository = app.repository,
                        installedAppsRepository = app.installedAppsRepository,
                        sessionEngine = app.sessionEngine,
                        timeProvider = app.timeProvider
                    ) as T
                }
            }
    }
}
