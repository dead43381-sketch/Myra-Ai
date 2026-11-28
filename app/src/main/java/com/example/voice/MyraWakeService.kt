package com.example.voice

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class WakeCommandEvent(
    val commandText: String,
    val fromLockScreenOrBackground: Boolean,
    val timestampMillis: Long = System.currentTimeMillis()
)

object MyraWakeBus {
    private val _isServiceRunning = MutableStateFlow(false)
    val isServiceRunning: StateFlow<Boolean> = _isServiceRunning.asStateFlow()

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _lastTranscript = MutableStateFlow("")
    val lastTranscript: StateFlow<String> = _lastTranscript.asStateFlow()

    private val _rmsDb = MutableStateFlow(0f)
    val rmsDb: StateFlow<Float> = _rmsDb.asStateFlow()

    private val _wakeError = MutableStateFlow<String?>(null)
    val wakeError: StateFlow<String?> = _wakeError.asStateFlow()

    private val _isPausedForSpeech = MutableStateFlow(false)
    val isPausedForSpeech: StateFlow<Boolean> = _isPausedForSpeech.asStateFlow()

    private val _wakeEvents = MutableSharedFlow<WakeCommandEvent>(extraBufferCapacity = 8)
    val wakeEvents: SharedFlow<WakeCommandEvent> = _wakeEvents.asSharedFlow()

    internal fun updateServiceRunning(running: Boolean) {
        _isServiceRunning.value = running
    }

    internal fun updateListening(listening: Boolean) {
        _isListening.value = listening
    }

    internal fun updateTranscript(transcript: String) {
        _lastTranscript.value = transcript
    }

    internal fun updateRmsDb(rms: Float) {
        _rmsDb.value = rms
    }

    internal fun updateWakeError(message: String?) {
        _wakeError.value = message
    }

    fun setPausedForSpeech(paused: Boolean) {
        _isPausedForSpeech.value = paused
    }

    fun emitWakeEvent(event: WakeCommandEvent) {
        _wakeEvents.tryEmit(event)
    }
}

