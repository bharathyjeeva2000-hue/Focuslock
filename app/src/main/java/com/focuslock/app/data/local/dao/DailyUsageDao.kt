package com.focuslock.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.focuslock.app.data.local.entity.DailyUsageEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface DailyUsageDao {
    @Query("SELECT * FROM daily_usage WHERE date = :date")
    fun observeByDate(date: String): Flow<List<DailyUsageEntity>>

    @Query("SELECT * FROM daily_usage WHERE date = :date")
    suspend fun getByDate(date: String): List<DailyUsageEntity>

    @Query("SELECT * FROM daily_usage WHERE packageName = :packageName AND date = :date LIMIT 1")
    suspend fun getForPackageAndDate(packageName: String, date: String): DailyUsageEntity?

    @Query("SELECT * FROM daily_usage WHERE date >= :startDate ORDER BY date ASC")
    fun observeFromDate(startDate: String): Flow<List<DailyUsageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(usage: DailyUsageEntity)

    @Query("DELETE FROM daily_usage WHERE packageName = :packageName AND date = :date")
    suspend fun deleteForPackageAndDate(packageName: String, date: String)
}
