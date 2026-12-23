package com.example.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.media.AudioAttributes
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CropRotate
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.RadioButtonChecked
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.UserProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.roundToInt

private val EditorCircleBg = Color(0xFF1F2227)
private val EditorCaptionBg = Color(0xFF1A1D22)
private val EditorCaptionBorder = Color(0xFF2B303A)
private val EditorChipIdleBg = Color(0xFF1B1E23)
private val EditorChipIdleBorder = Color(0xFF2D323D)
private val EditorChipActiveBg = Color(0xFF252A32)
private val EditorCloseFriendsPurple = Color(0xFFA855F7)

data class StoryVideoPublishOptions(
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = Long.MAX_VALUE,
    val durationMs: Long = 0L,
    val muteVideo: Boolean = false,
    val customAudioUri: Uri? = null,
)

private data class VideoEditorMeta(
    val frames: List<Bitmap>,
    val durationMs: Long,
    val sizeBytes: Long,
)

@Composable
fun StoryEditorDialog(
    mediaUri: Uri,
    isVideo: Boolean,
    isUploading: Boolean,
    uploadLabel: String?,
    mentionCandidates: List<UserProfile> = emptyList(),
    onDismiss: () -> Unit,
    onPickAnother: () -> Unit,
    onPublish: (
        caption: String,
        rotationDeg: Int,
        cropContain: Boolean,
        audience: String,
        editedBitmap: Bitmap?,
        videoOptions: StoryVideoPublishOptions,
        onError: (String) -> Unit,
    ) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var caption by remember(mediaUri) { mutableStateOf("") }
    var rotationDeg by remember(mediaUri) { mutableIntStateOf(0) }
    var cropContain by remember(mediaUri) { mutableStateOf(true) }
    var audience by remember { mutableStateOf("CONTACTS") }
    var inlineError by remember(mediaUri) { mutableStateOf<String?>(null) }
    var isRenderingEdit by remember { mutableStateOf(false) }

    var activeTool by remember(mediaUri) { mutableStateOf(StoryEditorTool.NONE) }
    var selectedFilter by remember(mediaUri) { mutableStateOf(StoryFilterPreset.ORIGINAL) }
    var selectedMusic by remember(mediaUri) { mutableStateOf<StoryMusicTrack?>(null) }
    var customAudioUri by remember(mediaUri) { mutableStateOf<Uri?>(null) }
    var customAudioName by remember(mediaUri) { mutableStateOf<String?>(null) }

    // Pen state (default green ink available right in toolbar)
    var penColor by remember { mutableStateOf(Color(0xFF22C55E)) }
    var penStrokeRatio by remember { mutableFloatStateOf(0.014f) }
    val strokes = remember(mediaUri) { mutableStateListOf<StoryPenStroke>() }
    var activeStrokePoints by remember(mediaUri) { mutableStateOf<List<Offset>>(emptyList()) }
    var nextLayerId by remember(mediaUri) { mutableLongStateOf(1L) }

    // Text & sticker layers
    val textLayers = remember(mediaUri) { mutableStateListOf<StoryTextLayer>() }
    var editingTextLayerId by remember { mutableStateOf<Long?>(null) }
    val stickers = remember(mediaUri) { mutableStateListOf<StoryStickerLayer>() }
    var selectedLayerId by remember { mutableStateOf<Long?>(null) }

    // Video-specific controls (auto-plays preview; tap stage toggles pause/play)
    var isVideoPaused by remember(mediaUri) { mutableStateOf(false) }
    var isMuted by remember(mediaUri) { mutableStateOf(false) }
    var trimStartFraction by remember(mediaUri) { mutableFloatStateOf(0f) }
    var trimEndFraction by remember(mediaUri) { mutableFloatStateOf(1f) }
    var seekNonce by remember(mediaUri) { mutableIntStateOf(0) }
    var seekTrigger by remember(mediaUri) { mutableStateOf<Pair<Long, Int>?>(null) }
    var videoMeta by remember(mediaUri) {
        mutableStateOf(VideoEditorMeta(frames = emptyList(), durationMs = 0L, sizeBytes = 0L))
    }

    // Live background audio player for gallery-selected audio/video sound
    var bgAudioPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var bgAudioPrepared by remember { mutableStateOf(false) }

    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            customAudioUri = uri
            customAudioName = readDisplayName(context, uri)
            selectedMusic = null
            isMuted = false
            activeTool = StoryEditorTool.NONE
        }
    }

    DisposableEffect(customAudioUri) {
        val uri = customAudioUri
        bgAudioPrepared = false
        var localPlayer: MediaPlayer? = null
        if (uri != null) {
            val mp = MediaPlayer()
            localPlayer = mp
            bgAudioPlayer = mp
            runCatching {
                mp.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                mp.setDataSource(context, uri)
                mp.isLooping = true
                mp.setOnPreparedListener { prepared ->
                    if (localPlayer === bgAudioPlayer) {
                        bgAudioPrepared = true
                        val vol = if (isMuted) 0f else 1f
                        runCatching { prepared.setVolume(vol, vol) }
                        if (!isVideoPaused && !isUploading) {
                            runCatching { prepared.start() }
                        }
                    }
                }
                mp.prepareAsync()
            }
        } else {
            bgAudioPlayer = null
        }
        onDispose {
            bgAudioPrepared = false
            if (bgAudioPlayer === localPlayer) bgAudioPlayer = null
            localPlayer?.let { mp ->
                runCatching { if (mp.isPlaying) mp.stop() }
                runCatching { mp.reset() }
                runCatching { mp.release() }
            }
        }
    }

    LaunchedEffect(isVideoPaused, isMuted, isUploading, bgAudioPrepared, bgAudioPlayer) {
        val mp = bgAudioPlayer ?: return@LaunchedEffect
        if (!bgAudioPrepared) return@LaunchedEffect
        val vol = if (isMuted) 0f else 1f
        runCatching { mp.setVolume(vol, vol) }
        val shouldPause = isVideoPaused || isUploading
        runCatching {
            if (shouldPause && mp.isPlaying) mp.pause()
            else if (!shouldPause && !mp.isPlaying) mp.start()
        }
    }

    var stageSize by remember { mutableStateOf(IntSize(1080, 1440)) }
    val animatedRotation by animateFloatAsState(
        targetValue = rotationDeg.toFloat(),
        animationSpec = tween(durationMillis = 250),
        label = "story_editor_rotation",
    )

    LaunchedEffect(mediaUri, isVideo) {
        if (isVideo) {
            videoMeta = loadVideoEditorMeta(context, mediaUri)
        }
    }

    val trimStartMs = (videoMeta.durationMs * trimStartFraction).roundToInt().toLong()
    val trimEndMs = if (videoMeta.durationMs > 0L) {
        (videoMeta.durationMs * trimEndFraction).roundToInt().toLong().coerceAtLeast(trimStartMs + 300L)
    } else {
        Long.MAX_VALUE
    }

    val busy = isUploading || isRenderingEdit
    BackHandler(enabled = !busy) {
        if (activeTool != StoryEditorTool.NONE) {
            activeTool = StoryEditorTool.NONE
            editingTextLayerId = null
        } else {
            onDismiss()
        }
    }

    Dialog(
        onDismissRequest = { if (!busy) onDismiss() },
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

            Column(modifier = Modifier.fillMaxSize()) {
                // Top Bar: Photo has [Close] + [Music, CropRotate, Sticker, Aa, Pen];
                // Video has [Close] + [Music, Sticker, Aa, Pen] (no CropRotate)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    EditorCircleButton(
                        onClick = { if (!busy) onDismiss() },
                        testTag = "story_editor_close",
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "Close editor", tint = Color.White, modifier = Modifier.size(21.dp))
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        EditorCircleButton(
                            onClick = {
                                activeTool = if (activeTool == StoryEditorTool.MUSIC) StoryEditorTool.NONE else StoryEditorTool.MUSIC
                            },
                            active = activeTool == StoryEditorTool.MUSIC || selectedMusic != null || customAudioUri != null,
                            testTag = "story_editor_music",
                        ) {
                            Icon(Icons.Filled.MusicNote, contentDescription = "Add music or audio", tint = Color.White, modifier = Modifier.size(20.dp))
                        }

                        if (!isVideo) {
                            EditorCircleButton(
                                onClick = {
                                    activeTool = if (activeTool == StoryEditorTool.CROP) StoryEditorTool.NONE else StoryEditorTool.CROP
                                },
                                active = activeTool == StoryEditorTool.CROP || !cropContain || rotationDeg != 0,
                                testTag = "story_editor_crop_rotate",
                            ) {
                                Icon(Icons.Filled.CropRotate, contentDescription = "Crop and rotate", tint = Color.White, modifier = Modifier.size(20.dp))
                            }
                        }

                        EditorCircleButton(
                            onClick = {
                                activeTool = if (activeTool == StoryEditorTool.STICKER) StoryEditorTool.NONE else StoryEditorTool.STICKER
                            },
                            active = activeTool == StoryEditorTool.STICKER,
                            testTag = "story_editor_sticker",
                        ) {
                            StickerPeelIcon(tint = Color.White)
                        }

                        EditorCircleButton(
                            onClick = {
                                editingTextLayerId = null
                                activeTool = StoryEditorTool.TEXT
                            },
                            active = activeTool == StoryEditorTool.TEXT,
                            testTag = "story_editor_text",
                        ) {
                            Text(
                                text = "Aa",
                                color = Color.White,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }

                        EditorCircleButton(
                            onClick = {
                                activeTool = if (activeTool == StoryEditorTool.PEN) StoryEditorTool.NONE else StoryEditorTool.PEN
                            },
                            active = activeTool == StoryEditorTool.PEN,
                            testTag = "story_editor_pen",
                        ) {
                            Icon(Icons.Filled.Edit, contentDescription = "Draw with pen", tint = Color.White, modifier = Modifier.size(19.dp))
                        }
                    }
                }

                // Video Timeline Frame Strip + Speaker Mute Toggle + Duration • File Size + Green Audio Label
                if (isVideo) {
                    VideoTrimStripSection(
                        frames = videoMeta.frames,
                        durationMs = videoMeta.durationMs,
                        sizeBytes = videoMeta.sizeBytes,
                        trimStartFraction = trimStartFraction,
                        trimEndFraction = trimEndFraction,
                        isMuted = isMuted,
                        audioLabel = customAudioName ?: selectedMusic?.title,
                        onTrimChanged = { s, e, startChanged ->
                            trimStartFraction = s
                            trimEndFraction = e
                            if (startChanged && videoMeta.durationMs > 0L) {
                                val nextStartMs = (videoMeta.durationMs * s).roundToInt().toLong()
                                seekNonce += 1
                                seekTrigger = nextStartMs to seekNonce
                            }
                        },
                        onToggleMute = { isMuted = !isMuted },
                    )
                }

                // Central Preview + Interactive Drawing / Text / Sticker Stage
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.Black)
                        .onSizeChanged { stageSize = it }
                        .then(
                            if (!isVideo && activeTool == StoryEditorTool.NONE) {
                                Modifier.pointerInput(Unit) {
                                    detectVerticalDragGestures { _, dragAmount ->
                                        if (dragAmount < -18f) {
                                            activeTool = StoryEditorTool.FILTER
                                        }
                                    }
                                }
                            } else {
                                Modifier
                            }
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (isVideo) {
                        NeonTextureVideoPlayer(
                            videoUri = mediaUri,
                            cropContain = cropContain,
                            isLooping = true,
                            isPaused = isVideoPaused || busy,
                            isMuted = isMuted || customAudioUri != null,
                            trimStartMs = trimStartMs,
                            trimEndMs = trimEndMs,
                            seekTrigger = seekTrigger,
                            onLoopReset = {
                                if (bgAudioPrepared) {
                                    runCatching { bgAudioPlayer?.seekTo(0) }
                                }
                            },
                            modifier = Modifier
                                .fillMaxSize()
                                .clickable(enabled = activeTool != StoryEditorTool.PEN) {
                                    selectedLayerId = null
                                    isVideoPaused = !isVideoPaused
                                },
                        )
                        if (isVideoPaused && activeTool != StoryEditorTool.PEN) {
                            Surface(
                                shape = CircleShape,
                                color = Color.Black.copy(alpha = 0.42f),
                                border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.55f)),
                                modifier = Modifier.size(64.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Filled.PlayArrow,
                                        contentDescription = "Play video",
                                        tint = Color.White,
                                        modifier = Modifier.size(38.dp),
                                    )
                                }
                            }
                        }
                    } else {
                        AsyncImage(
                            model = mediaUri,
                            contentDescription = "Story preview",
                            contentScale = if (cropContain) ContentScale.Fit else ContentScale.Crop,
                            colorFilter = selectedFilter.toComposeColorFilter(),
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer { rotationZ = animatedRotation }
                                .pointerInput(activeTool) {
                                    if (activeTool != StoryEditorTool.PEN) {
                                        detectTapGestures { selectedLayerId = null }
                                    }
                                },
                        )
                    }

                    // Freehand Pen Stroke Canvas
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .then(
                                if (activeTool == StoryEditorTool.PEN) {
                                    Modifier.pointerInput(penColor, penStrokeRatio, stageSize) {
                                        detectDragGestures(
                                            onDragStart = { start ->
                                                val w = stageSize.width.coerceAtLeast(1).toFloat()
                                                val h = stageSize.height.coerceAtLeast(1).toFloat()
                                                activeStrokePoints = listOf(
                                                    Offset((start.x / w).coerceIn(0f, 1f), (start.y / h).coerceIn(0f, 1f))
                                                )
                                            },
                                            onDrag = { change, _ ->
                                                change.consume()
                                                val w = stageSize.width.coerceAtLeast(1).toFloat()
                                                val h = stageSize.height.coerceAtLeast(1).toFloat()
                                                val norm = Offset(
                                                    (change.position.x / w).coerceIn(0f, 1f),
                                                    (change.position.y / h).coerceIn(0f, 1f),
                                                )
                                                activeStrokePoints = activeStrokePoints + norm
                                            },
                                            onDragEnd = {
                                                if (activeStrokePoints.isNotEmpty()) {
                                                    strokes.add(
                                                        StoryPenStroke(
                                                            id = nextLayerId++,
                                                            points = activeStrokePoints,
                                                            color = penColor,
                                                            widthRatio = penStrokeRatio,
                                                        )
                                                    )
                                                }
                                                activeStrokePoints = emptyList()
                                            },
                                            onDragCancel = { activeStrokePoints = emptyList() },
                                        )
                                    }
                                } else {
                                    Modifier
                                }
                            ),
                    ) {
                        val baseDim = minOf(size.width, size.height)
                        val allStrokes = if (activeStrokePoints.isNotEmpty()) {
                            strokes + StoryPenStroke(-1L, activeStrokePoints, penColor, penStrokeRatio)
                        } else {
                            strokes
                        }
                        allStrokes.forEach { stroke ->
                            if (stroke.points.isEmpty()) return@forEach
                            val sw = (stroke.widthRatio * baseDim).coerceAtLeast(3f)
                            if (stroke.points.size == 1) {
                                val p = stroke.points.first()
                                drawCircle(
                                    color = stroke.color,
                                    radius = sw / 2f,
                                    center = Offset(p.x * size.width, p.y * size.height),
                                )
                            } else {
                                val path = Path()
                                val first = stroke.points.first()
                                path.moveTo(first.x * size.width, first.y * size.height)
                                for (i in 1 until stroke.points.size) {
                                    val prev = stroke.points[i - 1]
                                    val cur = stroke.points[i]
                                    val midX = ((prev.x + cur.x) * 0.5f) * size.width
                                    val midY = ((prev.y + cur.y) * 0.5f) * size.height
                                    path.quadraticTo(prev.x * size.width, prev.y * size.height, midX, midY)
                                }
                                val last = stroke.points.last()
                                path.lineTo(last.x * size.width, last.y * size.height)
                                drawPath(
                                    path = path,
                                    color = stroke.color,
                                    style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round),
                                )
                            }
                        }
                    }

                    // Sticker Layers (exact center anchor + 1-finger drag + 2-finger pinch-to-zoom)
                    stickers.forEach { sticker ->
                        val isSelected = selectedLayerId == sticker.id
                        var boxSize by remember(sticker.id) { mutableStateOf(IntSize.Zero) }
                        val centerX = sticker.xFraction * stageSize.width
                        val centerY = sticker.yFraction * stageSize.height
                        val isWordBadge = sticker.label.all { it.isLetter() }
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .onSizeChanged { boxSize = it }
                                .offset {
                                    IntOffset(
                                        x = (centerX - boxSize.width / 2f).roundToInt(),
                                        y = (centerY - boxSize.height / 2f).roundToInt(),
                                    )
                                }
                                .graphicsLayer {
                                    scaleX = sticker.scale
                                    scaleY = sticker.scale
                                    rotationZ = sticker.rotationDeg
                                }
                                .pointerInput(sticker.id, stageSize) {
                                    detectTransformGestures { _, pan, zoom, rotation ->
                                        val idx = stickers.indexOfFirst { it.id == sticker.id }
                                        if (idx >= 0) {
                                            val cur = stickers[idx]
                                            val w = stageSize.width.coerceAtLeast(1).toFloat()
                                            val h = stageSize.height.coerceAtLeast(1).toFloat()
                                            stickers[idx] = cur.copy(
                                                xFraction = (cur.xFraction + pan.x / w).coerceIn(0.05f, 0.95f),
                                                yFraction = (cur.yFraction + pan.y / h).coerceIn(0.05f, 0.95f),
                                                scale = (cur.scale * zoom).coerceIn(0.4f, 4.0f),
                                                rotationDeg = cur.rotationDeg + rotation,
                                            )
                                        }
                                    }
                                }
                                .pointerInput(sticker.id) {
                                    detectTapGestures {
                                        selectedLayerId = if (selectedLayerId == sticker.id) null else sticker.id
                                    }
                                }
                                .padding(6.dp),
                        ) {
                            if (isWordBadge) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = Color(0xCC111827),
                                    border = if (isSelected) BorderStroke(1.5.dp, Color.White) else null,
                                ) {
                                    Text(
                                        text = sticker.label,
                                        color = Color.White,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    )
                                }
                            } else {
                                Text(
                                    text = sticker.label,
                                    fontSize = 42.sp,
                                    modifier = if (isSelected) {
                                        Modifier.border(1.5.dp, Color.White, RoundedCornerShape(10.dp)).padding(4.dp)
                                    } else {
                                        Modifier.padding(4.dp)
                                    },
                                )
                            }
                            if (isSelected) {
                                SmallRemoveCornerBadge(
                                    onRemove = {
                                        stickers.removeAll { it.id == sticker.id }
                                        selectedLayerId = null
                                    },
                                    modifier = Modifier.align(Alignment.TopEnd),
                                )
                            }
                        }
                    }

                    // Styled Aa Text Layers (exact center anchor + 1-finger drag anywhere + 2-finger pinch-to-zoom + tap edit)
                    textLayers.forEach { layer ->
                        val isSelected = selectedLayerId == layer.id
                        var boxSize by remember(layer.id) { mutableStateOf(IntSize.Zero) }
                        val centerX = layer.xFraction * stageSize.width
                        val centerY = layer.yFraction * stageSize.height
                        val pillFill = when {
                            !layer.hasPillBackground -> Color.Transparent
                            layer.color == Color.Black -> Color(0xE6FFFFFF)
                            else -> Color(0xCC0F172A)
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .onSizeChanged { boxSize = it }
                                .offset {
                                    IntOffset(
                                        x = (centerX - boxSize.width / 2f).roundToInt(),
                                        y = (centerY - boxSize.height / 2f).roundToInt(),
                                    )
                                }
                                .widthIn(max = 280.dp)
                                .graphicsLayer {
                                    scaleX = layer.scale
                                    scaleY = layer.scale
                                    rotationZ = layer.rotationDeg
                                }
                                .pointerInput(layer.id, stageSize) {
                                    detectTransformGestures { _, pan, zoom, rotation ->
                                        val idx = textLayers.indexOfFirst { it.id == layer.id }
                                        if (idx >= 0) {
                                            val cur = textLayers[idx]
                                            val w = stageSize.width.coerceAtLeast(1).toFloat()
                                            val h = stageSize.height.coerceAtLeast(1).toFloat()
                                            textLayers[idx] = cur.copy(
                                                xFraction = (cur.xFraction + pan.x / w).coerceIn(0.05f, 0.95f),
                                                yFraction = (cur.yFraction + pan.y / h).coerceIn(0.04f, 0.96f),
                                                scale = (cur.scale * zoom).coerceIn(0.4f, 4.0f),
                                                rotationDeg = cur.rotationDeg + rotation,
                                            )
                                        }
                                    }
                                }
                                .pointerInput(layer.id) {
                                    detectTapGestures(
                                        onTap = {
                                            selectedLayerId = layer.id
                                            editingTextLayerId = layer.id
                                            activeTool = StoryEditorTool.TEXT
                                        },
                                    )
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = pillFill,
                                border = if (isSelected) BorderStroke(1.5.dp, Color.White.copy(alpha = 0.85f)) else null,
                            ) {
                                Text(
                                    text = layer.text,
                                    color = layer.color,
                                    fontSize = 22.sp,
                                    fontFamily = layer.fontStyle.fontFamily,
                                    fontWeight = layer.fontStyle.weight,
                                    fontStyle = if (layer.fontStyle.italic) FontStyle.Italic else FontStyle.Normal,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                                )
                            }
                            if (isSelected) {
                                SmallRemoveCornerBadge(
                                    onRemove = {
                                        textLayers.removeAll { it.id == layer.id }
                                        selectedLayerId = null
                                    },
                                    modifier = Modifier.align(Alignment.TopEnd),
                                )
                            }
                        }
                    }

                    // Active Music Badge Pill
                    val activeMusicDisplay = customAudioName ?: selectedMusic?.let { "${it.title} • ${it.artist}" }
                    if (activeMusicDisplay != null) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = Color(0xCC141821),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 10.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(Icons.Filled.MusicNote, contentDescription = null, tint = Color(0xFF22C55E), modifier = Modifier.size(14.dp))
                                Text(
                                    text = activeMusicDisplay,
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .clickable {
                                            customAudioUri = null
                                            customAudioName = null
                                            selectedMusic = null
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Filled.Close, contentDescription = "Remove music", tint = Color.White, modifier = Modifier.size(13.dp))
                                }
                            }
                        }
                    }
                }

                // Inline tool bar when Pen / Crop / Filter active
                when (activeTool) {
                    StoryEditorTool.PEN -> {
                        Spacer(Modifier.height(6.dp))
                        StoryPenToolbar(
                            selectedColor = penColor,
                            strokeRatio = penStrokeRatio,
                            canUndo = strokes.isNotEmpty(),
                            onSelectColor = { penColor = it },
                            onChangeStrokeRatio = { penStrokeRatio = it },
                            onUndo = { if (strokes.isNotEmpty()) strokes.removeAt(strokes.lastIndex) },
                            onClear = { strokes.clear() },
                            onDone = { activeTool = StoryEditorTool.NONE },
                        )
                    }

                    StoryEditorTool.CROP -> {
                        Spacer(Modifier.height(6.dp))
                        StoryCropRotateBar(
                            cropContain = cropContain,
                            rotationDeg = rotationDeg,
                            onToggleCrop = { cropContain = !cropContain },
                            onRotate90 = { rotationDeg = (rotationDeg + 90) % 360 },
                            onDone = { activeTool = StoryEditorTool.NONE },
                        )
                    }

                    StoryEditorTool.FILTER -> {
                        Spacer(Modifier.height(6.dp))
                        StoryFilterStripBar(
                            selectedFilter = selectedFilter,
                            onSelectFilter = { selectedFilter = it },
                            onClose = { activeTool = StoryEditorTool.NONE },
                        )
                    }

                    else -> Unit
                }

                // Photo-only "^ Swipe up for filters" indicator
                if (!isVideo && activeTool == StoryEditorTool.NONE) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .clickable { activeTool = StoryEditorTool.FILTER }
                            .padding(vertical = 4.dp)
                            .testTag("story_swipe_up_filters"),
                    ) {
                        Icon(
                            Icons.Filled.KeyboardArrowUp,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = if (selectedFilter == StoryFilterPreset.ORIGINAL) {
                                "Swipe up for filters"
                            } else {
                                "Filter: ${selectedFilter.label} • Tap to change"
                            },
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                } else {
                    Spacer(Modifier.height(6.dp))
                }

                // Bottom Composer: Status banner + Caption Pill (+media, "Add a caption...", @) + Audience Chips + White Circular Send
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (busy) {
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
                                CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
                                Text(
                                    text = uploadLabel ?: "Preparing story…",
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

                    // Rounded dark caption pill with left add-media icon and right @ mention icon
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = EditorCaptionBg,
                        border = BorderStroke(1.dp, EditorCaptionBorder),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(
                                onClick = { if (!busy) onPickAnother() },
                                modifier = Modifier.testTag("story_editor_pick_more"),
                            ) {
                                Icon(
                                    Icons.Outlined.AddPhotoAlternate,
                                    contentDescription = "Pick another photo or video",
                                    tint = Color.White.copy(alpha = 0.88f),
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
                                        color = Color(0xFFB4BAC4),
                                        fontSize = 16.sp,
                                    )
                                }
                                BasicTextField(
                                    value = caption,
                                    onValueChange = { caption = it.take(280) },
                                    singleLine = true,
                                    enabled = !busy,
                                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                                        color = Color.White,
                                        fontSize = 16.sp,
                                    ),
                                    cursorBrush = SolidColor(Color.White),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 8.dp)
                                        .testTag("story_editor_caption_input"),
                                )
                            }

                            IconButton(
                                onClick = { if (!busy) activeTool = StoryEditorTool.MENTION },
                                modifier = Modifier.testTag("story_editor_mention_btn"),
                            ) {
                                Icon(
                                    Icons.Filled.AlternateEmail,
                                    contentDescription = "Mention contact",
                                    tint = Color.White,
                                    modifier = Modifier.size(21.dp),
                                )
                            }
                        }
                    }

                    // Bottom bar: Status (Contacts) + Close friends + White Circular Send button
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .weight(1f)
                                .horizontalScroll(rememberScrollState()),
                        ) {
                            val isContacts = audience == "CONTACTS"
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (isContacts) EditorChipActiveBg else EditorChipIdleBg,
                                border = BorderStroke(
                                    1.dp,
                                    if (isContacts) Color.White.copy(alpha = 0.42f) else EditorChipIdleBorder,
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable { audience = "CONTACTS" }
                                    .testTag("story_audience_contacts"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        Icons.Outlined.RadioButtonChecked,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        text = "Status (Contacts)",
                                        color = Color.White,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                    )
                                }
                            }

                            val isClose = audience == "CLOSE_FRIENDS"
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (isClose) Color(0xFF2D1942) else EditorChipIdleBg,
                                border = BorderStroke(
                                    1.dp,
                                    if (isClose) EditorCloseFriendsPurple else EditorChipIdleBorder,
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable { audience = if (isClose) "CONTACTS" else "CLOSE_FRIENDS" }
                                    .testTag("story_audience_close_friends"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        Icons.Filled.Favorite,
                                        contentDescription = null,
                                        tint = EditorCloseFriendsPurple,
                                        modifier = Modifier.size(15.dp),
                                    )
                                    Text(
                                        text = if (isClose) "Close friends ✓" else "Close friends",
                                        color = Color.White,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.width(10.dp))

                        // White circular Send button with dark Send arrow
                        Surface(
                            shape = CircleShape,
                            color = Color.White,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable(enabled = !busy) {
                                    inlineError = null
                                    val baseCap = caption.trim()
                                    val musicSuffix = when {
                                        !customAudioName.isNullOrBlank() -> "♪ $customAudioName"
                                        selectedMusic != null -> "♪ ${selectedMusic!!.title} - ${selectedMusic!!.artist}"
                                        else -> null
                                    }
                                    val finalCaption = listOfNotNull(
                                        baseCap.takeIf { it.isNotEmpty() },
                                        musicSuffix?.takeIf { !baseCap.contains(it) },
                                    ).joinToString("  •  ")

                                    if (isVideo) {
                                        val opts = StoryVideoPublishOptions(
                                            trimStartMs = trimStartMs,
                                            trimEndMs = trimEndMs,
                                            durationMs = videoMeta.durationMs,
                                            muteVideo = isMuted,
                                            customAudioUri = customAudioUri,
                                        )
                                        onPublish(finalCaption, rotationDeg, cropContain, audience, null, opts) { errMsg ->
                                            inlineError = errMsg
                                        }
                                    } else {
                                        scope.launch {
                                            isRenderingEdit = true
                                            val stageAspect = stageSize.width.toFloat() /
                                                stageSize.height.coerceAtLeast(1).toFloat()
                                            val composited = StoryPhotoCompositor.renderEditedPhoto(
                                                context = context,
                                                uri = mediaUri,
                                                rotationDeg = rotationDeg,
                                                cropContain = cropContain,
                                                filterPreset = selectedFilter,
                                                strokes = strokes.toList(),
                                                textLayers = textLayers.toList(),
                                                stickers = stickers.toList(),
                                                stageAspectRatio = stageAspect,
                                            )
                                            isRenderingEdit = false
                                            onPublish(
                                                finalCaption,
                                                rotationDeg,
                                                cropContain,
                                                audience,
                                                composited,
                                                StoryVideoPublishOptions(),
                                            ) { errMsg ->
                                                inlineError = errMsg
                                            }
                                        }
                                    }
                                }
                                .testTag("story_editor_send"),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (busy) {
                                    CircularProgressIndicator(
                                        color = Color.Black,
                                        strokeWidth = 2.4.dp,
                                        modifier = Modifier.size(20.dp),
                                    )
                                } else {
                                    Icon(
                                        Icons.AutoMirrored.Filled.Send,
                                        contentDescription = uploadLabel ?: "Share story",
                                        tint = Color.Black,
                                        modifier = Modifier.size(21.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Modal Tool Overlays (Text Composer, Sticker Picker, Music Picker, Mention Picker)
            when (activeTool) {
                StoryEditorTool.TEXT -> {
                    val existing = textLayers.firstOrNull { it.id == editingTextLayerId }
                    StoryTextLayerComposerOverlay(
                        initialText = existing?.text.orEmpty(),
                        initialColor = existing?.color ?: Color.White,
                        initialFont = existing?.fontStyle ?: StoryFontStyle.MODERN,
                        initialPillBg = existing?.hasPillBackground ?: true,
                        isEditingExisting = existing != null,
                        onDelete = existing?.let { layer ->
                            {
                                textLayers.removeAll { it.id == layer.id }
                                editingTextLayerId = null
                                selectedLayerId = null
                                activeTool = StoryEditorTool.NONE
                            }
                        },
                        onCancel = {
                            editingTextLayerId = null
                            activeTool = StoryEditorTool.NONE
                        },
                        onConfirm = { newText, color, font, hasPill ->
                            if (newText.isBlank()) {
                                existing?.let { layer -> textLayers.removeAll { it.id == layer.id } }
                            } else if (existing != null) {
                                val idx = textLayers.indexOfFirst { it.id == existing.id }
                                if (idx >= 0) {
                                    textLayers[idx] = existing.copy(
                                        text = newText,
                                        color = color,
                                        fontStyle = font,
                                        hasPillBackground = hasPill,
                                    )
                                }
                            } else {
                                val id = nextLayerId++
                                textLayers.add(
                                    StoryTextLayer(
                                        id = id,
                                        text = newText,
                                        xFraction = 0.5f,
                                        yFraction = 0.16f,
                                        color = color,
                                        fontStyle = font,
                                        hasPillBackground = hasPill,
                                    )
                                )
                                selectedLayerId = id
                            }
                            editingTextLayerId = null
                            activeTool = StoryEditorTool.NONE
                        },
                    )
                }

                StoryEditorTool.STICKER -> {
                    StoryStickerPickerSheet(
                        onPickSticker = { label ->
                            val id = nextLayerId++
                            stickers.add(StoryStickerLayer(id = id, label = label))
                            selectedLayerId = id
                            activeTool = StoryEditorTool.NONE
                        },
                        onDismiss = { activeTool = StoryEditorTool.NONE },
                    )
                }

                StoryEditorTool.MUSIC -> {
                    StoryMusicPickerSheet(
                        selectedTrack = selectedMusic,
                        customAudioName = customAudioName,
                        onPickDeviceAudio = {
                            audioPickerLauncher.launch(arrayOf("audio/*", "video/*"))
                        },
                        onSelectTrack = { track ->
                            customAudioUri = null
                            customAudioName = null
                            selectedMusic = track
                            activeTool = StoryEditorTool.NONE
                        },
                        onClearAllAudio = {
                            customAudioUri = null
                            customAudioName = null
                            selectedMusic = null
                            activeTool = StoryEditorTool.NONE
                        },
                        onDismiss = { activeTool = StoryEditorTool.NONE },
                    )
                }

                StoryEditorTool.MENTION -> {
                    StoryMentionPickerSheet(
                        candidates = mentionCandidates,
                        onPickHandle = { handle ->
                            val tag = "@$handle"
                            if (!caption.contains(tag, ignoreCase = true)) {
                                caption = (if (caption.isBlank()) tag else "${caption.trimEnd()} $tag").take(280)
                            }
                            activeTool = StoryEditorTool.NONE
                        },
                        onDismiss = { activeTool = StoryEditorTool.NONE },
                    )
                }

                else -> Unit
            }
        }
    }
}

@Composable
private fun VideoTrimStripSection(
    frames: List<Bitmap>,
    durationMs: Long,
    sizeBytes: Long,
    trimStartFraction: Float,
    trimEndFraction: Float,
    isMuted: Boolean,
    audioLabel: String?,
    onTrimChanged: (start: Float, end: Float, startChanged: Boolean) -> Unit,
    onToggleMute: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            val stripWidthPx = constraints.maxWidth.coerceAtLeast(1).toFloat()

            // Background thumbnails row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp)
                    .padding(horizontal = 6.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xFF1A1D24)),
            ) {
                if (frames.isEmpty()) {
                    repeat(8) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .border(0.5.dp, Color.White.copy(alpha = 0.08f)),
                        )
                    }
                } else {
                    frames.forEach { bmp ->
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                        )
                    }
                }
            }

            // Left dimmed untrimmed section
            if (trimStartFraction > 0.01f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .fillMaxWidth(trimStartFraction)
                        .height(42.dp)
                        .padding(start = 6.dp)
                        .background(Color.Black.copy(alpha = 0.65f)),
                )
            }

            // Right dimmed untrimmed section
            if (trimEndFraction < 0.99f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .fillMaxWidth(1f - trimEndFraction)
                        .height(42.dp)
                        .padding(end = 6.dp)
                        .background(Color.Black.copy(alpha = 0.65f)),
                )
            }

            // White trim frame border enclosing active range
            val startPx = trimStartFraction * stripWidthPx
            val endPx = trimEndFraction * stripWidthPx
            val frameWidthDp = with(LocalDensity.current) { (endPx - startPx).coerceAtLeast(24f).toDp() }
            Box(
                modifier = Modifier
                    .offset { IntOffset(x = startPx.roundToInt(), y = 0) }
                    .width(frameWidthDp)
                    .height(42.dp)
                    .border(2.dp, Color.White, RoundedCornerShape(4.dp)),
            )

            // Left trim handle (12dp white circle inside 48dp drag target)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .offset { IntOffset(x = (startPx - 24.dp.toPx()).roundToInt(), y = 0) }
                    .size(48.dp)
                    .pointerInput(stripWidthPx, trimEndFraction) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            val delta = dragAmount.x / stripWidthPx
                            val nextStart = (trimStartFraction + delta).coerceIn(0f, trimEndFraction - 0.08f)
                            onTrimChanged(nextStart, trimEndFraction, true)
                        }
                    },
            ) {
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(Color.White),
                )
            }

            // Right trim handle (12dp white circle inside 48dp drag target)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .offset { IntOffset(x = (endPx - 24.dp.toPx()).roundToInt(), y = 0) }
                    .size(48.dp)
                    .pointerInput(stripWidthPx, trimStartFraction) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            val delta = dragAmount.x / stripWidthPx
                            val nextEnd = (trimEndFraction + delta).coerceIn(trimStartFraction + 0.08f, 1f)
                            onTrimChanged(trimStartFraction, nextEnd, false)
                        }
                    },
            ) {
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(Color.White),
                )
            }
        }

        // Speaker Mute toggle + Duration & MB readout + optional green audio label
        val trimmedDurationMs = (durationMs * (trimEndFraction - trimStartFraction)).roundToInt().toLong()
        val trimmedSizeBytes = (sizeBytes * (trimEndFraction - trimStartFraction)).roundToInt().toLong()
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            IconButton(
                onClick = onToggleMute,
                modifier = Modifier.testTag("story_editor_mute_toggle"),
            ) {
                Icon(
                    imageVector = if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                    contentDescription = if (isMuted) "Unmute video" else "Mute video",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp),
                )
            }
            Text(
                text = "${formatDurationMs(trimmedDurationMs)}  •  ${formatBytesMb(trimmedSizeBytes)}",
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
            )
            if (!audioLabel.isNullOrBlank()) {
                Spacer(Modifier.weight(1f))
                Text(
                    text = "♪ $audioLabel",
                    color = Color(0xFF22C55E),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 150.dp),
                )
            }
        }
    }
}

