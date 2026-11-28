package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.emotion.EmotionalStateSnapshot
import com.example.emotion.UserSentiment
import com.example.model.ChatMessage
import com.example.model.LanguagePreference
import com.example.model.MyraEmotion
import com.example.model.UiState
import com.example.model.UserProfile
import com.example.ui.components.ChatMessageBubble
import com.example.ui.components.EmotionAndBondChip
import com.example.ui.components.MyraAuraOrb
import com.example.ui.components.VoiceWaveformIndicator
import com.example.ui.components.emotionAccentColor
import com.example.ui.theme.CoralBlush
import com.example.ui.theme.MintCare
import com.example.ui.theme.RoseGoldPrimary
import com.example.ui.theme.TwilightDeep
import com.example.ui.theme.TwilightVoid
import com.example.ui.theme.VelvetOutline
import com.example.ui.theme.VelvetSurface
import com.example.ui.theme.VelvetSurfaceHigh
import java.io.File

@Composable
fun CompanionScreen(
    profileState: UiState<UserProfile>,
    emotionalSnapshot: EmotionalStateSnapshot,
    messagesState: UiState<List<ChatMessage>>,
    isThinking: Boolean,
    isSpeaking: Boolean,
    isWakeRunning: Boolean,
    isWakeListening: Boolean,
    activeVoiceLabel: String,
    statusBanner: String?,
    onSendMessage: (String, Bitmap?) -> Unit,
    onSpeakMessage: (ChatMessage) -> Unit,
    onStopSpeaking: () -> Unit,
    onLanguageSelected: (LanguagePreference) -> Unit,
    onToggleWakeService: (Boolean) -> Unit,
    onDismissBanner: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val profile = (profileState as? UiState.Success)?.data ?: UserProfile()
    val emotion = emotionalSnapshot.currentMood
    val languagePref = LanguagePreference.fromRaw(profile.preferredLanguage)
    val accent = emotionAccentColor(emotion)

    var inputText by remember { mutableStateOf("") }
    var attachedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    val listState = rememberLazyListState()
    val messages = (messagesState as? UiState.Success)?.data.orEmpty()

    LaunchedEffect(messages.size, isThinking) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream)
                }
            }.getOrNull()?.let { bmp ->
                attachedBitmap = scaleDownBitmap(bmp, 1024)
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { saved ->
        val uri = pendingCameraUri
        if (saved && uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream)
                }
            }.getOrNull()?.let { bmp ->
                attachedBitmap = scaleDownBitmap(bmp, 1024)
            }
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val file = File(File(context.cacheDir, "camera").apply { mkdirs() }, "myra_snap_${System.currentTimeMillis()}.jpg")
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            pendingCameraUri = uri
            cameraLauncher.launch(uri)
        }
    }

    val voicePromptLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val spoken = result.data
            ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            ?.firstOrNull()
            ?.trim()
        if (!spoken.isNullOrEmpty()) {
            onSendMessage(spoken, attachedBitmap)
            attachedBitmap = null
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
                putExtra(RecognizerIntent.EXTRA_PROMPT, "Myra is listening...")
            }
            runCatching { voicePromptLauncher.launch(intent) }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(TwilightVoid, TwilightDeep, TwilightVoid)
                )
            )
            .imePadding()
    ) {
        // Companion Header Card
        Surface(
            color = VelvetSurface.copy(alpha = 0.88f),
            tonalElevation = 6.dp,
            shape = RoundedCornerShape(bottomStart = 26.dp, bottomEnd = 26.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    MyraAuraOrb(
                        emotion = emotion,
                        isSpeaking = isSpeaking,
                        isThinking = isThinking,
                        isWakeListening = isWakeListening,
                        size = 66.dp
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "Myra",
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            if (isSpeaking) {
                                VoiceWaveformIndicator(isActive = true, color = accent)
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        EmotionAndBondChip(
                            emotion = emotion,
                            affectionScore = emotionalSnapshot.affectionScore
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        val moodCaption = if (emotionalSnapshot.lastUserSentiment != UserSentiment.NEUTRAL) {
                            "${emotionalSnapshot.lastTriggerReason} • $activeVoiceLabel"
                        } else if (isWakeRunning) {
                            "Say \"Myra\" active • $activeVoiceLabel"
                        } else {
                            activeVoiceLabel
                        }
                        Text(
                            text = moodCaption,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isWakeRunning) MintCare else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }

                    if (isSpeaking) {
                        IconButton(
                            onClick = onStopSpeaking,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("stop_speaking_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Stop,
                                contentDescription = "Stop speaking",
                                tint = CoralBlush
                            )
                        }
                    } else {
                        val wakeTogglePermLauncher = rememberLauncherForActivityResult(
                            contract = ActivityResultContracts.RequestMultiplePermissions()
                        ) { perms ->
                            if (perms[Manifest.permission.RECORD_AUDIO] == true) {
                                onToggleWakeService(true)
                            }
                        }
                        IconButton(
                            onClick = {
                                if (isWakeRunning) {
                                    onToggleWakeService(false)
                                } else {
                                    val hasMic = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.RECORD_AUDIO
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (hasMic) {
                                        onToggleWakeService(true)
                                    } else {
                                        val req = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                                            arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS)
                                        } else {
                                            arrayOf(Manifest.permission.RECORD_AUDIO)
                                        }
                                        wakeTogglePermLauncher.launch(req)
                                    }
                                }
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("header_wake_toggle_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GraphicEq,
                                contentDescription = if (isWakeRunning) "Pause Say Myra wake mode" else "Enable Say Myra wake mode",
                                tint = if (isWakeRunning) MintCare else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Language quick switcher
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                ) {
                    LanguagePreference.entries.forEach { option ->
                        val selected = languagePref == option
                        FilterChip(
                            selected = selected,
                            onClick = { onLanguageSelected(option) },
                            label = {
                                Text(
                                    text = when (option) {
                                        LanguagePreference.BANGLISH -> "Banglish"
                                        LanguagePreference.HINGLISH -> "Hinglish"
                                        LanguagePreference.ENGLISH -> "English"
                                        LanguagePreference.AUTO -> "Auto"
                                    },
                                    style = MaterialTheme.typography.labelMedium
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = RoseGoldPrimary.copy(alpha = 0.22f),
                                selectedLabelColor = RoseGoldPrimary
                            ),
                            modifier = Modifier.testTag("lang_chip_${option.name.lowercase()}")
                        )
                    }
                }
            }
        }

        AnimatedVisibility(visible = !statusBanner.isNullOrBlank()) {
            Surface(
                color = VelvetSurfaceHigh,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .clickable { onDismissBanner() }
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = statusBanner.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = RoseGoldPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Dismiss notice",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // Conversation Stream
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            when (messagesState) {
                is UiState.Loading -> {
                    CircularProgressIndicator(
                        color = RoseGoldPrimary,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
                is UiState.Error -> {
                    Text(
                        text = messagesState.message,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(24.dp)
                    )
                }
                is UiState.Success -> {
                    if (messages.isEmpty()) {
                        EmptyCompanionWelcome(
                            userName = profile.displayName,
                            onPromptClick = { prompt ->
                                onSendMessage(prompt, null)
                            },
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(20.dp)
                                .widthIn(max = 520.dp)
                        )
                    } else {
                        LazyColumn(
                            state = listState,
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(messages, key = { it.id.ifBlank { "${it.sender}_${it.text.hashCode()}" } }) { msg ->
                                ChatMessageBubble(
                                    message = msg,
                                    onSpeakClick = { onSpeakMessage(msg) }
                                )
                            }
                            if (isThinking) {
                                item(key = "myra_thinking") {
                                    Surface(
                                        color = VelvetSurface,
                                        shape = RoundedCornerShape(18.dp),
                                        modifier = Modifier.padding(top = 4.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                        ) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(16.dp),
                                                strokeWidth = 2.dp,
                                                color = accent
                                            )
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Text(
                                                text = "Myra bhabche...",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = accent
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Attached photo preview
        AnimatedVisibility(visible = attachedBitmap != null) {
            attachedBitmap?.let { bmp ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(VelvetSurfaceHigh)
                        .padding(8.dp)
                ) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Attached photo for Myra",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(10.dp))
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Photo ready for Myra to see",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { attachedBitmap = null }) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Remove attached photo",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Input Composer
        Surface(
            color = VelvetSurface,
            tonalElevation = 8.dp,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 10.dp)
            ) {
                IconButton(
                    onClick = {
                        val granted = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.CAMERA
                        ) == PackageManager.PERMISSION_GRANTED
                        if (granted) {
                            val file = File(File(context.cacheDir, "camera").apply { mkdirs() }, "myra_snap_${System.currentTimeMillis()}.jpg")
                            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                            pendingCameraUri = uri
                            cameraLauncher.launch(uri)
                        } else {
                            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                        }
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("camera_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CameraAlt,
                        contentDescription = "Take photo for Myra",
                        tint = RoseGoldPrimary
                    )
                }

                IconButton(
                    onClick = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("gallery_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PhotoLibrary,
                        contentDescription = "Pick photo for Myra",
                        tint = MaterialTheme.colorScheme.secondary
                    )
                }

                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = {
                        Text(
                            text = "Bolo jaan... (Banglish / Hinglish / Eng)",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    },
                    maxLines = 3,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (inputText.isNotBlank() || attachedBitmap != null) {
                                onSendMessage(inputText, attachedBitmap)
                                inputText = ""
                                attachedBitmap = null
                            }
                        }
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = RoseGoldPrimary,
                        unfocusedBorderColor = VelvetOutline,
                        focusedContainerColor = TwilightDeep,
                        unfocusedContainerColor = TwilightDeep
                    ),
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("chat_input_field")
                )

                Spacer(modifier = Modifier.width(6.dp))

                if (inputText.isBlank() && attachedBitmap == null) {
                    Surface(
                        color = CoralBlush,
                        shape = CircleShape,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable {
                                val granted = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                if (granted) {
                                    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                        putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
                                        putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to Myra...")
                                    }
                                    runCatching { voicePromptLauncher.launch(intent) }
                                } else {
                                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            }
                            .testTag("mic_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Mic,
                                contentDescription = "Speak to Myra",
                                tint = Color.White
                            )
                        }
                    }
                } else {
                    Surface(
                        color = RoseGoldPrimary,
                        shape = CircleShape,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable(enabled = !isThinking) {
                                onSendMessage(inputText, attachedBitmap)
                                inputText = ""
                                attachedBitmap = null
                            }
                            .testTag("send_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = "Send message to Myra",
                                tint = Color(0xFF3E1019)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyCompanionWelcome(
    userName: String,
    onPromptClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val suggestions = listOf(
        "Myra, kemon acho ajke?",
        "Aaj amar mon ta ektu kharap, kotha bolbe?",
        "WhatsApp khulo toh ar amar calendar check koro",
        "Mera aaj ka mood thoda off hai yaar"
    )
    Surface(
        color = VelvetSurface.copy(alpha = 0.85f),
        shape = RoundedCornerShape(26.dp),
        modifier = modifier.border(1.dp, VelvetOutline, RoundedCornerShape(26.dp))
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Hey $userName, ami ekhanei 💕",
                style = MaterialTheme.typography.titleLarge,
                color = RoseGoldPrimary
            )
            Text(
                text = "Talk to me in Banglish, Hinglish, or English — or tell me to open WhatsApp, check your Calendar, find contacts, toggle flashlight, or open any app.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            suggestions.forEachIndexed { idx, prompt ->
                Surface(
                    color = VelvetSurfaceHigh,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onPromptClick(prompt) }
                        .testTag("starter_prompt_$idx")
                ) {
                    Text(
                        text = "\"$prompt\"",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp)
                    )
                }
            }
        }
    }
}

private fun scaleDownBitmap(bitmap: Bitmap, maxDimension: Int): Bitmap {
    val w = bitmap.width
    val h = bitmap.height
    if (w <= maxDimension && h <= maxDimension) return bitmap
    val ratio = maxDimension.toFloat() / maxOf(w, h).toFloat()
    return Bitmap.createScaledBitmap(bitmap, (w * ratio).toInt(), (h * ratio).toInt(), true)
}
