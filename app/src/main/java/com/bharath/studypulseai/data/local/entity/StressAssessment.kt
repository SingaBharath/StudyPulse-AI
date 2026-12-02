package com.bharath.studypulseai.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "stress_assessments")
data class StressAssessment(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val timestamp: Long = System.currentTimeMillis(),
    val totalScore: Int,
    val stressLevel: Int,
    val answersJson: String,
    val examSubject: String,
)
