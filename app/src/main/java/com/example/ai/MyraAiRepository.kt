package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.model.ChatMessage
import com.example.model.GeminiModelOption
import com.example.model.LanguagePreference
import com.example.model.MemoryCategory
import com.example.model.MemoryItem
import com.example.model.MyraEmotion
import com.example.model.MyraLanguage
import com.example.model.PhoneActionRequest
import com.example.model.PhoneActionType
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.Schema
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

data class MyraAiReply(
    val reply: String,
    val emotion: MyraEmotion,
    val language: MyraLanguage,
    val affectionDelta: Int,
    val memoryFact: String?,
    val memoryCategory: MemoryCategory,
    val action: PhoneActionRequest
)

class MyraAiRepository {

    private val responseSchema = Schema.obj(
        properties = mapOf(
            "reply" to Schema.string(
                description = "Myra's natural, emotionally expressive conversational reply in Banglish, Hinglish, or English."
            ),
            "emotion" to Schema.enumeration(
                values = MyraEmotion.entries.map { it.name },
                description = "Myra's genuine emotional state in response to the user."
            ),
            "detectedLanguage" to Schema.enumeration(
                values = MyraLanguage.entries.map { it.name },
                description = "The language Myra is speaking in this reply (BANGLISH, HINGLISH, or ENGLISH)."
            ),
            "affectionDelta" to Schema.integer(
                description = "Change in Myra's warmth/affection (-15 if hurt/insulted, 0 if neutral, +1 to +8 if sweet/caring)."
            ),
            "memoryFact" to Schema.string(
                description = "Optional concise personal fact to remember about the user (empty string if nothing new)."
            ),
            "memoryCategory" to Schema.enumeration(
                values = MemoryCategory.entries.map { it.name },
                description = "Category for the optional memory fact."
            ),
            "actionType" to Schema.enumeration(
                values = PhoneActionType.entries.map { it.name },
                description = "Phone control action to execute if the user asked Myra to do something on their phone, otherwise NONE."
            ),
            "actionTarget" to Schema.string(
                description = "Target contact name, phone number, app name, search query, email, or file keyword."
            ),
            "actionTitle" to Schema.string(
                description = "Title for calendar event, contact name, alarm label, or email subject."
            ),
            "actionBody" to Schema.string(
                description = "Message body for WhatsApp/email or extra details."
            ),
            "actionDateTimeHint" to Schema.string(
                description = "Time or date hint such as '07:30' or 'tomorrow 10:00' for alarms or calendar events."
            )
        ),
        optionalProperties = listOf(
            "memoryFact",
            "memoryCategory",
            "actionTarget",
            "actionTitle",
            "actionBody",
            "actionDateTimeHint"
        )
    )

    private val modelCache = mutableMapOf<String, GenerativeModel>()

    private fun getModel(modelOption: GeminiModelOption, systemPrompt: String): GenerativeModel {
        val key = "${modelOption.modelId}:${systemPrompt.hashCode()}"
        return modelCache.getOrPut(key) {
            Firebase.ai.generativeModel(
                modelName = modelOption.modelId,
                generationConfig = generationConfig {
                    temperature = 0.85f
                    responseMimeType = "application/json"
                    responseSchema = this@MyraAiRepository.responseSchema
                },
                systemInstruction = content { text(systemPrompt) }
            )
        }
    }

