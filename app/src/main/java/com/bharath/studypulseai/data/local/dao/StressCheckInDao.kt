package com.bharath.studypulseai.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.bharath.studypulseai.data.local.entity.StressCheckIn
import kotlinx.coroutines.flow.Flow

@Dao
interface StressCheckInDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(checkIn: StressCheckIn): Long

    @Delete
    suspend fun delete(checkIn: StressCheckIn)

    @Query("SELECT * FROM stress_check_ins ORDER BY timestamp DESC LIMIT 7")
    fun getRecentCheckIns(): Flow<List<StressCheckIn>>
}
