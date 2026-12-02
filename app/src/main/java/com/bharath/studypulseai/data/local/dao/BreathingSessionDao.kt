package com.bharath.studypulseai.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.bharath.studypulseai.data.local.entity.BreathingSession
import kotlinx.coroutines.flow.Flow

@Dao
interface BreathingSessionDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(session: BreathingSession): Long

    @Query("SELECT * FROM breathing_sessions WHERE timestamp >= :sinceTimestamp ORDER BY timestamp DESC")
    fun observeSessionsSince(sinceTimestamp: Long): Flow<List<BreathingSession>>
}
