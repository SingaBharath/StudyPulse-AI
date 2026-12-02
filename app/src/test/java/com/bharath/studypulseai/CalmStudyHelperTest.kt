package com.bharath.studypulseai

import com.bharath.studypulseai.domain.calm.AiJsonParser
import com.bharath.studypulseai.domain.calm.CalmStudyHelper
import com.bharath.studypulseai.domain.calm.PacingEngine
import com.bharath.studypulseai.domain.calm.StudyPlanGenerator
import com.bharath.studypulseai.domain.model.BurnoutRisk
import com.bharath.studypulseai.domain.model.CalmStudyPlan
import com.bharath.studypulseai.domain.model.GeneratedStudyContent
import com.bharath.studypulseai.domain.model.StressDriver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CalmStudyHelperTest {

    private val engine = PacingEngine(ioDispatcher = Dispatchers.Unconfined)
    private val forbiddenAndroidTerms = listOf("android", "compose", "kotlin", "cse226", "jetpack", "viewmodel")

    @Test
    fun englishGrammar_generatesStrictlyFromUserTextWithZeroAndroidTerms() = runTest {
        val notes = """
            Subjunctive mood expresses wishes, hypothetical conditions, or demands contrary to fact.
            Active voice keeps the subject performing the action, while passive voice places emphasis on the receiver.
            Independent clauses require either a comma with a coordinating conjunction or a semicolon.
        """.trimIndent()

        val result = engine.generateStudyContent(
            subject = "English Grammar",
            notes = notes,
        ).getOrThrow()

        val combinedOutput = buildString {
            appendLine(result.subject)
            result.keyBullets.forEach { appendLine(it) }
            result.flashcards.forEach { appendLine("${it.q} ${it.a}") }
            appendLine(result.pacingTip)
        }.lowercase()

        assertEquals("English Grammar", result.subject)
        assertTrue(result.keyBullets.any { it.contains("Subjunctive", ignoreCase = true) || it.contains("clauses", ignoreCase = true) })
        assertTrue(result.flashcards.isNotEmpty())
        forbiddenAndroidTerms.forEach { term ->
            assertFalse("Unexpected term '$term' in output", combinedOutput.contains(term))
        }
    }

    @Test
    fun organicChemistry_generatesStrictlyFromUserTextWithZeroAndroidTerms() = runTest {
        val notes = """
            SN2 reactions proceed via a concerted backside nucleophilic attack with inversion of stereochemistry.
            Carbocation stability increases from primary to secondary to tertiary due to hyperconjugation.
            Aromaticity requires a cyclic, planar, fully conjugated ring obeying Huckel's 4n+2 pi electron rule.
        """.trimIndent()

        val result = engine.generateStudyContent(
            subject = "Organic Chemistry",
            notes = notes,
        ).getOrThrow()

        val combinedOutput = buildString {
            appendLine(result.subject)
            result.keyBullets.forEach { appendLine(it) }
            result.flashcards.forEach { appendLine("${it.q} ${it.a}") }
            appendLine(result.pacingTip)
        }.lowercase()

        assertEquals("Organic Chemistry", result.subject)
        assertTrue(
            result.keyBullets.any {
                it.contains("SN2", ignoreCase = true) ||
                    it.contains("Carbocation", ignoreCase = true) ||
                    it.contains("Aromaticity", ignoreCase = true)
            }
        )
        assertTrue(result.flashcards.isNotEmpty())
        forbiddenAndroidTerms.forEach { term ->
            assertFalse("Unexpected term '$term' in output", combinedOutput.contains(term))
        }
    }

    @Test
    fun worldHistory_generatesStrictlyFromUserTextWithZeroAndroidTerms() = runTest {
        val notes = """
            The Treaty of Westphalia in 1648 established state sovereignty across European powers.
            The Industrial Revolution transformed agrarian economies through steam power and mechanized textile mills.
            Decolonization accelerated after 1945 as nationalist movements gained momentum across Asia and Africa.
        """.trimIndent()

        val result = engine.generateStudyContent(
            subject = "World History",
            notes = notes,
        ).getOrThrow()

        val combinedOutput = buildString {
            appendLine(result.subject)
            result.keyBullets.forEach { appendLine(it) }
            result.flashcards.forEach { appendLine("${it.q} ${it.a}") }
            appendLine(result.pacingTip)
        }.lowercase()

        assertEquals("World History", result.subject)
        assertTrue(
            result.keyBullets.any {
                it.contains("Westphalia", ignoreCase = true) ||
                    it.contains("Industrial Revolution", ignoreCase = true) ||
                    it.contains("Decolonization", ignoreCase = true)
            }
        )
        assertTrue(result.flashcards.isNotEmpty())
        forbiddenAndroidTerms.forEach { term ->
            assertFalse("Unexpected term '$term' in output", combinedOutput.contains(term))
        }
    }

    @Test
    fun aiJsonParser_parsesStrictJsonWithCodeFencesSafely() {
        val raw = """
            ```json
            {
              "subject": "Botany",
              "keyBullets": ["Chlorophyll absorbs red and blue wavelengths"],
              "flashcards": [{"q": "Where do light reactions occur?", "a": "Thylakoid membrane"}],
              "estimatedMinutes": 20,
              "pacingTip": "Sketch the chloroplast diagram from memory."
            }
            ```
        """.trimIndent()

        val parsed = AiJsonParser.parseGeneratedStudyContent(raw, fallbackSubject = "Botany").getOrThrow()
        assertEquals("Botany", parsed.subject)
        assertEquals(1, parsed.keyBullets.size)
        assertEquals("Thylakoid membrane", parsed.flashcards.first().a)
        assertEquals(20, parsed.estimatedMinutes)
    }

    @Test
    fun highStress_triggersHighBurnoutRiskAndTopTwoTopics() = runTest {
        val topics = listOf("Topic A", "Topic B", "Topic C", "Topic D")
        val plan = engine.generatePlan(
            subject = "Linear Algebra",
            topics = topics,
            stressLevel = 4,
            sleepHours = 7.0f,
        ).getOrThrow()

        assertEquals(BurnoutRisk.HIGH, plan.burnoutRisk)
        assertEquals(25, plan.blockMinutes)
        assertEquals(10, plan.breakMinutes)
        assertEquals(2, plan.selectedTopics.size)
        assertEquals(listOf("Topic A", "Topic B"), plan.selectedTopics)
    }

    @Test
    fun lowSleep_triggersHighBurnoutRiskEvenWithLowStress() = runTest {
        val plan = engine.generatePlan(
            subject = "Macroeconomics",
            topics = listOf("Fiscal Policy", "Monetary Policy", "Inflation"),
            stressLevel = 2,
            sleepHours = 5.0f,
        ).getOrThrow()

        assertEquals(BurnoutRisk.HIGH, plan.burnoutRisk)
        assertEquals(25, plan.blockMinutes)
        assertEquals(2, plan.selectedTopics.size)
    }

    @Test
    fun moderateStress_triggers40MinActiveRecallBlocks() = runTest {
        val topics = listOf("Syntax", "Morphology", "Phonology")
        val plan = engine.generatePlan(
            subject = "Linguistics",
            topics = topics,
            stressLevel = 3,
            sleepHours = 7.5f,
        ).getOrThrow()

        assertEquals(BurnoutRisk.MODERATE, plan.burnoutRisk)
        assertEquals(40, plan.blockMinutes)
        assertEquals(10, plan.breakMinutes)
        assertEquals(3, plan.selectedTopics.size)
    }

    @Test
    fun lowStressAndGoodSleep_triggers50MinDeepFocusFullSyllabus() = runTest {
        val topics = listOf("T1", "T2", "T3", "T4")
        val plan = engine.generatePlan(
            subject = "Microbiology",
            topics = topics,
            stressLevel = 2,
            sleepHours = 8.0f,
        ).getOrThrow()

        assertEquals(BurnoutRisk.LOW, plan.burnoutRisk)
        assertEquals(50, plan.blockMinutes)
        assertEquals(4, plan.selectedTopics.size)
    }

    @Test
    fun helperFallsBackToLocalEngineWhenRemoteGeneratorFails() = runTest {
        val failingRemote = object : StudyPlanGenerator {
            override suspend fun generateStudyContent(
                subject: String,
                notes: String,
            ): Result<GeneratedStudyContent> = Result.failure(IllegalStateException("Offline"))

            override suspend fun generatePlan(
                subject: String,
                topics: List<String>,
                stressLevel: Int,
                sleepHours: Float,
            ): Result<CalmStudyPlan> = Result.failure(IllegalStateException("Offline"))

            override suspend fun generateStressSummary(
                subject: String,
                totalScore: Int,
                stressLevel: Int,
                topDrivers: List<StressDriver>,
            ): Result<String> = Result.failure(IllegalStateException("Offline"))
        }
        val helper = CalmStudyHelper(localEngine = engine, remoteGenerator = failingRemote)

        val plan = helper.createStudyPlan("Organic Chemistry", listOf("Alkenes", "Alkynes"), 4, 6.0f).getOrThrow()

        assertTrue(plan.isFallbackUsed)
        assertEquals(BurnoutRisk.HIGH, plan.burnoutRisk)
        assertTrue(plan.llmPromptPreview.contains("Organic Chemistry"))
    }
}
