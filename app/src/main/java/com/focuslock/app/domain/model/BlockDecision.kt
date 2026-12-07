package com.focuslock.app.domain.model

data class BlockEvent(
    val packageName: String,
    val appName: String,
    val titleMessage: String,
    val subtitleMessage: String,
    val sessionsRemainingToday: Int,
    val sessionsAllowedToday: Int,
    val isDailyLimitExhausted: Boolean,
    val timestampMillis: Long
)

data class PermissionHealth(
    val accessibilityEnabled: Boolean,
    val usageStatsEnabled: Boolean,
    val notificationsEnabled: Boolean,
    val batteryOptimizationIgnored: Boolean
) {
    val corePermissionsReady: Boolean
        get() = accessibilityEnabled && usageStatsEnabled

    val setupCompletedCount: Int
        get() = listOf(accessibilityEnabled, usageStatsEnabled, notificationsEnabled).count { it }

    val setupTotalCount: Int = 3
}
