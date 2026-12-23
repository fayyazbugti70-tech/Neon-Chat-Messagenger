package com.example.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ImageCompressor
import com.example.data.UserProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import androidx.compose.ui.graphics.ColorMatrix as ComposeColorMatrix

enum class StoryEditorTool {
    NONE,
    PEN,
    TEXT,
    STICKER,
    MUSIC,
    FILTER,
    CROP,
    MENTION,
}

enum class StoryFontStyle(
    val label: String,
    val fontFamily: FontFamily,
    val weight: FontWeight,
    val italic: Boolean = false,
) {
    MODERN("Modern", FontFamily.SansSerif, FontWeight.Bold),
    CLASSIC("Serif", FontFamily.Serif, FontWeight.SemiBold),
    HEAVY("Heavy", FontFamily.SansSerif, FontWeight.ExtraBold),
    MONO("Mono", FontFamily.Monospace, FontWeight.Bold),
    SCRIPT("Cursive", FontFamily.Cursive, FontWeight.Bold, italic = true),
}

enum class StoryFilterPreset(
    val label: String,
    val matrix: FloatArray?,
) {
    ORIGINAL("Original", null),
    VIVID(
        "Vivid",
        floatArrayOf(
            1.22f, 0f, 0f, 0f, -10f,
            0f, 1.22f, 0f, 0f, -10f,
            0f, 0f, 1.22f, 0f, -10f,
            0f, 0f, 0f, 1f, 0f,
        ),
    ),
    WARM(
        "Warm",
        floatArrayOf(
            1.14f, 0.04f, 0f, 0f, 10f,
            0f, 1.04f, 0f, 0f, 4f,
            0f, 0f, 0.88f, 0f, -6f,
            0f, 0f, 0f, 1f, 0f,
        ),
    ),
    COOL(
        "Cool",
        floatArrayOf(
            0.90f, 0f, 0.04f, 0f, -4f,
            0f, 1.03f, 0.04f, 0f, 2f,
            0f, 0.06f, 1.18f, 0f, 12f,
            0f, 0f, 0f, 1f, 0f,
        ),
    ),
    FADE(
        "Fade",
        floatArrayOf(
            0.92f, 0.06f, 0.06f, 0f, 18f,
            0.05f, 0.92f, 0.05f, 0f, 18f,
            0.05f, 0.05f, 0.94f, 0f, 22f,
            0f, 0f, 0f, 1f, 0f,
        ),
    ),
    BW(
        "B&W",
        floatArrayOf(
            0.33f, 0.59f, 0.08f, 0f, 0f,
            0.33f, 0.59f, 0.08f, 0f, 0f,
            0.33f, 0.59f, 0.08f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f,
        ),
    ),
    NOIR(
        "Noir",
        floatArrayOf(
            0.42f, 0.72f, 0.10f, 0f, -24f,
            0.42f, 0.72f, 0.10f, 0f, -24f,
            0.42f, 0.72f, 0.10f, 0f, -24f,
            0f, 0f, 0f, 1f, 0f,
        ),
    ),
}

fun StoryFilterPreset.toComposeColorFilter(): ColorFilter? =
    matrix?.let { ColorFilter.colorMatrix(ComposeColorMatrix(it)) }

data class StoryPenStroke(
    val id: Long,
    val points: List<Offset>,
    val color: Color,
    val widthRatio: Float,
)

data class StoryTextLayer(
    val id: Long,
    val text: String,
    val xFraction: Float = 0.5f,
    val yFraction: Float = 0.16f,
    val scale: Float = 1f,
    val rotationDeg: Float = 0f,
    val color: Color = Color.White,
    val fontStyle: StoryFontStyle = StoryFontStyle.MODERN,
    val hasPillBackground: Boolean = true,
)

data class StoryStickerLayer(
    val id: Long,
    val label: String,
    val xFraction: Float = 0.5f,
    val yFraction: Float = 0.5f,
    val scale: Float = 1f,
    val rotationDeg: Float = 0f,
)

data class StoryMusicTrack(
    val id: String,
    val title: String,
    val artist: String,
    val durationLabel: String,
)

