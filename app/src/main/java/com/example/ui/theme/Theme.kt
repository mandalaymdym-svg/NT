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
    onPrimary = TextWhite,
    primaryContainer = ElectricBlueContainer,
    onPrimaryContainer = SoftBlueText,
    secondary = NeonCyan,
    onSecondary = DeepNavy,
    secondaryContainer = NeonCyanContainer,
    onSecondaryContainer = TextWhite,
    tertiary = AmberWarning,
    onTertiary = DeepNavy,
    background = DeepNavy,
    onBackground = TextWhite,
    surface = DarkBlueSurface,
    onSurface = TextWhite,
    surfaceVariant = DarkBlueCard,
    onSurfaceVariant = SoftBlueText,
    surfaceContainerLowest = DeepNavy,
    surfaceContainerLow = DeepNavyElevated,
    surfaceContainer = DarkBlueSurface,
    surfaceContainerHigh = DarkBlueCard,
    surfaceContainerHighest = DarkBlueHighest,
    outline = OutlineCyanGlow,
    outlineVariant = OutlineCyanSubtle,
    error = ErrorCrimson,
    onError = Color.White
)

private val NTRecapShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(26.dp)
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
