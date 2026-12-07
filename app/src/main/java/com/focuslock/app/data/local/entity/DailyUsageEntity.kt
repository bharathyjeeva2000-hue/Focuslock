package com.focuslock.app.data.local.entity

import androidx.room.Entity

@Entity(
    tableName = "daily_usage",
    primaryKeys = ["packageName", "date"]
)
data class DailyUsageEntity(
    val packageName: String,
    val date: String,
    val sessionsUsed: Int = 0,
    val totalUsageSeconds: Int = 0,
    val resetDate: String
)
