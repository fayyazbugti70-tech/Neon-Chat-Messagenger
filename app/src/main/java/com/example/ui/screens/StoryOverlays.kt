package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.graphics.drawable.ColorDrawable
import android.media.AudioAttributes
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.net.Uri
import android.view.Surface
import android.view.TextureView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.RadioButtonChecked
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import coil.compose.AsyncImage
import com.example.data.MediaCache
import com.example.data.StoryItem
import com.example.data.StoryViewer
import com.example.data.UserProfile
import com.example.ui.NeonChatViewModel
import com.example.ui.components.LiveUserAvatar
import com.example.ui.components.VersionedRemoteImage
import com.example.ui.theme.StoryGradients
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream

private val StorySendGreen = Color(0xFF22C55E)
private val StoryChipDarkBg = Color(0xFF14261D)
private val StoryChipDarkBorder = Color(0xFF1F4D36)
private val StoryCloseFriendsPurple = Color(0xFFA855F7)
private val StoryInputBg = Color(0xFF181C24)
private val StoryInputBorder = Color(0xFF2B3140)
private val StorySheetBg = Color(0xFF121620)
private val StoryRowDivider = Color(0xFF1E2536)

/**
 * Fullscreen Story Editor modeled after the user's dark WhatsApp-style screenshot:
 * - Uncropped photo/video stage (Fit by default) with smooth Rotate 90° and Crop/Fit toggle
 * - No AI editing buttons, zero billing, pure Spark-plan Firestore upload
 * - Rounded "Add a caption..." input pill + green circular Send button + Contacts / Close friends chips
 */
