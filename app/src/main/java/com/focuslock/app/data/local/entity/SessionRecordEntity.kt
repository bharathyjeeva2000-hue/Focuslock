package com.focuslock.app.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "session_records",
    indices = [Index(value = ["date"]), Index(value = ["packageName"])]
)
data class SessionRecordEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val packageName: String,
    val startTime: Long,
    val endTime: Long,
    val durationUsed: Int,
    val sessionStatus: String,
    val date: String
)
