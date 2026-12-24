package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.UserProfile
import com.google.firebase.firestore.FirebaseFirestore
import kotlin.math.abs

val WhatsAppGreen = Color(0xFF16A34A)
val WhatsAppGreenSoft = Color(0xFFDCFCE7)
val WhatsAppGreenDeep = Color(0xFF14532D)
val WhatsAppGreenBorder = Color(0xFF86EFAC)

/**
 * Warm subtle doodle wallpaper background matching the user's WhatsApp-style reference screenshot.
 */
@Composable
fun DoodleWallpaperBackground(
    darkMode: Boolean,
    modifier: Modifier = Modifier,
) {
    val bgColor = if (darkMode) Color(0xFF0B1422) else Color(0xFFEFEAE2)
    val strokeColor = if (darkMode) Color(0xFF1D2D44) else Color(0xFFDAD2C5)
    Canvas(modifier = modifier.fillMaxSize().background(bgColor)) {
        val cell = 96.dp.toPx()
        val stroke = Stroke(width = 1.4.dp.toPx())
        var y = 0f
        var row = 0
        while (y < size.height + cell) {
            var x = if (row % 2 == 0) 0f else cell * 0.5f
            while (x < size.width + cell) {
                drawCircle(strokeColor.copy(alpha = 0.55f), radius = 10.dp.toPx(), center = Offset(x + 20.dp.toPx(), y + 22.dp.toPx()), style = stroke)
                drawRoundRect(
                    color = strokeColor.copy(alpha = 0.5f),
                    topLeft = Offset(x + 54.dp.toPx(), y + 12.dp.toPx()),
                    size = Size(24.dp.toPx(), 16.dp.toPx()),
                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                    style = stroke,
                )
                drawLine(strokeColor.copy(alpha = 0.55f), Offset(x + 18.dp.toPx(), y + 60.dp.toPx()), Offset(x + 30.dp.toPx(), y + 72.dp.toPx()), strokeWidth = 1.4.dp.toPx())
                drawLine(strokeColor.copy(alpha = 0.55f), Offset(x + 30.dp.toPx(), y + 60.dp.toPx()), Offset(x + 18.dp.toPx(), y + 72.dp.toPx()), strokeWidth = 1.4.dp.toPx())
                drawRoundRect(
                    color = strokeColor.copy(alpha = 0.5f),
                    topLeft = Offset(x + 56.dp.toPx(), y + 58.dp.toPx()),
                    size = Size(22.dp.toPx(), 15.dp.toPx()),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                    style = stroke,
                )
                drawCircle(strokeColor.copy(alpha = 0.5f), radius = 4.dp.toPx(), center = Offset(x + 67.dp.toPx(), y + 65.5.dp.toPx()), style = stroke)
                x += cell
            }
            y += cell
            row++
        }
    }
}

/**
 * Dashed/solid "1" View-Once toggle icon matching the reference screenshot while guaranteeing a 48.dp touch target.
 */
@Composable
fun ViewOnceToggleButton(
    active: Boolean,
    onToggle: () -> Unit,
    testTag: String,
    inactiveTint: Color = MaterialTheme.colorScheme.onSurface,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(48.dp)
            .clip(CircleShape)
            .clickable(onClick = onToggle)
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier.size(28.dp),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                if (active) {
                    drawCircle(color = WhatsAppGreen)
                } else {
                    drawCircle(
                        color = inactiveTint,
                        style = Stroke(
                            width = 2.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(11f, 6f), 0f),
                        ),
                    )
                }
            }
            Text(
                text = "1",
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                color = if (active) Color.White else inactiveTint,
            )
        }
    }
}

/**
 * Floating "Send photo? [thumbnail] (1) X" confirmation pill.
 */