@Composable
fun StoryEditorDialog(
    mediaUri: Uri,
    isVideo: Boolean,
    isUploading: Boolean,
    uploadLabel: String?,
    onDismiss: () -> Unit,
    onPickAnother: () -> Unit,
    onPublish: (caption: String, rotationDeg: Int, cropContain: Boolean, audience: String, onError: (String) -> Unit) -> Unit,
) {
    BackHandler(enabled = !isUploading, onBack = onDismiss)

    var caption by remember { mutableStateOf("") }
    var rotationDeg by remember { mutableIntStateOf(0) }
    var cropContain by remember { mutableStateOf(true) }
    var audience by remember { mutableStateOf("CONTACTS") }
    var inlineError by remember { mutableStateOf<String?>(null) }
    val animatedRotation by animateFloatAsState(
        targetValue = rotationDeg.toFloat(),
        animationSpec = tween(durationMillis = 250),
        label = "story_editor_rotation",
    )

    Dialog(
        onDismissRequest = { if (!isUploading) onDismiss() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .systemBarsPadding()
                .imePadding(),
        ) {
            ForceOpaqueBlackDialogWindow()

            // Centered full uncropped media preview stage
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .padding(top = 68.dp, bottom = 132.dp, start = 8.dp, end = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (isVideo) {
                    NeonTextureVideoPlayer(
                        videoUri = mediaUri,
                        cropContain = cropContain,
                        isLooping = true,
                        isPaused = isUploading,
                        isMuted = false,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(14.dp))
                            .graphicsLayer { rotationZ = animatedRotation },
                    )
                } else {
                    AsyncImage(
                        model = mediaUri,
                        contentDescription = "Story preview",
                        contentScale = if (cropContain) ContentScale.Fit else ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black)
                            .clip(RoundedCornerShape(14.dp))
                            .graphicsLayer { rotationZ = animatedRotation },
                    )
                }
            }

            // Top bar: Close on left, Fit/Crop toggle & Rotate on right
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent)))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                EditorCircleButton(
                    onClick = { if (!isUploading) onDismiss() },
                    testTag = "story_editor_close",
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "Close editor", tint = Color.White, modifier = Modifier.size(22.dp))
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    EditorCircleButton(
                        onClick = { cropContain = !cropContain },
                        active = !cropContain,
                        testTag = "story_editor_crop_toggle",
                    ) {
                        Icon(
                            Icons.Filled.Crop,
                            contentDescription = if (cropContain) "Switch to fill crop" else "Switch to full uncropped fit",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    EditorCircleButton(
                        onClick = { rotationDeg = (rotationDeg + 90) % 360 },
                        testTag = "story_editor_rotate",
                    ) {
                        Icon(Icons.Filled.RotateRight, contentDescription = "Rotate 90 degrees", tint = Color.White, modifier = Modifier.size(22.dp))
                    }
                }
            }

            // Bottom composer bar matching Screenshot 1
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f), Color.Black)
                        )
                    )
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (isUploading && !uploadLabel.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xCC0C4A6E),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = uploadLabel,
                                color = Color.White,
                                fontSize = 12.sp,
                            )
                        }
                    }
                } else if (!inlineError.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xCC1E293B),
                        border = BorderStroke(1.dp, Color(0xFF475569)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = inlineError.orEmpty(),
                            color = Color.White,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                }

                // Rounded dark caption input pill
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = StoryInputBg,
                    border = BorderStroke(1.dp, StoryInputBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = { if (!isUploading) onPickAnother() },
                            modifier = Modifier.testTag("story_editor_pick_more"),
                        ) {
                            Icon(
                                Icons.Outlined.AddPhotoAlternate,
                                contentDescription = "Pick another photo or video",
                                tint = Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (caption.isEmpty()) {
                                Text(
                                    text = "Add a caption...",
                                    color = Color(0xFF94A3B8),
                                    fontSize = 15.sp,
                                )
                            }
                            BasicTextField(
                                value = caption,
                                onValueChange = { caption = it.take(280) },
                                singleLine = true,
                                enabled = !isUploading,
                                textStyle = MaterialTheme.typography.bodyLarge.copy(
                                    color = Color.White,
                                    fontSize = 15.sp,
                                ),
                                cursorBrush = SolidColor(StorySendGreen),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp)
                                    .testTag("story_editor_caption_input"),
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = Color.White.copy(alpha = 0.1f),
                            modifier = Modifier.padding(end = 6.dp),
                        ) {
                            Text(
                                text = if (cropContain) "Fit" else "Fill",
                                color = Color.White.copy(alpha = 0.85f),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }
                }

                // Audience chips + circular green Send button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f),
                    ) {
                        val isContacts = audience == "CONTACTS"
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (isContacts) StoryChipDarkBg else Color(0xFF151921),
                            border = BorderStroke(1.dp, if (isContacts) StoryChipDarkBorder else Color(0xFF2A303D)),
                            modifier = Modifier
                                .clickable { audience = "CONTACTS" }
                                .testTag("story_audience_contacts"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    Icons.Outlined.RadioButtonChecked,
                                    contentDescription = null,
                                    tint = if (isContacts) Color(0xFFDCFCE7) else Color(0xFF94A3B8),
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = "Status (Contacts)",
                                    color = if (isContacts) Color(0xFFDCFCE7) else Color(0xFFCBD5E1),
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        val isClose = audience == "CLOSE_FRIENDS"
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (isClose) Color(0xFF2A193C) else Color(0xFF151921),
                            border = BorderStroke(1.dp, if (isClose) StoryCloseFriendsPurple else Color(0xFF2A303D)),
                            modifier = Modifier
                                .clickable { audience = if (isClose) "CONTACTS" else "CLOSE_FRIENDS" }
                                .testTag("story_audience_close_friends"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(
                                    Icons.Filled.Favorite,
                                    contentDescription = null,
                                    tint = StoryCloseFriendsPurple,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = if (isClose) "Close ✓" else "Close friends",
                                    color = if (isClose) Color(0xFFF3E8FF) else Color(0xFFCBD5E1),
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    Spacer(Modifier.width(10.dp))

                    Surface(
                        shape = CircleShape,
                        color = StorySendGreen,
                        modifier = Modifier
                            .size(50.dp)
                            .clickable(enabled = !isUploading) {
                                inlineError = null
                                onPublish(caption, rotationDeg, cropContain, audience) { errMsg ->
                                    inlineError = errMsg
                                }
                            }
                            .testTag("story_editor_send"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (isUploading) {
                                CircularProgressIndicator(
                                    color = Color.Black,
                                    strokeWidth = 2.4.dp,
                                    modifier = Modifier.size(22.dp),
                                )
                            } else {
                                Icon(
                                    Icons.AutoMirrored.Filled.Send,
                                    contentDescription = uploadLabel ?: "Share story",
                                    tint = Color.Black,
                                    modifier = Modifier.size(22.dp),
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
private fun EditorCircleButton(
    onClick: () -> Unit,
    active: Boolean = false,
    testTag: String,
    content: @Composable () -> Unit,
) {
    Surface(
        shape = CircleShape,
        color = if (active) Color(0xFF2563EB) else Color.White.copy(alpha = 0.14f),
        modifier = Modifier
            .size(44.dp)
            .clickable(onClick = onClick)
            .testTag(testTag),
    ) {
        Box(contentAlignment = Alignment.Center) {
            content()
        }
    }
}

/**
 * Fullscreen Story Viewer modeled after Screenshots 2 & 3:
 * - Segmented progress bars (auto-advances 6s for photos/text or video length capped at 60s)
 * - Tap left 35% = previous story, tap right 35% = next story, hold = pause
 * - Exact saved rotationDeg & cropContain (uncropped by default)
 * - Owner footer (Screenshot 2): "👁 N views" pill opening real-time "Story Views & Reactions" sheet
 * - Guest footer (Screenshot 3): Reply... pill + emoji stickers + Follow toggle + Heart like toggle
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoryViewerDialog(
    queue: List<StoryItem>,
    initialIndex: Int,
    viewModel: NeonChatViewModel,
    liveProfiles: Map<String, UserProfile>,
    viewers: List<StoryViewer>,
    onDismiss: () -> Unit,
) {
    if (queue.isEmpty()) {
        onDismiss()
        return
    }

    var currentIndex by remember(queue.map { it.id }) {
        mutableIntStateOf(initialIndex.coerceIn(0, queue.lastIndex))
    }
    val story = queue.getOrElse(currentIndex) { queue.first() }
    val isOwner = story.authorId == viewModel.currentUserId
    val canDelete = isOwner || viewModel.isAdmin

    BackHandler(onBack = onDismiss)
    DisposableEffect(story.id) {
        // Record real seen receipt only for other users' stories; always subscribe to live viewers list
        viewModel.setActiveStory(story.id, markSeen = !isOwner)
        onDispose { viewModel.setActiveStory(null, markSeen = false) }
    }

    val author = liveProfiles[story.authorId]
    val myInteraction = remember(viewers, viewModel.currentUserId) {
        viewers.firstOrNull { it.viewerUid == viewModel.currentUserId }
    }
    val grad = StoryGradients.getOrElse(story.gradientIndex.toInt()) { StoryGradients.first() }

    var isPaused by remember { mutableStateOf(false) }
    var isMuted by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var showViewsSheet by remember { mutableStateOf(false) }
    var replyText by remember(story.id) { mutableStateOf("") }
    var burstEmoji by remember { mutableStateOf<String?>(null) }
    var durationMs by remember(story.id) { mutableIntStateOf(6000) }
    var videoError by remember(story.id) { mutableStateOf(false) }
    var videoPrepared by remember(story.id) { mutableStateOf(false) }
    var videoRetryAttempt by remember(story.id) { mutableIntStateOf(0) }
    var playerSession by remember(story.id) { mutableIntStateOf(0) }

    // Video playback file cache for Spark-plan Base64 videos (retries once on corrupt cache)
    val context = LocalContext.current
    var localVideoFile by remember(story.id) { mutableStateOf<File?>(null) }
    var videoLoadFailed by remember(story.id) { mutableStateOf(false) }
    val storyUpdatedMillis = story.createdAt?.toDate()?.time ?: 0L
    LaunchedEffect(story.id, story.storyType, story.mediaDocPath, videoRetryAttempt, playerSession) {
        if (story.storyType == "VIDEO" && story.imageUrl.isBlank() && story.mediaDocPath.isNotBlank()) {
            val needFetch = videoRetryAttempt > 0 || localVideoFile == null || localVideoFile?.exists() != true
            if (needFetch) {
                videoLoadFailed = false
                var loaded: File? = null
                val delays = longArrayOf(0L, 1_500L)
                for ((idx, waitMs) in delays.withIndex()) {
                    if (waitMs > 0L) delay(waitMs)
                    loaded = MediaCache.loadVideoFile(
                        context = context,
                        db = viewModel.repository.db,
                        docPath = story.mediaDocPath,
                        mediaVersion = story.mediaVersion,
                        updatedAtMillis = storyUpdatedMillis,
                        forceRefresh = videoRetryAttempt > 0 || idx > 0,
                    )
                    if (loaded != null) break
                }
                localVideoFile = loaded
                if (loaded == null) {
                    videoLoadFailed = true
                    videoError = true
                }
            }
        }
    }

    // Progress bar animation honoring pause/resume, bottom sheet, and video buffering
    val progress = remember(story.id, playerSession) { Animatable(0f) }
    val isVideoWaiting = story.storyType == "VIDEO" && (!videoPrepared || videoError)
    val effectivePaused = isPaused || showViewsSheet || showMenu || replyText.isNotEmpty()
    LaunchedEffect(story.id, playerSession, effectivePaused, durationMs, isVideoWaiting) {
        if (!effectivePaused && !isVideoWaiting) {
            val remainingMs = ((1f - progress.value) * durationMs).toInt().coerceAtLeast(100)
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = remainingMs, easing = LinearEasing),
            )
            // For video stories let MediaPlayer.onCompleted drive advance/dismiss to avoid cutting playback early
            if (story.storyType != "VIDEO") {
                if (currentIndex + 1 < queue.size) {
                    currentIndex += 1
                } else {
                    onDismiss()
                }
            }
        }
    }

    // Clear burst emoji briefly after showing
    LaunchedEffect(burstEmoji) {
        if (burstEmoji != null) {
            delay(900)
            burstEmoji = null
        }
    }

    val authorTitle = when {
        isOwner -> "My status"
        author != null && author.displayName.isNotBlank() -> author.displayName
        author != null && author.username.isNotBlank() -> "@${author.username}"
        else -> "NeonChat User"
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    if (story.storyType == "TEXT") {
                        Brush.verticalGradient(listOf(grad.first, grad.second))
                    } else {
                        Brush.verticalGradient(listOf(Color.Black, Color.Black))
                    }
                )
                .systemBarsPadding()
                .imePadding(),
        ) {
            ForceOpaqueBlackDialogWindow()

            // Media Stage (tap left/right to navigate, press-and-hold center to pause)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(if (story.storyType == "TEXT") Color.Transparent else Color.Black)
                    .pointerInput(story.id, queue.size) {
                        detectTapGestures(
                            onPress = {
                                isPaused = true
                                tryAwaitRelease()
                                isPaused = false
                            },
                            onTap = { offset ->
                                val widthPx = size.width.toFloat().coerceAtLeast(1f)
                                when {
                                    offset.x < widthPx * 0.35f -> {
                                        if (currentIndex > 0) currentIndex -= 1
                                    }
                                    offset.x > widthPx * 0.65f -> {
                                        if (currentIndex + 1 < queue.size) currentIndex += 1 else onDismiss()
                                    }
                                }
                            },
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                when (story.storyType) {
                    "IMAGE" -> {
                        VersionedRemoteImage(
                            db = viewModel.repository.db,
                            imageUrl = story.imageUrl,
                            mediaDocPath = story.mediaDocPath,
                            mediaVersion = story.mediaVersion,
                            updatedAtMillis = story.createdAt?.toDate()?.time ?: 0L,
                            contentDescription = "Story image",
                            contentScale = if (story.cropContain) ContentScale.Fit else ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black)
                                .graphicsLayer { rotationZ = story.rotationDeg.toFloat() },
                        )
                    }
                    "VIDEO" -> {
                        val videoSourceUri: Uri? = when {
                            story.imageUrl.isNotBlank() -> Uri.parse(story.imageUrl)
                            localVideoFile != null && localVideoFile?.exists() == true -> Uri.fromFile(localVideoFile)
                            else -> null
                        }
                        if (videoError || videoLoadFailed) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.padding(24.dp),
                            ) {
                                Text(
                                    text = "Unable to play this video story.",
                                    color = Color.White,
                                    style = MaterialTheme.typography.bodyMedium,
                                    textAlign = TextAlign.Center,
                                )
                                Button(
                                    onClick = {
                                        if (story.imageUrl.isBlank() && story.mediaDocPath.isNotBlank()) {
                                            MediaCache.deleteVideoCache(
                                                context = context,
                                                docPath = story.mediaDocPath,
                                                mediaVersion = story.mediaVersion,
                                                updatedAtMillis = storyUpdatedMillis,
                                            )
                                        }
                                        localVideoFile = null
                                        videoLoadFailed = false
                                        videoError = false
                                        videoPrepared = false
                                        videoRetryAttempt += 1
                                        playerSession += 1
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color.White.copy(alpha = 0.18f),
                                        contentColor = Color.White,
                                    ),
                                    shape = RoundedCornerShape(999.dp),
                                    modifier = Modifier.testTag("story_video_retry_button"),
                                ) {
                                    Icon(Icons.Filled.Replay, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Retry")
                                }
                            }
                        } else if (videoSourceUri != null) {
                            key(story.id, videoSourceUri.toString(), playerSession) {
                                NeonTextureVideoPlayer(
                                    videoUri = videoSourceUri,
                                    cropContain = story.cropContain,
                                    isLooping = false,
                                    isPaused = effectivePaused,
                                    isMuted = isMuted,
                                    onPrepared = {
                                        videoError = false
                                        videoPrepared = true
                                    },
                                    onDurationReady = { realMs ->
                                        durationMs = realMs.coerceIn(2000, 60000)
                                    },
                                    onError = {
                                        if (videoRetryAttempt == 0 && story.imageUrl.isBlank() && story.mediaDocPath.isNotBlank()) {
                                            // Delete potentially corrupted cached file and retry once from Firestore
                                            MediaCache.deleteVideoCache(
                                                context = context,
                                                docPath = story.mediaDocPath,
                                                mediaVersion = story.mediaVersion,
                                                updatedAtMillis = storyUpdatedMillis,
                                            )
                                            localVideoFile = null
                                            videoPrepared = false
                                            videoRetryAttempt = 1
                                            playerSession += 1
                                        } else {
                                            videoPrepared = false
                                            videoError = true
                                        }
                                    },
                                    onCompleted = {
                                        if (currentIndex + 1 < queue.size) currentIndex += 1 else onDismiss()
                                    },
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .graphicsLayer { rotationZ = story.rotationDeg.toFloat() },
                                )
                            }
                        } else {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                CircularProgressIndicator(color = Color.White)
                                Text(
                                    text = "Loading video…",
                                    color = Color.White.copy(alpha = 0.85f),
                                    fontSize = 13.sp,
                                )
                            }
                        }
                    }
                    else -> {
                        Text(
                            text = story.text,
                            color = Color.White,
                            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.SemiBold),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 32.dp),
                        )
                    }
                }

                // Caption overlay badge for photo/video stories
                if (story.storyType != "TEXT" && story.text.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color.Black.copy(alpha = 0.68f),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 20.dp, vertical = 92.dp),
                    ) {
                        Text(
                            text = story.text,
                            color = Color.White,
                            fontSize = 14.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                }

                // Brief animated reaction burst feedback
                AnimatedVisibility(
                    visible = burstEmoji != null,
                    enter = fadeIn(tween(150)),
                    exit = fadeOut(tween(350)),
                    modifier = Modifier.align(Alignment.Center),
                ) {
                    Text(
                        text = burstEmoji.orEmpty(),
                        fontSize = 72.sp,
                    )
                }
            }

            // Top chrome: Segmented progress bars + Header (Screenshots 2 & 3)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent)))
                    .padding(top = 8.dp, bottom = 10.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    queue.forEachIndexed { idx, _ ->
                        val frac = when {
                            idx < currentIndex -> 1f
                            idx == currentIndex -> progress.value
                            else -> 0f
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(2.8.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(Color.White.copy(alpha = 0.28f)),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(frac)
                                    .background(Color.White),
                            )
                        }
                    }
                }

                Spacer(Modifier.height(6.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onDismiss, modifier = Modifier.testTag("story_viewer_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                    Box(modifier = Modifier.size(40.dp)) {
                        LiveUserAvatar(
                            db = viewModel.repository.db,
                            profile = author,
                            fallbackName = authorTitle,
                            size = 38.dp,
                            viewerUid = viewModel.currentUserId,
                            isAdminViewer = false,
                        )
                        if (isOwner) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black)
                                    .padding(1.5.dp)
                                    .clip(CircleShape)
                                    .background(StorySendGreen),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, tint = Color.Black, modifier = Modifier.size(11.dp))
                            }
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = authorTitle,
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val rel = formatRelativeTimestamp(story.createdAt).ifBlank { "Just now" }
                        val audSuffix = if (story.audience == "CLOSE_FRIENDS") " • Close friends" else ""
                        Text(
                            text = "$rel$audSuffix",
                            color = Color.White.copy(alpha = 0.78f),
                            fontSize = 12.sp,
                            maxLines = 1,
                        )
                    }
                    if (story.storyType == "VIDEO") {
                        IconButton(
                            onClick = {
                                videoError = false
                                videoLoadFailed = false
                                videoPrepared = false
                                playerSession += 1
                            },
                            modifier = Modifier.testTag("story_viewer_replay_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Replay,
                                contentDescription = "Replay story video",
                                tint = Color.White,
                            )
                        }
                        IconButton(
                            onClick = { isMuted = !isMuted },
                            modifier = Modifier.testTag("story_viewer_mute_toggle"),
                        ) {
                            Icon(
                                imageVector = if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = if (isMuted) "Unmute story video" else "Mute story video",
                                tint = Color.White,
                            )
                        }
                    }
                    Box {
                        IconButton(onClick = { showMenu = true }, modifier = Modifier.testTag("story_viewer_menu")) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "Story options", tint = Color.White)
                        }
                        DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                            if (isOwner) {
                                DropdownMenuItem(
                                    text = { Text("Views & reactions (${viewers.size})") },
                                    leadingIcon = { Icon(Icons.Filled.Visibility, contentDescription = null) },
                                    onClick = { showMenu = false; showViewsSheet = true },
                                )
                            }
                            if (canDelete) {
                                DropdownMenuItem(
                                    text = { Text("Delete story") },
                                    leadingIcon = { Icon(Icons.Filled.DeleteOutline, contentDescription = null) },
                                    onClick = {
                                        showMenu = false
                                        viewModel.deleteStory(story.id) {
                                            if (queue.size <= 1) onDismiss()
                                            else currentIndex = currentIndex.coerceAtMost(queue.lastIndex - 1)
                                        }
                                    },
                                )
                            } else {
                                DropdownMenuItem(
                                    text = { Text("Report story") },
                                    leadingIcon = { Icon(Icons.Filled.Flag, contentDescription = null) },
                                    onClick = {
                                        showMenu = false
                                        viewModel.submitReport(
                                            category = "REPORT",
                                            subject = "Reported story ${story.id.take(8)}",
                                            details = "Reported story by ${authorTitle}",
                                            targetUid = story.authorId,
                                        )
                                    },
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Close") },
                                onClick = { showMenu = false; onDismiss() },
                            )
                        }
                    }
                }
            }

            // Bottom Footer: Owner vs Guest (Screenshots 2 & 3)
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f), Color.Black.copy(alpha = 0.96f))
                        )
                    )
                    .padding(horizontal = 14.dp, vertical = 14.dp),
            ) {
                if (isOwner) {
                    // Screenshot 2 Owner Footer: "👁 N views" pill + compact reaction tally
                    val likeCount = viewers.count { it.liked }
                    val followCount = viewers.count { it.followed }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = StoryInputBg,
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                            modifier = Modifier
                                .clickable { showViewsSheet = true }
                                .testTag("story_views_pill"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Filled.Visibility, contentDescription = "Views", tint = Color.White, modifier = Modifier.size(18.dp))
                                Text(
                                    text = "${viewers.size} view${if (viewers.size == 1) "" else "s"}",
                                    color = Color.White,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (likeCount > 0) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = StoryInputBg,
                                    modifier = Modifier.clickable { showViewsSheet = true },
                                ) {
                                    Text(
                                        text = "♥ $likeCount",
                                        color = Color(0xFFF43F5E),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                    )
                                }
                            }
                            if (followCount > 0) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = StoryInputBg,
                                    modifier = Modifier.clickable { showViewsSheet = true },
                                ) {
                                    Text(
                                        text = "+$followCount",
                                        color = StorySendGreen,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                    )
                                }
                            }
                        }
                    }
                } else {
                    // Screenshot 3 Guest Footer: Reply... pill + emoji stickers + Follow chip + Heart Like button
                    val liked = myInteraction?.liked == true
                    val followed = myInteraction?.followed == true
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = StoryInputBg,
                            border = BorderStroke(1.dp, StoryInputBorder),
                            modifier = Modifier.weight(1f),
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                                    if (replyText.isEmpty()) {
                                        Text("Reply", color = Color(0xFF94A3B8), fontSize = 14.sp)
                                    }
                                    BasicTextField(
                                        value = replyText,
                                        onValueChange = { replyText = it.take(280) },
                                        singleLine = true,
                                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                                            color = Color.White,
                                            fontSize = 14.sp,
                                        ),
                                        cursorBrush = SolidColor(StorySendGreen),
                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                        keyboardActions = KeyboardActions(
                                            onSend = {
                                                if (replyText.isNotBlank()) {
                                                    viewModel.replyToStory(story, replyText) { replyText = "" }
                                                }
                                            }
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 8.dp)
                                            .testTag("story_reply_input"),
                                    )
                                }
                                if (replyText.isNotBlank()) {
                                    IconButton(
                                        onClick = { viewModel.replyToStory(story, replyText) { replyText = "" } },
                                        modifier = Modifier.testTag("story_reply_send"),
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send reply", tint = StorySendGreen, modifier = Modifier.size(18.dp))
                                    }
                                } else {
                                    listOf("😍", "😂").forEach { emoji ->
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(CircleShape)
                                                .clickable {
                                                    burstEmoji = emoji
                                                    viewModel.sendStorySticker(story.id, emoji)
                                                },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(emoji, fontSize = 18.sp)
                                        }
                                    }
                                }
                            }
                        }

                        // Follow toggle chip
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (followed) Color(0xFF14532D) else StoryInputBg,
                            border = BorderStroke(1.dp, if (followed) StorySendGreen else StoryInputBorder),
                            modifier = Modifier
                                .height(46.dp)
                                .clickable { viewModel.toggleStoryFollow(story.id, !followed) }
                                .testTag("story_follow_button"),
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 11.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = if (followed) "Following" else "Follow",
                                    color = if (followed) Color(0xFFDCFCE7) else Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }

                        // Heart / Like button
                        Surface(
                            shape = CircleShape,
                            color = StoryInputBg,
                            border = BorderStroke(1.dp, if (liked) Color(0xFFF43F5E) else StoryInputBorder),
                            modifier = Modifier
                                .size(46.dp)
                                .clickable {
                                    val next = !liked
                                    if (next) burstEmoji = "❤️"
                                    viewModel.toggleStoryLike(story.id, next)
                                }
                                .testTag("story_like_button"),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (liked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                    contentDescription = if (liked) "Unlike story" else "Like story",
                                    tint = if (liked) Color(0xFFF43F5E) else Color.White,
                                    modifier = Modifier.size(21.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Owner Views & Reactions Sheet matching HTML bottom sheet
    if (showViewsSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showViewsSheet = false },
            sheetState = sheetState,
            containerColor = StorySheetBg,
            contentColor = Color.White,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Story Views & Reactions (${viewers.size})",
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color(0xFF1F2937),
                        modifier = Modifier.clickable { showViewsSheet = false },
                    ) {
                        Text(
                            text = "Close",
                            color = Color.White,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                HorizontalDivider(color = StoryRowDivider)

                if (viewers.isEmpty()) {
                    Text(
                        text = "No one has viewed your story yet. Seen receipts, likes, follows, stickers, and replies appear here live.",
                        color = Color(0xFF94A3B8),
                        fontSize = 13.sp,
                        modifier = Modifier.padding(vertical = 24.dp),
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(280.dp),
                    ) {
                        items(viewers, key = { it.viewerUid }) { v ->
                            val vp = liveProfiles[v.viewerUid]
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                LiveUserAvatar(
                                    db = viewModel.repository.db,
                                    profile = vp,
                                    fallbackName = vp?.displayName ?: "User",
                                    size = 40.dp,
                                    viewerUid = viewModel.currentUserId,
                                    isAdminViewer = false,
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = vp?.displayName?.ifBlank { "@${vp.username}" } ?: "NeonChat User",
                                        color = Color.White,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val meta = buildList {
                                        if (v.liked) add("♥ Liked")
                                        if (v.followed) add("Followed")
                                        if (v.sticker.isNotBlank()) add(v.sticker)
                                    }.joinToString(" • ")
                                    if (meta.isNotEmpty()) {
                                        Text(
                                            text = meta,
                                            color = Color(0xFF38BDF8),
                                            fontSize = 12.sp,
                                        )
                                    }
                                    if (v.lastReply.isNotBlank()) {
                                        Text(
                                            text = "\"${v.lastReply}\"",
                                            color = Color(0xFFE2E8F0),
                                            fontSize = 12.sp,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                                    ) {
                                        Text("Seen", color = Color(0xFF94A3B8), fontSize = 11.5.sp)
                                        Icon(
                                            Icons.Filled.Check,
                                            contentDescription = "Seen",
                                            tint = StorySendGreen,
                                            modifier = Modifier.size(13.dp),
                                        )
                                    }
                                    Text(
                                        text = formatRelativeTimestamp(v.viewedAt).ifBlank { "Now" },
                                        color = Color(0xFF64748B),
                                        fontSize = 11.sp,
                                    )
                                }
                            }
                            HorizontalDivider(color = StoryRowDivider)
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
            }
        }
    }
}

@Composable
private fun ForceOpaqueBlackDialogWindow() {
    val view = LocalView.current
    SideEffect {
        val window = (view.parent as? DialogWindowProvider)?.window ?: return@SideEffect
        window.setBackgroundDrawable(ColorDrawable(android.graphics.Color.BLACK))
        window.setDimAmount(1f)
    }
}

/**
 * Hardware-friendly TextureView + MediaPlayer wrapper paired with an instant
 * MediaMetadataRetriever first-frame thumbnail so video previews and playback
 * support Compose clipping/rotation and never appear stuck black.
 */
@Composable
private fun NeonTextureVideoPlayer(
    videoUri: Uri,
    cropContain: Boolean,
    isLooping: Boolean,
    isPaused: Boolean,
    isMuted: Boolean,
    modifier: Modifier = Modifier,
    onPrepared: () -> Unit = {},
    onDurationReady: (Int) -> Unit = {},
    onError: () -> Unit = {},
    onCompleted: () -> Unit = {},
) {
    val context = LocalContext.current
    val currentCropContain by androidx.compose.runtime.rememberUpdatedState(cropContain)
    val currentIsPaused by androidx.compose.runtime.rememberUpdatedState(isPaused)
    val currentIsMuted by androidx.compose.runtime.rememberUpdatedState(isMuted)
    val currentIsLooping by androidx.compose.runtime.rememberUpdatedState(isLooping)
    val currentOnPrepared by androidx.compose.runtime.rememberUpdatedState(onPrepared)
    val currentOnDurationReady by androidx.compose.runtime.rememberUpdatedState(onDurationReady)
    val currentOnError by androidx.compose.runtime.rememberUpdatedState(onError)
    val currentOnCompleted by androidx.compose.runtime.rememberUpdatedState(onCompleted)

    var thumbnail by remember(videoUri) { mutableStateOf<Bitmap?>(null) }
    var firstFrameRendered by remember(videoUri) { mutableStateOf(false) }
    var playerRef by remember(videoUri) { mutableStateOf<MediaPlayer?>(null) }
    var isPrepared by remember(videoUri) { mutableStateOf(false) }
    var isReleased by remember(videoUri) { mutableStateOf(false) }
    var surfaceRef by remember(videoUri) { mutableStateOf<Surface?>(null) }
    var videoW by remember(videoUri) { mutableIntStateOf(0) }
    var videoH by remember(videoUri) { mutableIntStateOf(0) }
    var textureRef by remember(videoUri) { mutableStateOf<TextureView?>(null) }

    fun releasePlayerSafely() {
        isReleased = true
        isPrepared = false
        val mp = playerRef
        playerRef = null
        if (mp != null) {
            runCatching { mp.setOnPreparedListener(null) }
            runCatching { mp.setOnCompletionListener(null) }
            runCatching { mp.setOnErrorListener(null) }
            runCatching { mp.setOnInfoListener(null) }
            runCatching { mp.setOnVideoSizeChangedListener(null) }
            runCatching { if (mp.isPlaying) mp.stop() }
            runCatching { mp.reset() }
            runCatching { mp.release() }
        }
        val surf = surfaceRef
        surfaceRef = null
        if (surf != null) {
            runCatching { surf.release() }
        }
    }

    LaunchedEffect(videoUri) {
        firstFrameRendered = false
        thumbnail = withContext(Dispatchers.IO) {
            val retriever = MediaMetadataRetriever()
            try {
                when {
                    videoUri.scheme == "http" || videoUri.scheme == "https" -> {
                        retriever.setDataSource(videoUri.toString(), emptyMap())
                    }
                    videoUri.scheme == "file" && !videoUri.path.isNullOrBlank() -> {
                        FileInputStream(File(videoUri.path!!)).use { fis ->
                            retriever.setDataSource(fis.fd)
                        }
                    }
                    else -> retriever.setDataSource(context, videoUri)
                }
                retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            } catch (_: Exception) {
                null
            } finally {
                runCatching { retriever.release() }
            }
        }
    }

    fun applyTransform(tv: TextureView, vw: Int, vh: Int, contain: Boolean) {
        if (vw <= 0 || vh <= 0 || tv.width <= 0 || tv.height <= 0) return
        val viewW = tv.width.toFloat()
        val viewH = tv.height.toFloat()
        val videoRatio = vw.toFloat() / vh.toFloat()
        val viewRatio = viewW / viewH
        val scaleX: Float
        val scaleY: Float
        if (contain) {
            if (videoRatio > viewRatio) {
                scaleX = 1f
                scaleY = viewRatio / videoRatio
            } else {
                scaleX = videoRatio / viewRatio
                scaleY = 1f
            }
        } else {
            if (videoRatio > viewRatio) {
                scaleX = videoRatio / viewRatio
                scaleY = 1f
            } else {
                scaleX = 1f
                scaleY = viewRatio / videoRatio
            }
        }
        val matrix = Matrix()
        matrix.setScale(scaleX, scaleY, viewW / 2f, viewH / 2f)
        tv.setTransform(matrix)
    }

    LaunchedEffect(cropContain, videoW, videoH, textureRef) {
        textureRef?.let { tv ->
            applyTransform(tv, videoW, videoH, cropContain)
        }
    }

    LaunchedEffect(isMuted, playerRef, isPrepared, isReleased) {
        if (isReleased || !isPrepared) return@LaunchedEffect
        val vol = if (isMuted) 0f else 1f
        runCatching { playerRef?.setVolume(vol, vol) }
    }

    LaunchedEffect(isPaused, playerRef, isPrepared, isReleased) {
        if (isReleased || !isPrepared) return@LaunchedEffect
        val mp = playerRef ?: return@LaunchedEffect
        runCatching {
            if (isPaused && mp.isPlaying) mp.pause()
            else if (!isPaused && !mp.isPlaying) mp.start()
        }
    }

    DisposableEffect(videoUri) {
        onDispose {
            releasePlayerSafely()
            textureRef = null
        }
    }

    Box(
        modifier = modifier.background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        AndroidView(
            factory = { ctx ->
                TextureView(ctx).apply {
                    isOpaque = false
                    surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                        override fun onSurfaceTextureAvailable(st: SurfaceTexture, width: Int, height: Int) {
                            // Ensure any previous session is cleanly released before creating a new player
                            releasePlayerSafely()
                            isReleased = false
                            isPrepared = false
                            firstFrameRendered = false
                            textureRef = this@apply
                            val surf = Surface(st)
                            surfaceRef = surf
                            val mp = MediaPlayer()
                            playerRef = mp
                            try {
                                mp.setAudioAttributes(
                                    AudioAttributes.Builder()
                                        .setUsage(AudioAttributes.USAGE_MEDIA)
                                        .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                                        .build()
                                )
                                mp.setSurface(surf)
                                when {
                                    videoUri.scheme == "http" || videoUri.scheme == "https" -> {
                                        mp.setDataSource(videoUri.toString())
                                    }
                                    videoUri.scheme == "file" && !videoUri.path.isNullOrBlank() -> {
                                        val localFile = File(videoUri.path!!)
                                        if (!localFile.exists() || localFile.length() <= 32L) {
                                            throw IllegalStateException("Cached video file missing or empty")
                                        }
                                        FileInputStream(localFile).use { fis ->
                                            mp.setDataSource(fis.fd)
                                        }
                                    }
                                    else -> mp.setDataSource(ctx, videoUri)
                                }
                                mp.isLooping = currentIsLooping
                                mp.setOnVideoSizeChangedListener { active, w, h ->
                                    if (isReleased || active !== playerRef) return@setOnVideoSizeChangedListener
                                    if (w > 0 && h > 0) {
                                        videoW = w
                                        videoH = h
                                        applyTransform(this@apply, w, h, currentCropContain)
                                    }
                                }
                                mp.setOnInfoListener { active, what, _ ->
                                    if (isReleased || active !== playerRef) return@setOnInfoListener false
                                    if (what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) {
                                        firstFrameRendered = true
                                    }
                                    false
                                }
                                mp.setOnPreparedListener { prepared ->
                                    if (isReleased || prepared !== playerRef) return@setOnPreparedListener
                                    isPrepared = true
                                    videoW = prepared.videoWidth
                                    videoH = prepared.videoHeight
                                    applyTransform(this@apply, videoW, videoH, currentCropContain)
                                    val vol = if (currentIsMuted) 0f else 1f
                                    runCatching { prepared.setVolume(vol, vol) }
                                    runCatching { prepared.seekTo(0) }
                                    if (prepared.duration > 0) currentOnDurationReady(prepared.duration)
                                    currentOnPrepared()
                                    if (!currentIsPaused) {
                                        runCatching { prepared.start() }
                                    }
                                }
                                mp.setOnCompletionListener { active ->
                                    if (isReleased || active !== playerRef) return@setOnCompletionListener
                                    if (!currentIsLooping) currentOnCompleted()
                                }
                                mp.setOnErrorListener { active, _, _ ->
                                    if (isReleased || active !== playerRef) return@setOnErrorListener true
                                    isPrepared = false
                                    currentOnError()
                                    true
                                }
                                mp.prepareAsync()
                            } catch (_: Exception) {
                                if (!isReleased && mp === playerRef) {
                                    releasePlayerSafely()
                                    currentOnError()
                                }
                            }
                        }

                        override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, width: Int, height: Int) {
                            applyTransform(this@apply, videoW, videoH, currentCropContain)
                        }

                        override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                            releasePlayerSafely()
                            return true
                        }

                        override fun onSurfaceTextureUpdated(st: SurfaceTexture) {
                            if (!firstFrameRendered) firstFrameRendered = true
                        }
                    }
                }
            },
            modifier = Modifier.fillMaxSize(),
        )

        val thumb = thumbnail
        if (!firstFrameRendered && thumb != null) {
            Image(
                bitmap = thumb.asImageBitmap(),
                contentDescription = "Video preview",
                contentScale = if (cropContain) ContentScale.Fit else ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

