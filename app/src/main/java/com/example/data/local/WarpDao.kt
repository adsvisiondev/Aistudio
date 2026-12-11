package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface WarpDao {
    @Query("SELECT * FROM warp_profiles ORDER BY isActive DESC, createdAtMs DESC")
    fun observeAllProfiles(): Flow<List<WarpProfileEntity>>

    @Query("SELECT * FROM warp_profiles WHERE isActive = 1 LIMIT 1")
    fun observeActiveProfile(): Flow<WarpProfileEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProfile(profile: WarpProfileEntity): Long

    @Query("UPDATE warp_profiles SET isActive = 0")
    suspend fun clearAllActive()

    @Query("UPDATE warp_profiles SET isActive = 1 WHERE id = :id")
    suspend fun markActive(id: Long)

    @Transaction
    suspend fun setActiveProfile(id: Long) {
        clearAllActive()
        markActive(id)
    }

    @Query("DELETE FROM warp_profiles WHERE id = :id")
    suspend fun deleteProfileById(id: Long)

    @Query("SELECT * FROM connection_logs ORDER BY startedAtMs DESC LIMIT 25")
    fun observeRecentLogs(): Flow<List<ConnectionLogEntity>>

    @Insert
    suspend fun insertLog(log: ConnectionLogEntity)

    @Query("DELETE FROM connection_logs")
    suspend fun clearLogs()
}