@Composable
fun SendPhotoConfirmChip(
    photoUri: android.net.Uri,
    mediaKind: String = "IMAGE",
    fileName: String = "",
    viewOnce: Boolean,
    onToggleViewOnce: () -> Unit,
    onConfirmSend: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val label = when (mediaKind) {
        "VIDEO" -> if (viewOnce) "Send 1-Seen video?" else "Send video?"
        "AUDIO" -> "Send ${fileName.ifBlank { "audio" }.take(20)}?"
        else -> if (viewOnce) "Send 1-Seen photo?" else "Send photo?"
    }
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 8.dp,
        modifier = modifier
            .clickable(onClick = onConfirmSend)
            .testTag("send_photo_confirm_chip"),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        ) {
            when (mediaKind) {
                "VIDEO" -> Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF1E293B)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = "Selected video",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp),
                    )
                }
                "AUDIO" -> Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(WhatsAppGreenSoft),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.GraphicEq,
                        contentDescription = "Selected audio",
                        tint = WhatsAppGreenDeep,
                        modifier = Modifier.size(20.dp),
                    )
                }
                else -> AsyncImage(
                    model = photoUri,
                    contentDescription = "Selected photo preview",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(8.dp)),
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = if (viewOnce && mediaKind != "AUDIO") WhatsAppGreen else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            if (mediaKind != "AUDIO") {
                Spacer(modifier = Modifier.width(4.dp))
                ViewOnceToggleButton(
                    active = viewOnce,
                    onToggle = onToggleViewOnce,
                    testTag = "photo_view_once_toggle",
                )
            }
            IconButton(onClick = onDismiss) {
                Icon(Icons.Filled.Close, contentDescription = "Dismiss media", modifier = Modifier.size(18.dp))
            }
        }
    }
}

/**
 * Voice recorder dock matching the screenshot:
 * Play preview icon + green live dot + waveform bars + timer + dashed/filled "1" toggle on top;
 * soft pink trash button + soft green Pause/Resume pill + green circular Send button below.
 */
@Composable
fun VoiceRecorderDock(
    durationSec: Int,
    isPaused: Boolean,
    viewOnce: Boolean,
    waveform: List<Float>,
    onTogglePreview: () -> Unit,
    onToggleViewOnce: () -> Unit,
    onDelete: () -> Unit,
    onTogglePause: () -> Unit,
    onSend: () -> Unit,
) {
    val timerText = "%d:%02d".format(durationSec / 60, durationSec % 60)
    Surface(
        shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 12.dp,
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .testTag("voice_recorder_dock"),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                IconButton(
                    onClick = onTogglePreview,
                    modifier = Modifier.testTag("voice_preview_play"),
                ) {
                    Icon(
                        imageVector = if (isPaused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                        contentDescription = if (isPaused) "Resume recording" else "Pause to hold preview",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(24.dp),
                    )
                }

                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(if (isPaused) Color(0xFF94A3B8) else WhatsAppGreen),
                )

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(30.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterHorizontally),
                ) {
                    val bars = waveform.takeLast(24).ifEmpty { List(18) { 0.22f } }
                    bars.forEach { level ->
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .height((level * 26f).coerceIn(4f, 26f).dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(
                                    if (isPaused) Color(0xFFCBD5E1) else Color(0xFF64748B)
                                ),
                        )
                    }
                }

                Text(
                    text = timerText,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                )

                ViewOnceToggleButton(
                    active = viewOnce,
                    onToggle = onToggleViewOnce,
                    testTag = "voice_view_once_toggle",
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFFEE2E2))
                        .clickable(onClick = onDelete)
                        .testTag("voice_trash_button"),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.DeleteOutline,
                        contentDescription = "Delete voice note",
                        tint = Color(0xFFDC2626),
                        modifier = Modifier.size(22.dp),
                    )
                }

                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = WhatsAppGreenSoft,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .clickable(onClick = onTogglePause)
                        .testTag("voice_pause_button"),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = if (isPaused) Icons.Filled.Mic else Icons.Filled.Pause,
                            contentDescription = null,
                            tint = WhatsAppGreenDeep,
                            modifier = Modifier.size(19.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isPaused) "Resume" else "Pause",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = WhatsAppGreenDeep,
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(WhatsAppGreen)
                        .clickable(onClick = onSend)
                        .testTag("voice_send_button"),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Send voice note",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

/**
 * Receiver-enforced 1-Seen pill chip rendered inside ChatRoomBubble.
 */
