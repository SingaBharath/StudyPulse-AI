package com.bharath.studypulseai.data.repository

import com.bharath.studypulseai.data.local.CalmPreferences
import com.bharath.studypulseai.data.local.dao.BreathingSessionDao
import com.bharath.studypulseai.data.local.dao.StressAssessmentDao
import com.bharath.studypulseai.data.local.dao.StressCheckInDao
import com.bharath.studypulseai.data.local.dao.StudyNoteDao
import com.bharath.studypulseai.data.local.entity.BreathingSession
import com.bharath.studypulseai.data.local.entity.StressAssessment
import com.bharath.studypulseai.data.local.entity.StressCheckIn
import com.bharath.studypulseai.domain.calm.CalmStudyHelper
import com.bharath.studypulseai.domain.calm.GeminiStudyPlanGenerator
import com.bharath.studypulseai.domain.calm.PacingEngine
import com.bharath.studypulseai.domain.model.BreathingTechnique
import com.bharath.studypulseai.domain.model.CalmStudyPlan
import com.bharath.studypulseai.domain.model.StressAssessmentResult
import com.bharath.studypulseai.domain.model.WeeklyBreathingStats
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.Calendar

class CalmRepository(
    private val stressCheckInDao: StressCheckInDao,
    private val studyNoteDao: StudyNoteDao,
    private val breathingSessionDao: BreathingSessionDao,
    private val stressAssessmentDao: StressAssessmentDao,
    private val preferences: CalmPreferences? = null,
    private val calmStudyHelper: CalmStudyHelper = CalmStudyHelper(
        localEngine = PacingEngine(),
        remoteGenerator = GeminiStudyPlanGenerator(),
    ),
) {

    val recentCheckIns: Flow<List<StressCheckIn>> = stressCheckInDao.getRecentCheckIns()
    val recentAssessments: Flow<List<StressAssessment>> = stressAssessmentDao.getRecentAssessments()

    private val _weeklyGoalLevel = MutableStateFlow(preferences?.getWeeklyGoalLevel() ?: 3)
    val weeklyGoalLevel: StateFlow<Int> = _weeklyGoalLevel.asStateFlow()

    private val _reminderEnabled = MutableStateFlow(preferences?.isReminderEnabled() ?: false)
    val reminderEnabled: StateFlow<Boolean> = _reminderEnabled.asStateFlow()

    fun setWeeklyGoalLevel(level: Int) {
        val clamped = level.coerceIn(1, 5)
        preferences?.setWeeklyGoalLevel(clamped)
        _weeklyGoalLevel.value = clamped
    }

    fun setReminderEnabled(enabled: Boolean) {
        preferences?.setReminderEnabled(enabled)
        _reminderEnabled.value = enabled
    }

    val availableStudySubjects: Flow<List<String>> = studyNoteDao.observeAll().map { notes ->
        notes.map { it.subject.trim() }
            .filter { it.isNotBlank() }
            .distinct()
    }

    fun observeWeeklyBreathingStats(): Flow<WeeklyBreathingStats> {
        val weekAgo = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, -6)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        return breathingSessionDao.observeSessionsSince(weekAgo).map { sessions ->
            val totalSeconds = sessions.sumOf { it.durationSec }
            WeeklyBreathingStats(
                sessionCount = sessions.size,
                totalMinutes = if (totalSeconds == 0) 0 else (totalSeconds + 59) / 60,
            )
        }
    }

    suspend fun saveBreathingSession(
        technique: BreathingTechnique,
        durationSec: Int,
        moodAfter: Int,
    ): Long {
        return breathingSessionDao.insert(
            BreathingSession(
                timestamp = System.currentTimeMillis(),
                technique = technique.displayName,
                durationSec = durationSec.coerceAtLeast(1),
                moodAfter = moodAfter.coerceIn(1, 5),
            )
        )
    }

    suspend fun saveStressAssessment(result: StressAssessmentResult): StressAssessment {
        val now = System.currentTimeMillis()
        val assessment = StressAssessment(
            timestamp = now,
            totalScore = result.totalScore,
            stressLevel = result.stressLevel,
            answersJson = result.answersJson,
            examSubject = result.examSubject,
        )
        val insertedId = stressAssessmentDao.insert(assessment)

        // Keep legacy StressCheckIn history in sync so Insights & downstream flows stay unified
        stressCheckInDao.insert(
            StressCheckIn(
                timestamp = now,
                stressLevel = result.stressLevel,
                sleepHours = result.sleepHours.coerceIn(3f, 10f),
                examSubject = result.examSubject,
            )
        )

        return assessment.copy(id = insertedId.toInt())
    }

    suspend fun deleteStressAssessment(assessment: StressAssessment) {
        stressAssessmentDao.delete(assessment)
    }

    suspend fun generateAssessmentSummary(result: StressAssessmentResult): String {
        return calmStudyHelper.generateStressSummary(
            subject = result.examSubject,
            totalScore = result.totalScore,
            stressLevel = result.stressLevel,
            topDrivers = result.topDrivers,
        )
    }

    suspend fun saveCheckIn(
        examSubject: String,
        stressLevel: Int,
        sleepHours: Float,
    ): StressCheckIn {
        val checkIn = StressCheckIn(
            timestamp = System.currentTimeMillis(),
            stressLevel = stressLevel.coerceIn(1, 5),
            sleepHours = sleepHours.coerceIn(3f, 10f),
            examSubject = examSubject.trim().ifBlank { "Study Session" },
        )
        val insertedId = stressCheckInDao.insert(checkIn)
        return checkIn.copy(id = insertedId.toInt())
    }

    suspend fun deleteCheckIn(checkIn: StressCheckIn) {
        stressCheckInDao.delete(checkIn)
    }

    suspend fun generateCalmPlan(
        examSubject: String,
        stressLevel: Int,
        sleepHours: Float,
    ): Result<CalmStudyPlan> {
        val topics = extractTopicsForSubject(examSubject)
        return calmStudyHelper.createStudyPlan(
            subject = examSubject,
            topics = topics,
            stressLevel = stressLevel,
            sleepHours = sleepHours,
        )
    }

    private suspend fun extractTopicsForSubject(examSubject: String): List<String> {
        val query = examSubject.trim().lowercase()
        if (query.isBlank()) return emptyList()

        val allNotes = studyNoteDao.observeAll().first()
        val matchingNotes = allNotes.filter { note ->
            val noteSubject = note.subject.trim().lowercase()
            noteSubject.isNotBlank() && (noteSubject.contains(query) || query.contains(noteSubject))
        }

        if (matchingNotes.isEmpty()) return emptyList()

        return matchingNotes
            .flatMap { note ->
                val noteLines = note.topicNotes
                    .lines()
                    .map { line ->
                        line.trim()
                            .trimStart('-', '*', '•', '–')
                            .replaceFirst(Regex("^\\d+([.)]|\\s)\\s*"), "")
                            .trim()
                    }
                    .filter { it.length >= 3 }

                if (noteLines.isNotEmpty()) noteLines else listOf(note.subject)
            }
            .distinctBy { it.lowercase() }
    }
}
