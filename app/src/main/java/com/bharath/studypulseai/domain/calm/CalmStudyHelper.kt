package com.bharath.studypulseai.domain.calm

import com.bharath.studypulseai.domain.model.BurnoutRisk
import com.bharath.studypulseai.domain.model.CalmStudyPlan
import com.bharath.studypulseai.domain.model.FlashcardItem
import com.bharath.studypulseai.domain.model.GeneratedStudyContent
import com.bharath.studypulseai.domain.model.StressDriver
import com.bharath.studypulseai.domain.model.StressLevelCategory
import com.bharath.studypulseai.domain.model.StressScoringEngine
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Pluggable AI interface for note summarization/flashcards, burnout-aware pacing, and stress reflection summaries.
 */
interface StudyPlanGenerator {
    suspend fun generateStudyContent(
        subject: String,
        notes: String,
    ): Result<GeneratedStudyContent>

    suspend fun generatePlan(
        subject: String,
        topics: List<String>,
        stressLevel: Int,
        sleepHours: Float,
    ): Result<CalmStudyPlan>

    suspend fun generateStressSummary(
        subject: String,
        totalScore: Int,
        stressLevel: Int,
        topDrivers: List<StressDriver>,
    ): Result<String>
}

/**
 * Offline TF-based study note extractor & rule-based burnout-aware pacing engine.
 * Works purely on user-provided subject and text on [Dispatchers.IO] without hardcoded domain assumptions.
 */