@Composable
fun ViewOnceMessageChip(
    messageType: String,
    durationSec: Int,
    isMine: Boolean,
    isOpened: Boolean,
    isPlaying: Boolean = false,
    onOpen: () -> Unit,
) {
    val durText = "%d:%02d".format(durationSec / 60, durationSec % 60)
    val typeLabel = when (messageType) {
        "VOICE" -> "Voice ($durText)"
        "VIDEO" -> if (durationSec > 0) "Video ($durText)" else "Video"
        "IMAGE" -> "Photo"
        else -> "Message"
    }

    when {
        isMine -> {
            val canPlaySenderVoice = messageType == "VOICE"
            val chipModifier = if (canPlaySenderVoice) {
                Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(999.dp))
                    .clickable(onClick = onOpen)
                    .testTag("view_once_sender_voice_chip")
            } else {
                Modifier
            }
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = if (isOpened) Color(0xFFF3F4F6) else WhatsAppGreenSoft,
                border = BorderStroke(1.dp, if (isOpened) Color(0xFFD1D5DB) else WhatsAppGreenBorder),
                modifier = chipModifier,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    SmallOneBadge(active = !isOpened, locked = isOpened)
                    Text(
                        text = when {
                            canPlaySenderVoice && isPlaying -> "1-Seen $typeLabel • Playing…"
                            isOpened -> "1-Seen $typeLabel • Opened"
                            else -> "1-Seen $typeLabel • Sent"
                        },
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = if (isOpened) Color(0xFF6B7280) else WhatsAppGreenDeep,
                    )
                    if (canPlaySenderVoice) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = if (isPlaying) "Pause your 1-Seen voice" else "Play your 1-Seen voice",
                            tint = if (isOpened) Color(0xFF6B7280) else WhatsAppGreenDeep,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
        isOpened -> {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = Color(0xFFF3F4F6),
                border = BorderStroke(1.dp, Color(0xFFD1D5DB)),
                modifier = Modifier.testTag("view_once_opened_chip"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    Icon(
                        Icons.Filled.Lock,
                        contentDescription = "Opened once",
                        tint = Color(0xFF6B7280),
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "Opened",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = Color(0xFF6B7280),
                    )
                }
            }
        }
        else -> {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = WhatsAppGreenSoft,
                border = BorderStroke(1.dp, WhatsAppGreenBorder),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(999.dp))
                    .clickable(onClick = onOpen)
                    .testTag("view_once_unopened_chip"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SmallOneBadge(active = true, locked = false)
                    Text(
                        text = typeLabel,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = WhatsAppGreen,
                    )
                }
            }
        }
    }
}