class MyraWakeService : Service() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var speechRecognizer: SpeechRecognizer? = null
    private var shouldKeepListening = false
    private var awaitingFollowUpCommand = false
    private var activeLanguageTag = "en-IN"
    private var pauseObserverJob: Job? = null
    private var lastWakeTimestampMillis = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()
        observeSpeechPauseState()
    }

    private fun observeSpeechPauseState() {
        pauseObserverJob?.cancel()
        pauseObserverJob = serviceScope.launch {
            MyraWakeBus.isPausedForSpeech.collect { paused ->
                if (!shouldKeepListening) return@collect
                if (paused) {
                    pauseRecognizerTemporarily()
                } else {
                    scheduleRestart(350L)
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopWakeListening()
            stopSelf()
            return START_NOT_STICKY
        }

        intent?.getStringExtra(EXTRA_LANGUAGE_TAG)?.takeIf { it.isNotBlank() }?.let {
            activeLanguageTag = it
        }

        val hasAudioPermission = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasAudioPermission) {
            Log.w(TAG, "RECORD_AUDIO permission missing; stopping MyraWakeService")
            MyraWakeBus.updateWakeError("Microphone permission is required for Say \"Myra\".")
            stopSelf()
            return START_NOT_STICKY
        }

        MyraWakeBus.updateWakeError(null)
        startForeground(NOTIFICATION_ID, buildOngoingNotification())
        MyraWakeBus.updateServiceRunning(true)
        shouldKeepListening = true
        mainHandler.post { startRecognitionCycle() }
        return START_STICKY
    }

    private fun pauseRecognizerTemporarily() {
        mainHandler.removeCallbacksAndMessages(null)
        try {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        } catch (_: Exception) {
        }
        speechRecognizer = null
        MyraWakeBus.updateListening(false)
        MyraWakeBus.updateRmsDb(0f)
    }

    private fun startRecognitionCycle() {
        if (!shouldKeepListening) return
        if (MyraWakeBus.isPausedForSpeech.value) return

        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            Log.w(TAG, "SpeechRecognizer unavailable on this device")
            MyraWakeBus.updateListening(false)
            MyraWakeBus.updateWakeError("Speech recognition service unavailable on this device.")
            return
        }

        try {
            speechRecognizer?.destroy()
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
                setRecognitionListener(createListener())
            }
            val recognizerIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                )
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, activeLanguageTag)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1200L)
                putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, packageName)
            }
            MyraWakeBus.updateWakeError(null)
            MyraWakeBus.updateListening(true)
            speechRecognizer?.startListening(recognizerIntent)
        } catch (e: Exception) {
            Log.e(TAG, "Failed starting wake recognition cycle", e)
            scheduleRestart(1500L)
        }
    }

    private fun createListener(): RecognitionListener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            MyraWakeBus.updateListening(true)
        }

        override fun onBeginningOfSpeech() {}

        override fun onRmsChanged(rmsdB: Float) {
            MyraWakeBus.updateRmsDb(rmsdB)
        }

        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}

        override fun onError(error: Int) {
            MyraWakeBus.updateListening(false)
            MyraWakeBus.updateRmsDb(0f)
            if (MyraWakeBus.isPausedForSpeech.value) return

            val delay = when (error) {
                SpeechRecognizer.ERROR_NO_MATCH,
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> 350L
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> 1100L
                SpeechRecognizer.ERROR_AUDIO -> 1500L
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                    MyraWakeBus.updateWakeError("Microphone permission denied.")
                    shouldKeepListening = false
                    stopSelf()
                    return
                }
                SpeechRecognizer.ERROR_CLIENT -> 600L
                else -> 900L
            }
            scheduleRestart(delay)
        }

        override fun onResults(results: Bundle?) {
            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
            val primary = matches.firstOrNull().orEmpty().trim()
            if (primary.isNotEmpty()) {
                MyraWakeBus.updateTranscript(primary)
            }
            if (matches.isNotEmpty()) {
                handleRecognizedHypotheses(matches)
            }
            scheduleRestart(350L)
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val matches = partialResults
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                .orEmpty()
            val partial = matches.firstOrNull().orEmpty().trim()
            if (partial.isNotBlank()) {
                MyraWakeBus.updateTranscript(partial)
            }
        }

        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    private fun handleRecognizedHypotheses(hypotheses: List<String>) {
        if (awaitingFollowUpCommand) {
            val command = hypotheses.firstOrNull { it.isNotBlank() }?.trim().orEmpty()
            if (command.isNotEmpty()) {
                awaitingFollowUpCommand = false
                triggerMyraWake(command)
                return
            }
        }

        val wakeMatch = WakeWordMatcher.matchWakePhrase(hypotheses) ?: return
        val now = System.currentTimeMillis()
        if (now - lastWakeTimestampMillis < 1200L) return
        lastWakeTimestampMillis = now

        vibrateGentle()
        if (wakeMatch.trailingCommand.isNotEmpty()) {
            awaitingFollowUpCommand = false
            triggerMyraWake(wakeMatch.trailingCommand)
        } else {
            awaitingFollowUpCommand = true
            triggerMyraWake("")
        }
    }

    private fun triggerMyraWake(commandText: String) {
        MyraWakeBus.emitWakeEvent(
            WakeCommandEvent(
                commandText = commandText,
                fromLockScreenOrBackground = true
            )
        )
        postWakeNotification(commandText)
    }

    private fun postWakeNotification(commandText: String) {
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_WAKE_TRIGGERED, true)
            putExtra(EXTRA_WAKE_COMMAND, commandText)
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            202,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val body = if (commandText.isBlank()) {
            "Haan bolchi jaan, ki bolbe?"
        } else {
            commandText
        }

        val notification = NotificationCompat.Builder(this, WAKE_ALERT_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Myra is listening")
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .setFullScreenIntent(pendingIntent, true)
            .build()

        val nm = getSystemService(NotificationManager::class.java)
        nm.notify(WAKE_ALERT_NOTIFICATION_ID, notification)

        try {
            startActivity(launchIntent)
        } catch (e: Exception) {
            Log.w(TAG, "Background activity launch deferred to full-screen notification", e)
        }
    }

    private fun scheduleRestart(delayMillis: Long) {
        if (!shouldKeepListening) return
        if (MyraWakeBus.isPausedForSpeech.value) return
        mainHandler.removeCallbacksAndMessages(null)
        mainHandler.postDelayed({ startRecognitionCycle() }, delayMillis)
    }

    private fun stopWakeListening() {
        shouldKeepListening = false
        awaitingFollowUpCommand = false
        mainHandler.removeCallbacksAndMessages(null)
        try {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        } catch (_: Exception) {
        }
        speechRecognizer = null
        MyraWakeBus.updateListening(false)
        MyraWakeBus.updateRmsDb(0f)
        MyraWakeBus.updateServiceRunning(false)
    }

    override fun onDestroy() {
        stopWakeListening()
        pauseObserverJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun vibrateGentle() {
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = getSystemService(VibratorManager::class.java)
                vm.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(60L, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(60L)
            }
        } catch (_: Exception) {
        }
    }

    private fun buildOngoingNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            100,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this,
            101,
            Intent(this, MyraWakeService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, ONGOING_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Myra is with you")
            .setContentText("Say \"Myra\" anytime, even from lock screen")
            .setOngoing(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openIntent)
            .addAction(0, "Pause", stopIntent)
            .build()
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            val ongoing = NotificationChannel(
                ONGOING_CHANNEL_ID,
                getString(R.string.wake_service_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.wake_service_channel_desc)
            }
            val alerts = NotificationChannel(
                WAKE_ALERT_CHANNEL_ID,
                getString(R.string.wake_alert_channel_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = getString(R.string.wake_alert_channel_desc)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            nm.createNotificationChannel(ongoing)
            nm.createNotificationChannel(alerts)
        }
    }

    companion object {
        private const val TAG = "MyraWakeService"
        private const val ONGOING_CHANNEL_ID = "myra_wake_ongoing"
        private const val WAKE_ALERT_CHANNEL_ID = "myra_wake_alerts"
        private const val NOTIFICATION_ID = 4101
        private const val WAKE_ALERT_NOTIFICATION_ID = 4102
        const val ACTION_STOP = "com.example.voice.ACTION_STOP_WAKE"
        const val EXTRA_WAKE_TRIGGERED = "extra_wake_triggered"
        const val EXTRA_WAKE_COMMAND = "extra_wake_command"
        const val EXTRA_LANGUAGE_TAG = "extra_language_tag"

        fun start(context: Context, languageTag: String = "en-IN") {
            val intent = Intent(context, MyraWakeService::class.java).apply {
                putExtra(EXTRA_LANGUAGE_TAG, languageTag)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, MyraWakeService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }
}