val StoryEditorPaletteColors: List<Color> = listOf(
    Color.White,
    Color(0xFF22C55E), // Green ink
    Color(0xFF0088FF), // Neon blue
    Color(0xFFEF4444), // Red
    Color(0xFFFACC15), // Yellow
    Color(0xFFA855F7), // Purple
    Color(0xFFEC4899), // Pink
    Color(0xFF000000), // Black
)

val StoryDefaultStickers: List<String> = listOf(
    "🔥", "❤️", "😂", "✨", "🎉", "👏",
    "😍", "💯", "🥳", "🎶", "⚡", "📍",
    "🫶", "🙌", "😎", "💫", "🚀", "🎧",
    "VIBES", "MOOD", "NEW", "LIVE",
)

val StoryDefaultMusicTracks: List<StoryMusicTrack> = listOf(
    StoryMusicTrack("m1", "Midnight Neon", "Synthwave Collective", "0:30"),
    StoryMusicTrack("m2", "Golden Hour", "Lo-Fi Drift", "0:28"),
    StoryMusicTrack("m3", "City Pulse", "Electro Horizon", "0:35"),
    StoryMusicTrack("m4", "Soft Echoes", "Acoustic Breeze", "0:24"),
    StoryMusicTrack("m5", "Afterglow", "Chillwave Studio", "0:32"),
)

