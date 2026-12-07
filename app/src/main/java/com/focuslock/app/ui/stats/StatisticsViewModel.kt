package com.focuslock.app.ui.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.focuslock.app.FocusLockApplication
import com.focuslock.app.data.local.entity.SessionRecordEntity
import com.focuslock.app.data.repository.FocusLockRepository
import com.focuslock.app.domain.time.TimeProvider
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.Instant
import java.time.format.TextStyle
import java.util.Locale

data class DailyChartPoint(
    val date: String,
    val dayLabel: String,
    val totalMinutes: Int,
    val sessionsCount: Int
)

data class AppUsageBreakdown(
    val packageName: String,
    val appName: String,
    val sessionsCount: Int,
    val totalMinutes: Int
)

data class StatisticsUiState(
    val sessionsCompletedToday: Int = 0,
    val sessionsRemainingToday: Int = 0,
    val totalMinutesToday: Int = 0,
    val weeklyChart: List<DailyChartPoint> = emptyList(),
    val mostOpenedApps: List<AppUsageBreakdown> = emptyList(),
    val recentHistory: List<Pair<SessionRecordEntity, String>> = emptyList()
)

class StatisticsViewModel(
    repository: FocusLockRepository,
    timeProvider: TimeProvider
) : ViewModel() {

    private val zone = timeProvider.zoneId()
    private val todayLocalDate = Instant.ofEpochMilli(timeProvider.currentTimeMillis())
        .atZone(zone)
        .toLocalDate()
    private val todayStr = todayLocalDate.toString()
    private val sevenDaysAgoStr = todayLocalDate.minusDays(6).toString()

    val uiState: StateFlow<StatisticsUiState> = combine(
        repository.observeAllAppSettings(),
        repository.observeUsageFromDate(sevenDaysAgoStr),
        repository.observeRecentSessions(limit = 30)
    ) { apps, weeklyUsage, recentSessions ->
        val appNames = apps.associate { it.packageName to it.appName }
        val todayUsage = weeklyUsage.filter { it.date == todayStr }

        val completedToday = todayUsage.sumOf { it.sessionsUsed }
        val totalAllowedToday = apps.filter { it.protectionEnabled }.sumOf { it.sessionsPerDay }
        val remainingToday = (totalAllowedToday - completedToday).coerceAtLeast(0)
        val totalSecondsToday = todayUsage.sumOf { it.totalUsageSeconds }

        val usageByDate = weeklyUsage.groupBy { it.date }
        val chartPoints = (6 downTo 0).map { daysBack ->
            val dateObj = todayLocalDate.minusDays(daysBack.toLong())
            val key = dateObj.toString()
            val rows = usageByDate[key].orEmpty()
            DailyChartPoint(
                date = key,
                dayLabel = dateObj.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()),
                totalMinutes = rows.sumOf { it.totalUsageSeconds } / 60,
                sessionsCount = rows.sumOf { it.sessionsUsed }
            )
        }

        val breakdown = weeklyUsage
            .groupBy { it.packageName }
            .map { (pkg, rows) ->
                AppUsageBreakdown(
                    packageName = pkg,
                    appName = appNames[pkg] ?: pkg,
                    sessionsCount = rows.sumOf { it.sessionsUsed },
                    totalMinutes = rows.sumOf { it.totalUsageSeconds } / 60
                )
            }
            .filter { it.sessionsCount > 0 }
            .sortedByDescending { it.sessionsCount }

        val historyWithNames = recentSessions.map { rec ->
            rec to (appNames[rec.packageName] ?: rec.packageName)
        }

        StatisticsUiState(
            sessionsCompletedToday = completedToday,
            sessionsRemainingToday = remainingToday,
            totalMinutesToday = totalSecondsToday / 60,
            weeklyChart = chartPoints,
            mostOpenedApps = breakdown,
            recentHistory = historyWithNames
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = StatisticsUiState()
    )

    companion object {
        fun factory(app: FocusLockApplication): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return StatisticsViewModel(
                        repository = app.repository,
                        timeProvider = app.timeProvider
                    ) as T
                }
            }
    }
}
