package com.bharath.studypulseai.domain.calm

import com.bharath.studypulseai.BuildConfig
import com.bharath.studypulseai.domain.model.CalmStudyPlan
import com.bharath.studypulseai.domain.model.GeneratedStudyContent
import com.bharath.studypulseai.domain.model.StressDriver
import com.bharath.studypulseai.domain.model.StressLevelCategory
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

/**
 * Gemini API implementation of [StudyPlanGenerator].
 * Reads the API key from [BuildConfig.GEMINI_API_KEY] (configured via local.properties).
 * Fails fast when no key is configured or offline so [CalmStudyHelper] falls back to [PacingEngine].
 */
class GeminiStudyPlanGenerator(
    private val apiKey: String = BuildConfig.GEMINI_API_KEY,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val localFallback: PacingEngine = PacingEngine(ioDispatcher),
) : StudyPlanGenerator {

    override suspend fun generateStudyContent(
        subject: String,
        notes: String,
    ): Result<GeneratedStudyContent> = withContext(ioDispatcher) {
        if (apiKey.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Gemini API key not configured"))
        }

        runCatching {
            val prompt = CalmStudyHelper.buildStudyPrompt(subject = subject, notes = notes)
            val responseJson = postToGemini(prompt)
            val modelText = extractCandidateText(responseJson)
                ?: throw IllegalStateException("Empty Gemini response")
            AiJsonParser.parseGeneratedStudyContent(modelText, fallbackSubject = subject).getOrThrow()
        }
    }

    override suspend fun generatePlan(
        subject: String,
        topics: List<String>,
        stressLevel: Int,
        sleepHours: Float,
    ): Result<CalmStudyPlan> = withContext(ioDispatcher) {
        if (apiKey.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Gemini API key not configured"))
        }

        // Build base pacing structure offline, and enrich tip/bullets from Gemini when online
        runCatching {
            val basePlan = localFallback.generatePlan(subject, topics, stressLevel, sleepHours).getOrThrow()
            val prompt = CalmStudyHelper.buildStudyPrompt(
                subject = subject,
                notes = topics.joinToString("\n"),
            )
            val responseJson = postToGemini(prompt)
            val modelText = extractCandidateText(responseJson)
                ?: throw IllegalStateException("Empty Gemini response")
            val parsed = AiJsonParser.parseGeneratedStudyContent(modelText, fallbackSubject = subject).getOrThrow()

            val scopedTopics = if (basePlan.burnoutRisk.name == "HIGH") {
                parsed.keyBullets.take(2)
            } else {
                parsed.keyBullets
            }

            basePlan.copy(
                selectedTopics = scopedTopics.ifEmpty { basePlan.selectedTopics },
                wellnessTip = parsed.pacingTip.ifBlank { basePlan.wellnessTip },
                isFallbackUsed = false,
            )
        }
    }

    override suspend fun generateStressSummary(
        subject: String,
        totalScore: Int,
        stressLevel: Int,
        topDrivers: List<StressDriver>,
    ): Result<String> = withContext(ioDispatcher) {
        if (apiKey.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Gemini API key not configured"))
        }

        runCatching {
            val cleanSubject = subject.trim().ifBlank { "the upcoming exam" }
            val levelLabel = StressLevelCategory.fromLevel(stressLevel).label
            val driversText = topDrivers.joinToString(", ") { "${it.label} (${it.score}/4)" }
            val prompt = """
                ${CalmStudyHelper.SYSTEM_INSTRUCTION}

                Write a calm, encouraging 2-sentence self-reflection summary for a student based ONLY on these numbers and chosen subject. Never mention or assume Android or programming unless the chosen subject itself is that. Never diagnose or use alarming language.
                Subject: $cleanSubject
                Total Score: $totalScore / 32
                Stress Level: $stressLevel / 5 ($levelLabel)
                Top Stress Drivers: $driversText

                Return strict JSON: { "subject": "$cleanSubject", "keyBullets": ["sentence 1", "sentence 2"], "flashcards": [], "estimatedMinutes": 5, "pacingTip": "one calm sentence" }
            """.trimIndent()

            val responseJson = postToGemini(prompt)
            val modelText = extractCandidateText(responseJson)
                ?: throw IllegalStateException("Empty Gemini response")
            val parsed = AiJsonParser.parseGeneratedStudyContent(modelText, fallbackSubject = cleanSubject).getOrThrow()
            parsed.keyBullets.take(2).joinToString("\n")
        }
    }

    private fun postToGemini(prompt: String): String {
        val endpoint = URL(
            "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.0-flash:generateContent?key=$apiKey"
        )
        val escapedPrompt = escapeJsonString(prompt)
        val payload = """
            {
              "contents": [
                {
                  "parts": [
                    { "text": "$escapedPrompt" }
                  ]
                }
              ],
              "generationConfig": {
                "responseMimeType": "application/json",
                "temperature": 0.3
              }
            }
        """.trimIndent()

        val connection = (endpoint.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 8_000
            readTimeout = 12_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
        }

        return try {
            OutputStreamWriter(connection.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(payload)
            }
            val stream = if (connection.responseCode in 200..299) {
                connection.inputStream
            } else {
                connection.errorStream ?: throw IllegalStateException("HTTP ${connection.responseCode}")
            }
            val body = stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            if (connection.responseCode !in 200..299) {
                throw IllegalStateException("Gemini API HTTP ${connection.responseCode}: $body")
            }
            body
        } finally {
            connection.disconnect()
        }
    }

    private fun extractCandidateText(rawResponse: String): String? {
        // Locate the first "text": "..." field inside Gemini's JSON response safely
        val marker = "\"text\""
        val keyIndex = rawResponse.indexOf(marker)
        if (keyIndex < 0) return null
        val colonIndex = rawResponse.indexOf(':', keyIndex + marker.length)
        if (colonIndex < 0) return null
        val openQuote = rawResponse.indexOf('"', colonIndex + 1)
        if (openQuote < 0) return null

        val sb = StringBuilder()
        var i = openQuote + 1
        while (i < rawResponse.length) {
            val c = rawResponse[i++]
            when (c) {
                '"' -> return sb.toString()
                '\\' -> {
                    if (i >= rawResponse.length) break
                    when (val esc = rawResponse[i++]) {
                        '"', '\\', '/' -> sb.append(esc)
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            if (i + 4 <= rawResponse.length) {
                                sb.append(rawResponse.substring(i, i + 4).toInt(16).toChar())
                                i += 4
                            }
                        }
                        else -> sb.append(esc)
                    }
                }
                else -> sb.append(c)
            }
        }
        return null
    }

    private fun escapeJsonString(text: String): String = buildString(text.length + 16) {
        for (c in text) {
            when (c) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> append(c)
            }
        }
    }
}