@Composable
fun StickerPeelIcon(
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(21.dp)) {
        val strokePx = 2.dp.toPx()
        val w = size.width
        val h = size.height
        val r = 4.5.dp.toPx()
        val peel = 6.dp.toPx()

        val outerPath = androidx.compose.ui.graphics.Path().apply {
            moveTo(r, 0f)
            lineTo(w - r, 0f)
            quadraticTo(w, 0f, w, r)
            lineTo(w, h - peel)
            lineTo(w - peel, h)
            lineTo(r, h)
            quadraticTo(0f, h, 0f, h - r)
            lineTo(0f, r)
            quadraticTo(0f, 0f, r, 0f)
            close()
        }
        drawPath(
            path = outerPath,
            color = tint,
            style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
        val foldPath = androidx.compose.ui.graphics.Path().apply {
            moveTo(w - peel, h)
            lineTo(w - peel, h - peel + 1.dp.toPx())
            quadraticTo(w - peel, h - peel, w - peel + 1.dp.toPx(), h - peel)
            lineTo(w, h - peel)
        }
        drawPath(
            path = foldPath,
            color = tint,
            style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

@Composable
fun StoryPenToolbar(
    selectedColor: Color,
    strokeRatio: Float,
    canUndo: Boolean,
    onSelectColor: (Color) -> Unit,
    onChangeStrokeRatio: (Float) -> Unit,
    onUndo: () -> Unit,
    onClear: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = Color(0xEE14171D),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(
                        onClick = onUndo,
                        enabled = canUndo,
                        modifier = Modifier.testTag("story_pen_undo"),
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.Undo,
                            contentDescription = "Undo stroke",
                            tint = if (canUndo) Color.White else Color.White.copy(alpha = 0.35f),
                        )
                    }
                    IconButton(
                        onClick = onClear,
                        enabled = canUndo,
                        modifier = Modifier.testTag("story_pen_clear"),
                    ) {
                        Icon(
                            Icons.Filled.DeleteSweep,
                            contentDescription = "Clear drawing",
                            tint = if (canUndo) Color(0xFFFCA5A5) else Color.White.copy(alpha = 0.35f),
                        )
                    }
                }
                Text(
                    text = "Draw with Pen",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color.White,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(999.dp))
                        .clickable(onClick = onDone)
                        .testTag("story_pen_done"),
                ) {
                    Text(
                        text = "Done",
                        color = Color.Black,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StoryEditorPaletteColors.forEachIndexed { idx, swatch ->
                    val selected = swatch == selectedColor
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(swatch)
                            .border(
                                width = if (selected) 3.dp else 1.5.dp,
                                color = if (selected) Color(0xFF38BDF8) else Color.White.copy(alpha = 0.6f),
                                shape = CircleShape,
                            )
                            .clickable { onSelectColor(swatch) }
                            .testTag("story_pen_color_$idx"),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Size", color = Color(0xFFCBD5E1), fontSize = 12.sp)
                Slider(
                    value = strokeRatio,
                    onValueChange = onChangeStrokeRatio,
                    valueRange = 0.006f..0.032f,
                    colors = SliderDefaults.colors(
                        thumbColor = selectedColor,
                        activeTrackColor = selectedColor,
                        inactiveTrackColor = Color.White.copy(alpha = 0.22f),
                    ),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
fun StoryTextLayerComposerOverlay(
    initialText: String,
    initialColor: Color,
    initialFont: StoryFontStyle,
    initialPillBg: Boolean,
    isEditingExisting: Boolean,
    onDelete: (() -> Unit)?,
    onCancel: () -> Unit,
    onConfirm: (text: String, color: Color, font: StoryFontStyle, hasPillBg: Boolean) -> Unit,
) {
    var text by remember { mutableStateOf(initialText) }
    var color by remember { mutableStateOf(initialColor) }
    var font by remember { mutableStateOf(initialFont) }
    var hasPillBg by remember { mutableStateOf(initialPillBg) }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.78f))
            .clickable(onClick = {})
            .padding(14.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onCancel) {
                Text("Cancel", color = Color.White, fontSize = 15.sp)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (isEditingExisting && onDelete != null) {
                    TextButton(onClick = onDelete) {
                        Text("Remove", color = Color(0xFFF87171), fontSize = 14.sp)
                    }
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (hasPillBg) Color(0xFF2563EB) else Color.White.copy(alpha = 0.16f),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(999.dp))
                        .clickable { hasPillBg = !hasPillBg },
                ) {
                    Text(
                        text = if (hasPillBg) "Pill On" else "Pill Off",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color.White,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(999.dp))
                        .clickable {
                            onConfirm(text.trim(), color, font, hasPillBg)
                        }
                        .testTag("story_text_done"),
                ) {
                    Text(
                        text = "Done",
                        color = Color.Black,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
            }
        }

        val pillFill = when {
            !hasPillBg -> Color.Transparent
            color == Color.White -> Color(0xCC0F172A)
            color == Color.Black -> Color(0xE6FFFFFF)
            else -> Color(0xCC0B0F17)
        }
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = pillFill,
                modifier = Modifier.padding(horizontal = 8.dp),
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (text.isEmpty()) {
                        Text(
                            text = "Type something…",
                            color = color.copy(alpha = 0.45f),
                            fontSize = 26.sp,
                            fontFamily = font.fontFamily,
                            fontWeight = font.weight,
                            fontStyle = if (font.italic) FontStyle.Italic else FontStyle.Normal,
                            textAlign = TextAlign.Center,
                        )
                    }
                    BasicTextField(
                        value = text,
                        onValueChange = { if (it.length <= 140) text = it },
                        textStyle = TextStyle(
                            color = color,
                            fontSize = 26.sp,
                            fontFamily = font.fontFamily,
                            fontWeight = font.weight,
                            fontStyle = if (font.italic) FontStyle.Italic else FontStyle.Normal,
                            textAlign = TextAlign.Center,
                        ),
                        cursorBrush = SolidColor(color),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester)
                            .testTag("story_text_layer_input"),
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StoryFontStyle.entries.forEach { preset ->
                    val selected = preset == font
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (selected) Color.White else Color.White.copy(alpha = 0.14f),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { font = preset }
                            .testTag("story_font_${preset.name}"),
                    ) {
                        Text(
                            text = preset.label,
                            color = if (selected) Color.Black else Color.White,
                            fontSize = 13.sp,
                            fontFamily = preset.fontFamily,
                            fontWeight = preset.weight,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                StoryEditorPaletteColors.forEach { swatch ->
                    val selected = swatch == color
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(swatch)
                            .border(
                                width = if (selected) 3.dp else 1.5.dp,
                                color = if (selected) Color(0xFF38BDF8) else Color.White.copy(alpha = 0.7f),
                                shape = CircleShape,
                            )
                            .clickable { color = swatch },
                    )
                }
            }
        }
    }
}

@Composable
fun StoryFilterStripBar(
    selectedFilter: StoryFilterPreset,
    onSelectFilter: (StoryFilterPreset) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        color = Color(0xF011141A),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Filters",
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                IconButton(onClick = onClose) {
                    Icon(Icons.Filled.Close, contentDescription = "Close filters", tint = Color.White)
                }
            }
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 4.dp),
            ) {
                items(StoryFilterPreset.entries) { preset ->
                    val selected = preset == selectedFilter
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) Color.White else Color(0xFF1E242E),
                        border = BorderStroke(
                            1.dp,
                            if (selected) Color.White else Color.White.copy(alpha = 0.16f),
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onSelectFilter(preset) }
                            .testTag("story_filter_${preset.name}"),
                    ) {
                        Text(
                            text = preset.label,
                            color = if (selected) Color.Black else Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun StoryCropRotateBar(
    cropContain: Boolean,
    rotationDeg: Int,
    onToggleCrop: () -> Unit,
    onRotate90: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = Color(0xEE14171D),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = if (!cropContain) Color(0xFF2563EB) else Color.White.copy(alpha = 0.14f),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(999.dp))
                    .clickable(onClick = onToggleCrop)
                    .testTag("story_editor_crop_toggle"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.Filled.Crop, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Text(
                        text = if (cropContain) "Fit" else "Fill Crop",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(999.dp),
                color = Color.White.copy(alpha = 0.14f),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(999.dp))
                    .clickable(onClick = onRotate90)
                    .testTag("story_editor_rotate"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.Filled.RotateRight, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Text(
                        text = "Rotate ${rotationDeg}°",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(999.dp),
                color = Color.White,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(999.dp))
                    .clickable(onClick = onDone),
            ) {
                Text(
                    text = "Done",
                    color = Color.Black,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                )
            }
        }
    }
}