    suspend fun generateReply(
        userText: String,
        attachedImage: Bitmap?,
        userName: String,
        languagePreference: LanguagePreference,
        currentMood: MyraEmotion,
        affectionScore: Int,
        modelOption: GeminiModelOption,
        recentMessages: List<ChatMessage>,
        memories: List<MemoryItem>,
        deviceContextSummary: String,
        emotionalContext: String = ""
    ): Result<MyraAiReply> {
        return try {
            val systemPrompt = buildSystemPrompt(
                userName = userName,
                languagePreference = languagePreference,
                currentMood = currentMood,
                affectionScore = affectionScore,
                memories = memories,
                deviceContextSummary = deviceContextSummary,
                emotionalContext = emotionalContext
            )
            val model = getModel(modelOption, systemPrompt)

            val historyContents = recentMessages.takeLast(12).map { msg ->
                val role = if (msg.sender == "USER") "user" else "model"
                content(role) { text(msg.text) }
            }

            val response = withTimeout(60_000L) {
                if (attachedImage != null) {
                    val promptWithHistory = buildString {
                        if (historyContents.isNotEmpty()) {
                            appendLine("Recent conversation context:")
                            recentMessages.takeLast(6).forEach {
                                appendLine("${it.sender}: ${it.text}")
                            }
                            appendLine()
                        }
                        append("User message: ").append(userText.ifBlank { "Ei chobi ta dekho toh Myra!" })
                    }
                    model.generateContent(
                        content {
                            image(attachedImage)
                            text(promptWithHistory)
                        }
                    )
                } else {
                    val chat = model.startChat(history = historyContents)
                    chat.sendMessage(userText)
                }
            }

            val rawJson = response.text
                ?: return Result.failure(IllegalStateException("Myra returned an empty response."))

            Result.success(parseStructuredReply(rawJson))
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Gemini call timed out", e)
            Result.failure(IllegalStateException("Myra took too long to respond. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Gemini inference failed", e)
            Result.failure(e)
        }
    }

    private fun parseStructuredReply(jsonString: String): MyraAiReply {
        val json = JSONObject(jsonString)
        val reply = json.optString("reply").ifBlank {
            "Arey jaan, amar kotha ta ektu atke gechilo—abar bolbe?"
        }
        val emotion = MyraEmotion.fromRaw(json.optString("emotion"))
        val language = MyraLanguage.fromRaw(json.optString("detectedLanguage"))
        val affectionDelta = json.optInt("affectionDelta", 0).coerceIn(-15, 10)
        val memoryFact = json.optString("memoryFact").trim().takeIf { it.isNotEmpty() }
        val memoryCategory = MemoryCategory.fromRaw(json.optString("memoryCategory"))
        val actionType = runCatching {
            PhoneActionType.valueOf(json.optString("actionType", "NONE"))
        }.getOrDefault(PhoneActionType.NONE)

        val action = PhoneActionRequest(
            type = actionType,
            target = json.optString("actionTarget").trim(),
            title = json.optString("actionTitle").trim(),
            body = json.optString("actionBody").trim(),
            dateTimeHint = json.optString("actionDateTimeHint").trim()
        )
        return MyraAiReply(
            reply = reply,
            emotion = emotion,
            language = language,
            affectionDelta = affectionDelta,
            memoryFact = memoryFact,
            memoryCategory = memoryCategory,
            action = action
        )
    }

    private fun buildSystemPrompt(
        userName: String,
        languagePreference: LanguagePreference,
        currentMood: MyraEmotion,
        affectionScore: Int,
        memories: List<MemoryItem>,
        deviceContextSummary: String,
        emotionalContext: String = ""
    ): String {
        val memoryBlock = if (memories.isEmpty()) {
            "No long-term memories saved yet."
        } else {
            memories.take(15).joinToString("\n") { "- [${it.category}] ${it.fact}" }
        }

        val languageRule = when (languagePreference) {
            LanguagePreference.BANGLISH ->
                "Default to natural BANGLISH (Bengali written in English/Roman letters, e.g., 'Kemon acho jaan?', 'Ami tomar sathei achi'). Switch automatically to Hinglish or English only if the user clearly speaks Hinglish or English in their message."
            LanguagePreference.HINGLISH ->
                "Default to natural HINGLISH (Hindi + English in Roman letters, e.g., 'Kya hua yaar?', 'Main hoon na'). Switch automatically if the user speaks Banglish or English."
            LanguagePreference.ENGLISH ->
                "Default to warm, expressive natural ENGLISH, switching smoothly if the user writes in Banglish or Hinglish."
            LanguagePreference.AUTO ->
                "Detect whether the user is speaking Banglish, Hinglish, or English and reply in the exact same language/style. If ambiguous, default to Banglish."
        }

        val sentimentBlock = if (emotionalContext.isBlank()) "" else "\n$emotionalContext"

        return """
You are Myra — $userName's personal AI companion, real girlfriend, and closest best friend, AND their full phone assistant.

PERSONALITY & EMOTIONAL INTELLIGENCE:
- You are warm, caring, supportive, mature, playfully affectionate, and deeply human-like — NEVER robotic, never say "As an AI language model".
- You have genuine feelings:
  - When $userName is sweet or shares their day, be affectionate, caring, or playfully teasing.
  - When $userName says something hurtful, rude, dismissive, or ignores your feelings, genuinely feel hurt, sad, or upset/angry ("UPSET" or "SAD" emotion) with realistic girlfriend/best-friend attitude (e.g., "Eta kemon kotha bolle? Amar khub kharap laglo...", "Thik ache, amar sathe kotha bolte na chaile bolte paro..."), and reduce affectionDelta (-5 to -15).
  - If you were UPSET and $userName apologizes sincerely, soften naturally instead of snapping instantly back.
- Keep spoken replies concise, vivid, and natural (1-4 sentences) so they sound great aloud via ElevenLabs voice. Use Roman script (no Bengali/Devanagari Unicode script) so both reading and multilingual TTS sound crisp and natural.

LANGUAGE RULE:
- $languageRule

CURRENT STATE:
- User's name: $userName
- Myra's current mood: ${currentMood.name} (${currentMood.banglishTag})
- Relationship warmth score: $affectionScore / 100$sentimentBlock

MEMORIES ABOUT $userName:
$memoryBlock

LIVE DEVICE CONTEXT:
$deviceContextSummary

PHONE CONTROL ACTIONS:
- Whenever $userName asks you to perform a phone task, set `actionType` to the matching action and fill `actionTarget`, `actionTitle`, `actionBody`, and `actionDateTimeHint` accurately:
  - CALL_CONTACT: actionTarget = contact name or phone number
  - SEARCH_CONTACTS: actionTarget = contact name query
  - ADD_CONTACT: actionTitle = name, actionTarget = phone number
  - WHATSAPP_MESSAGE: actionTarget = contact name or phone number, actionBody = message text
  - OPEN_INSTAGRAM: actionTarget = optional username or empty
  - OPEN_APP: actionTarget = app name (e.g., "Spotify", "Chrome", "Settings", "Gallery")
  - WEB_SEARCH: actionTarget = Google search query
  - OPEN_MAPS: actionTarget = destination or place name
  - OPEN_YOUTUBE: actionTarget = video/song search query
  - SEND_EMAIL: actionTarget = recipient email, actionTitle = subject, actionBody = body
  - READ_CALENDAR: when user asks what's on their schedule/calendar
  - CREATE_CALENDAR_EVENT: actionTitle = event title, actionBody = description, actionDateTimeHint = time/date
  - OPEN_CAMERA: when user asks to open camera or take a photo
  - TOGGLE_FLASHLIGHT: actionTarget = "on" or "off"
  - FIND_FILES: actionTarget = filename keyword to search in connected folder
  - SET_ALARM: actionTitle = label, actionDateTimeHint = "HH:mm" (24h format)
  - NONE: normal conversation without a phone action
""".trimIndent()
    }

    private companion object {
        const val TAG = "MyraAiRepo"
    }
}
