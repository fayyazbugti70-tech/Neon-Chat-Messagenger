package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val NeonLightColorScheme = lightColorScheme(
    primary = SkyBlue,
    onPrimary = Color.White,
    primaryContainer = LightIceTint,
    onPrimaryContainer = DeepNavy,
    secondary = SkyBlueBright,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDCEBFF),
    onSecondaryContainer = DeepNavy,
    tertiary = NeonPurple,
    onTertiary = Color.White,
    background = LightBg,
    onBackground = TextPrimaryLight,
    surface = LightSurface,
    onSurface = TextPrimaryLight,
    surfaceVariant = LightVariant,
    onSurfaceVariant = TextSecondaryLight,
    surfaceContainer = LightCardSurface,
    surfaceContainerHigh = LightVariant,
    outline = LightBorder,
    outlineVariant = Color(0xFFEBF2FA),
    error = DangerRed,
    onError = Color.White,
    errorContainer = DangerContainerLight,
    onErrorContainer = DangerRed,
)

private val NeonDarkColorScheme = darkColorScheme(
    primary = Color(0xFF38BDF8),
    onPrimary = Color(0xFF04131E),
    primaryContainer = Color(0xFF0B2E52),
    onPrimaryContainer = Color(0xFFD6EEFF),
    secondary = NeonIndigoBright,
    onSecondary = Color(0xFF0C102B),
    secondaryContainer = Color(0xFF252A5C),
    onSecondaryContainer = Color(0xFFD8DCFF),
    tertiary = NeonPurple,
    onTertiary = Color.White,
    background = ObsidianBg,
    onBackground = TextPrimaryDark,
    surface = SlateSurface,
    onSurface = TextPrimaryDark,
    surfaceVariant = SlateVariant,
    onSurfaceVariant = TextSecondaryDark,
    surfaceContainer = SlateElevated,
    surfaceContainerHigh = SlateVariant,
    outline = SlateBorder,
    outlineVariant = SlateBorder,
    error = DangerRed,
    onError = Color.White,
    errorContainer = DangerContainerDark,
    onErrorContainer = Color(0xFFFFA3A3),
)

val NeonChatShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun NeonChatTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) NeonDarkColorScheme else NeonLightColorScheme,
        typography = NeonChatTypography,
        shapes = NeonChatShapes,
        content = content,
    )
}
