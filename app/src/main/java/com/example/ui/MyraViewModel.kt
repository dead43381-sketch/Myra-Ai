package com.example.ui

import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.MyraAiRepository
import com.example.data.LocalPreferencesRepository
import com.example.data.MyraFirestoreRepository
import com.example.emotion.EmotionalStateManager
import com.example.emotion.EmotionalStateSnapshot
import com.example.model.ChatMessage
import com.example.model.DeviceAppInfo
import com.example.model.DeviceCalendarEvent
import com.example.model.DeviceContact
import com.example.model.DeviceFileItem
import com.example.model.GeminiModelOption
import com.example.model.LanguagePreference
import com.example.model.MemoryCategory
import com.example.model.MemoryItem
import com.example.model.MessageSender
import com.example.model.MyraEmotion
import com.example.model.MyraLanguage
import com.example.model.PhoneActionRequest
import com.example.model.PhoneActionResult
import com.example.model.PhoneActionType
import com.example.model.UiState
import com.example.model.UserProfile
import com.example.phone.PhoneActionExecutor
import com.example.voice.MyraVoiceEngine
import com.example.voice.MyraWakeBus
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class DeviceInventoryState(
    val contacts: List<DeviceContact> = emptyList(),
    val calendarEvents: List<DeviceCalendarEvent> = emptyList(),
    val installedApps: List<DeviceAppInfo> = emptyList(),
    val safFiles: List<DeviceFileItem> = emptyList()
)

