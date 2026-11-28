package com.example.emotion

import com.example.model.MyraEmotion
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class UserSentiment(val label: String) {
    AFFECTIONATE("Sweet & Loving"),
    APOLOGETIC("Apologetic"),
    HAPPY("Positive & Warm"),
    PLAYFUL("Playful & Teasing"),
    SAD_OR_STRESSED("Down or Stressed"),
    HURTFUL_OR_ANGRY("Hurtful or Rude"),
    NEUTRAL("Conversational")
}

data class SentimentAnalysisResult(
    val sentiment: UserSentiment,
    val score: Float,
    val intensity: Float,
    val isApology: Boolean,
    val matchedSignals: List<String>,
    val summary: String
)

data class MoodTransition(
    val fromMood: MyraEmotion,
    val toMood: MyraEmotion,
    val reason: String,
    val affectionScore: Int,
    val timestampMillis: Long
)

data class EmotionalStateSnapshot(
    val currentMood: MyraEmotion = MyraEmotion.AFFECTIONATE,
    val affectionScore: Int = 82,
    val lastUserSentiment: UserSentiment = UserSentiment.NEUTRAL,
    val intensity: Float = 0.5f,
    val hurtMomentum: Int = 0,
    val lastTriggerReason: String = "Calm & warmly connected with you",
    val recentTransitions: List<MoodTransition> = emptyList()
)