@Composable
fun StoryStickerPickerSheet(
    onPickSticker: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.65f))
            .clickable(onClick = onDismiss),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Surface(
            shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
            color = Color(0xFF141820),
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = {}),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Stickers", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "Close stickers", tint = Color.White)
                    }
                }
                Spacer(Modifier.height(8.dp))
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 66.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.heightIn(max = 260.dp),
                ) {
                    items(StoryDefaultStickers) { item ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color.White.copy(alpha = 0.08f),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onPickSticker(item) },
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(vertical = 12.dp, horizontal = 6.dp),
                            ) {
                                val isWordBadge = item.all { it.isLetter() }
                                Text(
                                    text = item,
                                    color = Color.White,
                                    fontSize = if (isWordBadge) 13.sp else 26.sp,
                                    fontWeight = if (isWordBadge) FontWeight.ExtraBold else FontWeight.Normal,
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
fun StoryMusicPickerSheet(
    selectedTrack: StoryMusicTrack?,
    customAudioName: String?,
    onPickDeviceAudio: () -> Unit,
    onSelectTrack: (StoryMusicTrack?) -> Unit,
    onClearAllAudio: () -> Unit,
    onDismiss: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.65f))
            .clickable(onClick = onDismiss),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Surface(
            shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
            color = Color(0xFF141820),
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = {}),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Add Music", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (selectedTrack != null || !customAudioName.isNullOrBlank()) {
                            TextButton(onClick = onClearAllAudio) {
                                Text("Clear", color = Color(0xFFF87171))
                            }
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Filled.Close, contentDescription = "Close music", tint = Color.White)
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFF16A34A).copy(alpha = 0.2f),
                    border = BorderStroke(1.dp, Color(0xFF22C55E).copy(alpha = 0.65f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(onClick = onPickDeviceAudio)
                        .testTag("story_music_pick_gallery"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Color(0xFF22C55E),
                            modifier = Modifier.size(36.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Filled.MusicNote, contentDescription = null, tint = Color.Black, modifier = Modifier.size(18.dp))
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Choose Song or Audio from Device",
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = customAudioName?.let { "Playing: $it" } ?: "Pick audio or video sound from gallery",
                                color = if (customAudioName != null) Color(0xFF86EFAC) else Color(0xFF94A3B8),
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                LazyColumn(modifier = Modifier.heightIn(max = 220.dp)) {
                    items(StoryDefaultMusicTracks, key = { it.id }) { track ->
                        val active = track.id == selectedTrack?.id && customAudioName.isNullOrBlank()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (active) Color(0xFF1E3A8A).copy(alpha = 0.4f) else Color.Transparent)
                                .clickable { onSelectTrack(track) }
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Color(0xFF2563EB).copy(alpha = 0.25f),
                                modifier = Modifier.size(38.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Filled.MusicNote, contentDescription = null, tint = Color(0xFF93C5FD), modifier = Modifier.size(18.dp))
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(track.title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${track.artist} • ${track.durationLabel}", color = Color(0xFF94A3B8), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            if (active) {
                                Icon(Icons.Filled.Check, contentDescription = "Selected", tint = Color(0xFF38BDF8))
                            }
                        }
                        HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                    }
                }
            }
        }
    }
}

