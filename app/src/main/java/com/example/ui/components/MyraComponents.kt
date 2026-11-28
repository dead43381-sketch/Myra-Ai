package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.ChatMessage
import com.example.model.MessageSender
import com.example.model.MyraEmotion
import com.example.model.MyraLanguage
import com.example.ui.theme.CoralBlush
import com.example.ui.theme.MintCare
import com.example.ui.theme.RoseGoldPrimary
import com.example.ui.theme.SadSlateBlue
import com.example.ui.theme.SoftLavender
import com.example.ui.theme.UpsetCrimson
import com.example.ui.theme.VelvetSurface
import com.example.ui.theme.VelvetSurfaceHigh
import com.example.ui.theme.WarmAmber
import com.google.firebase.Timestamp
import java.text.SimpleDateFormat
import java.util.Locale

fun emotionAccentColor(emotion: MyraEmotion): Color = when (emotion) {
    MyraEmotion.AFFECTIONATE -> CoralBlush
    MyraEmotion.HAPPY -> WarmAmber
    MyraEmotion.CARING -> MintCare
    MyraEmotion.PLAYFUL -> RoseGoldPrimary
    MyraEmotion.SAD -> SadSlateBlue
    MyraEmotion.UPSET -> UpsetCrimson
    MyraEmotion.EXCITED -> WarmAmber
    MyraEmotion.THOUGHTFUL -> SoftLavender
}

@Composable
fun MyraAuraOrb(
    emotion: MyraEmotion,
    isSpeaking: Boolean,
    isThinking: Boolean,
    isWakeListening: Boolean,
    size: Dp = 74.dp,
    modifier: Modifier = Modifier
) {
    val targetColor = emotionAccentColor(emotion)
    val glowColor by animateColorAsState(targetValue = targetColor, label = "auraColor")

    val infiniteTransition = rememberInfiniteTransition(label = "myraPulse")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.88f,
        targetValue = if (isSpeaking || isThinking) 1.15f else 1.03f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (isSpeaking) 480 else if (isThinking) 650 else 1600,
                easing = FastOutSlowInEasing
            ),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseScale"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.size(size)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val radius = (this.size.minDimension / 2f) * pulse
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        glowColor.copy(alpha = if (isSpeaking || isThinking) 0.55f else 0.30f),
                        glowColor.copy(alpha = 0.08f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = radius
                ),
                radius = radius,
                center = center
            )
            if (isWakeListening) {
                drawCircle(
                    color = MintCare.copy(alpha = 0.45f),
                    radius = (this.size.minDimension / 2f) * 0.92f,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx())
                )
            }
        }

        Image(
            painter = painterResource(id = R.drawable.img_myra_avatar),
            contentDescription = "Myra avatar showing ${emotion.label} mood",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(size * 0.78f)
                .clip(CircleShape)
                .border(2.dp, glowColor, CircleShape)
        )
    }
}

@Composable
fun VoiceWaveformIndicator(
    isActive: Boolean,
    color: Color,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "wave")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 6.283f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wavePhase"
    )

    Canvas(
        modifier = modifier
            .height(22.dp)
            .width(56.dp)
    ) {
        val barCount = 7
        val spacing = size.width / (barCount + 1)
        for (i in 0 until barCount) {
            val x = spacing * (i + 1)
            val norm = if (isActive) {
                0.28f + 0.65f * kotlin.math.abs(kotlin.math.sin(phase + i * 0.75f)).toFloat()
            } else {
                0.22f
            }
            val barH = size.height * norm
            val topY = (size.height - barH) / 2f
            drawLine(
                color = color,
                start = Offset(x, topY),
                end = Offset(x, topY + barH),
                strokeWidth = 3.dp.toPx(),
                cap = StrokeCap.Round
            )
        }
    }
}

@Composable
fun EmotionAndBondChip(
    emotion: MyraEmotion,
    affectionScore: Int,
    modifier: Modifier = Modifier
) {
    val accent = emotionAccentColor(emotion)
    Surface(
        color = accent.copy(alpha = 0.14f),
        shape = RoundedCornerShape(50),
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        ) {
            Text(
                text = "${emotion.emoji} ${emotion.banglishTag}",
                style = MaterialTheme.typography.labelMedium,
                color = accent,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = Icons.Rounded.Favorite,
                contentDescription = "Bond level",
                tint = CoralBlush,
                modifier = Modifier.size(13.dp)
            )
            Spacer(modifier = Modifier.width(3.dp))
            Text(
                text = "$affectionScore%",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
fun ChatMessageBubble(
    message: ChatMessage,
    onSpeakClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isUser = MessageSender.fromRaw(message.sender) == MessageSender.USER
    val emotion = MyraEmotion.fromRaw(message.emotion)
    val language = MyraLanguage.fromRaw(message.language)
    val accent = emotionAccentColor(emotion)
    val timestamp = message.updatedAt ?: message.createdAt ?: Timestamp.now()
    val timeText = SimpleDateFormat("h:mm a", Locale.getDefault()).format(timestamp.toDate())

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        Column(
            horizontalAlignment = if (isUser) Alignment.End else Alignment.Start,
            modifier = Modifier.widthIn(max = 310.dp)
        ) {
            if (!isUser) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(start = 6.dp, bottom = 4.dp)
                ) {
                    Text(
                        text = "Myra • ${emotion.emoji} ${emotion.label}",
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Surface(
                        color = VelvetSurfaceHigh,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = language.displayName,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            Surface(
                color = if (isUser) MaterialTheme.colorScheme.primaryContainer else VelvetSurface,
                shape = RoundedCornerShape(
                    topStart = 20.dp,
                    topEnd = 20.dp,
                    bottomStart = if (isUser) 20.dp else 6.dp,
                    bottomEnd = if (isUser) 6.dp else 20.dp
                ),
                tonalElevation = if (isUser) 2.dp else 4.dp,
                modifier = Modifier
                    .border(
                        width = 1.dp,
                        color = if (isUser) {
                            RoseGoldPrimary.copy(alpha = 0.25f)
                        } else {
                            accent.copy(alpha = 0.28f)
                        },
                        shape = RoundedCornerShape(
                            topStart = 20.dp,
                            topEnd = 20.dp,
                            bottomStart = if (isUser) 20.dp else 6.dp,
                            bottomEnd = if (isUser) 6.dp else 20.dp
                        )
                    )
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Text(
                        text = message.text,
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (isUser) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        }
                    )

                    if (!message.actionSummary.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Surface(
                            color = accent.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Bolt,
                                    contentDescription = "Phone action executed",
                                    tint = accent,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = message.actionSummary,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.End,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp)
                    ) {
                        Text(
                            text = timeText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                        )
                        if (!isUser) {
                            Spacer(modifier = Modifier.width(4.dp))
                            IconButton(
                                onClick = onSpeakClick,
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                                    contentDescription = "Play Myra voice reply",
                                    tint = accent,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AffectionMeterBar(
    score: Int,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "Emotional Bond",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "$score / 100",
                style = MaterialTheme.typography.labelMedium,
                color = RoseGoldPrimary,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        LinearProgressIndicator(
            progress = { (score.coerceIn(0, 100)) / 100f },
            color = CoralBlush,
            trackColor = VelvetSurfaceHigh,
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(50))
        )
    }
}
