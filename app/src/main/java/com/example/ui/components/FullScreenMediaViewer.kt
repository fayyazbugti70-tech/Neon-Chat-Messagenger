package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.view.Surface
import android.view.TextureView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.ChatMediaHelper
import com.example.data.ChatMessage
import com.example.data.MediaCache
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileInputStream

/**
 * Full-screen dark photo & video viewer with:
 * - Header back button (←) and three-dot (⋮) menu containing Download
 * - Double-tap zoom (1x <-> 2.5x)
 * - Two-finger pinch-to-zoom (1x..4x) and pan
 * - Swipe down to dismiss with fading backdrop (when scale == 1x)
 * - Video auto-play with play/pause, seek bar, elapsed/total duration, and mute toggle
 */
@Composable
fun FullScreenMediaViewerDialog(
    db: FirebaseFirestore,
    message: ChatMessage,
    senderName: String = "",
    onDismiss: () -> Unit,
    onToast: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val isVideo = message.messageType == "VIDEO"

    var showMenu by remember { mutableStateOf(false) }
    var isDownloading by remember { mutableStateOf(false) }
    var showChrome by remember { mutableStateOf(true) }

    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    var scale by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }
    val dismissAnimY = remember { Animatable(0f) }
    var isDraggingDown by remember { mutableStateOf(false) }

    val effectiveTranslateY = if (isDraggingDown || dismissAnimY.isRunning) dismissAnimY.value else offsetY
    val dismissPxThreshold = with(density) { 120.dp.toPx() }
    val fadeRangePx = with(density) { 350.dp.toPx() }
    val backdropAlpha = if (scale <= 1.02f && effectiveTranslateY > 0f) {
        (0.96f * (1f - (effectiveTranslateY / fadeRangePx).coerceIn(0f, 0.8f))).coerceIn(0.2f, 0.96f)
    } else {
        0.96f
    }

    val animateZoomToggle: () -> Unit = {
        scope.launch {
            if (scale > 1.05f) {
                scale = 1f
                offsetX = 0f
                offsetY = 0f
                dismissAnimY.snapTo(0f)
            } else {
                scale = 2.5f
                offsetX = 0f
                offsetY = 0f
                dismissAnimY.snapTo(0f)
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
        ),
    ) {
        BackHandler { onDismiss() }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = backdropAlpha))
                .onSizeChanged { containerSize = it }
                .testTag("fullscreen_media_viewer"),
        ) {
            // Zoomable & swipe-dismissable media container
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(message.id) {
                        detectTapGestures(
                            onTap = { showChrome = !showChrome },
                            onDoubleTap = { animateZoomToggle() },
                        )
                    }
                    .pointerInput(message.id) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            var gestureScale = scale
                            var gesturePanX = offsetX
                            var gesturePanY = offsetY
                            var dragDownTotal = 0f
                            var multiTouchUsed = false

                            do {
                                val event = awaitPointerEvent()
                                val pressedCount = event.changes.count { it.pressed }
                                if (pressedCount >= 2) {
                                    multiTouchUsed = true
                                    isDraggingDown = false
                                    val zoomChange = event.calculateZoom()
                                    val panChange = event.calculatePan()
                                    val nextScale = (gestureScale * zoomChange).coerceIn(1f, 4f)
                                    gestureScale = nextScale
                                    if (nextScale > 1.01f) {
                                        val maxPanX = (containerSize.width * (nextScale - 1f)) / 2f
                                        val maxPanY = (containerSize.height * (nextScale - 1f)) / 2f
                                        gesturePanX = (gesturePanX + panChange.x).coerceIn(-maxPanX, maxPanX)
                                        gesturePanY = (gesturePanY + panChange.y).coerceIn(-maxPanY, maxPanY)
                                    } else {
                                        gesturePanX = 0f
                                        gesturePanY = 0f
                                    }
                                    scale = gestureScale
                                    offsetX = gesturePanX
                                    offsetY = gesturePanY
                                    event.changes.forEach { it.consume() }
                                } else if (pressedCount == 1 && !multiTouchUsed) {
                                    val change = event.changes.firstOrNull() ?: continue
                                    val pan = event.calculatePan()
                                    if (scale > 1.02f) {
                                        val maxPanX = (containerSize.width * (scale - 1f)) / 2f
                                        val maxPanY = (containerSize.height * (scale - 1f)) / 2f
                                        gesturePanX = (gesturePanX + pan.x).coerceIn(-maxPanX, maxPanX)
                                        gesturePanY = (gesturePanY + pan.y).coerceIn(-maxPanY, maxPanY)
                                        offsetX = gesturePanX
                                        offsetY = gesturePanY
                                        if (pan != Offset.Zero) change.consume()
                                    } else if (pan.y > 0f || dragDownTotal > 0f) {
                                        // Swipe down to close
                                        dragDownTotal = (dragDownTotal + pan.y).coerceAtLeast(0f)
                                        isDraggingDown = true
                                        scope.launch { dismissAnimY.snapTo(dragDownTotal) }
                                        change.consume()
                                    }
                                }
                            } while (event.changes.any { it.pressed })

                            if (isDraggingDown) {
                                isDraggingDown = false
                                if (dragDownTotal > dismissPxThreshold && scale <= 1.02f) {
                                    onDismiss()
                                } else {
                                    scope.launch {
                                        dismissAnimY.animateTo(0f, animationSpec = tween(200))
                                    }
                                }
                            }
                        }
                    }
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offsetX
                        translationY = effectiveTranslateY
                    },
                contentAlignment = Alignment.Center,
            ) {
                if (isVideo) {
                    ChatFullscreenVideoPlayer(
                        db = db,
                        message = message,
                        showControls = showChrome,
                    )
                } else {
                    val localBytes = message.localPendingMediaBytes
                    if (localBytes != null && message.mediaDocPath.isBlank() && message.imageUrl.isBlank()) {
                        val bmp = remember(localBytes) {
                            BitmapFactory.decodeByteArray(localBytes, 0, localBytes.size)
                        }
                        if (bmp != null) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Full screen photo",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    } else {
                        VersionedRemoteImage(
                            db = db,
                            imageUrl = message.imageUrl,
                            mediaDocPath = message.mediaDocPath,
                            mediaVersion = message.mediaVersion,
                            updatedAtMillis = message.createdAt?.toDate()?.time ?: 0L,
                            contentDescription = "Full screen photo",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }

            // Top overlay header bar (← Back + optional title + ⋮ Download menu)
            AnimatedVisibility(
                visible = showChrome,
                enter = fadeIn(tween(150)),
                exit = fadeOut(tween(150)),
                modifier = Modifier.align(Alignment.TopCenter),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color(0xB8000000), Color.Transparent)
                            )
                        )
                        .statusBarsPadding()
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f),
                    ) {
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("media_viewer_back"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Close viewer",
                                tint = Color.White,
                                modifier = Modifier.size(26.dp),
                            )
                        }
                        if (senderName.isNotBlank()) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Column {
                                Text(
                                    text = senderName,
                                    color = Color.White,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (message.text.isNotBlank()) {
                                    Text(
                                        text = message.text,
                                        color = Color.White.copy(alpha = 0.78f),
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }

                    Box {
                        IconButton(
                            onClick = { showMenu = true },
                            enabled = !isDownloading,
                            modifier = Modifier.testTag("media_viewer_menu"),
                        ) {
                            if (isDownloading) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(20.dp),
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.MoreVert,
                                    contentDescription = "Media options",
                                    tint = Color.White,
                                    modifier = Modifier.size(26.dp),
                                )
                            }
                        }
                        DropdownMenu(
                            expanded = showMenu,
                            onDismissRequest = { showMenu = false },
                            shape = RoundedCornerShape(10.dp),
                            containerColor = Color(0xFF222222),
                        ) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "Download",
                                        color = Color.White,
                                        fontSize = 15.sp,
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.Download,
                                        contentDescription = null,
                                        tint = Color.White,
                                    )
                                },
                                colors = MenuDefaults.itemColors(
                                    textColor = Color.White,
                                    leadingIconColor = Color.White,
                                ),
                                modifier = Modifier.testTag("media_viewer_download"),
                                onClick = {
                                    showMenu = false
                                    isDownloading = true
                                    scope.launch {
                                        val res = ChatMediaHelper.saveChatMediaToDevice(context, db, message)
                                        isDownloading = false
                                        res.onSuccess { msg -> onToast(msg) }
                                            .onFailure { err -> onToast(err.message ?: "Download failed.") }
                                    }
                                },
                            )
                        }
                    }
                }
            }

            // Caption footer for photos (when caption is present and chrome visible)
            if (!isVideo && message.text.isNotBlank()) {
                AnimatedVisibility(
                    visible = showChrome,
                    enter = fadeIn(tween(150)),
                    exit = fadeOut(tween(150)),
                    modifier = Modifier.align(Alignment.BottomCenter),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(Color.Transparent, Color(0xB8000000))
                                )
                            )
                            .navigationBarsPadding()
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                    ) {
                        Text(
                            text = message.text,
                            color = Color.White,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ChatFullscreenVideoPlayer(
    db: FirebaseFirestore,
    message: ChatMessage,
    showControls: Boolean,
) {
    val context = LocalContext.current
    val updatedMs = message.createdAt?.toDate()?.time ?: 0L
    var resolvedUri by remember(message.id, message.imageUrl, message.mediaDocPath) {
        mutableStateOf<Uri?>(message.imageUrl.takeIf { it.isNotBlank() }?.let { Uri.parse(it) })
    }
    var isLoading by remember(message.id) { mutableStateOf(resolvedUri == null) }
    var loadError by remember(message.id) { mutableStateOf<String?>(null) }
    var retryNonce by remember { mutableIntStateOf(0) }

    LaunchedEffect(message.id, message.imageUrl, message.mediaDocPath, retryNonce) {
        if (message.imageUrl.isNotBlank()) {
            resolvedUri = Uri.parse(message.imageUrl)
            isLoading = false
            loadError = null
            return@LaunchedEffect
        }
        if (message.mediaDocPath.isBlank()) {
            isLoading = false
            loadError = "Video unavailable."
            return@LaunchedEffect
        }
        isLoading = true
        loadError = null
        val file = MediaCache.loadVideoFile(
            context = context,
            db = db,
            docPath = message.mediaDocPath,
            mediaVersion = message.mediaVersion,
            updatedAtMillis = updatedMs,
            forceRefresh = retryNonce > 0,
        )
        if (file != null) {
            resolvedUri = Uri.fromFile(file)
            isLoading = false
        } else {
            loadError = "Could not load video."
            isLoading = false
        }
    }

    when {
        isLoading -> {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CircularProgressIndicator(color = Color.White)
                Text("Loading video…", color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.bodySmall)
            }
        }
        loadError != null -> {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(loadError.orEmpty(), color = Color.White, style = MaterialTheme.typography.bodyMedium)
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color.White.copy(alpha = 0.16f),
                    modifier = Modifier.clickable { retryNonce++ },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Text("Retry", color = Color.White, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        resolvedUri != null -> {
            InteractiveVideoSurface(
                videoUri = resolvedUri!!,
                showControls = showControls,
                caption = message.text,
            )
        }
    }
}

@Composable
private fun InteractiveVideoSurface(
    videoUri: Uri,
    showControls: Boolean,
    caption: String,
) {
    var playerRef by remember { mutableStateOf<MediaPlayer?>(null) }
    var surfaceRef by remember { mutableStateOf<Surface?>(null) }
    var textureRef by remember { mutableStateOf<TextureView?>(null) }
    var isPrepared by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(false) }
    var isMuted by remember { mutableStateOf(false) }
    var durationMs by remember { mutableIntStateOf(0) }
    var positionMs by remember { mutableIntStateOf(0) }
    var isSeeking by remember { mutableStateOf(false) }
    var seekValue by remember { mutableFloatStateOf(0f) }
    var videoW by remember { mutableIntStateOf(0) }
    var videoH by remember { mutableIntStateOf(0) }
    var isReleased by remember { mutableStateOf(false) }

    fun applyFitTransform(tv: TextureView, vw: Int, vh: Int) {
        val viewW = tv.width.toFloat()
        val viewH = tv.height.toFloat()
        if (viewW <= 0f || viewH <= 0f || vw <= 0 || vh <= 0) return
        val videoRatio = vw.toFloat() / vh.toFloat()
        val viewRatio = viewW / viewH
        val scaleX: Float
        val scaleY: Float
        if (videoRatio > viewRatio) {
            scaleX = 1f
            scaleY = viewRatio / videoRatio
        } else {
            scaleX = videoRatio / viewRatio
            scaleY = 1f
        }
        val matrix = Matrix().apply {
            setScale(scaleX, scaleY, viewW / 2f, viewH / 2f)
        }
        tv.setTransform(matrix)
    }

    fun releaseSafely() {
        isReleased = true
        isPrepared = false
        isPlaying = false
        runCatching {
            playerRef?.setOnPreparedListener(null)
            playerRef?.setOnCompletionListener(null)
            playerRef?.setOnErrorListener(null)
            playerRef?.setOnVideoSizeChangedListener(null)
            playerRef?.stop()
        }
        runCatching { playerRef?.release() }
        playerRef = null
        runCatching { surfaceRef?.release() }
        surfaceRef = null
    }

    LaunchedEffect(isPrepared, isPlaying, isSeeking) {
        while (isPrepared && !isReleased) {
            val mp = playerRef
            if (mp != null && !isSeeking) {
                runCatching {
                    positionMs = mp.currentPosition.coerceAtLeast(0)
                    durationMs = mp.duration.coerceAtLeast(0)
                    isPlaying = mp.isPlaying
                }
            }
            delay(200L)
        }
    }

    LaunchedEffect(isMuted) {
        val vol = if (isMuted) 0f else 1f
        runCatching { playerRef?.setVolume(vol, vol) }
    }

    DisposableEffect(videoUri) {
        onDispose {
            releaseSafely()
            textureRef = null
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            factory = { ctx ->
                TextureView(ctx).apply {
                    isOpaque = false
                    surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                        override fun onSurfaceTextureAvailable(st: SurfaceTexture, width: Int, height: Int) {
                            releaseSafely()
                            isReleased = false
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
                                    videoUri.scheme == "http" || videoUri.scheme == "https" -> mp.setDataSource(videoUri.toString())
                                    videoUri.scheme == "file" && !videoUri.path.isNullOrBlank() -> {
                                        FileInputStream(File(videoUri.path!!)).use { fis ->
                                            mp.setDataSource(fis.fd)
                                        }
                                    }
                                    else -> mp.setDataSource(ctx, videoUri)
                                }
                                mp.isLooping = false
                                mp.setOnVideoSizeChangedListener { active, w, h ->
                                    if (isReleased || active !== playerRef) return@setOnVideoSizeChangedListener
                                    videoW = w
                                    videoH = h
                                    applyFitTransform(this@apply, w, h)
                                }
                                mp.setOnPreparedListener { prepared ->
                                    if (isReleased || prepared !== playerRef) return@setOnPreparedListener
                                    isPrepared = true
                                    durationMs = prepared.duration.coerceAtLeast(0)
                                    videoW = prepared.videoWidth
                                    videoH = prepared.videoHeight
                                    applyFitTransform(this@apply, videoW, videoH)
                                    val vol = if (isMuted) 0f else 1f
                                    prepared.setVolume(vol, vol)
                                    prepared.start()
                                    isPlaying = true
                                }
                                mp.setOnCompletionListener {
                                    isPlaying = false
                                    positionMs = durationMs
                                }
                                mp.setOnErrorListener { _, _, _ ->
                                    isPlaying = false
                                    true
                                }
                                mp.prepareAsync()
                            } catch (_: Exception) {
                                isPlaying = false
                            }
                        }

                        override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, width: Int, height: Int) {
                            if (videoW > 0 && videoH > 0) applyFitTransform(this@apply, videoW, videoH)
                        }

                        override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                            releaseSafely()
                            return true
                        }

                        override fun onSurfaceTextureUpdated(st: SurfaceTexture) = Unit
                    }
                }
            },
            modifier = Modifier.fillMaxSize(),
        )

        // Centered Play / Pause button
        AnimatedVisibility(
            visible = showControls || !isPlaying,
            enter = fadeIn(tween(150)),
            exit = fadeOut(tween(150)),
            modifier = Modifier.align(Alignment.Center),
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(Color(0x99000000))
                    .clickable(enabled = isPrepared) {
                        val mp = playerRef ?: return@clickable
                        runCatching {
                            if (mp.isPlaying) {
                                mp.pause()
                                isPlaying = false
                            } else {
                                if (durationMs > 0 && mp.currentPosition >= durationMs - 200) {
                                    mp.seekTo(0)
                                }
                                mp.start()
                                isPlaying = true
                            }
                        }
                    }
                    .testTag("video_viewer_play_pause"),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = if (isPlaying) "Pause video" else "Play video",
                    tint = Color.White,
                    modifier = Modifier.size(36.dp),
                )
            }
        }

        // Bottom controls bar
        AnimatedVisibility(
            visible = showControls,
            enter = fadeIn(tween(150)),
            exit = fadeOut(tween(150)),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color(0xCC000000))
                        )
                    )
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (caption.isNotBlank()) {
                    Text(
                        text = caption,
                        color = Color.White,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(bottom = 2.dp),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val currentSec = ((if (isSeeking) seekValue.toInt() else positionMs) / 1000).coerceAtLeast(0)
                    val totalSec = (durationMs / 1000).coerceAtLeast(0)
                    Text(
                        text = "%d:%02d".format(currentSec / 60, currentSec % 60),
                        color = Color.White,
                        fontSize = 12.sp,
                    )
                    Slider(
                        value = if (durationMs > 0) {
                            (if (isSeeking) seekValue else positionMs.toFloat()).coerceIn(0f, durationMs.toFloat())
                        } else 0f,
                        onValueChange = { v ->
                            isSeeking = true
                            seekValue = v
                        },
                        onValueChangeFinished = {
                            val target = seekValue.toInt()
                            runCatching { playerRef?.seekTo(target) }
                            positionMs = target
                            isSeeking = false
                        },
                        valueRange = 0f..(durationMs.toFloat().coerceAtLeast(1f)),
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = WhatsAppGreen,
                            inactiveTrackColor = Color.White.copy(alpha = 0.35f),
                        ),
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "%d:%02d".format(totalSec / 60, totalSec % 60),
                        color = Color.White,
                        fontSize = 12.sp,
                    )
                    IconButton(
                        onClick = { isMuted = !isMuted },
                        modifier = Modifier.testTag("video_viewer_mute_toggle"),
                    ) {
                        Icon(
                            imageVector = if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = if (isMuted) "Unmute" else "Mute",
                            tint = Color.White,
                        )
                    }
                }
            }
        }
    }
}

