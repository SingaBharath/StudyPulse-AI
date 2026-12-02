package com.bharath.studypulseai

import com.bharath.studypulseai.domain.model.BreathingTechnique
import com.bharath.studypulseai.domain.model.StressLevelCategory
import com.bharath.studypulseai.domain.model.StressScoringEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StressScoringEngineTest {

    @Test
    fun boundaryScores_mapToExpectedStressLevels() {
        assertEquals(1, StressScoringEngine.normalizeTotalScoreToLevel(0))
        assertEquals(1, StressScoringEngine.normalizeTotalScoreToLevel(6))

        assertEquals(2, StressScoringEngine.normalizeTotalScoreToLevel(7))
        assertEquals(2, StressScoringEngine.normalizeTotalScoreToLevel(12))

        assertEquals(3, StressScoringEngine.normalizeTotalScoreToLevel(13))
        assertEquals(3, StressScoringEngine.normalizeTotalScoreToLevel(19))

        assertEquals(4, StressScoringEngine.normalizeTotalScoreToLevel(20))
        assertEquals(4, StressScoringEngine.normalizeTotalScoreToLevel(26))

        assertEquals(5, StressScoringEngine.normalizeTotalScoreToLevel(27))
        assertEquals(5, StressScoringEngine.normalizeTotalScoreToLevel(32))
    }

    @Test
    fun reverseScoring_onSelfCareQuestion_invertsScoreCorrectly() {
        // Answer 0 ("Never" having rest/self-care) on Q8 must contribute 4 stress points
        val zeroSelfCareAnswers = mapOf(
            1 to 0, 2 to 0, 3 to 0, 4 to 0,
            5 to 0, 6 to 0, 7 to 0, 8 to 0,
        )
        val resultLowCare = StressScoringEngine.evaluate(
            answers = zeroSelfCareAnswers,
            examSubject = "Organic Chemistry",
            sleepHours = 7.0f,
        )
        assertEquals(4, resultLowCare.totalScore)
        assertEquals("Rest & Self-Care", resultLowCare.topDrivers.first().label)
        assertEquals(4, resultLowCare.topDrivers.first().score)

        // Answer 4 ("Very often" having rest/self-care) on Q8 must contribute 0 stress points
        val highSelfCareAnswers = mapOf(
            1 to 0, 2 to 0, 3 to 0, 4 to 0,
            5 to 0, 6 to 0, 7 to 0, 8 to 4,
        )
        val resultHighCare = StressScoringEngine.evaluate(
            answers = highSelfCareAnswers,
            examSubject = "Organic Chemistry",
            sleepHours = 8.0f,
        )
        assertEquals(0, resultHighCare.totalScore)
        assertEquals(StressLevelCategory.CALM, resultHighCare.category)
    }

    @Test
    fun topThreeDrivers_returnsHighestScoringQuestionsInDescendingOrder() {
        val answers = mapOf(
            1 to 1, // Workload: 1
            2 to 4, // Sleep: 4
            3 to 3, // Concentration: 3
            4 to 1, // Irritability: 1
            5 to 2, // Physical Tension: 2
            6 to 0, // Preparedness: 0
            7 to 1, // Procrastination: 1
            8 to 4, // Rest & Self-Care (reversed): 4 - 4 = 0
        )

        val result = StressScoringEngine.evaluate(
            answers = answers,
            examSubject = "World History",
            sleepHours = 6.0f,
        )

        assertEquals(12, result.totalScore)
        assertEquals(2, result.stressLevel)
        assertEquals(3, result.topDrivers.size)
        assertEquals("Sleep", result.topDrivers[0].label)
        assertEquals("Concentration", result.topDrivers[1].label)
        assertEquals("Physical Tension", result.topDrivers[2].label)
    }

    @Test
    fun fiveOrMoreVeryOftenAnswers_showsCounselingSupportEvenAtLevel4() {
        // 5 questions at 4 (20 pts) + 3 questions at 0 (Q8 at 4 => 0 pts) -> total 20 (level 4)
        val answers = mapOf(
            1 to 4, 2 to 4, 3 to 4, 4 to 4,
            5 to 4, 6 to 0, 7 to 0, 8 to 4,
        )
        val result = StressScoringEngine.evaluate(
            answers = answers,
            examSubject = "English Grammar",
            sleepHours = 6.5f,
        )

        assertEquals(20, result.totalScore)
        assertEquals(4, result.stressLevel)
        assertTrue(result.showCounselingSupport)
        assertEquals(BreathingTechnique.FOUR_SEVEN_EIGHT, result.recommendedTechnique)
    }

    @Test
    fun recommendedTechnique_matchesStressLevel() {
        assertEquals(BreathingTechnique.CALM_FIVE, StressScoringEngine.recommendedTechniqueForLevel(1))
        assertEquals(BreathingTechnique.CALM_FIVE, StressScoringEngine.recommendedTechniqueForLevel(2))
        assertEquals(BreathingTechnique.BOX, StressScoringEngine.recommendedTechniqueForLevel(3))
        assertEquals(BreathingTechnique.FOUR_SEVEN_EIGHT, StressScoringEngine.recommendedTechniqueForLevel(4))
        assertEquals(BreathingTechnique.FOUR_SEVEN_EIGHT, StressScoringEngine.recommendedTechniqueForLevel(5))
    }

    @Test
    fun localSummary_neverAssumesAndroidAndUsesChosenSubject() {
        val answers = mapOf(
            1 to 3, 2 to 3, 3 to 2, 4 to 2,
            5 to 2, 6 to 2, 7 to 1, 8 to 2,
        )
        val result = StressScoringEngine.evaluate(
            answers = answers,
            examSubject = "English Literature",
            sleepHours = 6.5f,
        )
        assertTrue(result.summary.contains("English Literature"))
        assertFalse(result.summary.lowercase().contains("android"))
        assertEquals(3, result.tips.size)
    }
}
