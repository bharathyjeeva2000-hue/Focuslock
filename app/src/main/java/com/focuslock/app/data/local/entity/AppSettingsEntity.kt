package com.focuslock.app.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "app_settings")
data class AppSettingsEntity(
    @PrimaryKey
    val packageName: String,
    val appName: String,
    val sessionDurationSeconds: Int = 300,
    val sessionsPerDay: Int = 5,
    val strictMode: Boolean = true,
    val protectionEnabled: Boolean = true,
    val createdAt: Long,
    val updatedAt: Long
)
