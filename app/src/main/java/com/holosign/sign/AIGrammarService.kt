package com.holosign.sign

import com.google.ai.client.generativeai.GenerativeModel
import com.google.ai.client.generativeai.type.content
import com.holosign.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class AIGrammarService {

    private var generativeModel: GenerativeModel? = null

    init {
        // ✅ Load key securely from BuildConfig (injected at compile-time from secrets.properties)
        val apiKey = BuildConfig.GEMINI_API_KEY

        if (apiKey.isNotBlank()) {
            generativeModel = GenerativeModel(
                modelName = "gemini-1.5-flash",
                apiKey = apiKey,
                systemInstruction = content {
                    text(
                        "You are an expert American Sign Language (ASL) translator. " +
                        "Translate the provided English text into ASL gloss/grammar. " +
                        "Rules: " +
                        "1. Use Time-Topic-Comment structure. " +
                        "2. Remove articles (the, a, an) and auxiliary verbs (is, am, are, to). " +
                        "3. Move negations (not, never) to the end. " +
                        "4. Keep it concise. " +
                        "5. Output ONLY the translated words separated by spaces. " +
                        "6. If it's a question, add a '?' at the end."
                    )
                }
            )
        }
    }

    suspend fun translateToSignGrammar(text: String): String = withContext(Dispatchers.Default) {
        val lowercase = text.lowercase().trim()
        if (lowercase.isEmpty()) return@withContext ""

        // Try Gemini first
        generativeModel?.let { model ->
            try {
                val response = model.generateContent(lowercase)
                return@withContext response.text?.lowercase() ?: fallbackTranslate(lowercase)
            } catch (e: Exception) {
                // Fallback on any error
            }
        }

        return@withContext fallbackTranslate(lowercase)
    }

    private fun fallbackTranslate(text: String): String {
        var lowercase = text
        val isQuestion = lowercase.endsWith("?")
        lowercase = lowercase.replace("?", "")

        val words = lowercase.split(" ").toMutableList()

        val fillers = listOf(
            "am", "is", "are", "was", "were", "been", "being",
            "the", "a", "an", "to", "of", "for", "with",
            "do", "does", "did", "done"
        )
        words.removeAll { it in fillers }

        val pronounMap = mapOf(
            "my" to "me", "mine" to "me", "your" to "you", "yours" to "you",
            "his" to "he", "her" to "she", "its" to "it", "our" to "we",
            "ours" to "we", "their" to "they", "theirs" to "they"
        )
        val mappedWords = words.map { pronounMap[it] ?: it }.toMutableList()

        val timeWords = listOf(
            "tomorrow", "yesterday", "today", "now", "later",
            "morning", "afternoon", "night", "soon", "before", "after"
        )
        val detectedTime = mappedWords.find { it in timeWords }
        if (detectedTime != null) {
            mappedWords.remove(detectedTime)
            mappedWords.add(0, detectedTime)
        }

        val negations = listOf("not", "never", "no", "don't", "can't", "won't", "nothing")
        val detectedNegation = mappedWords.find { it in negations }
        if (detectedNegation != null) {
            mappedWords.remove(detectedNegation)
            mappedWords.add(detectedNegation)
        }

        val commonVerbs = listOf("eat", "go", "see", "like", "want", "have", "study", "work", "play", "buy")
        val detectedVerb = mappedWords.find { it in commonVerbs }
        if (detectedVerb != null && mappedWords.size > 2) {
            mappedWords.remove(detectedVerb)
            mappedWords.add(detectedVerb)
        }

        if (isQuestion) mappedWords.add("?")

        return mappedWords.joinToString(" ")
    }
}