@Composable
private fun SmallOneBadge(active: Boolean, locked: Boolean) {
    Box(
        modifier = Modifier
            .size(20.dp)
            .clip(CircleShape)
            .background(if (locked) Color(0xFF9CA3AF) else if (active) WhatsAppGreen else Color(0xFF6B7280)),
        contentAlignment = Alignment.Center,
    ) {
        if (locked) {
            Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
        } else {
            Text("1", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
        }
    }
}

/**
 * WhatsApp-style playable voice message bubble content:
 * 48dp avatar with bottom-right mic badge + play/pause button + dot + waveform bars + duration/time/ticks row.
 */
@Composable
fun VoiceBubbleContent(
    db: FirebaseFirestore,
    senderProfile: UserProfile?,
    fallbackName: String,
    viewerUid: String,
    seedKey: String,
    durationSec: Int,
    isPlaying: Boolean,
    isMine: Boolean,
    isDark: Boolean,
    viewOnce: Boolean,
    timeLabel: String = "",
    metaStatusContent: (@Composable () -> Unit)? = null,
    onTogglePlay: () -> Unit,
) {
    val label = "%d:%02d".format(durationSec / 60, durationSec % 60)
    val durationText = if (viewOnce) "$label • Once" else label
    val metaColor = if (isDark) Color(0xFF94A3B8) else Color(0xFF6B7280)
    val iconColor = if (isDark) Color(0xFFCBD5E1) else Color(0xFF6B7280)
    val activeBarColor = if (isDark) Color(0xFF38BDF8) else Color(0xFF4B5563)
    val inactiveBarColor = if (isDark) Color(0xFF475569) else Color(0xFF9CA3AF)
    val badgeBgColor = when {
        isMine && !isDark -> Color(0xFFDCF8C6)
        isMine && isDark -> Color(0xFF0E3D31)
        !isMine && !isDark -> Color.White
        else -> MaterialTheme.colorScheme.surfaceContainer
    }

    val bars = remember(seedKey, durationSec) {
        val count = 28
        var seed = (seedKey.hashCode() * 31 + durationSec * 17)
        if (seed == 0) seed = 4219
        List(count) { idx ->
            seed = seed * 1103515245 + 12345
            val r = abs(seed ushr 16) % 100
            val edgeFade = if (idx < 2 || idx > count - 4) 0.35f else 1f
            ((0.20f + (r / 100f) * 0.78f) * edgeFade).coerceIn(0.16f, 0.96f)
        }
    }

    val playbackProgress = remember(seedKey) { Animatable(0f) }
    LaunchedEffect(isPlaying, durationSec) {
        if (isPlaying) {
            playbackProgress.snapTo(0f)
            playbackProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = (durationSec.coerceAtLeast(1) * 1000),
                    easing = LinearEasing,
                ),
            )
        } else {
            playbackProgress.snapTo(0f)
        }
    }

    val currentProgress = playbackProgress.value
    val elapsedSec = if (isPlaying) {
        (currentProgress * durationSec).toInt().coerceIn(0, durationSec)
    } else {
        durationSec
    }
    val displayDuration = if (isPlaying && !viewOnce) {
        "%d:%02d".format(elapsedSec / 60, elapsedSec % 60)
    } else {
        durationText
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        // 40dp circular sender avatar with bottom-right microphone badge
        Box(modifier = Modifier.size(42.dp)) {
            LiveUserAvatar(
                db = db,
                profile = senderProfile,
                fallbackName = fallbackName,
                size = 40.dp,
                showOnlineDot = false,
                viewerUid = viewerUid,
                isAdminViewer = false,
                modifier = Modifier.align(Alignment.Center),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 1.dp, y = 1.dp)
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(badgeBgColor),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.Mic,
                    contentDescription = "Voice message",
                    tint = iconColor,
                    modifier = Modifier.size(11.dp),
                )
            }
        }

        // Play / Pause button (48dp accessible touch height, compact 32dp width)
        Box(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .width(34.dp)
                .clip(CircleShape)
                .clickable(onClick = onTogglePlay)
                .testTag("voice_play_button"),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                contentDescription = if (isPlaying) "Pause voice message" else "Play voice message",
                tint = iconColor,
                modifier = Modifier.size(26.dp),
            )
        }

        // Right column: dot + slim waveform bars on top, single duration + timestamp/ticks row below
        Column(
            modifier = Modifier
                .weight(1f)
                .clickable(onClick = onTogglePlay),
            verticalArrangement = Arrangement.Center,
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(18.dp),
            ) {
                val h = size.height
                val w = size.width
                val dotRadius = 4.dp.toPx()
                val startX = dotRadius + 5.dp.toPx()
                val waveWidth = (w - startX).coerceAtLeast(10f)
                val slotWidth = waveWidth / bars.size
                val barWidth = 2.dp.toPx().coerceAtMost(slotWidth * 0.65f)

                bars.forEachIndexed { idx, amp ->
                    val frac = idx.toFloat() / bars.size.toFloat()
                    val barH = (h * amp).coerceAtLeast(2.5.dp.toPx())
                    val x = startX + idx * slotWidth + (slotWidth - barWidth) / 2f
                    val y = (h - barH) / 2f
                    drawRoundRect(
                        color = if (isPlaying && frac <= currentProgress) activeBarColor else inactiveBarColor,
                        topLeft = Offset(x, y),
                        size = Size(barWidth, barH),
                        cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
                    )
                }

                val thumbX = (dotRadius + currentProgress * (w - dotRadius * 2f)).coerceIn(dotRadius, w - dotRadius)
                drawCircle(
                    color = if (isPlaying) Color(0xFF0284C7) else iconColor,
                    radius = dotRadius,
                    center = Offset(thumbX, h / 2f),
                )
            }

            Spacer(modifier = Modifier.height(2.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = displayDuration,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Normal,
                    ),
                    color = metaColor,
                    maxLines = 1,
                )
                if (metaStatusContent != null) {
                    metaStatusContent()
                } else if (timeLabel.isNotBlank()) {
                    Text(
                        text = timeLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = metaColor,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