/**
 * In-chat Video thumbnail bubble with centered play button overlay and duration pill.
 */
@Composable
fun ChatVideoThumbnail(
    db: FirebaseFirestore,
    message: ChatMessage,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val updatedMs = message.createdAt?.toDate()?.time ?: 0L
    var thumb by remember(message.id, message.mediaDocPath, message.imageUrl) {
        mutableStateOf<Bitmap?>(null)
    }

    LaunchedEffect(message.id, message.mediaDocPath) {
        if (message.mediaDocPath.isNotBlank()) {
            val f = MediaCache.loadVideoFile(
                context = context,
                db = db,
                docPath = message.mediaDocPath,
                mediaVersion = message.mediaVersion,
                updatedAtMillis = updatedMs,
            )
            if (f != null) {
                thumb = ChatMediaHelper.extractVideoThumbnail(f)
            }
        }
    }

    val durLabel = if (message.audioDurationSec > 0L) {
        "%d:%02d".format(message.audioDurationSec / 60, message.audioDurationSec % 60)
    } else ""

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(Color(0xFF111827))
            .clickable(onClick = onTap)
            .testTag("chat_video_bubble_${message.id}"),
        contentAlignment = Alignment.Center,
    ) {
        if (thumb != null) {
            Image(
                bitmap = thumb!!.asImageBitmap(),
                contentDescription = "Video thumbnail",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0x38000000)),
        )
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(CircleShape)
                .background(Color(0xB3000000)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.PlayArrow,
                contentDescription = "Play video",
                tint = Color.White,
                modifier = Modifier.size(30.dp),
            )
        }
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = Color(0xA6000000),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(8.dp),
        ) {
            Text(
                text = if (durLabel.isNotBlank()) "🎥 Video • $durLabel" else "🎥 Video",
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            )
        }
    }
}
