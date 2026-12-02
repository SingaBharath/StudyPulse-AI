package com.bharath.studypulseai.domain.model

enum class BurnoutRisk(val label: String) {
    LOW("Low"),
    MODERATE("Moderate"),
    HIGH("High"),
}

data class FlashcardItem(
    val q: String,
    val a: String,
)

data class GeneratedStudyContent(
    val subject: String,
    val keyBullets: List<String>,
    val flashcards: List<FlashcardItem>,
    val estimatedMinutes: Int,
    val pacingTip: String,
    val usedRemoteLlm: Boolean = false,
)

data class CalmStudyPlan(
    val subject: String,
    val burnoutRisk: BurnoutRisk,
    val blockMinutes: Int,
    val breakMinutes: Int,
    val strategyLabel: String,
    val selectedTopics: List<String>,
    val steps: List<String>,
    val wellnessTip: String,
    val llmPromptPreview: String,
    val isFallbackUsed: Boolean = false,
)

enum class BreathingTechnique(
    val displayName: String,
    val subtitle: String,
    val benefits: String,
    val inhaleSec: Int,
    val holdSec: Int,
    val exhaleSec: Int,
    val holdEmptySec: Int,
) {
    FOUR_SEVEN_EIGHT(
        displayName = "4-7-8",
        subtitle = "Deep anxiety & sleep relief",
        benefits = "Longer 8-second exhalations engage the parasympathetic nervous system, lowering heart rate during high exam stress or before sleep.",
        inhaleSec = 4,
        holdSec = 7,
        exhaleSec = 8,
        holdEmptySec = 0,
    ),
    BOX(
        displayName = "Box 4-4-4-4",
        subtitle = "Focus & composure",
        benefits = "Equal 4-second intervals steady your attention and calm pre-exam jitters before tackling difficult problem sets.",
        inhaleSec = 4,
        holdSec = 4,
        exhaleSec = 4,
        holdEmptySec = 4,
    ),
    CALM_FIVE(
        displayName = "Calm 5-5",
        subtitle = "Coherent steady pace",
        benefits = "Balanced 5-second breaths support heart-rate coherence and gentle concentration during everyday revision.",
        inhaleSec = 5,
        holdSec = 0,
        exhaleSec = 5,
        holdEmptySec = 0,
    );

    val cycleDurationSec: Int
        get() = inhaleSec + holdSec + exhaleSec + holdEmptySec
}

enum class BreathingPhase(
    val label: String,
    val instruction: String,
) {
    IDLE("Ready", "Choose a technique and duration to begin"),
    COUNTDOWN("Get comfortable", "Sit upright, relax your shoulders"),
    INHALE("Breathe in", "Inhale gently through your nose"),
    HOLD("Hold", "Hold your breath softly"),
    EXHALE("Breathe out", "Exhale slowly and evenly"),
    HOLD_EMPTY("Hold", "Rest quietly before the next breath"),
}

enum class BreathingSessionStatus {
    IDLE,
    COUNTDOWN,
    RUNNING,
    PAUSED,
    COMPLETED,
}

data class WeeklyBreathingStats(
    val sessionCount: Int = 0,
    val totalMinutes: Int = 0,
)
