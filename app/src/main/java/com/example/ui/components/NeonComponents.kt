package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.imageLoader
import coil.memory.MemoryCache
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.example.data.AppBanner
import com.example.data.ConnectionState
import com.example.data.MediaCache
import com.example.data.UserProfile
import com.example.data.buildMediaCacheKey
import com.example.data.buildVersionedUrl
import com.example.ui.theme.AvatarPalette
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonIndigo
import com.example.ui.theme.OnlineGreen
import com.example.ui.theme.PlusJakartaSans
import com.example.ui.theme.SeenGray
import com.example.ui.theme.WarningAmber
import com.google.firebase.firestore.FirebaseFirestore

@Composable
fun NeonPlaneEmblem(
    size: Dp = 88.dp,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        // Back swoosh orbit
        rotate(degrees = -18f, pivot = Offset(w * 0.5f, h * 0.56f)) {
            drawArc(
                brush = Brush.linearGradient(colors = listOf(Color(0xFF00A8FF), Color(0xFF0066FF))),
                startAngle = 155f,
                sweepAngle = 215f,
                useCenter = false,
                topLeft = Offset(w * 0.04f, h * 0.36f),
                size = Size(w * 0.92f, h * 0.36f),
                style = Stroke(width = w * 0.055f, cap = StrokeCap.Round),
            )
        }
        val tip = Offset(w * 0.86f, h * 0.14f)
        val leftWing = Offset(w * 0.14f, h * 0.45f)
        val foldTop = Offset(w * 0.42f, h * 0.56f)
        val foldBottom = Offset(w * 0.46f, h * 0.78f)
        val foldInner = Offset(w * 0.56f, h * 0.62f)
        val rightWing = Offset(w * 0.72f, h * 0.73f)

        drawPath(
            Path().apply { moveTo(tip.x, tip.y); lineTo(leftWing.x, leftWing.y); lineTo(foldTop.x, foldTop.y); close() },
            brush = Brush.linearGradient(colors = listOf(Color(0xFF33B5FF), Color(0xFF0077FF)), start = leftWing, end = tip),
        )
        drawPath(
            Path().apply { moveTo(tip.x, tip.y); lineTo(foldTop.x, foldTop.y); lineTo(foldBottom.x, foldBottom.y); close() },
            color = Color(0xFF0047B3),
        )
        drawPath(
            Path().apply { moveTo(tip.x, tip.y); lineTo(foldInner.x, foldInner.y); lineTo(rightWing.x, rightWing.y); close() },
            brush = Brush.linearGradient(colors = listOf(Color(0xFF0099FF), Color(0xFF005FCC)), start = tip, end = rightWing),
        )
        // Front swoosh arc
        rotate(degrees = -18f, pivot = Offset(w * 0.5f, h * 0.56f)) {
            drawArc(
                brush = Brush.linearGradient(colors = listOf(Color(0xFF0066FF), Color(0xFF33BBFF))),
                startAngle = 15f,
                sweepAngle = 155f,
                useCenter = false,
                topLeft = Offset(w * 0.04f, h * 0.36f),
                size = Size(w * 0.92f, h * 0.36f),
                style = Stroke(width = w * 0.056f, cap = StrokeCap.Round),
            )
        }
    }
}

@Composable
fun NeonWordmark(fontSize: TextUnit = 24.sp, modifier: Modifier = Modifier) {
    val onSurface = MaterialTheme.colorScheme.onBackground
    val primary = MaterialTheme.colorScheme.primary
    Text(
        text = buildAnnotatedString {
            withStyle(SpanStyle(color = onSurface, fontFamily = PlusJakartaSans, fontWeight = FontWeight.ExtraBold)) {
                append("Neon")
            }
            withStyle(SpanStyle(color = primary, fontFamily = PlusJakartaSans, fontWeight = FontWeight.ExtraBold)) {
                append("Chat")
            }
        },
        fontSize = fontSize,
        letterSpacing = (-0.8).sp,
        modifier = modifier,
    )
}

