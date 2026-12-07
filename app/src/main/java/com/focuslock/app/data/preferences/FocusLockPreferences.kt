package com.focuslock.app.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "focuslock_prefs")

enum class AppThemeMode(val label: String) {
    DARK("Dark (Default)"),
    AMOLED("Midnight AMOLED"),
    SYSTEM("System Default")
}

data class PersistedSessionSnapshot(
    val packageName: String,
    val appName: String,
    val remainingMillis: Long,
    val totalDurationSeconds: Int,
    val sessionStartWallMillis: Long,
    val date: String
)

open class FocusLockPreferences(private val context: Context) {

    private object Keys {
        val LAST_RESET_DATE = stringPreferencesKey("last_reset_date")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val MASTER_PROTECTION_ENABLED = booleanPreferencesKey("master_protection_enabled")

        val SNAPSHOT_PACKAGE = stringPreferencesKey("snapshot_package")
        val SNAPSHOT_APP_NAME = stringPreferencesKey("snapshot_app_name")
        val SNAPSHOT_REMAINING_MILLIS = longPreferencesKey("snapshot_remaining_millis")
        val SNAPSHOT_TOTAL_SECONDS = intPreferencesKey("snapshot_total_seconds")
        val SNAPSHOT_START_WALL = longPreferencesKey("snapshot_start_wall")
        val SNAPSHOT_DATE = stringPreferencesKey("snapshot_date")
    }

    val lastResetDateFlow: Flow<String?> = context.dataStore.data.map { it[Keys.LAST_RESET_DATE] }

    val themeModeFlow: Flow<AppThemeMode> = context.dataStore.data.map { prefs ->
        val raw = prefs[Keys.THEME_MODE] ?: AppThemeMode.DARK.name
        runCatching { AppThemeMode.valueOf(raw) }.getOrDefault(AppThemeMode.DARK)
    }

    val masterProtectionFlow: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.MASTER_PROTECTION_ENABLED] ?: true
    }

    open suspend fun getLastResetDate(): String? = lastResetDateFlow.first()

    open suspend fun setLastResetDate(date: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LAST_RESET_DATE] = date
        }
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.dataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = mode.name
        }
    }

    suspend fun setMasterProtectionEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.MASTER_PROTECTION_ENABLED] = enabled
        }
    }

    open suspend fun saveSessionSnapshot(snapshot: PersistedSessionSnapshot?) {
        context.dataStore.edit { prefs ->
            if (snapshot == null) {
                prefs.remove(Keys.SNAPSHOT_PACKAGE)
                prefs.remove(Keys.SNAPSHOT_APP_NAME)
                prefs.remove(Keys.SNAPSHOT_REMAINING_MILLIS)
                prefs.remove(Keys.SNAPSHOT_TOTAL_SECONDS)
                prefs.remove(Keys.SNAPSHOT_START_WALL)
                prefs.remove(Keys.SNAPSHOT_DATE)
            } else {
                prefs[Keys.SNAPSHOT_PACKAGE] = snapshot.packageName
                prefs[Keys.SNAPSHOT_APP_NAME] = snapshot.appName
                prefs[Keys.SNAPSHOT_REMAINING_MILLIS] = snapshot.remainingMillis
                prefs[Keys.SNAPSHOT_TOTAL_SECONDS] = snapshot.totalDurationSeconds
                prefs[Keys.SNAPSHOT_START_WALL] = snapshot.sessionStartWallMillis
                prefs[Keys.SNAPSHOT_DATE] = snapshot.date
            }
        }
    }

    open suspend fun getSessionSnapshot(): PersistedSessionSnapshot? {
        val prefs = context.dataStore.data.first()
        val pkg = prefs[Keys.SNAPSHOT_PACKAGE] ?: return null
        val remaining = prefs[Keys.SNAPSHOT_REMAINING_MILLIS] ?: return null
        if (remaining <= 0L) return null
        return PersistedSessionSnapshot(
            packageName = pkg,
            appName = prefs[Keys.SNAPSHOT_APP_NAME] ?: pkg,
            remainingMillis = remaining,
            totalDurationSeconds = prefs[Keys.SNAPSHOT_TOTAL_SECONDS] ?: 300,
            sessionStartWallMillis = prefs[Keys.SNAPSHOT_START_WALL] ?: System.currentTimeMillis(),
            date = prefs[Keys.SNAPSHOT_DATE] ?: ""
        )
    }
}
