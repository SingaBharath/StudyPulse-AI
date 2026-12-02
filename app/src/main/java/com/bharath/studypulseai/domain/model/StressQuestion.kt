package com.bharath.studypulseai.domain.model

data class StressQuestion(
    val id: Int,
    val text: String,
    val driverLabel: String,
    val isReverseScored: Boolean = false,
)

enum class StressAnswerOption(val label: String, val score: Int) {
    NEVER("Never", 0),
    RARELY("Rarely", 1),
    SOMETIMES("Sometimes", 2),
    OFTEN("Often", 3),
    VERY_OFTEN("Very often", 4),
}

enum class StressLevelCategory(val level: Int, val label: String) {
    CALM(1, "Calm"),
    MILD(2, "Mild"),
    MODERATE(3, "Moderate"),
    HIGH(4, "High"),
    VERY_HIGH(5, "Very high");

    companion object {
        fun fromLevel(level: Int): StressLevelCategory =
            entries.firstOrNull { it.level == level } ?: MODERATE
    }
}

data class StressDriver(
    val questionId: Int,
    val label: String,
    val score: Int,
)

data class StressAssessmentResult(
    val examSubject: String,
    val totalScore: Int,
    val stressLevel: Int,
    val category: StressLevelCategory,
    val summary: String,
    val topDrivers: List<StressDriver>,
    val tips: List<String>,
    val recommendedTechnique: BreathingTechnique,
    val showCounselingSupport: Boolean,
    val answersJson: String,
    val sleepHours: Float,
)

object StressQuestions {
    val all: List<StressQuestion> = listOf(
        StressQuestion(
            id = 1,
            text = "How often have you felt overwhelmed by how much you have to cover for your exams?",
            driverLabel = "Workload",
        ),
        StressQuestion(
            id = 2,
            text = "How often have you had trouble falling asleep or staying asleep because of exam thoughts?",
            driverLabel = "Sleep",
        ),
        StressQuestion(
            id = 3,
            text = "How often has it been difficult to concentrate when you sit down to study?",
            driverLabel = "Concentration",
        ),
        StressQuestion(
            id = 4,
            text = "How often have you felt unusually irritable, impatient, or on edge?",
            driverLabel = "Irritability",
        ),
        StressQuestion(
            id = 5,
            text = "How often have you noticed physical tension such as headaches, tight shoulders, or a tight chest?",
            driverLabel = "Physical Tension",
        ),
        StressQuestion(
            id = 6,
            text = "How often have you felt unprepared even after spending time revising?",
            driverLabel = "Preparedness",
        ),
        StressQuestion(
            id = 7,
            text = "How often have you found yourself putting off studying or avoiding your notes?",
            driverLabel = "Procrastination",
        ),
        StressQuestion(
            id = 8,
            text = "How often have you made time for proper rest, meals, and stepping away from study screens?",
            driverLabel = "Rest & Self-Care",
            isReverseScored = true,
        ),
    )
}

object StressScoringEngine {

    fun normalizeTotalScoreToLevel(totalScore: Int): Int {
        val clamped = totalScore.coerceIn(0, 32)
        return when {
            clamped <= 6 -> 1
            clamped <= 12 -> 2
            clamped <= 19 -> 3
            clamped <= 26 -> 4
            else -> 5
        }
    }

    fun recommendedTechniqueForLevel(stressLevel: Int): BreathingTechnique = when {
        stressLevel >= 4 -> BreathingTechnique.FOUR_SEVEN_EIGHT
        stressLevel == 3 -> BreathingTechnique.BOX
        else -> BreathingTechnique.CALM_FIVE
    }

