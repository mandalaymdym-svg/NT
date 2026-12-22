package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val NTRecapDarkColorScheme = darkColorScheme(
    primary = ElectricBlue,
    onPrimary = Color.White,
    primaryContainer = ElectricBlueContainer,
    onPrimaryContainer = TextWhite,
    secondary = NeonCyan,
    onSecondary = Color(0xFF041320),
    secondaryContainer = NeonCyanContainer,
    onSecondaryContainer = NeonCyan,
    tertiary = AmberWarning,
    onTertiary = Color(0xFF1F1200),
    background = DeepNavy,
    onBackground = TextWhite,
    surface = DarkBlueSurface,
    onSurface = TextWhite,
    surfaceVariant = DarkBlueCard,
    onSurfaceVariant = SoftBlueText,
    surfaceContainerLowest = VideoViewportBg,
    surfaceContainerLow = DeepNavyElevated,
    surfaceContainer = DarkBlueSurface,
    surfaceContainerHigh = DarkBlueCard,
    surfaceContainerHighest = DarkBlueHighest,
    outline = OutlineCyanGlow,
    outlineVariant = OutlineCyanSubtle,
    error = ErrorCrimson,
    onError = Color.White,
    errorContainer = Color(0xFF3B1220),
    onErrorContainer = Color(0xFFFDA4AF)
)

private val NTRecapShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun NTRecapTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = NTRecapDarkColorScheme,
        typography = StudioTypography,
        shapes = NTRecapShapes,
        content = content
    )
}
