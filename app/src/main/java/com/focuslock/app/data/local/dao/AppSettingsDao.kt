package com.focuslock.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.focuslock.app.data.local.entity.AppSettingsEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AppSettingsDao {
    @Query("SELECT * FROM app_settings ORDER BY appName COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<AppSettingsEntity>>

    @Query("SELECT * FROM app_settings ORDER BY appName COLLATE NOCASE ASC")
    suspend fun getAll(): List<AppSettingsEntity>

    @Query("SELECT * FROM app_settings WHERE packageName = :packageName LIMIT 1")
    suspend fun getByPackage(packageName: String): AppSettingsEntity?

    @Query("SELECT * FROM app_settings WHERE packageName = :packageName LIMIT 1")
    fun observeByPackage(packageName: String): Flow<AppSettingsEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: AppSettingsEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(entities: List<AppSettingsEntity>)

    @Update
    suspend fun update(entity: AppSettingsEntity)

    @Query("DELETE FROM app_settings WHERE packageName = :packageName")
    suspend fun deleteByPackage(packageName: String)
}