@Composable
private fun SmallRemoveCornerBadge(
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .offset(x = 8.dp, y = (-8).dp)
            .minimumInteractiveComponentSize()
            .size(22.dp)
            .clip(CircleShape)
            .background(Color(0xFFEF4444))
            .clickable(onClick = onRemove),
    ) {
        Icon(Icons.Filled.Close, contentDescription = "Remove layer", tint = Color.White, modifier = Modifier.size(13.dp))
    }
}

@Composable
fun EditorCircleButton(
    onClick: () -> Unit,
    active: Boolean = false,
    testTag: String,
    content: @Composable () -> Unit,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(42.dp)
            .clip(CircleShape)
            .background(if (active) Color(0xFF2563EB) else EditorCircleBg)
            .clickable(onClick = onClick)
            .testTag(testTag),
    ) {
        content()
    }
}

private fun readDisplayName(context: Context, uri: Uri): String {
    val raw = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && c.moveToFirst()) c.getString(idx) else null
        }
    }.getOrNull().orEmpty()
    val clean = raw.substringBeforeLast('.').trim()
    return clean.ifBlank { "Selected Audio" }.take(24)
}

private suspend fun loadVideoEditorMeta(
    context: Context,
    uri: Uri,
): VideoEditorMeta = withContext(Dispatchers.IO) {
    var sizeBytes = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
            val idx = c.getColumnIndex(OpenableColumns.SIZE)
            if (idx >= 0 && c.moveToFirst()) c.getLong(idx) else 0L
        } ?: 0L
    }.getOrDefault(0L)
    if (sizeBytes <= 0L) {
        sizeBytes = runCatching {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: 0L
        }.getOrDefault(0L)
    }

    val retriever = MediaMetadataRetriever()
    val frames = mutableListOf<Bitmap>()
    var durationMs = 0L
    try {
        retriever.setDataSource(context, uri)
        durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        val count = 8
        for (i in 0 until count) {
            val timeUs = if (durationMs > 0L) {
                (durationMs * 1000L * i) / count.coerceAtLeast(1)
            } else {
                0L
            }
            val raw = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            if (raw != null) {
                val thumb = Bitmap.createScaledBitmap(raw, 96, 128, true)
                if (thumb !== raw) raw.recycle()
                frames.add(thumb)
            }
        }
    } catch (_: Exception) {
    } finally {
        runCatching { retriever.release() }
    }
    VideoEditorMeta(frames = frames, durationMs = durationMs, sizeBytes = sizeBytes)
}

private fun formatDurationMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return String.format(Locale.US, "%d:%02d", min, sec)
}

private fun formatBytesMb(bytes: Long): String {
    if (bytes <= 0L) return "0.0 MB"
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb < 0.1) {
        String.format(Locale.US, "%d KB", (bytes / 1024L).coerceAtLeast(1L))
    } else {
        String.format(Locale.US, "%.1f MB", mb)
    }
}