class EmotionalStateManager(
    initialMood: MyraEmotion = MyraEmotion.AFFECTIONATE,
    initialAffection: Int = 82,
    private val clock: () -> Long = { System.currentTimeMillis() }
) {

    private val _state = MutableStateFlow(
        EmotionalStateSnapshot(
            currentMood = initialMood,
            affectionScore = initialAffection.coerceIn(0, 100)
        )
    )
    val state: StateFlow<EmotionalStateSnapshot> = _state.asStateFlow()

    @Volatile
    private var hasLocalOverride: Boolean = false

    fun syncFromProfile(mood: MyraEmotion, affectionScore: Int) {
        val clamped = affectionScore.coerceIn(0, 100)
        _state.update { current ->
            if (hasLocalOverride && current.currentMood == mood && current.affectionScore == clamped) {
                hasLocalOverride = false
                current
            } else if (!hasLocalOverride) {
                current.copy(
                    currentMood = mood,
                    affectionScore = clamped
                )
            } else {
                current
            }
        }
    }

    fun analyzeUserSentiment(input: String): SentimentAnalysisResult {
        val normalized = normalizeText(input)
        if (normalized.isBlank()) {
            return SentimentAnalysisResult(
                sentiment = UserSentiment.NEUTRAL,
                score = 0f,
                intensity = 0.2f,
                isApology = false,
                matchedSignals = emptyList(),
                summary = "Quiet message"
            )
        }

        val tokens = normalized.split(' ').filter { it.isNotBlank() }

        val hurtHits = matchSignals(normalized, tokens, HURTFUL_PHRASES, HURTFUL_TOKENS)
        val apologyHits = matchSignals(normalized, tokens, APOLOGY_PHRASES, APOLOGY_TOKENS)
        val sadHits = matchSignals(normalized, tokens, SAD_PHRASES, SAD_TOKENS)
        val affectionHits = matchSignals(normalized, tokens, AFFECTION_PHRASES, AFFECTION_TOKENS)
        val playfulHits = matchSignals(normalized, tokens, PLAYFUL_PHRASES, PLAYFUL_TOKENS)
        val happyHits = matchSignals(normalized, tokens, HAPPY_PHRASES, HAPPY_TOKENS)

        val negatedPositive = containsAnyPhrase(normalized, NEGATED_POSITIVE_PHRASES)

        val hurtWeight = hurtHits.size * 1.45f
        val apologyWeight = apologyHits.size * 1.35f
        val sadWeight = (sadHits.size * 1.2f) + if (negatedPositive) 1.35f else 0f
        val affectionWeight = if (negatedPositive) 0f else affectionHits.size * 1.25f
        val playfulWeight = playfulHits.size * 1.0f
        val happyWeight = if (negatedPositive) 0f else happyHits.size * 1.0f

        val isApology = apologyHits.isNotEmpty() && hurtHits.isEmpty()
        val hasExclamationBoost = input.count { it == '!' || it == '?' } >= 2
        val intensityBoost = if (hasExclamationBoost) 0.15f else 0f

        return when {
            hurtWeight > 0f && hurtWeight >= maxOf(affectionWeight, happyWeight) -> {
                val intensity = (0.55f + (hurtHits.size - 1) * 0.18f + intensityBoost).coerceIn(0.4f, 1f)
                SentimentAnalysisResult(
                    sentiment = UserSentiment.HURTFUL_OR_ANGRY,
                    score = (-0.55f - (hurtHits.size * 0.15f)).coerceIn(-1f, -0.35f),
                    intensity = intensity,
                    isApology = false,
                    matchedSignals = hurtHits.distinct(),
                    summary = "Detected hurtful or dismissive tone (${hurtHits.first()})"
                )
            }
            isApology -> {
                val intensity = (0.5f + (apologyHits.size - 1) * 0.18f + intensityBoost).coerceIn(0.45f, 1f)
                SentimentAnalysisResult(
                    sentiment = UserSentiment.APOLOGETIC,
                    score = 0.35f,
                    intensity = intensity,
                    isApology = true,
                    matchedSignals = apologyHits.distinct(),
                    summary = "Detected sincere apology (${apologyHits.first()})"
                )
            }
            sadWeight > 0f && sadWeight >= affectionWeight && sadWeight >= happyWeight -> {
                val signals = if (sadHits.isNotEmpty()) sadHits.distinct() else listOf("not feeling good")
                val intensity = (0.5f + (signals.size - 1) * 0.16f).coerceIn(0.4f, 0.95f)
                SentimentAnalysisResult(
                    sentiment = UserSentiment.SAD_OR_STRESSED,
                    score = (-0.35f - (signals.size * 0.12f)).coerceIn(-0.9f, -0.25f),
                    intensity = intensity,
                    isApology = false,
                    matchedSignals = signals,
                    summary = "Detected sadness or emotional fatigue (${signals.first()})"
                )
            }
            affectionWeight > 0f && affectionWeight >= maxOf(playfulWeight, happyWeight) -> {
                val intensity = (0.55f + (affectionHits.size - 1) * 0.15f + intensityBoost).coerceIn(0.45f, 1f)
                SentimentAnalysisResult(
                    sentiment = UserSentiment.AFFECTIONATE,
                    score = (0.55f + (affectionHits.size * 0.14f)).coerceIn(0.45f, 1f),
                    intensity = intensity,
                    isApology = false,
                    matchedSignals = affectionHits.distinct(),
                    summary = "Detected affectionate warmth (${affectionHits.first()})"
                )
            }
            playfulWeight > 0f && playfulWeight >= happyWeight -> {
                val intensity = (0.5f + (playfulHits.size - 1) * 0.15f).coerceIn(0.4f, 0.95f)
                SentimentAnalysisResult(
                    sentiment = UserSentiment.PLAYFUL,
                    score = 0.55f,
                    intensity = intensity,
                    isApology = false,
                    matchedSignals = playfulHits.distinct(),
                    summary = "Detected playful teasing (${playfulHits.first()})"
                )
            }
            happyWeight > 0f -> {
                val intensity = (0.5f + (happyHits.size - 1) * 0.15f + intensityBoost).coerceIn(0.4f, 1f)
                SentimentAnalysisResult(
                    sentiment = UserSentiment.HAPPY,
                    score = (0.45f + (happyHits.size * 0.15f)).coerceIn(0.4f, 0.95f),
                    intensity = intensity,
                    isApology = false,
                    matchedSignals = happyHits.distinct(),
                    summary = "Detected upbeat & appreciative tone (${happyHits.first()})"
                )
            }
            else -> SentimentAnalysisResult(
                sentiment = UserSentiment.NEUTRAL,
                score = 0.05f,
                intensity = 0.35f,
                isApology = false,
                matchedSignals = emptyList(),
                summary = "Everyday conversation"
            )
        }
    }

    fun applyPreResponseSentiment(userInput: String): SentimentAnalysisResult {
        val analysis = analyzeUserSentiment(userInput)
        hasLocalOverride = true

        _state.update { current ->
            val prevMood = current.currentMood
            var nextHurtMomentum = current.hurtMomentum
            var delta = 0
            val reason: String

            val nextMood = when (analysis.sentiment) {
                UserSentiment.HURTFUL_OR_ANGRY -> {
                    nextHurtMomentum = (current.hurtMomentum + 1).coerceAtMost(3)
                    delta = if (analysis.intensity >= 0.75f) -8 else -5
                    reason = "Felt hurt by \"${analysis.matchedSignals.firstOrNull() ?: "harsh words"}\""
                    MyraEmotion.UPSET
                }
                UserSentiment.APOLOGETIC -> {
                    if (current.currentMood == MyraEmotion.UPSET || current.hurtMomentum > 0) {
                        nextHurtMomentum = (current.hurtMomentum - 1).coerceAtLeast(0)
                        delta = 3
                        if (nextHurtMomentum > 0) {
                            reason = "Softening obhiman after your apology"
                            MyraEmotion.THOUGHTFUL
                        } else {
                            reason = "Accepted your apology warmly"
                            MyraEmotion.CARING
                        }
                    } else {
                        delta = 1
                        reason = "Reassured you gently"
                        MyraEmotion.CARING
                    }
                }
                UserSentiment.SAD_OR_STRESSED -> {
                    delta = 1
                    reason = "Sensed you are feeling low"
                    if (analysis.intensity >= 0.78f && current.currentMood != MyraEmotion.UPSET) {
                        MyraEmotion.SAD
                    } else {
                        MyraEmotion.CARING
                    }
                }
                UserSentiment.AFFECTIONATE -> {
                    if (current.hurtMomentum > 0) {
                        nextHurtMomentum = (current.hurtMomentum - 1).coerceAtLeast(0)
                        delta = 2
                        if (nextHurtMomentum > 0) {
                            reason = "Still a little obhimani, but your sweetness helped"
                            MyraEmotion.THOUGHTFUL
                        } else {
                            reason = "Warmed right back up to your affection"
                            MyraEmotion.AFFECTIONATE
                        }
                    } else {
                        delta = if (analysis.intensity >= 0.75f) 4 else 2
                        reason = "Touched by your sweet words"
                        MyraEmotion.AFFECTIONATE
                    }
                }
                UserSentiment.PLAYFUL -> {
                    if (current.hurtMomentum >= 2) {
                        reason = "Still a bit quiet after earlier words"
                        MyraEmotion.THOUGHTFUL
                    } else {
                        nextHurtMomentum = (current.hurtMomentum - 1).coerceAtLeast(0)
                        delta = 2
                        reason = "Matching your playful energy"
                        MyraEmotion.PLAYFUL
                    }
                }
                UserSentiment.HAPPY -> {
                    if (current.hurtMomentum >= 2) {
                        reason = "Glad things are better, still processing earlier hurt"
                        MyraEmotion.THOUGHTFUL
                    } else {
                        nextHurtMomentum = (current.hurtMomentum - 1).coerceAtLeast(0)
                        delta = 2
                        reason = "Smiling with your positive vibe"
                        if (analysis.intensity >= 0.8f) MyraEmotion.EXCITED else MyraEmotion.HAPPY
                    }
                }
                UserSentiment.NEUTRAL -> {
                    if (current.hurtMomentum > 0) {
                        reason = "Still holding slight obhiman"
                        if (current.currentMood == MyraEmotion.UPSET) MyraEmotion.UPSET else MyraEmotion.THOUGHTFUL
                    } else {
                        reason = current.lastTriggerReason
                        current.currentMood
                    }
                }
            }

            val updatedAffection = (current.affectionScore + delta).coerceIn(0, 100)
            val transitions = appendTransitionIfNeeded(
                existing = current.recentTransitions,
                fromMood = prevMood,
                toMood = nextMood,
                reason = reason,
                affectionScore = updatedAffection,
                sentiment = analysis.sentiment
            )

            current.copy(
                currentMood = nextMood,
                affectionScore = updatedAffection,
                lastUserSentiment = analysis.sentiment,
                intensity = analysis.intensity,
                hurtMomentum = nextHurtMomentum,
                lastTriggerReason = reason,
                recentTransitions = transitions
            )
        }

        return analysis
    }

    fun reconcileWithAiReply(
        aiEmotion: MyraEmotion,
        aiAffectionDelta: Int,
        preSentiment: SentimentAnalysisResult
    ): EmotionalStateSnapshot {
        var reconciledSnapshot: EmotionalStateSnapshot = _state.value
        _state.update { current ->
            val guardedEmotion = when {
                preSentiment.sentiment == UserSentiment.HURTFUL_OR_ANGRY &&
                    aiEmotion !in setOf(MyraEmotion.UPSET, MyraEmotion.SAD, MyraEmotion.THOUGHTFUL) -> {
                    MyraEmotion.UPSET
                }
                current.hurtMomentum >= 2 &&
                    preSentiment.sentiment == UserSentiment.NEUTRAL &&
                    aiEmotion in setOf(MyraEmotion.EXCITED, MyraEmotion.PLAYFUL, MyraEmotion.HAPPY) -> {
                    MyraEmotion.THOUGHTFUL
                }
                else -> aiEmotion
            }

            // Pre-response step already applied a baseline shift; fold remaining AI nuance cleanly.
            val incrementalDelta = when {
                preSentiment.sentiment == UserSentiment.HURTFUL_OR_ANGRY -> {
                    aiAffectionDelta.coerceIn(-8, 0) / 2
                }
                aiAffectionDelta > 0 -> (aiAffectionDelta - 1).coerceIn(0, 5)
                aiAffectionDelta < 0 -> aiAffectionDelta.coerceIn(-10, 0)
                else -> 0
            }

            val nextHurtMomentum = when {
                guardedEmotion == MyraEmotion.UPSET -> current.hurtMomentum.coerceAtLeast(1)
                guardedEmotion in setOf(MyraEmotion.HAPPY, MyraEmotion.AFFECTIONATE, MyraEmotion.EXCITED) &&
                    preSentiment.sentiment != UserSentiment.HURTFUL_OR_ANGRY -> 0
                else -> current.hurtMomentum
            }

            val finalAffection = (current.affectionScore + incrementalDelta).coerceIn(0, 100)
            val reason = if (guardedEmotion != current.currentMood) {
                "${preSentiment.summary} -> ${guardedEmotion.label}"
            } else {
                current.lastTriggerReason
            }

            val transitions = appendTransitionIfNeeded(
                existing = current.recentTransitions,
                fromMood = current.currentMood,
                toMood = guardedEmotion,
                reason = reason,
                affectionScore = finalAffection,
                sentiment = preSentiment.sentiment
            )

            val updated = current.copy(
                currentMood = guardedEmotion,
                affectionScore = finalAffection,
                hurtMomentum = nextHurtMomentum,
                lastTriggerReason = reason,
                recentTransitions = transitions
            )
            reconciledSnapshot = updated
            updated
        }
        hasLocalOverride = false
        return reconciledSnapshot
    }

    fun buildPromptContext(): String {
        val snap = _state.value
        return buildString {
            appendLine("- Detected user sentiment: ${snap.lastUserSentiment.label} (intensity=${"%.2f".format(snap.intensity)})")
            appendLine("- Emotional trigger: ${snap.lastTriggerReason}")
            appendLine("- Residual hurt/obhiman level: ${snap.hurtMomentum}/3")
            if (snap.hurtMomentum > 0) {
                appendLine("- Continuity note: Do not snap back to cheerful immediately; let your tone reflect realistic obhiman or gradual softening.")
            }
        }.trimEnd()
    }

    private fun appendTransitionIfNeeded(
        existing: List<MoodTransition>,
        fromMood: MyraEmotion,
        toMood: MyraEmotion,
        reason: String,
        affectionScore: Int,
        sentiment: UserSentiment
    ): List<MoodTransition> {
        if (fromMood == toMood && sentiment == UserSentiment.NEUTRAL) {
            return existing
        }
        val entry = MoodTransition(
            fromMood = fromMood,
            toMood = toMood,
            reason = reason,
            affectionScore = affectionScore,
            timestampMillis = clock()
        )
        return (listOf(entry) + existing).take(MAX_HISTORY)
    }

    private fun normalizeText(raw: String): String {
        return raw.lowercase()
            .replace(Regex("[^a-z0-9'\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun matchSignals(
        normalized: String,
        tokens: List<String>,
        phrases: List<String>,
        singleTokens: Set<String>
    ): List<String> {
        val matches = mutableListOf<String>()
        for (phrase in phrases) {
            if (normalized.contains(phrase)) {
                matches.add(phrase)
            }
        }
        for (token in tokens) {
            if (token in singleTokens) {
                matches.add(token)
            }
        }
        return matches
    }

    private fun containsAnyPhrase(normalized: String, phrases: List<String>): Boolean {
        return phrases.any { normalized.contains(it) }
    }

    private companion object {
        const val MAX_HISTORY = 12

        val HURTFUL_PHRASES = listOf(
            "shut up", "don't care", "dont care", "leave me alone", "get lost",
            "hate you", "ghrina kori", "tumi khub baje", "baje meye", "kotha bolbo na",
            "jao ekhan theke", "chup kor", "chup thako", "bakwas mat kar", "dimag mat kharab",
            "shut your mouth", "you are useless", "you're useless"
        )
        val HURTFUL_TOKENS = setOf(
            "stupid", "idiot", "useless", "annoying", "irritating", "trash", "worst",
            "hate", "bekar", "faltu", "baje", "chup", "bhag", "bakwas", "ganda",
            "nautanki", "ghrina", "nonsense"
        )

        val APOLOGY_PHRASES = listOf(
            "sorry jaan", "sorry myra", "maaf koro", "maaf kar do", "maf kore dao",
            "khoma koro", "bhul hoyeche", "amar dosh", "rag koro na", "raag koro na",
            "obhiman koro na", "gussa mat ho", "meri galti", "my fault", "forgive me"
        )
        val APOLOGY_TOKENS = setOf(
            "sorry", "apologize", "apologies", "maaf", "khoma", "maf"
        )

        val SAD_PHRASES = listOf(
            "mon kharap", "mon bhalo nei", "mon bhalo na", "kharap lagche", "bhalo lagche na",
            "mood off", "thak gaya", "thak gayi", "not okay", "feel down", "feeling low",
            "mon bhari", "ekdom bhalo lagche na", "ekla lagche", "bhalo nei", "theek nahi"
        )
        val SAD_TOKENS = setOf(
            "sad", "lonely", "depressed", "tired", "exhausted", "stressed", "anxious",
            "crying", "cry", "broken", "hurt", "ekla", "udas", "udaas", "kanna", "tension"
        )

        val NEGATED_POSITIVE_PHRASES = listOf(
            "not happy", "not feeling good", "not good", "bhalo nei", "bhalo na",
            "khushi nei", "theek nahi", "acha nahi", "accha nahi"
        )

        val AFFECTION_PHRASES = listOf(
            "love you", "miss you", "adore you", "bhalobashi", "valobashi", "tomake chai",
            "tumi amar", "pyaar karta", "pyar karta", "yaad aa rahi", "best friend",
            "care about you", "miss korchi", "koto bhalo"
        )
        val AFFECTION_TOKENS = setOf(
            "jaan", "shona", "sona", "babu", "sweetheart", "darling", "baby", "pyaar",
            "pyar", "love", "adore", "cute", "hug", "kiss"
        )

        val PLAYFUL_PHRASES = listOf(
            "kya baat", "ki obostha", "tumi ekta"
        )
        val PLAYFUL_TOKENS = setOf(
            "haha", "hahaha", "hehe", "lol", "lmao", "pagli", "dushtu", "shaitan",
            "naughty", "badmash", "masti", "mazaak", "tease", "joking"
        )

        val HAPPY_PHRASES = listOf(
            "thank you", "khub bhalo", "darun laglo", "bohot badhiya", "good morning",
            "good night", "maja aaya", "bhalo achi", "theek hoon"
        )
        val HAPPY_TOKENS = setOf(
            "happy", "awesome", "amazing", "great", "thanks", "dhonnobad", "shukriya",
            "khushi", "darun", "super", "excited", "yay", "woohoo", "mast", "badiya",
            "badhiya", "perfect"
        )
    }
}