@Composable
fun NeonBubbleLogo(
    size: Dp = 44.dp,
    modifier: Modifier = Modifier,
) {
    Canvas(
        modifier = modifier
            .size(size)
            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen),
    ) {
        val w = this.size.width
        val h = this.size.height
        val cx = w * 0.52f
        val cy = h * 0.49f
        val r = w * 0.415f

        // 1) Crisp solid white circular speech bubble with rounded bottom-left tail
        val tailPath = Path().apply {
            moveTo(cx - r * 0.88f, cy + r * 0.36f)
            lineTo(cx - r * 0.99f, cy + r * 0.94f)
            quadraticTo(
                cx - r * 1.00f, cy + r * 1.03f,
                cx - r * 0.90f, cy + r * 0.99f,
            )
            lineTo(cx - r * 0.36f, cy + r * 0.83f)
            close()
        }
        drawCircle(
            color = Color.White,
            radius = r,
            center = Offset(cx, cy),
        )
        drawPath(path = tailPath, color = Color.White)
        drawPath(
            path = tailPath,
            color = Color.White,
            style = Stroke(
                width = w * 0.04f,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            ),
        )

        // 2) Tilted paper airplane cutout inside the bubble (shows header background cleanly)
        val planePath = Path().apply {
            // Nose tip (top-right)
            moveTo(cx + r * 0.55f, cy - r * 0.47f)
            // Left wing tip
            lineTo(cx - r * 0.67f, cy - r * 0.02f)
            // Inner wing crease
            lineTo(cx - r * 0.34f, cy + r * 0.14f)
            // Fuselage keel bottom
            lineTo(cx - r * 0.21f, cy + r * 0.54f)
            // Rear inner fold notch
            lineTo(cx - r * 0.02f, cy + r * 0.32f)
            // Lower-right wing tip
            lineTo(cx + r * 0.30f, cy + r * 0.55f)
            close()
        }
        drawPath(
            path = planePath,
            color = Color.Transparent,
            blendMode = BlendMode.Clear,
        )
        drawPath(
            path = planePath,
            color = Color.Transparent,
            style = Stroke(
                width = w * 0.042f,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            ),
            blendMode = BlendMode.Clear,
        )

        // 3) Crisp white inner wing fold crease line matching the paper plane silhouette
        val creasePath = Path().apply {
            moveTo(cx - r * 0.35f, cy + r * 0.15f)
            lineTo(cx + r * 0.30f, cy - r * 0.29f)
            lineTo(cx - r * 0.12f, cy + r * 0.26f)
            lineTo(cx - r * 0.21f, cy + r * 0.53f)
        }
        drawPath(
            path = creasePath,
            color = Color.White,
            style = Stroke(
                width = (w * 0.032f).coerceAtLeast(1.4f),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            ),
        )
    }
}

@Composable
fun NeonChatHeaderWordmark(
    fontSize: TextUnit = 25.sp,
    modifier: Modifier = Modifier,
) {
    Text(
        text = buildAnnotatedString {
            withStyle(
                SpanStyle(
                    color = Color.White,
                    fontFamily = PlusJakartaSans,
                    fontWeight = FontWeight.ExtraBold,
                )
            ) {
                append("Neon ")
            }
            withStyle(
                SpanStyle(
                    color = Color(0xFFFFFB00),
                    fontFamily = PlusJakartaSans,
                    fontWeight = FontWeight.ExtraBold,
                    fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
                )
            ) {
                append("Chat")
            }
        },
        fontSize = fontSize,
        letterSpacing = 0.2.sp,
        maxLines = 1,
        softWrap = false,
        modifier = modifier,
    )
}

/**
 * Loads either a cache-busted HTTPS URL or a versioned Firestore compressed media document.
 * Automatically evicts previous cache keys when mediaVersion/updatedAt changes.
 */
@Composable
fun VersionedRemoteImage(
    db: FirebaseFirestore,
    imageUrl: String,
    mediaDocPath: String,
    mediaVersion: Long,
    updatedAtMillis: Long,
    contentDescription: String?,
    contentScale: ContentScale = ContentScale.Crop,
    modifier: Modifier = Modifier,
    fallback: @Composable () -> Unit = {},
) {
    val context = LocalContext.current
    val sourceKey = mediaDocPath.ifBlank { imageUrl }
    val versionKey = buildMediaCacheKey(sourceKey, mediaVersion, updatedAtMillis)
    var decodedBitmap by remember(versionKey) { mutableStateOf<Bitmap?>(null) }
    var attemptedMediaLoad by remember(versionKey) { mutableStateOf(false) }

    LaunchedEffect(sourceKey, mediaVersion, updatedAtMillis) {
        if (sourceKey.isNotBlank()) {
            CoilVersionRegistry.evictIfUpdated(context, sourceKey, versionKey)
        }
        if (mediaDocPath.isNotBlank()) {
            val retryDelays = longArrayOf(0L, 2_000L, 5_000L, 10_000L)
            for (delayMs in retryDelays) {
                if (delayMs > 0L) kotlinx.coroutines.delay(delayMs)
                val loaded = MediaCache.loadMediaBlob(context, db, mediaDocPath, mediaVersion, updatedAtMillis)
                if (loaded != null) {
                    decodedBitmap = loaded
                    attemptedMediaLoad = true
                    break
                }
                attemptedMediaLoad = true
            }
        }
    }

    Crossfade(targetState = Triple(imageUrl, decodedBitmap, versionKey), animationSpec = tween(220), label = "img_swap") { (url, bmp, key) ->
        when {
            url.isNotBlank() -> {
                val versionedUrl = buildVersionedUrl(url, mediaVersion, updatedAtMillis)
                val request = ImageRequest.Builder(context)
                    .data(versionedUrl)
                    .memoryCacheKey(key)
                    .diskCacheKey(key)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .crossfade(true)
                    .build()
                AsyncImage(
                    model = request,
                    contentDescription = contentDescription,
                    contentScale = contentScale,
                    modifier = modifier,
                )
            }
            bmp != null -> {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = contentDescription,
                    contentScale = contentScale,
                    modifier = modifier,
                )
            }
            attemptedMediaLoad || mediaDocPath.isBlank() -> fallback()
            else -> Box(modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant))
        }
    }
}