class MyraViewModel(
    private val firestoreRepo: MyraFirestoreRepository,
    private val aiRepo: MyraAiRepository,
    private val voiceEngine: MyraVoiceEngine,
    private val phoneExecutor: PhoneActionExecutor,
    private val localPrefs: LocalPreferencesRepository,
    private val currentUserId: String,
    initialDisplayName: String?,
    private val emotionalStateManager: EmotionalStateManager = EmotionalStateManager()
) : ViewModel() {

    val profileState: StateFlow<UiState<UserProfile>> = firestoreRepo.observeProfile(currentUserId)
        .map<UserProfile?, UiState<UserProfile>> { profile ->
            UiState.Success(profile ?: UserProfile(userId = currentUserId))
        }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing profile", rootError)
            emit(UiState.Error(rootError.message ?: "Failed to load Myra profile"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    val messagesState: StateFlow<UiState<List<ChatMessage>>> = firestoreRepo.observeMessages(currentUserId)
        .map<List<ChatMessage>, UiState<List<ChatMessage>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing messages", rootError)
            emit(UiState.Error(rootError.message ?: "Failed to load messages"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    val memoriesState: StateFlow<UiState<List<MemoryItem>>> = firestoreRepo.observeMemories(currentUserId)
        .map<List<MemoryItem>, UiState<List<MemoryItem>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing memories", rootError)
            emit(UiState.Error(rootError.message ?: "Failed to load memories"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    val safFolderUri: StateFlow<String?> = localPrefs.safFolderUri
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val autoSpeakReplies: StateFlow<Boolean> = localPrefs.autoSpeakReplies
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), true)

    val lockScreenWakeUi: StateFlow<Boolean> = localPrefs.lockScreenWakeUi
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), true)

    val isSpeaking: StateFlow<Boolean> = voiceEngine.isSpeaking
    val activeVoiceEngineLabel: StateFlow<String> = voiceEngine.activeEngineLabel
    val isWakeServiceRunning: StateFlow<Boolean> = MyraWakeBus.isServiceRunning
    val isWakeListening: StateFlow<Boolean> = MyraWakeBus.isListening
    val lastWakeTranscript: StateFlow<String> = MyraWakeBus.lastTranscript

    private val _isThinking = MutableStateFlow(false)
    val isThinking: StateFlow<Boolean> = _isThinking.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _deviceInventory = MutableStateFlow(DeviceInventoryState())
    val deviceInventory: StateFlow<DeviceInventoryState> = _deviceInventory.asStateFlow()

    val emotionalSnapshot: StateFlow<EmotionalStateSnapshot> = emotionalStateManager.state

    init {
        viewModelScope.launch {
            firestoreRepo.ensureUserProfile(currentUserId, initialDisplayName)
        }
        viewModelScope.launch {
            profileState.collect { state ->
                if (state is UiState.Success) {
                    emotionalStateManager.syncFromProfile(
                        mood = MyraEmotion.fromRaw(state.data.currentMood),
                        affectionScore = state.data.affectionScore.toInt()
                    )
                }
            }
        }
        refreshDeviceInventory()
        observeWakeEvents()
    }

    private fun observeWakeEvents() {
        viewModelScope.launch {
            MyraWakeBus.wakeEvents.collect { event ->
                if (event.commandText.isBlank()) {
                    val profile = currentProfileOrDefault()
                    val lang = when (LanguagePreference.fromRaw(profile.preferredLanguage)) {
                        LanguagePreference.HINGLISH -> MyraLanguage.HINGLISH
                        LanguagePreference.ENGLISH -> MyraLanguage.ENGLISH
                        else -> MyraLanguage.BANGLISH
                    }
                    val prompt = when (lang) {
                        MyraLanguage.HINGLISH -> "Haan jaan, main sun rahi hoon. Kya karna hai?"
                        MyraLanguage.ENGLISH -> "Hey love, I'm right here. What do you need?"
                        MyraLanguage.BANGLISH -> "Haan bolchi jaan, ami shunchi. Ki hoyeche bolo?"
                    }
                    voiceEngine.speak(
                        text = prompt,
                        emotion = MyraEmotion.AFFECTIONATE,
                        language = lang,
                        preferElevenLabs = profile.elevenLabsEnabled,
                        voiceId = profile.voiceId
                    )
                } else {
                    sendMessage(event.commandText, attachedImage = null)
                }
            }
        }
    }

    fun sendMessage(rawText: String, attachedImage: Bitmap?) {
        val text = rawText.trim()
        if (text.isEmpty() && attachedImage == null) return
        val effectiveUserText = if (text.isEmpty()) "Ei chobi ta dekho toh Myra!" else text

        viewModelScope.launch {
            _isThinking.value = true
            _statusBanner.value = null

            val profile = currentProfileOrDefault()
            val prefLang = LanguagePreference.fromRaw(profile.preferredLanguage)
            val activeModel = GeminiModelOption.fromModelId(profile.activeModel)
            val initialMsgLang = when (prefLang) {
                LanguagePreference.HINGLISH -> MyraLanguage.HINGLISH
                LanguagePreference.ENGLISH -> MyraLanguage.ENGLISH
                else -> MyraLanguage.BANGLISH
            }

            // Analyze user sentiment immediately and shift Myra's emotional state dynamically
            val preSentiment = emotionalStateManager.applyPreResponseSentiment(effectiveUserText)
            val reactiveSnapshot = emotionalStateManager.state.value

            val userSaveResult = firestoreRepo.addMessage(
                userId = currentUserId,
                sender = MessageSender.USER,
                text = effectiveUserText,
                emotion = reactiveSnapshot.currentMood,
                language = initialMsgLang
            )
            if (userSaveResult.isFailure) {
                _statusBanner.value = userSaveResult.exceptionOrNull()?.localizedMessage
                    ?: "Could not save message"
            }

            val recentMessages = (messagesState.value as? UiState.Success)?.data.orEmpty()
            val memories = (memoriesState.value as? UiState.Success)?.data.orEmpty()
            val folderUri = safFolderUri.value
            val deviceSummary = withContext(Dispatchers.IO) {
                phoneExecutor.buildLiveDeviceContextSummary(folderUri)
            }

            val aiResult = aiRepo.generateReply(
                userText = effectiveUserText,
                attachedImage = attachedImage,
                userName = profile.displayName,
                languagePreference = prefLang,
                currentMood = reactiveSnapshot.currentMood,
                affectionScore = reactiveSnapshot.affectionScore,
                modelOption = activeModel,
                recentMessages = recentMessages,
                memories = memories,
                deviceContextSummary = deviceSummary,
                emotionalContext = emotionalStateManager.buildPromptContext()
            )

            aiResult.onSuccess { reply ->
                val actionResult = if (reply.action.type != PhoneActionType.NONE) {
                    phoneExecutor.executeAction(reply.action, folderUri)
                } else {
                    PhoneActionResult(true, "")
                }

                val actionSummary = actionResult.summary.takeIf { it.isNotBlank() }
                val finalSnapshot = emotionalStateManager.reconcileWithAiReply(
                    aiEmotion = reply.emotion,
                    aiAffectionDelta = reply.affectionDelta,
                    preSentiment = preSentiment
                )

                firestoreRepo.updateProfile(
                    userId = currentUserId,
                    currentMood = finalSnapshot.currentMood,
                    affectionScore = finalSnapshot.affectionScore
                )

                val fullReplyText = if (!actionResult.details.isNullOrBlank() &&
                    (reply.action.type == PhoneActionType.READ_CALENDAR ||
                        reply.action.type == PhoneActionType.SEARCH_CONTACTS)
                ) {
                    "${reply.reply}\n\n${actionResult.details}"
                } else {
                    reply.reply
                }

                firestoreRepo.addMessage(
                    userId = currentUserId,
                    sender = MessageSender.MYRA,
                    text = fullReplyText,
                    emotion = finalSnapshot.currentMood,
                    language = reply.language,
                    actionSummary = actionSummary
                )

                if (!reply.memoryFact.isNullOrBlank()) {
                    val alreadyExists = memories.any {
                        it.fact.equals(reply.memoryFact, ignoreCase = true)
                    }
                    if (!alreadyExists) {
                        firestoreRepo.addMemory(
                            userId = currentUserId,
                            fact = reply.memoryFact,
                            category = reply.memoryCategory
                        )
                    }
                }

                if (autoSpeakReplies.first()) {
                    voiceEngine.speak(
                        text = reply.reply,
                        emotion = finalSnapshot.currentMood,
                        language = reply.language,
                        preferElevenLabs = profile.elevenLabsEnabled,
                        voiceId = profile.voiceId
                    )
                }
            }.onFailure { err ->
                // Even if network/AI fails, persist the sentiment-driven mood update locally/in profile
                firestoreRepo.updateProfile(
                    userId = currentUserId,
                    currentMood = reactiveSnapshot.currentMood,
                    affectionScore = reactiveSnapshot.affectionScore
                )
                _statusBanner.value = err.localizedMessage ?: "Myra could not respond right now."
            }

            _isThinking.value = false
        }
    }

    fun runQuickAction(request: PhoneActionRequest): PhoneActionResult {
        val result = phoneExecutor.executeAction(request, safFolderUri.value)
        _statusBanner.value = result.summary
        return result
    }

    fun refreshDeviceInventory() {
        viewModelScope.launch(Dispatchers.IO) {
            val contacts = phoneExecutor.readContacts(limit = 25)
            val events = phoneExecutor.readUpcomingCalendarEvents(limit = 10)
            val apps = phoneExecutor.listLaunchableApps()
            val files = phoneExecutor.listSafFiles(safFolderUri.value, limit = 30)
            _deviceInventory.value = DeviceInventoryState(
                contacts = contacts,
                calendarEvents = events,
                installedApps = apps,
                safFiles = files
            )
        }
    }

    fun setSafFolderUri(uriString: String?) {
        viewModelScope.launch {
            localPrefs.setSafFolderUri(uriString)
            refreshDeviceInventory()
        }
    }

    fun setAutoSpeak(enabled: Boolean) {
        viewModelScope.launch { localPrefs.setAutoSpeakReplies(enabled) }
    }

    fun setLockScreenWakeUi(enabled: Boolean) {
        viewModelScope.launch { localPrefs.setLockScreenWakeUi(enabled) }
    }

    fun updateLanguagePreference(preference: LanguagePreference) {
        viewModelScope.launch {
            val res = firestoreRepo.updateProfile(currentUserId, preferredLanguage = preference)
            if (res.isFailure) _statusBanner.value = res.exceptionOrNull()?.localizedMessage
        }
    }

    fun updateActiveModel(model: GeminiModelOption) {
        viewModelScope.launch {
            val res = firestoreRepo.updateProfile(currentUserId, activeModel = model)
            if (res.isFailure) _statusBanner.value = res.exceptionOrNull()?.localizedMessage
        }
    }

    fun updateVoiceSettings(elevenLabsEnabled: Boolean, voiceId: String) {
        viewModelScope.launch {
            val res = firestoreRepo.updateProfile(
                currentUserId,
                elevenLabsEnabled = elevenLabsEnabled,
                voiceId = voiceId
            )
            if (res.isFailure) _statusBanner.value = res.exceptionOrNull()?.localizedMessage
        }
    }

    fun updateDisplayName(name: String) {
        viewModelScope.launch {
            val res = firestoreRepo.updateProfile(currentUserId, displayName = name)
            if (res.isFailure) _statusBanner.value = res.exceptionOrNull()?.localizedMessage
        }
    }

    fun updateWakePreference(enabled: Boolean) {
        viewModelScope.launch {
            firestoreRepo.updateProfile(currentUserId, wakeWordEnabled = enabled)
        }
    }

    fun addMemory(fact: String, category: MemoryCategory) {
        viewModelScope.launch {
            val res = firestoreRepo.addMemory(currentUserId, fact, category)
            if (res.isFailure) _statusBanner.value = res.exceptionOrNull()?.localizedMessage
        }
    }

    fun deleteMemory(memoryId: String) {
        viewModelScope.launch {
            val res = firestoreRepo.deleteMemory(currentUserId, memoryId)
            if (res.isFailure) _statusBanner.value = res.exceptionOrNull()?.localizedMessage
        }
    }

    fun clearChatHistory() {
        viewModelScope.launch {
            val res = firestoreRepo.clearMessages(currentUserId)
            if (res.isFailure) _statusBanner.value = res.exceptionOrNull()?.localizedMessage
            else _statusBanner.value = "Conversation cleared cleanly."
        }
    }

    fun speakMessage(message: ChatMessage) {
        val profile = currentProfileOrDefault()
        voiceEngine.speak(
            text = message.text,
            emotion = MyraEmotion.fromRaw(message.emotion),
            language = MyraLanguage.fromRaw(message.language),
            preferElevenLabs = profile.elevenLabsEnabled,
            voiceId = profile.voiceId
        )
    }

    fun stopSpeaking() {
        voiceEngine.stopSpeaking()
    }

    fun dismissBanner() {
        _statusBanner.value = null
    }

    private fun currentProfileOrDefault(): UserProfile {
        return (profileState.value as? UiState.Success)?.data ?: UserProfile(userId = currentUserId)
    }

    private companion object {
        const val TAG = "MyraViewModel"
    }
}