    fun evaluate(
        answers: Map<Int, Int>,
        examSubject: String,
        sleepHours: Float,
        questions: List<StressQuestion> = StressQuestions.all,
    ): StressAssessmentResult {
        val cleanSubject = examSubject.trim().ifBlank { "your exam" }

        val driverScores = questions.map { question ->
            val raw = (answers[question.id] ?: 0).coerceIn(0, 4)
            val effective = if (question.isReverseScored) 4 - raw else raw
            StressDriver(
                questionId = question.id,
                label = question.driverLabel,
                score = effective,
            )
        }

        val totalScore = driverScores.sumOf { it.score }.coerceIn(0, 32)
        val stressLevel = normalizeTotalScoreToLevel(totalScore)
        val category = StressLevelCategory.fromLevel(stressLevel)

        val topDrivers = driverScores
            .sortedWith(compareByDescending<StressDriver> { it.score }.thenBy { it.questionId })
            .take(3)

        val veryOftenStressCount = questions.count { q ->
            !q.isReverseScored && (answers[q.id] ?: 0) == StressAnswerOption.VERY_OFTEN.score
        }
        val showSupport = stressLevel == 5 || veryOftenStressCount >= 5

        val answersJson = buildString {
            append("{")
            questions.forEachIndexed { idx, q ->
                val raw = (answers[q.id] ?: 0).coerceIn(0, 4)
                append("\"${q.id}\":$raw")
                if (idx < questions.lastIndex) append(",")
            }
            append("}")
        }

        return StressAssessmentResult(
            examSubject = cleanSubject,
            totalScore = totalScore,
            stressLevel = stressLevel,
            category = category,
            summary = buildLocalSummary(cleanSubject, category, topDrivers),
            topDrivers = topDrivers,
            tips = tipsForLevel(stressLevel),
            recommendedTechnique = recommendedTechniqueForLevel(stressLevel),
            showCounselingSupport = showSupport,
            answersJson = answersJson,
            sleepHours = sleepHours,
        )
    }

    fun buildLocalSummary(
        subject: String,
        category: StressLevelCategory,
        topDrivers: List<StressDriver>,
    ): String {
        val primaryDriver = topDrivers.firstOrNull()?.label?.lowercase() ?: "workload"
        return when (category) {
            StressLevelCategory.CALM ->
                "Your stress around $subject looks steady and manageable right now.\nKeep your healthy breaks going so your focus stays sustainable."
            StressLevelCategory.MILD ->
                "You're experiencing light exam tension around $subject, mostly tied to $primaryDriver.\nA calm pace and short resets will keep things on track."
            StressLevelCategory.MODERATE ->
                "Your stress around $subject is at a moderate level, led by $primaryDriver.\nStructured active-recall blocks and recovery breaks will help."
            StressLevelCategory.HIGH ->
                "You're feeling high pressure preparing for $subject, especially around $primaryDriver.\nDialing back to short sprints and protecting rest will help you absorb more."
            StressLevelCategory.VERY_HIGH ->
                "Exam stress around $subject feels heavy right now, with $primaryDriver weighing most.\nGo gently today—short sprints, breathing resets, and support can make a real difference."
        }
    }

    fun tipsForLevel(stressLevel: Int): List<String> = when (stressLevel) {
        1 -> listOf(
            "Use 50-minute focused study blocks followed by a 10-minute screen-free break.",
            "Keep your sleep and meal schedule steady throughout the week.",
            "End each session by noting 2 things you understood well today.",
        )
        2 -> listOf(
            "Start with one priority topic before checking harder sections.",
            "Take a 5-minute Calm 5-5 breathing pause whenever attention drifts.",
            "Wrap up revision at least 45 minutes before bedtime to wind down.",
        )
        3 -> listOf(
            "Work in 40-minute active-recall blocks with 10-minute recovery breaks.",
            "Try a Box 4-4-4-4 breathing reset before starting your next topic.",
            "Write a short 3-item plan for today instead of reviewing the whole syllabus at once.",
        )
        4 -> listOf(
            "Switch to shorter 25-minute study sprints with 10-minute breathing breaks.",
            "Do a 4-7-8 breathing session and protect at least 7 hours of sleep tonight.",
            "Focus strictly on your top 2 high-yield topics and reach out to a friend or mentor.",
        )
        else -> listOf(
            "Pause cramming for 15 minutes and complete a 4-7-8 breathing cycle to settle your nervous system.",
            "Trim today's goal down to 1–2 essential topics in short 25-minute sprints.",
            "Protect sleep tonight and consider talking with a trusted counselor, friend, or family member.",
        )
    }
}