@Composable
fun LiveUserAvatar(
    db: FirebaseFirestore,
    profile: UserProfile?,
    fallbackName: String = "?",
    size: Dp = 48.dp,
    showOnlineDot: Boolean = false,
    viewerUid: String? = null,
    isAdminViewer: Boolean = false,
    isMutualBlocked: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val fallbackSource = profile?.displayName?.ifBlank { null }
        ?: fallbackName.ifBlank { null }
        ?: profile?.username?.ifBlank { null }
        ?: profile?.email?.ifBlank { null }
        ?: ""
    val name = fallbackSource.ifBlank { "?" }
    val initials = name.removePrefix("@").trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.take(2)
        .joinToString("") { it.first().uppercaseChar().toString() }.ifEmpty { "?" }
    val colorIdx = (profile?.resolvedUid ?: name).hashCode().and(0x7fffffff) % AvatarPalette.size
    val pair = AvatarPalette[colorIdx]
    val canViewPhoto = !isMutualBlocked && (profile?.isProfileVisibleTo(viewerUid, isAdminViewer) ?: true)
    val shouldShowNeutralHidden = profile != null && !canViewPhoto
    val canViewOnline = !isMutualBlocked && (profile?.isOnlineVisibleTo(viewerUid, isAdminViewer) ?: false)

    Box(modifier = modifier.size(size)) {
        when {
            shouldShowNeutralHidden -> {
                NeutralPlaceholderAvatar(
                    size = size,
                    contentDescription = "Hidden profile avatar",
                )
            }
            canViewPhoto -> {
                VersionedRemoteImage(
                    db = db,
                    imageUrl = profile?.avatarUrl.orEmpty(),
                    mediaDocPath = profile?.avatarMediaPath.orEmpty(),
                    mediaVersion = profile?.avatarMediaVersion ?: 0L,
                    updatedAtMillis = if ((profile?.avatarMediaVersion ?: 0L) > 0L) 0L else (profile?.avatarUpdatedMillis ?: 0L),
                    contentDescription = "$name avatar",
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape),
                    fallback = {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                                .background(pair.first),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = initials,
                                color = pair.second,
                                fontFamily = PlusJakartaSans,
                                fontWeight = FontWeight.Bold,
                                fontSize = (size.value * 0.36f).sp,
                            )
                        }
                    },
                )
            }
            else -> {
                NeutralPlaceholderAvatar(
                    size = size,
                    contentDescription = "Default profile avatar",
                )
            }
        }
        if (showOnlineDot && canViewOnline) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size((size * 0.28f).coerceAtLeast(11.dp))
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(2.dp)
                    .clip(CircleShape)
                    .background(OnlineGreen),
            )
        }
    }
}

@Composable
fun NeutralPlaceholderAvatar(
    size: Dp,
    contentDescription: String = "Hidden profile avatar",
    modifier: Modifier = Modifier,
) {
    val bg = MaterialTheme.colorScheme.surfaceVariant
    val fg = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(bg),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Filled.Person,
            contentDescription = contentDescription,
            tint = fg,
            modifier = Modifier.size(size * 0.58f),
        )
    }
}

val StoryRainbowColors = listOf(
    Color(0xFFFF0000),
    Color(0xFFFF7F00),
    Color(0xFFFFFF00),
    Color(0xFF00FF00),
    Color(0xFF00BFFF),
    Color(0xFF4B0082),
    Color(0xFFEE82EE),
    Color(0xFFFF0000),
)

val StorySeenRingColors = listOf(
    Color(0xFF475569),
    Color(0xFF94A3B8),
    Color(0xFF38BDF8),
    Color(0xFF64748B),
    Color(0xFF475569),
)

