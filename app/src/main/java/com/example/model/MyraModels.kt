package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class MyraEmotion(
    val label: String,
    val banglishTag: String,
    val emoji: String
) {
    AFFECTIONATE("Affectionate", "Adore bhora", "💕"),
    HAPPY("Happy", "Khushi khushi", "✨"),
    CARING("Caring", "Jotnoshil", "🤍"),
    PLAYFUL("Playful", "Dushtu mishti", "😉"),
    SAD("Sad", "Mon kharap", "🥺"),
    UPSET("Upset / Hurt", "Obhiman / Raag", "😤"),
    EXCITED("Excited", "Utthejito", "🌟"),
    THOUGHTFUL("Thoughtful", "Bhabuk", "🌙");

    companion object {
        fun fromRaw(raw: String?): MyraEmotion =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: AFFECTIONATE
    }
}

enum class MyraLanguage(val displayName: String, val bcp47Hint: String) {
    BANGLISH("Banglish", "bn-BD"),
    HINGLISH("Hinglish", "hi-IN"),
    ENGLISH("English", "en-IN");

    companion object {
        fun fromRaw(raw: String?): MyraLanguage =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: BANGLISH
    }
}

enum class LanguagePreference(val displayName: String, val subtitle: String) {
    BANGLISH("Banglish (Default)", "Bengali written in English letters"),
    HINGLISH("Hinglish", "Hindi + English conversational blend"),
    ENGLISH("English", "Natural warm English"),
    AUTO("Auto-Detect", "Matches whichever language you speak");

    companion object {
        fun fromRaw(raw: String?): LanguagePreference =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: BANGLISH
    }
}

enum class GeminiModelOption(
    val modelId: String,
    val title: String,
    val subtitle: String
) {
    FLASH_3_8(
        "gemini-3.8-flash",
        "Gemini 3.8 Flash",
        "Balanced intelligence, fast replies & multimodal vision"
    ),
    FLASH_LITE_3_5(
        "gemini-3.5-flash-lite",
        "Gemini 3.5 Flash-Lite",
        "Ultra-fast low-latency voice responses"
    ),
    ARGON_4(
        "gemini-4-argon",
        "Gemini 4 Argon",
        "Deep emotional & complex reasoning (Blaze plan)"
    );

    companion object {
        fun fromModelId(id: String?): GeminiModelOption =
            entries.firstOrNull { it.modelId == id } ?: FLASH_3_8
    }
}

enum class MessageSender {
    USER,
    MYRA;

    companion object {
        fun fromRaw(raw: String?): MessageSender =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: MYRA
    }
}

enum class MemoryCategory(val label: String) {
    PREFERENCE("Preference"),
    RELATIONSHIP("Bond"),
    SCHEDULE("Schedule"),
    PERSON("People"),
    MOOD("Mood");

    companion object {
        fun fromRaw(raw: String?): MemoryCategory =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: PREFERENCE
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "Jaan",
    val preferredLanguage: String = LanguagePreference.BANGLISH.name,
    val activeModel: String = GeminiModelOption.FLASH_3_8.modelId,
    val currentMood: String = MyraEmotion.AFFECTIONATE.name,
    val affectionScore: Long = 82L,
    val voiceId: String = DEFAULT_MYRA_VOICE_ID,
    val wakeWordEnabled: Boolean = false,
    val elevenLabsEnabled: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    companion object {
        const val DEFAULT_MYRA_VOICE_ID = "vWju0yMKPn1ekbYm8GIc"
    }
}

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val sender: String = MessageSender.MYRA.name,
    val text: String = "",
    val emotion: String = MyraEmotion.AFFECTIONATE.name,
    val language: String = MyraLanguage.BANGLISH.name,
    val actionSummary: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MemoryItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val fact: String = "",
    val category: String = MemoryCategory.PREFERENCE.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

enum class PhoneActionType {
    NONE,
    CALL_CONTACT,
    SEARCH_CONTACTS,
    ADD_CONTACT,
    WHATSAPP_MESSAGE,
    OPEN_INSTAGRAM,
    OPEN_APP,
    WEB_SEARCH,
    OPEN_MAPS,
    OPEN_YOUTUBE,
    SEND_EMAIL,
    READ_CALENDAR,
    CREATE_CALENDAR_EVENT,
    OPEN_CAMERA,
    TOGGLE_FLASHLIGHT,
    FIND_FILES,
    SET_ALARM
}

data class PhoneActionRequest(
    val type: PhoneActionType = PhoneActionType.NONE,
    val target: String = "",
    val title: String = "",
    val body: String = "",
    val dateTimeHint: String = ""
)

data class PhoneActionResult(
    val success: Boolean,
    val summary: String,
    val details: String = ""
)

data class DeviceContact(
    val id: String,
    val name: String,
    val phoneNumber: String
)

data class DeviceCalendarEvent(
    val id: Long,
    val title: String,
    val startMillis: Long,
    val location: String
)

data class DeviceAppInfo(
    val label: String,
    val packageName: String
)

data class DeviceFileItem(
    val name: String,
    val uriString: String,
    val mimeType: String,
    val sizeBytes: Long
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
