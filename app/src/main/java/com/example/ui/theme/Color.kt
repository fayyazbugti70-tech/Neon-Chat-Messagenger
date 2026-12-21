package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Brand Sky-Blue Palette (Matching NeonChat Mockup)
val SkyBlue = Color(0xFF0077FF)
val SkyBlueDark = Color(0xFF005FCC)
val SkyBlueBright = Color(0xFF3399FF)
val SkyBlueSoft = Color(0xFF66B2FF)
val DeepNavy = Color(0xFF0B1C39)

// Keep aliases for existing components
val NeonCyan = SkyBlue
val NeonCyanDim = SkyBlueDark
val NeonIndigo = Color(0xFF3B82F6)
val NeonIndigoBright = Color(0xFF60A5FA)
val NeonPurple = Color(0xFF6366F1)

// Light Surfaces (Primary Default Theme)
val LightBg = Color(0xFFFFFFFF)
val LightSurface = Color(0xFFFFFFFF)
val LightIceTint = Color(0xFFE6F2FF)
val LightCardSurface = Color(0xFFF6F9FE)
val LightVariant = Color(0xFFF0F4F8)
val LightBorder = Color(0xFFE5EEF8)
val TextPrimaryLight = Color(0xFF0B1C39)
val TextSecondaryLight = Color(0xFF5A6B82)

// Dark Surfaces (Optional Appearance Toggle)
val ObsidianBg = Color(0xFF070D1A)
val SlateSurface = Color(0xFF0F172A)
val SlateElevated = Color(0xFF16213B)
val SlateVariant = Color(0xFF1D2B4A)
val SlateBorder = Color(0xFF243456)
val TextPrimaryDark = Color(0xFFF4F7FC)
val TextSecondaryDark = Color(0xFF94A3B8)
val TextMutedDark = Color(0xFF64748B)

// Semantic
val OnlineGreen = Color(0xFF10B981)
val SeenGray = Color(0xFF94A3B8)
val DangerRed = Color(0xFFE53935)
val LogoutSoftBg = Color(0xFFFFF0F0)
val DangerContainerDark = Color(0xFF3A161A)
val DangerContainerLight = Color(0xFFFFF0F0)
val WarningAmber = Color(0xFFF59E0B)
val GoogleBadgeRed = Color(0xFFDB4437)

// Story Gradient Presets (index -> Pair<start, end>)
val StoryGradients = listOf(
    Color(0xFF0077FF) to Color(0xFF00C6FF),
    Color(0xFF0B1C39) to Color(0xFF0077FF),
    Color(0xFF2563EB) to Color(0xFF7C3AED),
    Color(0xFF059669) to Color(0xFF0EA5E9),
    Color(0xFFEC4899) to Color(0xFFF59E0B),
    Color(0xFF1E3A8A) to Color(0xFF3B82F6),
)

// Pastel Avatar Accent Pairs matching mockup (bg, fg)
val AvatarPalette = listOf(
    Color(0xFFD4E8FF) to Color(0xFF0077FF),
    Color(0xFFFCE4EC) to Color(0xFFD81B60),
    Color(0xFFE8F5E9) to Color(0xFF2E7D32),
    Color(0xFFEDE7F6) to Color(0xFF5E35B1),
    Color(0xFFFFF3E0) to Color(0xFFEF6C00),
    Color(0xFFE0F7FA) to Color(0xFF00838F),
    Color(0xFFE3F2FD) to Color(0xFF1565C0),
    Color(0xFFF3E5F5) to Color(0xFF7B1FA2),
)
