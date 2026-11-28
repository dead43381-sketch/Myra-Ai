package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.GeminiModelOption
import com.example.model.LanguagePreference
import com.example.model.UiState
import com.example.model.UserProfile
import com.example.ui.theme.CoralBlush
import com.example.ui.theme.MintCare
import com.example.ui.theme.RoseGoldPrimary
import com.example.ui.theme.SoftLavender
import com.example.ui.theme.TwilightDeep
import com.example.ui.theme.TwilightVoid
import com.example.ui.theme.VelvetOutline
import com.example.ui.theme.VelvetSurface
import com.example.ui.theme.VelvetSurfaceHigh

@Composable
fun StudioSettingsScreen(
    profileState: UiState<UserProfile>,
    activeVoiceLabel: String,
    autoSpeakReplies: Boolean,
    lockScreenWakeUi: Boolean,
    onUpdateDisplayName: (String) -> Unit,
    onSelectModel: (GeminiModelOption) -> Unit,
    onSelectLanguage: (LanguagePreference) -> Unit,
    onUpdateVoiceSettings: (Boolean, String) -> Unit,
    onSetAutoSpeak: (Boolean) -> Unit,
    onSetLockScreenWakeUi: (Boolean) -> Unit,
    onClearChat: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val profile = (profileState as? UiState.Success)?.data ?: UserProfile()
    val currentModel = GeminiModelOption.fromModelId(profile.activeModel)
    val currentLang = LanguagePreference.fromRaw(profile.preferredLanguage)

    var nameInput by remember(profile.displayName) { mutableStateOf(profile.displayName) }
    var voiceIdInput by remember(profile.voiceId) { mutableStateOf(profile.voiceId) }

    LaunchedEffect(profile.displayName) {
        nameInput = profile.displayName
    }
    LaunchedEffect(profile.voiceId) {
        voiceIdInput = profile.voiceId
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(TwilightVoid, TwilightDeep, TwilightVoid)))
    ) {
        item {
            Text(
                text = "AI & Voice Studio",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = "Models, ElevenLabs voice, languages & companion preferences",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // How Myra Calls You
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = VelvetSurface),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Person, contentDescription = null, tint = RoseGoldPrimary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Your Nickname for Myra", style = MaterialTheme.typography.titleMedium)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = nameInput,
                            onValueChange = { nameInput = it },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = RoseGoldPrimary,
                                unfocusedBorderColor = VelvetOutline
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = { onUpdateDisplayName(nameInput) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = RoseGoldPrimary,
                                contentColor = Color(0xFF3E1019)
                            ),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text("Save")
                        }
                    }
                }
            }
        }

        // Google AI / Gemini Model Selector
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = VelvetSurface),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = SoftLavender)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Google AI Brain (Firebase AI Logic)", style = MaterialTheme.typography.titleMedium)
                    }
                    GeminiModelOption.entries.forEach { option ->
                        val selected = currentModel == option
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (selected) VelvetSurfaceHigh else Color.Transparent)
                                .clickable { onSelectModel(option) }
                                .padding(horizontal = 8.dp, vertical = 8.dp)
                        ) {
                            RadioButton(
                                selected = selected,
                                onClick = { onSelectModel(option) },
                                colors = RadioButtonDefaults.colors(selectedColor = RoseGoldPrimary)
                            )
                            Column {
                                Text(option.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                                Text(option.subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }

        // ElevenLabs & Voice Settings
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = VelvetSurface),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = MintCare)
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text("Voice & ElevenLabs Synthesis", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Active: $activeVoiceLabel",
                                style = MaterialTheme.typography.labelMedium,
                                color = MintCare
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("ElevenLabs HD Voice", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                text = "Uses ELEVENLABS_API_KEY from AI Studio Secrets with automatic Device TTS fallback",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = profile.elevenLabsEnabled,
                            onCheckedChange = { enabled ->
                                onUpdateVoiceSettings(enabled, voiceIdInput)
                            },
                            colors = SwitchDefaults.colors(checkedThumbColor = TwilightVoid, checkedTrackColor = RoseGoldPrimary)
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = voiceIdInput,
                            onValueChange = { voiceIdInput = it },
                            label = { Text("Myra Voice ID") },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = RoseGoldPrimary,
                                unfocusedBorderColor = VelvetOutline
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = { onUpdateVoiceSettings(profile.elevenLabsEnabled, voiceIdInput) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = VelvetSurfaceHigh,
                                contentColor = RoseGoldPrimary
                            ),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text("Apply")
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Auto-speak Myra replies", style = MaterialTheme.typography.bodyLarge)
                        Switch(
                            checked = autoSpeakReplies,
                            onCheckedChange = onSetAutoSpeak
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Wake screen on lock screen", style = MaterialTheme.typography.bodyLarge)
                        Switch(
                            checked = lockScreenWakeUi,
                            onCheckedChange = onSetLockScreenWakeUi
                        )
                    }
                }
            }
        }

        // Language Settings
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = VelvetSurface),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Language, contentDescription = null, tint = RoseGoldPrimary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Primary Language", style = MaterialTheme.typography.titleMedium)
                    }
                    LanguagePreference.entries.forEach { lang ->
                        val selected = currentLang == lang
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (selected) VelvetSurfaceHigh else Color.Transparent)
                                .clickable { onSelectLanguage(lang) }
                                .padding(horizontal = 8.dp, vertical = 8.dp)
                        ) {
                            RadioButton(
                                selected = selected,
                                onClick = { onSelectLanguage(lang) },
                                colors = RadioButtonDefaults.colors(selectedColor = RoseGoldPrimary)
                            )
                            Column {
                                Text(lang.displayName, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                                Text(lang.subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }

        // Conversation Reset & Account Sign Out
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = onClearChat,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("clear_chat_button")
                ) {
                    Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Clear Chat History")
                }

                Button(
                    onClick = onSignOut,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CoralBlush.copy(alpha = 0.2f),
                        contentColor = CoralBlush
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .border(1.dp, CoralBlush.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                        .testTag("sign_out_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Sign Out", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