@Composable
fun StoryMentionPickerSheet(
    candidates: List<UserProfile>,
    onPickHandle: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val mentionable = remember(candidates) {
        candidates.filter { it.username.isNotBlank() }.distinctBy { it.username.lowercase() }
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.65f))
            .clickable(onClick = onDismiss),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Surface(
            shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
            color = Color(0xFF141820),
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = {}),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Mention someone", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "Close mentions", tint = Color.White)
                    }
                }
                if (mentionable.isEmpty()) {
                    Text(
                        text = "No handles found yet. Type @username directly in the caption box.",
                        color = Color(0xFF94A3B8),
                        fontSize = 13.sp,
                        modifier = Modifier.padding(vertical = 18.dp),
                    )
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 240.dp)) {
                        items(mentionable, key = { it.uid }) { user ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .clickable { onPickHandle(user.username) }
                                    .padding(horizontal = 8.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column {
                                    Text(user.displayName.ifBlank { user.username }, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                    Text("@${user.username}", color = Color(0xFF60A5FA), fontSize = 12.sp)
                                }
                            }
                            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                        }
                    }
                }
            }
        }
    }
}

object StoryPhotoCompositor {
    suspend fun renderEditedPhoto(
        context: Context,
        uri: Uri,
        rotationDeg: Int,
        cropContain: Boolean,
        filterPreset: StoryFilterPreset,
        strokes: List<StoryPenStroke>,
        textLayers: List<StoryTextLayer>,
        stickers: List<StoryStickerLayer>,
        stageAspectRatio: Float,
    ): Bitmap? = withContext(Dispatchers.IO) {
        val hasOverlays = strokes.isNotEmpty() || textLayers.isNotEmpty() || stickers.isNotEmpty()
        val hasVisualEdits = hasOverlays ||
            filterPreset != StoryFilterPreset.ORIGINAL ||
            (rotationDeg % 360 != 0) ||
            !cropContain
        if (!hasVisualEdits) return@withContext null

        val source = ImageCompressor.decodeUriBitmap(context, uri, 1280) ?: return@withContext null
        val rotated = rotateBitmap(source, rotationDeg)
        if (rotated !== source) source.recycle()

        val safeAspect = stageAspectRatio.coerceIn(0.45f, 1.8f)
        val outW: Int
        val outH: Int
        if (hasOverlays || !cropContain) {
            if (safeAspect <= 1f) {
                outH = 1280
                outW = (1280f * safeAspect).roundToInt().coerceAtLeast(360)
            } else {
                outW = 1280
                outH = (1280f / safeAspect).roundToInt().coerceAtLeast(360)
            }
        } else {
            outW = rotated.width
            outH = rotated.height
        }

        val outBitmap = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(outBitmap)
        canvas.drawColor(android.graphics.Color.BLACK)

        val imgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            filterPreset.matrix?.let { colorFilter = ColorMatrixColorFilter(ColorMatrix(it)) }
        }

        val srcW = rotated.width.toFloat()
        val srcH = rotated.height.toFloat()
        val scale = if (cropContain) {
            minOf(outW / srcW, outH / srcH)
        } else {
            maxOf(outW / srcW, outH / srcH)
        }
        val drawW = srcW * scale
        val drawH = srcH * scale
        val left = (outW - drawW) / 2f
        val top = (outH - drawH) / 2f
        canvas.drawBitmap(rotated, null, RectF(left, top, left + drawW, top + drawH), imgPaint)
        rotated.recycle()

