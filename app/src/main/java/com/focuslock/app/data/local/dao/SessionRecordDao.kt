package com.focuslock.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.focuslock.app.data.local.entity.SessionRecordEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SessionRecordDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(record: SessionRecordEntity): Long

    @Query("SELECT * FROM session_records ORDER BY endTime DESC LIMIT :limit")
    fun observeRecent(limit: Int = 50): Flow<List<SessionRecordEntity>>

    @Query("SELECT * FROM session_records WHERE date = :date ORDER BY endTime DESC")
    fun observeByDate(date: String): Flow<List<SessionRecordEntity>>
}
