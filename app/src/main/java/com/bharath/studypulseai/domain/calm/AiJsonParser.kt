package com.bharath.studypulseai.domain.calm

import com.bharath.studypulseai.domain.model.FlashcardItem
import com.bharath.studypulseai.domain.model.GeneratedStudyContent

/**
 * Pure-Kotlin strict JSON parser and validator for AI responses.
 * Runs identically in Android runtime and JVM unit tests without external JSON dependencies.
 */
object AiJsonParser {

    fun stripCodeFences(raw: String): String {
        var cleaned = raw.trim()
        if (cleaned.startsWith("```")) {
            cleaned = cleaned.removePrefix("```json")
                .removePrefix("```JSON")
                .removePrefix("```")
                .trim()
            if (cleaned.endsWith("```")) {
                cleaned = cleaned.removeSuffix("```").trim()
            }
        }
        val firstBrace = cleaned.indexOf('{')
        val lastBrace = cleaned.lastIndexOf('}')
        return if (firstBrace >= 0 && lastBrace > firstBrace) {
            cleaned.substring(firstBrace, lastBrace + 1)
        } else {
            cleaned
        }
    }

    fun parseGeneratedStudyContent(raw: String, fallbackSubject: String): Result<GeneratedStudyContent> =
        runCatching {
            val jsonText = stripCodeFences(raw)
            val root = Parser(jsonText).parseObject()
                ?: throw IllegalArgumentException("Root JSON must be an object")

            val subject = (root["subject"] as? String)?.trim().orEmpty()
                .ifBlank { fallbackSubject.trim() }
            if (subject.isBlank()) throw IllegalArgumentException("Missing subject")

            val bulletsRaw = root["keyBullets"] as? List<*>
                ?: throw IllegalArgumentException("Missing keyBullets array")
            val keyBullets = bulletsRaw
                .mapNotNull { (it as? String)?.trim() }
                .filter { it.isNotBlank() }
            if (keyBullets.isEmpty()) throw IllegalArgumentException("keyBullets cannot be empty")

            val flashcardsRaw = root["flashcards"] as? List<*> ?: emptyList<Any?>()
            val flashcards = flashcardsRaw.mapNotNull { entry ->
                val map = entry as? Map<*, *> ?: return@mapNotNull null
                val q = (map["q"] as? String)?.trim().orEmpty()
                val a = (map["a"] as? String)?.trim().orEmpty()
                if (q.isNotBlank() && a.isNotBlank()) FlashcardItem(q = q, a = a) else null
            }

            val estimatedMinutes = when (val mins = root["estimatedMinutes"]) {
                is Number -> mins.toInt().coerceIn(5, 180)
                else -> 15
            }

            val pacingTip = (root["pacingTip"] as? String)?.trim().orEmpty()
                .ifBlank { "Take short breaks between study blocks to keep recall sharp." }

            GeneratedStudyContent(
                subject = subject,
                keyBullets = keyBullets,
                flashcards = flashcards,
                estimatedMinutes = estimatedMinutes,
                pacingTip = pacingTip,
                usedRemoteLlm = true,
            )
        }

    private class Parser(private val input: String) {
        private var pos = 0

        fun parseObject(): Map<String, Any?>? {
            skipWhitespace()
            if (peek() != '{') return null
            pos++ // '{'
            val map = linkedMapOf<String, Any?>()
            skipWhitespace()
            if (peek() == '}') {
                pos++
                return map
            }
            while (pos < input.length) {
                skipWhitespace()
                val key = parseString() ?: throw IllegalArgumentException("Expected string key at $pos")
                skipWhitespace()
                if (peek() != ':') throw IllegalArgumentException("Expected ':' at $pos")
                pos++
                skipWhitespace()
                map[key] = parseValue()
                skipWhitespace()
                when (peek()) {
                    ',' -> pos++
                    '}' -> {
                        pos++
                        return map
                    }
                    else -> throw IllegalArgumentException("Expected ',' or '}' at $pos")
                }
            }
            throw IllegalArgumentException("Unterminated JSON object")
        }

        private fun parseArray(): List<Any?> {
            pos++ // '['
            val list = mutableListOf<Any?>()
            skipWhitespace()
            if (peek() == ']') {
                pos++
                return list
            }
            while (pos < input.length) {
                skipWhitespace()
                list.add(parseValue())
                skipWhitespace()
                when (peek()) {
                    ',' -> pos++
                    ']' -> {
                        pos++
                        return list
                    }
                    else -> throw IllegalArgumentException("Expected ',' or ']' at $pos")
                }
            }
            throw IllegalArgumentException("Unterminated JSON array")
        }

        private fun parseValue(): Any? {
            skipWhitespace()
            return when (val c = peek()) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> parseString()
                't' -> {
                    expectLiteral("true")
                    true
                }
                'f' -> {
                    expectLiteral("false")
                    false
                }
                'n' -> {
                    expectLiteral("null")
                    null
                }
                '-', in '0'..'9' -> parseNumber()
                else -> throw IllegalArgumentException("Unexpected character '$c' at $pos")
            }
        }

        private fun parseString(): String? {
            if (peek() != '"') return null
            pos++ // '"'
            val sb = StringBuilder()
            while (pos < input.length) {
                val c = input[pos++]
                when (c) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (pos >= input.length) throw IllegalArgumentException("Unterminated escape")
                        when (val esc = input[pos++]) {
                            '"', '\\', '/' -> sb.append(esc)
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (pos + 4 > input.length) throw IllegalArgumentException("Invalid unicode escape")
                                val code = input.substring(pos, pos + 4).toInt(16)
                                sb.append(code.toChar())
                                pos += 4
                            }
                            else -> sb.append(esc)
                        }
                    }
                    else -> sb.append(c)
                }
            }
            throw IllegalArgumentException("Unterminated JSON string")
        }

        private fun parseNumber(): Number {
            val start = pos
            if (peek() == '-') pos++
            while (pos < input.length && input[pos] in "0123456789.eE+-") {
                pos++
            }
            val token = input.substring(start, pos)
            return if (token.contains('.') || token.contains('e', ignoreCase = true)) {
                token.toDouble()
            } else {
                token.toLong()
            }
        }

        private fun expectLiteral(lit: String) {
            if (!input.startsWith(lit, pos)) {
                throw IllegalArgumentException("Expected '$lit' at $pos")
            }
            pos += lit.length
        }

        private fun skipWhitespace() {
            while (pos < input.length && input[pos].isWhitespace()) pos++
        }

        private fun peek(): Char? = input.getOrNull(pos)
    }
}