        // Render pen strokes
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val baseDim = minOf(outW, outH).toFloat()
        strokes.forEach { stroke ->
            if (stroke.points.isEmpty()) return@forEach
            strokePaint.color = stroke.color.toArgb()
            strokePaint.strokeWidth = (stroke.widthRatio * baseDim).coerceAtLeast(4f)
            if (stroke.points.size == 1) {
                val p = stroke.points.first()
                canvas.drawPoint(p.x * outW, p.y * outH, strokePaint)
            } else {
                val path = Path()
                val first = stroke.points.first()
                path.moveTo(first.x * outW, first.y * outH)
                for (i in 1 until stroke.points.size) {
                    val prev = stroke.points[i - 1]
                    val cur = stroke.points[i]
                    val midX = ((prev.x + cur.x) * 0.5f) * outW
                    val midY = ((prev.y + cur.y) * 0.5f) * outH
                    path.quadTo(prev.x * outW, prev.y * outH, midX, midY)
                }
                val last = stroke.points.last()
                path.lineTo(last.x * outW, last.y * outH)
                canvas.drawPath(path, strokePaint)
            }
        }

        // Render stickers
        stickers.forEach { sticker ->
            canvas.save()
            canvas.translate(sticker.xFraction * outW, sticker.yFraction * outH)
            canvas.rotate(sticker.rotationDeg)
            val isWordBadge = sticker.label.all { it.isLetter() }
            val textSizePx = (if (isWordBadge) outW * 0.052f else outW * 0.13f) * sticker.scale
            val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.WHITE
                this.textSize = textSizePx
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            if (isWordBadge) {
                val tw = paint.measureText(sticker.label)
                val padX = textSizePx * 0.55f
                val padY = textSizePx * 0.35f
                val bgRect = RectF(-tw / 2f - padX, -textSizePx * 0.65f - padY, tw / 2f + padX, textSizePx * 0.35f + padY)
                val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xCC111827.toInt() }
                canvas.drawRoundRect(bgRect, textSizePx * 0.5f, textSizePx * 0.5f, bgPaint)
            }
            val fm = paint.fontMetrics
            val baseline = -(fm.ascent + fm.descent) / 2f
            canvas.drawText(sticker.label, 0f, baseline, paint)
            canvas.restore()
        }

        // Render text layers
        textLayers.forEach { layer ->
            if (layer.text.isBlank()) return@forEach
            canvas.save()
            canvas.translate(layer.xFraction * outW, layer.yFraction * outH)
            canvas.rotate(layer.rotationDeg)
            val textSizePx = (outW * 0.062f) * layer.scale
            val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = layer.color.toArgb()
                textSize = textSizePx
                typeface = when (layer.fontStyle) {
                    StoryFontStyle.CLASSIC -> Typeface.create(Typeface.SERIF, Typeface.BOLD)
                    StoryFontStyle.MONO -> Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                    StoryFontStyle.SCRIPT -> Typeface.create(Typeface.SERIF, Typeface.BOLD_ITALIC)
                    StoryFontStyle.HEAVY, StoryFontStyle.MODERN -> Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                }
                if (!layer.hasPillBackground) {
                    setShadowLayer(6f, 0f, 2f, 0xAA000000.toInt())
                }
            }
            val maxTextWidth = (outW * 0.82f).roundToInt().coerceAtLeast(120)
            val layout = StaticLayout.Builder
                .obtain(layer.text, 0, layer.text.length, tp, maxTextWidth)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setIncludePad(false)
                .build()

            var maxLineW = 0f
            for (line in 0 until layout.lineCount) {
                maxLineW = maxOf(maxLineW, layout.getLineWidth(line))
            }
            val blockW = maxLineW.coerceAtLeast(textSizePx)
            val blockH = layout.height.toFloat()

            if (layer.hasPillBackground) {
                val padX = textSizePx * 0.55f
                val padY = textSizePx * 0.34f
                val pillColor = when (layer.color) {
                    Color.Black -> 0xE6FFFFFF.toInt()
                    else -> 0xCC0F172A.toInt()
                }
                val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pillColor }
                val rect = RectF(
                    -blockW / 2f - padX,
                    -blockH / 2f - padY,
                    blockW / 2f + padX,
                    blockH / 2f + padY,
                )
                canvas.drawRoundRect(rect, textSizePx * 0.48f, textSizePx * 0.48f, bgPaint)
            }

            canvas.translate(-maxTextWidth / 2f, -blockH / 2f)
            layout.draw(canvas)
            canvas.restore()
        }

        outBitmap
    }

    private fun rotateBitmap(source: Bitmap, rotationDeg: Int): Bitmap {
        val norm = ((rotationDeg % 360) + 360) % 360
        if (norm == 0) return source
        val matrix = android.graphics.Matrix().apply { postRotate(norm.toFloat()) }
        return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
    }
}
