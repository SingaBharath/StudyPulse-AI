package com.bharath.studypulseai.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "stress_check_ins")
data class StressCheckIn(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val timestamp: Long = System.currentTimeMillis(),
    val stressLevel: Int,
    val sleepHours: Float,
    val examSubject: String,
)