@Composable
fun StoryRainbowRing(
    size: Dp = 64.dp,
    strokeWidth: Dp = 3.dp,
    active: Boolean = true,
    seen: Boolean = false,
    content: @Composable () -> Unit,
) {
    val angle = if (active) {
        val infiniteTransition = rememberInfiniteTransition(label = "story_ring_spin")
        val animatedAngle by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = if (seen) 5200 else 3200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "story_ring_angle",
        )
        animatedAngle
    } else {
        0f
    }

    Box(
        modifier = Modifier.size(size),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = strokeWidth.toPx()
            val radius = (this.size.minDimension - strokePx) / 2f
            when {
                active && !seen -> {
                    rotate(degrees = angle) {
                        drawCircle(
                            brush = Brush.sweepGradient(colors = StoryRainbowColors),
                            style = Stroke(width = strokePx),
                            radius = radius,
                        )
                    }
                }
                active && seen -> {
                    rotate(degrees = angle) {
                        drawCircle(
                            brush = Brush.sweepGradient(colors = StorySeenRingColors),
                            style = Stroke(width = strokePx),
                            radius = radius,
                        )
                    }
                }
                else -> {
                    drawCircle(
                        color = Color(0xFF272C38),
                        style = Stroke(width = strokePx),
                        radius = radius,
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(strokeWidth + 2.5.dp)
                .clip(CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            content()
        }
    }
}

@Composable
fun StoryRingAvatar(
    db: FirebaseFirestore,
    profile: UserProfile?,
    fallbackName: String,
    seen: Boolean,
    size: Dp = 62.dp,
    viewerUid: String? = null,
    onClick: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(size + 14.dp)
            .clickable(onClick = onClick),
    ) {
        StoryRainbowRing(
            size = size + 6.dp,
            strokeWidth = 3.dp,
            active = true,
            seen = seen,
        ) {
            LiveUserAvatar(
                db = db,
                profile = profile,
                fallbackName = fallbackName,
                size = size - 4.dp,
                viewerUid = viewerUid,
                isAdminViewer = false,
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = profile?.displayName?.ifBlank { fallbackName } ?: fallbackName,
            style = MaterialTheme.typography.labelSmall,
            color = if (seen) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun VersionedBannerCard(
    db: FirebaseFirestore,
    banner: AppBanner?,
    modifier: Modifier = Modifier,
) {
    if (banner == null || !banner.active) return
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 2.dp,
        modifier = modifier
            .fillMaxWidth()
            .height(140.dp),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            VersionedRemoteImage(
                db = db,
                imageUrl = banner.imageUrl,
                mediaDocPath = banner.mediaDocPath,
                mediaVersion = banner.mediaVersion,
                updatedAtMillis = banner.updatedMillis,
                contentDescription = banner.title,
                modifier = Modifier.fillMaxSize(),
                fallback = {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.linearGradient(
                                    listOf(Color(0xFF0A2A43), Color(0xFF312E81), Color(0xFF0891B2))
                                )
                            )
                    )
                },
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f))
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(16.dp),
            ) {
                if (banner.title.isNotBlank()) {
                    Text(
                        text = banner.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (banner.subtitle.isNotBlank()) {
                    Text(
                        text = banner.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.85f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
fun OfflineStatusStrip(connectionState: ConnectionState) {
    AnimatedVisibility(visible = connectionState != ConnectionState.CONNECTED) {
        val isOffline = connectionState == ConnectionState.OFFLINE
        val bg = if (isOffline) Color(0xFF7F1D1D) else Color(0xFF78350F)
        val icon = if (isOffline) Icons.Filled.CloudOff else Icons.Filled.Sync
        val label = if (isOffline) "Offline — messages queued for auto-send" else "Reconnecting to Neon Chat…"
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = bg,
                tonalElevation = 4.dp,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(icon, contentDescription = null, tint = if (isOffline) Color.White else WarningAmber, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(text = label, style = MaterialTheme.typography.labelSmall, color = Color.White)
                }
            }
        }
    }
}

private object CoilVersionRegistry {
    private val lastKeyBySource = mutableMapOf<String, String>()

    @OptIn(coil.annotation.ExperimentalCoilApi::class)
    @Synchronized
    fun evictIfUpdated(context: android.content.Context, sourceKey: String, newKey: String) {
        val prevKey = lastKeyBySource[sourceKey]
        if (prevKey != null && prevKey != newKey) {
            runCatching {
                context.imageLoader.memoryCache?.remove(MemoryCache.Key(prevKey))
                context.imageLoader.diskCache?.remove(prevKey)
            }
        }
        lastKeyBySource[sourceKey] = newKey
    }
}

@Composable
fun BlueTickBadge(
    size: Dp = 16.dp,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        drawCircle(
            color = Color(0xFF1D9BF0),
            radius = w * 0.5f,
            center = Offset(w * 0.5f, h * 0.5f),
        )
        val checkPath = Path().apply {
            // Perfectly straight, optically centered 45° symmetrical checkmark
            moveTo(w * 0.27f, h * 0.50f)
            lineTo(w * 0.43f, h * 0.66f)
            lineTo(w * 0.74f, h * 0.35f)
        }
        drawPath(
            path = checkPath,
            color = Color.White,
            style = Stroke(
                width = (w * 0.145f).coerceAtLeast(1.4f),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            ),
        )
    }
}


