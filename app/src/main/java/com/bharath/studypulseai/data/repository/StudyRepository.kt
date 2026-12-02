package com.bharath.studypulseai.data.repository

import com.bharath.studypulseai.data.local.dao.StudyNoteDao
import com.bharath.studypulseai.data.mapper.StudyNoteMapper.toDomainList
import com.bharath.studypulseai.data.mapper.StudyNoteMapper.toEntity
import com.bharath.studypulseai.domain.calm.CalmStudyHelper
import com.bharath.studypulseai.domain.calm.GeminiStudyPlanGenerator
import com.bharath.studypulseai.domain.calm.PacingEngine
import com.bharath.studypulseai.domain.model.GeneratedStudyContent
import com.bharath.studypulseai.domain.model.StudyNote
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.Calendar

class StudyRepository(
    private val dao: StudyNoteDao,
    private val calmStudyHelper: CalmStudyHelper = CalmStudyHelper(
        localEngine = PacingEngine(),
        remoteGenerator = GeminiStudyPlanGenerator(),
    ),
) {

    // ── Observe ───────────────────────────────────────────────────────────────

    val allNotes: Flow<List<StudyNote>>
        get() = dao.observeAll().map { it.toDomainList() }

    val pendingNotes: Flow<List<StudyNote>>
        get() = dao.observePending().map { it.toDomainList() }

    val completedNotes: Flow<List<StudyNote>>
        get() = dao.observeCompleted().map { it.toDomainList() }

    val pinnedNotes: Flow<List<StudyNote>>
        get() = dao.observePinned().map { it.toDomainList() }

    fun dueTodayNotes(): Flow<List<StudyNote>> {
        val (start, end) = todayBoundsMillis()
        return dao.observeDueToday(start, end).map { it.toDomainList() }
    }

    fun dueTodayRemainingCount(): Flow<Int> {
        val (start, end) = todayBoundsMillis()
        return dao.observeDueTodayRemainingCount(start, end)
    }

    fun overdueNotes(): Flow<List<StudyNote>> {
        val (start, _) = todayBoundsMillis()
        return dao.observeOverdue(start).map { it.toDomainList() }
    }

    fun search(query: String): Flow<List<StudyNote>> =
        dao.search(query).map { it.toDomainList() }

    val totalCount: Flow<Int> = dao.observeTotalCount()
    val completedCount: Flow<Int> = dao.observeCompletedCount()
    val totalReviews: Flow<Int> = dao.observeTotalReviews().map { it ?: 0 }

    // ── Mutations ─────────────────────────────────────────────────────────────

    suspend fun insert(note: StudyNote): Long = dao.insert(note.toEntity())
    suspend fun update(note: StudyNote) = dao.update(note.toEntity())
    suspend fun delete(note: StudyNote) = dao.delete(note.toEntity())

    suspend fun setCompleted(id: Int, done: Boolean) {
        val now = System.currentTimeMillis()
        dao.setCompleted(
            id = id,
            done = done,
            completedAt = if (done) now else null,
            now = now,
        )
    }

    suspend fun setPinned(id: Int, pinned: Boolean) = dao.setPinned(id, pinned)

    suspend fun recordReview(id: Int) {
        val entity = dao.findById(id) ?: return
        val next = scheduleNextReview(entity.reviewCount)
        dao.recordReview(id, next)
    }

    // ── Input-Driven AI Flashcard Generation ──────────────────────────────────

    suspend fun generateStudyContent(subject: String, rawNotes: String): Result<GeneratedStudyContent> =
        calmStudyHelper.generateStudyContent(subject = subject, notes = rawNotes)

    suspend fun generateAiSummary(
        subject: String,
        rawNotes: String,
        styleIndex: Int = 0,
    ): Result<String> = generateStudyContent(subject, rawNotes).map { content ->
        formatGeneratedContent(content, styleIndex)
    }

    private fun formatGeneratedContent(
        content: GeneratedStudyContent,
        styleIndex: Int,
    ): String {
        val mode = (styleIndex % 4 + 4) % 4
        val bulletsText = content.keyBullets
            .mapIndexed { idx, bullet -> "${idx + 1}. $bullet" }
            .joinToString("\n")
        val primaryCard = content.flashcards.firstOrNull()

        return when (mode) {
            0 -> buildString {
                appendLine("Key Concepts (${content.subject}):")
                appendLine(bulletsText)
                if (primaryCard != null) {
                    appendLine()
                    appendLine("Active Recall Flashcard:")
                    appendLine("Q: ${primaryCard.q}")
                    appendLine("A: ${primaryCard.a}")
                }
                appendLine()
                appendLine("Pacing (${content.estimatedMinutes} min):")
                append(content.pacingTip)
            }.trimEnd()

            1 -> buildString {
                if (content.flashcards.isNotEmpty()) {
                    appendLine("Flashcards (${content.subject}):")
                    content.flashcards.forEachIndexed { idx, card ->
                        appendLine("Q${idx + 1}: ${card.q}")
                        appendLine("A${idx + 1}: ${card.a}")
                        if (idx < content.flashcards.lastIndex) appendLine()
                    }
                    appendLine()
                }
                appendLine("Summary Points:")
                appendLine(bulletsText)
                appendLine()
                append("Estimated study time: ${content.estimatedMinutes} min")
            }.trimEnd()

            2 -> buildString {
                appendLine("High-Yield Takeaways — ${content.subject}:")
                content.keyBullets.reversed().forEach { bullet ->
                    appendLine("• $bullet")
                }
                appendLine()
                appendLine("Coach Tip (${content.estimatedMinutes} min):")
                append(content.pacingTip)
            }.trimEnd()

            else -> buildString {
                appendLine("Rapid Recall — ${content.subject}:")
                if (primaryCard != null) {
                    appendLine("FRONT: ${primaryCard.q}")
                    appendLine("BACK: ${primaryCard.a}")
                    appendLine()
                }
                appendLine("Checkpoints:")
                append(bulletsText)
            }.trimEnd()
        }
    }

    private fun scheduleNextReview(reviewCount: Int): Long {
        val days = when (reviewCount) {
            0 -> 1
            1 -> 3
            2 -> 7
            3 -> 14
            else -> 30
        }
        return System.currentTimeMillis() + days * 86_400_000L
    }

    companion object {
        fun todayBoundsMillis(): Pair<Long, Long> {
            val cal = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val startOfDay = cal.timeInMillis
            cal.set(Calendar.HOUR_OF_DAY, 23)
            cal.set(Calendar.MINUTE, 59)
            cal.set(Calendar.SECOND, 59)
            cal.set(Calendar.MILLISECOND, 999)
            val endOfDay = cal.timeInMillis
            return startOfDay to endOfDay
        }
    }
}
