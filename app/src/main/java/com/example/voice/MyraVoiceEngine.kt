package com.example.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.example.BuildConfig
import com.example.model.MyraEmotion
import com.example.model.MyraLanguage
import com.example.model.UserProfile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.concurrent.TimeUnit

class MyraVoiceEngine(context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private var mediaPlayer: MediaPlayer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _activeEngineLabel = MutableStateFlow(resolveInitialLabel())
    val activeEngineLabel: StateFlow<String> = _activeEngineLabel.asStateFlow()

    init {
        initAndroidTts()
    }

    private fun resolveInitialLabel(): String {
        return if (hasValidElevenLabsKey()) "ElevenLabs Multilingual v2" else "Device Neural TTS"
    }

    fun hasValidElevenLabsKey(): Boolean {
        val key = BuildConfig.ELEVENLABS_API_KEY.trim()
        return key.isNotEmpty() && key != "MY_ELEVENLABS_API_KEY"
    }

    private fun initAndroidTts() {
        tts = TextToSpeech(appContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                ttsReady = true
                tts?.setSpeechRate(1.0f)
                tts?.setPitch(1.08f)
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        _isSpeaking.value = true
                        MyraWakeBus.setPausedForSpeech(true)
                    }

                    override fun onDone(utteranceId: String?) {
                        _isSpeaking.value = false
                        MyraWakeBus.setPausedForSpeech(false)
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        _isSpeaking.value = false
                        MyraWakeBus.setPausedForSpeech(false)
                    }
                })
            } else {
                Log.w(TAG, "Android TextToSpeech initialization failed with status $status")
            }
        }
    }

    fun speak(
        text: String,
        emotion: MyraEmotion,
        language: MyraLanguage,
        preferElevenLabs: Boolean,
        voiceId: String = UserProfile.DEFAULT_MYRA_VOICE_ID
    ) {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return

        stopSpeaking()

        if (preferElevenLabs && hasValidElevenLabsKey()) {
            scope.launch {
                val success = playWithElevenLabs(cleaned, emotion, voiceId)
                if (!success) {
                    _activeEngineLabel.value = "Device TTS (ElevenLabs fallback)"
                    speakWithAndroidTts(cleaned, emotion, language)
                } else {
                    _activeEngineLabel.value = "ElevenLabs Multilingual v2"
                }
            }
        } else {
            _activeEngineLabel.value = if (hasValidElevenLabsKey()) {
                "Device Neural TTS"
            } else {
                "Device TTS (Add ELEVENLABS_API_KEY in Secrets)"
            }
            speakWithAndroidTts(cleaned, emotion, language)
        }
    }

    private suspend fun playWithElevenLabs(
        text: String,
        emotion: MyraEmotion,
        voiceId: String
    ): Boolean {
        val cleanVoiceId = voiceId.trim().ifEmpty { UserProfile.DEFAULT_MYRA_VOICE_ID }
        val stability = when (emotion) {
            MyraEmotion.UPSET, MyraEmotion.EXCITED -> 0.35
            MyraEmotion.SAD, MyraEmotion.CARING -> 0.55
            else -> 0.45
        }
        val style = when (emotion) {
            MyraEmotion.AFFECTIONATE, MyraEmotion.PLAYFUL, MyraEmotion.EXCITED -> 0.55
            MyraEmotion.UPSET -> 0.65
            else -> 0.35
        }

        val audioFile = withContext(Dispatchers.IO) {
            try {
                val payload = JSONObject().apply {
                    put("text", text)
                    put("model_id", "eleven_multilingual_v2")
                    put(
                        "voice_settings",
                        JSONObject().apply {
                            put("stability", stability)
                            put("similarity_boost", 0.80)
                            put("style", style)
                            put("use_speaker_boost", true)
                        }
                    )
                }.toString()

                val request = Request.Builder()
                    .url("https://api.elevenlabs.io/v1/text-to-speech/$cleanVoiceId")
                    .addHeader("xi-api-key", BuildConfig.ELEVENLABS_API_KEY.trim())
                    .addHeader("Accept", "audio/mpeg")
                    .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .build()

                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        Log.w(TAG, "ElevenLabs HTTP ${response.code}: ${response.message}")
                        return@withContext null
                    }
                    val bytes = response.body?.bytes() ?: return@withContext null
                    val outFile = File(appContext.cacheDir, "myra_voice_reply.mp3")
                    outFile.writeBytes(bytes)
                    outFile
                }
            } catch (e: Exception) {
                Log.e(TAG, "ElevenLabs request failed", e)
                null
            }
        } ?: return false

        return try {
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .setUsage(AudioAttributes.USAGE_ASSISTANT)
                        .build()
                )
                setDataSource(audioFile.absolutePath)
                setOnCompletionListener { mp ->
                    _isSpeaking.value = false
                    MyraWakeBus.setPausedForSpeech(false)
                    mp.release()
                    if (mediaPlayer === mp) mediaPlayer = null
                }
                setOnErrorListener { mp, _, _ ->
                    _isSpeaking.value = false
                    MyraWakeBus.setPausedForSpeech(false)
                    mp.release()
                    if (mediaPlayer === mp) mediaPlayer = null
                    true
                }
                prepare()
                start()
            }
            mediaPlayer = player
            _isSpeaking.value = true
            MyraWakeBus.setPausedForSpeech(true)
            true
        } catch (e: Exception) {
            Log.e(TAG, "MediaPlayer failed for ElevenLabs audio", e)
            _isSpeaking.value = false
            MyraWakeBus.setPausedForSpeech(false)
            false
        }
    }

    private fun speakWithAndroidTts(
        text: String,
        emotion: MyraEmotion,
        language: MyraLanguage
    ) {
        val engine = tts
        if (engine == null || !ttsReady) {
            _isSpeaking.value = false
            return
        }
        val locale = when (language) {
            MyraLanguage.BANGLISH -> Locale.forLanguageTag("en-IN")
            MyraLanguage.HINGLISH -> Locale.forLanguageTag("hi-IN")
            MyraLanguage.ENGLISH -> Locale.forLanguageTag("en-IN")
        }
        val availability = engine.isLanguageAvailable(locale)
        if (availability >= TextToSpeech.LANG_AVAILABLE) {
            engine.language = locale
        } else {
            engine.language = Locale.US
        }

        val pitch = when (emotion) {
            MyraEmotion.EXCITED, MyraEmotion.PLAYFUL -> 1.14f
            MyraEmotion.SAD -> 0.98f
            MyraEmotion.UPSET -> 1.05f
            else -> 1.08f
        }
        val rate = when (emotion) {
            MyraEmotion.SAD, MyraEmotion.THOUGHTFUL -> 0.94f
            MyraEmotion.EXCITED -> 1.06f
            else -> 1.0f
        }
        engine.setPitch(pitch)
        engine.setSpeechRate(rate)

        val params = Bundle().apply {
            putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, "myra_${System.currentTimeMillis()}")
        }
        _isSpeaking.value = true
        MyraWakeBus.setPausedForSpeech(true)
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, params, "myra_${System.currentTimeMillis()}")
    }

    fun stopSpeaking() {
        try {
            mediaPlayer?.let {
                if (it.isPlaying) it.stop()
                it.release()
            }
        } catch (_: Exception) {
        }
        mediaPlayer = null
        try {
            tts?.stop()
        } catch (_: Exception) {
        }
        _isSpeaking.value = false
        MyraWakeBus.setPausedForSpeech(false)
    }

    fun shutdown() {
        stopSpeaking()
        try {
            tts?.shutdown()
        } catch (_: Exception) {
        }
        tts = null
    }

    private companion object {
        const val TAG = "MyraVoiceEngine"
    }
}
