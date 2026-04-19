package com.holosign.sign

class SignGrammarEngine {

    private val stopWords = setOf(
        "am", "is", "are", "was", "were", "be", "been", "being",
        "the", "a", "an", "to", "of", "for", "with", "at", "by",
        "this", "that", "in", "on", "and", "or", "but", "so"
    )

    private val synonymMap = mapOf(
        "glad"       to "happy",
        "joy"        to "happy",
        "joyful"     to "happy",
        "pretty"     to "beautiful",
        "laptop"     to "computer",
        "pc"         to "computer",
        "university" to "college",
        "school"     to "college",
        "don't"      to "do_not",
        "doesn't"    to "does_not",
        "didn't"     to "finish",
        "thanks"     to "thank",
        "hey"        to "welcome",
        "hi"         to "welcome",
        "hello"      to "welcome",
        "running"    to "walk",
        "runs"       to "walk",
        "ran"        to "walk",
        "eating"     to "eat",
        "ate"        to "eat",
        "speaking"   to "talk",
        "says"       to "talk",
        "crying"     to "sad",
        "require"    to "need",
        "requires"   to "need",
        "want"       to "need",
        "wants"      to "need",
        "finish"     to "done"
    )

    private val negationWords = setOf("not", "no", "never", "do_not", "does_not")

    private val ISL_TOPICS = setOf(
        "home", "college", "computer", "world", "television",
        "god", "gold", "distance", "time", "day", "age",
        "language", "name", "food", "water", "money"
    )

    /**
     * Translates an English sentence into an ordered list of ISL tokens.
     * Applies: stop-word removal → synonym mapping → topic-comment reorder → negation-at-end.
     */
    fun translate(sentence: String?): List<String> {
        if (sentence.isNullOrBlank()) return emptyList()

        val raw = sentence
            .lowercase()
            .replace(Regex("[^a-z0-9'_ ]"), "")
            .split(" ")
            .filter { it.isNotBlank() }

        val processed = raw
            .map  { synonymMap[it] ?: it }
            .filter { it !in stopWords }

        return applyStructureRules(processed)
    }

    private fun applyStructureRules(words: List<String>): List<String> {
        if (words.size <= 1) return words
        val topics    = mutableListOf<String>()
        val negations = mutableListOf<String>()
        val others    = mutableListOf<String>()

        for (word in words) {
            when {
                word in negationWords -> negations.add(word)
                word in ISL_TOPICS   -> topics.add(word)
                else                 -> others.add(word)
            }
        }
        return topics + others + negations
    }
}
