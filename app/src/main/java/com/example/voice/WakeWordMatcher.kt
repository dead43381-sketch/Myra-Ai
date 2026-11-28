package com.example.voice

data class WakeMatchResult(
    val matchedWakeWord: String,
    val trailingCommand: String
)

object WakeWordMatcher {

    private val WAKE_WORD_REGEX =
        Regex("\\b(myra|maira|mayra|mira|mayrah|myrah)\\b|মায়রা|मायरा", RegexOption.IGNORE_CASE)

    fun matchWakePhrase(hypotheses: List<String>): WakeMatchResult? {
        for (raw in hypotheses) {
            val cleaned = raw.trim()
            if (cleaned.isEmpty()) continue
            val match = WAKE_WORD_REGEX.find(cleaned) ?: continue
            val trailing = cleaned.substring(match.range.last + 1)
                .trim(' ', ',', '.', '!', '?', ':', ';', '-')
            return WakeMatchResult(
                matchedWakeWord = match.value,
                trailingCommand = trailing
            )
        }
        return null
    }
}
