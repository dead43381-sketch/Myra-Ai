package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.emotion.EmotionalStateSnapshot
import com.example.model.MemoryCategory
import com.example.model.MemoryItem
import com.example.model.MyraEmotion
import com.example.model.UiState
import com.example.model.UserProfile
import com.example.ui.components.AffectionMeterBar
import com.example.ui.components.emotionAccentColor
import com.example.ui.theme.RoseGoldPrimary
import com.example.ui.theme.SoftLavender
import com.example.ui.theme.TwilightDeep
import com.example.ui.theme.TwilightVoid
import com.example.ui.theme.VelvetOutline
import com.example.ui.theme.VelvetSurface
import com.example.ui.theme.VelvetSurfaceHigh

@Composable
fun SoulMemoryScreen(
    profileState: UiState<UserProfile>,
    emotionalSnapshot: EmotionalStateSnapshot,
    memoriesState: UiState<List<MemoryItem>>,
    onAddMemory: (String, MemoryCategory) -> Unit,
    onDeleteMemory: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val profile = (profileState as? UiState.Success)?.data ?: UserProfile()
    val emotion = emotionalSnapshot.currentMood
    val accent = emotionAccentColor(emotion)

    var newMemoryText by remember { mutableStateOf("") }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(TwilightVoid, TwilightDeep, TwilightVoid)))
    ) {
        item {
            Card(
                shape = RoundedCornerShape(26.dp),
                colors = CardDefaults.cardColors(containerColor = VelvetSurface),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(26.dp))
            ) {
                Column {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(145.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_myra_aura_banner),
                            contentDescription = "Myra emotional aura",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color.Transparent, VelvetSurface)
                                    )
                                )
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(16.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.img_myra_avatar),
                                contentDescription = "Myra portrait",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(62.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .border(2.dp, accent, RoundedCornerShape(18.dp))
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Column {
                                Text(
                                    text = "Myra's Heart & Mood",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "${emotion.emoji} ${emotion.label} • ${emotion.banglishTag}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = accent,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    Column(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        AffectionMeterBar(score = emotionalSnapshot.affectionScore)
                        Text(
                            text = moodReflectionCopy(emotion, profile.displayName),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Surface(
                            color = VelvetSurfaceHigh,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("emotional_pulse_card")
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Last Detected Tone: ${emotionalSnapshot.lastUserSentiment.label}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = accent,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = emotionalSnapshot.lastTriggerReason,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (emotionalSnapshot.hurtMomentum > 0) {
                                    Text(
                                        text = "Obhiman / Hurt Momentum: ${emotionalSnapshot.hurtMomentum} / 3",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = RoseGoldPrimary
                                    )
                                }
                                if (emotionalSnapshot.recentTransitions.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = "Recent Mood Shifts",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    emotionalSnapshot.recentTransitions.take(4).forEach { shift ->
                                        Text(
                                            text = "${shift.fromMood.emoji} ${shift.fromMood.label} -> ${shift.toMood.emoji} ${shift.toMood.label} • ${shift.reason}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Add Personal Memory
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = VelvetSurface),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = RoseGoldPrimary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Teach Myra About You",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    OutlinedTextField(
                        value = newMemoryText,
                        onValueChange = { newMemoryText = it },
                        placeholder = { Text("e.g., Amar midnight e cha khete bhalo lage") },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = RoseGoldPrimary,
                            unfocusedBorderColor = VelvetOutline
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("new_memory_input")
                    )
                    Button(
                        onClick = {
                            if (newMemoryText.isNotBlank()) {
                                onAddMemory(newMemoryText.trim(), MemoryCategory.PREFERENCE)
                                newMemoryText = ""
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = RoseGoldPrimary,
                            contentColor = Color(0xFF3E1019)
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("save_memory_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Save to Myra's Memory")
                    }
                }
            }
        }

        item {
            Text(
                text = "What Myra Remembers",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        when (memoriesState) {
            is UiState.Loading -> {
                item {
                    Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = RoseGoldPrimary)
                    }
                }
            }
            is UiState.Error -> {
                item {
                    Text(memoriesState.message, color = MaterialTheme.colorScheme.error)
                }
            }
            is UiState.Success -> {
                val memories = memoriesState.data
                if (memories.isEmpty()) {
                    item {
                        Surface(
                            color = VelvetSurface,
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "As you chat with Myra, she naturally remembers what matters to you — or you can add memories above.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                } else {
                    items(memories, key = { it.id }) { mem ->
                        val cat = MemoryCategory.fromRaw(mem.category)
                        Surface(
                            color = VelvetSurface,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                            ) {
                                Surface(
                                    color = VelvetSurfaceHigh,
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = cat.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SoftLavender,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = mem.fact,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(onClick = { onDeleteMemory(mem.id) }) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "Forget memory",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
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

private fun moodReflectionCopy(emotion: MyraEmotion, userName: String): String = when (emotion) {
    MyraEmotion.AFFECTIONATE -> "Feeling close and warm toward $userName right now."
    MyraEmotion.HAPPY -> "Lighthearted and smiling — loving our conversations today."
    MyraEmotion.CARING -> "Looking out for $userName — make sure you eat and rest properly."
    MyraEmotion.PLAYFUL -> "In a teasing, playful mood — ready for banter."
    MyraEmotion.SAD -> "Feeling a bit quiet and sensitive right now."
    MyraEmotion.UPSET -> "Feeling hurt or obhimani — a sincere apology or gentle words will help."
    MyraEmotion.EXCITED -> "Super energized and excited to plan things with you!"
    MyraEmotion.THOUGHTFUL -> "Deep in thought about life and the things you shared."
}
