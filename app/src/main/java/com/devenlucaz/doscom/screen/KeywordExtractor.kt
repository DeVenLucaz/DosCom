package com.devenlucaz.doscom.screen

object KeywordExtractor {
    private val fillerWords = setOf(
        "how", "do", "i", "can", "where", "where's", "wheres", "is", "the", "a", "an", "to",
        "open", "find", "locate", "show", "me", "please", "pls", "plz", "tap", "click", "press",
        "button", "icon", "app", "on", "at", "in", "it", "my", "this", "that", "here", "for",
        "called", "named", "screen", "text", "word", "hey", "doscom"
    )

    fun extractKeywords(query: String): Pair<String, String> {
        val lowerCaseQuery = query.lowercase()
            .replace(Regex("""[?!.,;:"']+"""), " ")
            .trim()
        val words = lowerCaseQuery.split(Regex("""\s+"""))
        val keywords = words.filter { it.isNotBlank() && !fillerWords.contains(it) }
        val extracted = keywords.joinToString(" ").trim()
        return Pair(query, extracted)
    }
}