class PacingEngine(
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : StudyPlanGenerator {

    override suspend fun generateStudyContent(
        subject: String,
        notes: String,
    ): Result<GeneratedStudyContent> = withContext(ioDispatcher) {
        runCatching {
            val cleanSubject = subject.trim()
            val cleanNotes = notes.trim()
            if (cleanSubject.isBlank() && cleanNotes.isBlank()) {
                throw IllegalArgumentException("Subject and notes cannot both be empty")
            }
            val effectiveSubject = cleanSubject.ifBlank { "Study Topic" }
            val sourceText = cleanNotes.ifBlank { effectiveSubject }

            val sentences = splitIntoSentences(sourceText)
            val termFreq = computeTermFrequencies(sourceText)

            val rankedSentences = rankSentencesByTf(sentences, termFreq, maxResults = 4)
            val keyBullets = rankedSentences.ifEmpty { listOf(sourceText) }

            val flashcards = buildFlashcardsFromSentences(
                subject = effectiveSubject,
                sentences = keyBullets,
                termFreq = termFreq,
            )

            val wordCount = sourceText.split(Regex("\\s+")).count { it.isNotBlank() }
            val estimatedMinutes = (wordCount / 15).coerceIn(5, 90)
            val topTerm = topKeyword(termFreq)

            val pacingTip = if (topTerm != null) {
                "Focus on explaining '$topTerm' in $effectiveSubject out loud without looking at your notes, then take a 5-minute break."
            } else {
                "Review your $effectiveSubject notes using short active-recall intervals with brief breaks."
            }

            GeneratedStudyContent(
                subject = effectiveSubject,
                keyBullets = keyBullets,
                flashcards = flashcards,
                estimatedMinutes = estimatedMinutes,
                pacingTip = pacingTip,
                usedRemoteLlm = false,
            )
        }
    }

    override suspend fun generatePlan(
        subject: String,
        topics: List<String>,
        stressLevel: Int,
        sleepHours: Float,
    ): Result<CalmStudyPlan> = withContext(ioDispatcher) {
        runCatching {
            val cleanSubject = subject.trim().ifBlank { "Your Exam" }
            val normalizedTopics = topics
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinct()

            val effectiveTopics = if (normalizedTopics.isNotEmpty()) {
                normalizedTopics
            } else {
                listOf(
                    "$cleanSubject key concepts from your notes",
                    "$cleanSubject practice questions & summaries",
                )
            }

            val prompt = CalmStudyHelper.buildStudyPrompt(
                subject = cleanSubject,
                notes = effectiveTopics.joinToString("\n"),
            )

            when {
                stressLevel >= 4 || sleepHours < 5.5f -> {
                    val topTopics = effectiveTopics.take(2)
                    CalmStudyPlan(
                        subject = cleanSubject,
                        burnoutRisk = BurnoutRisk.HIGH,
                        blockMinutes = 25,
                        breakMinutes = 10,
                        strategyLabel = "25-min gentle sprints + 10-min breathing breaks",
                        selectedTopics = topTopics,
                        steps = listOf(
                            "Sprint 1 (25 min): Focus solely on ${topTopics[0]} — light review only.",
                            "Reset (10 min): Step away from screens and complete 2 cycles of calm breathing.",
                            if (topTopics.size > 1) {
                                "Sprint 2 (25 min): Gentle active recall on ${topTopics[1]}."
                            } else {
                                "Sprint 2 (25 min): Try 2 low-pressure practice prompts on $cleanSubject."
                            },
                            "Wrap up early: Protect tonight's sleep instead of pushing through full coverage.",
                        ),
                        wellnessTip = "Wellness tip: High fatigue lowers memory retention. Resting early today helps tomorrow's recall more than late-night cramming.",
                        llmPromptPreview = prompt,
                    )
                }

                stressLevel == 3 -> {
                    CalmStudyPlan(
                        subject = cleanSubject,
                        burnoutRisk = BurnoutRisk.MODERATE,
                        blockMinutes = 40,
                        breakMinutes = 10,
                        strategyLabel = "40-min active recall blocks + 10-min recovery breaks",
                        selectedTopics = effectiveTopics,
                        steps = listOf(
                            "Block 1 (40 min): Active recall on ${effectiveTopics.take(2).joinToString(", ")}.",
                            "Recovery Break (10 min): Hydrate, stretch your shoulders, and rest your eyes.",
                            "Block 2 (40 min): Self-quiz on $cleanSubject without notes, then check weak spots.",
                            "Wrap up (10 min): Summarize 3 takeaways in your own words.",
                        ),
                        wellnessTip = "Wellness tip: Step away from notifications during breaks so your working memory actually resets.",
                        llmPromptPreview = prompt,
                    )
                }

                else -> {
                    CalmStudyPlan(
                        subject = cleanSubject,
                        burnoutRisk = BurnoutRisk.LOW,
                        blockMinutes = 50,
                        breakMinutes = 10,
                        strategyLabel = "50-min deep-focus blocks • Full syllabus coverage",
                        selectedTopics = effectiveTopics,
                        steps = listOf(
                            "Deep Focus 1 (50 min): Work through foundational concepts across ${effectiveTopics.size} topic(s) in $cleanSubject.",
                            "Active Break (10 min): Short walk or stretch away from your desk.",
                            "Deep Focus 2 (50 min): Timed practice problems & synthesis for $cleanSubject.",
                            "Consolidation (15 min): Review errors and check off completed topics.",
                        ),
                        wellnessTip = "Wellness tip: Keep steady hydration and posture; balanced pacing now prevents burnout later in the week.",
                        llmPromptPreview = prompt,
                    )
                }
            }
        }
    }

    override suspend fun generateStressSummary(
        subject: String,
        totalScore: Int,
        stressLevel: Int,
        topDrivers: List<StressDriver>,
    ): Result<String> = withContext(ioDispatcher) {
        runCatching {
            val category = StressLevelCategory.fromLevel(stressLevel)
            StressScoringEngine.buildLocalSummary(
                subject = subject.trim().ifBlank { "your exam" },
                category = category,
                topDrivers = topDrivers,
            )
        }
    }

    internal fun splitIntoSentences(text: String): List<String> {
        val cleanedLines = text
            .lines()
            .map { line ->
                line.trim()
                    .trimStart('-', '*', '•', '–')
                    .replaceFirst(Regex("^\\d+([.)]|\\s)\\s*"), "")
                    .trim()
            }
            .filter { it.isNotBlank() }

        val segments = cleanedLines.flatMap { line ->
            line.split(Regex("(?<=[.!?])\\s+"))
                .map { it.trim() }
                .filter { it.length >= 3 }
        }
        return segments.distinctBy { it.lowercase() }
    }

    internal fun computeTermFrequencies(text: String): Map<String, Int> {
        val counts = LinkedHashMap<String, Int>()
        Regex("[a-zA-Z0-9']+").findAll(text.lowercase()).forEach { match ->
            val token = match.value.trim('\'')
            if (token.length >= 3 && token !in ENGLISH_STOPWORDS) {
                counts[token] = (counts[token] ?: 0) + 1
            }
        }
        return counts
    }

    private fun rankSentencesByTf(
        sentences: List<String>,
        termFreq: Map<String, Int>,
        maxResults: Int,
    ): List<String> {
        if (sentences.isEmpty()) return emptyList()
        if (sentences.size <= maxResults) return sentences

        val scored = sentences.mapIndexed { index, sentence ->
            val tokens = Regex("[a-zA-Z0-9']+").findAll(sentence.lowercase())
                .map { it.value.trim('\'') }
                .filter { it.length >= 3 && it !in ENGLISH_STOPWORDS }
                .toList()
            val score = if (tokens.isEmpty()) {
                0.0
            } else {
                tokens.sumOf { termFreq[it] ?: 0 }.toDouble() / kotlin.math.sqrt(tokens.size.toDouble())
            }
            Triple(index, sentence, score)
        }

        // Select top N by TF score, then restore document order for coherent reading
        return scored
            .sortedByDescending { it.third }
            .take(maxResults)
            .sortedBy { it.first }
            .map { it.second }
    }

    private fun buildFlashcardsFromSentences(
        subject: String,
        sentences: List<String>,
        termFreq: Map<String, Int>,
    ): List<FlashcardItem> {
        return sentences.take(3).map { sentence ->
            val question = when {
                sentence.contains(":") -> {
                    val term = sentence.substringBefore(":").trim()
                    "In $subject, what does '$term' mean or describe?"
                }
                sentence.contains(" - ") -> {
                    val term = sentence.substringBefore(" - ").trim()
                    "In $subject, explain '$term'."
                }
                else -> {
                    val focusWord = Regex("[a-zA-Z0-9']+").findAll(sentence)
                        .map { it.value }
                        .filter { it.length >= 3 && it.lowercase() !in ENGLISH_STOPWORDS }
                        .maxByOrNull { termFreq[it.lowercase()] ?: 0 }
                    if (focusWord != null) {
                        "In $subject, what is the role or rule of '$focusWord'?"
                    } else {
                        "Recall the key idea from $subject."
                    }
                }
            }
            FlashcardItem(q = question, a = sentence)
        }
    }

    private fun topKeyword(termFreq: Map<String, Int>): String? =
        termFreq.maxByOrNull { it.value }?.key

    companion object {
        private val ENGLISH_STOPWORDS = setOf(
            "the", "and", "that", "have", "for", "not", "with", "you", "this", "but",
            "his", "from", "they", "say", "her", "she", "will", "one", "all", "would",
            "there", "their", "what", "out", "about", "who", "get", "which", "when",
            "make", "can", "like", "time", "just", "him", "know", "take", "into",
            "year", "your", "good", "some", "could", "them", "see", "other", "than",
            "then", "now", "look", "only", "come", "its", "over", "think", "also",
            "back", "after", "use", "two", "how", "our", "work", "first", "well",
            "way", "even", "new", "want", "because", "any", "these", "give", "day",
            "most", "are", "was", "were", "been", "being", "has", "had", "does",
            "did", "doing", "such", "more", "very", "between", "through", "during",
            "before", "above", "below", "each", "both", "few", "more", "same",
            "should", "may", "might", "must", "where", "why", "while", "using",
        )
    }
}

class CalmStudyHelper(
    private val localEngine: StudyPlanGenerator = PacingEngine(),
    private val remoteGenerator: StudyPlanGenerator? = null,
) {

    suspend fun generateStudyContent(
        subject: String,
        notes: String,
    ): Result<GeneratedStudyContent> {
        val remoteResult = remoteGenerator?.generateStudyContent(subject, notes)
        if (remoteResult != null && remoteResult.isSuccess) {
            return remoteResult
        }
        return localEngine.generateStudyContent(subject, notes)
    }

    suspend fun createStudyPlan(
        subject: String,
        topics: List<String>,
        stressLevel: Int,
        sleepHours: Float,
    ): Result<CalmStudyPlan> {
        val remoteResult = remoteGenerator?.generatePlan(subject, topics, stressLevel, sleepHours)
        if (remoteResult != null && remoteResult.isSuccess) {
            return remoteResult
        }
        return localEngine.generatePlan(subject, topics, stressLevel, sleepHours).map { plan ->
            if (remoteGenerator != null) plan.copy(isFallbackUsed = true) else plan
        }
    }

    suspend fun generateStressSummary(
        subject: String,
        totalScore: Int,
        stressLevel: Int,
        topDrivers: List<StressDriver>,
    ): String {
        val remoteResult = remoteGenerator?.generateStressSummary(subject, totalScore, stressLevel, topDrivers)
        if (remoteResult != null && remoteResult.isSuccess) {
            return remoteResult.getOrThrow()
        }
        return localEngine.generateStressSummary(subject, totalScore, stressLevel, topDrivers)
            .getOrElse {
                StressScoringEngine.buildLocalSummary(
                    subject = subject.trim().ifBlank { "your exam" },
                    category = StressLevelCategory.fromLevel(stressLevel),
                    topDrivers = topDrivers,
                )
            }
    }

    companion object {
        const val SYSTEM_INSTRUCTION =
            "You are a study and wellness assistant. Use ONLY the subject and notes provided by the user. Never assume the subject is Android or programming. If the notes are in English, respond in English. Return strict JSON."

        fun buildStudyPrompt(
            subject: String,
            notes: String,
        ): String = """
            $SYSTEM_INSTRUCTION

            Subject: $subject
            User Notes:
            $notes

            Return strict JSON with this exact schema:
            {
              "subject": "$subject",
              "keyBullets": ["..."],
              "flashcards": [{"q":"...","a":"..."}],
              "estimatedMinutes": 0,
              "pacingTip": "..."
            }
        """.trimIndent()

        fun buildLlmPrompt(
            subject: String,
            topics: List<String>,
            stressLevel: Int,
            sleepHours: Float,
        ): String {
            val formattedTopics = if (topics.isEmpty()) {
                "- Key topics from $subject"
            } else {
                topics.joinToString("\n") { "- $it" }
            }
            return """
                $SYSTEM_INSTRUCTION

                Exam Subject: $subject
                Self-Reported Stress (1-5): $stressLevel
                Last Night Sleep (hours): ${"%.1f".format(sleepHours)}
                Syllabus Topics Provided by Student:
                $formattedTopics

                Rules:
                - If stress >= 4 or sleep < 5.5h: classify High burnout risk; 25-min sprints, 10-min breathing breaks, top 2 topics only.
                - If stress == 3: classify Moderate burnout risk; 40-min blocks, 10-min recovery breaks, active recall.
                - Else: classify Low burnout risk; 50-min deep-focus blocks covering the full syllabus.
                - End with a short wellness tip.
            """.trimIndent()
        }
    }
}
