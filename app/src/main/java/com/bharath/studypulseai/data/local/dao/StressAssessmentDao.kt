package com.bharath.studypulseai.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.bharath.studypulseai.data.local.entity.StressAssessment
import kotlinx.coroutines.flow.Flow

@Dao
interface StressAssessmentDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(assessment: StressAssessment): Long

    @Delete
    suspend fun delete(assessment: StressAssessment)

    @Query("SELECT * FROM stress_assessments ORDER BY timestamp DESC LIMIT 7")
    fun getRecentAssessments(): Flow<List<StressAssessment>>
}
