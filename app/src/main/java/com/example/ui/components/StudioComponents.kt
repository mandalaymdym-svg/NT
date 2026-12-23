package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SliderColors
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected as semanticsSelected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.DarkBlueCard
import com.example.ui.theme.DarkBlueHighest
import com.example.ui.theme.DarkBlueSurface
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.MutedBlueText
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.OutlineCyanGlow
import com.example.ui.theme.OutlineCyanSubtle
import com.example.ui.theme.SoftBlueText
import com.example.ui.theme.TextWhite

private val CinemaPrimaryGradient = Brush.horizontalGradient(
    colors = listOf(ElectricBlue, Color(0xFF2563EB))
)

private val CinemaCyanGradient = Brush.horizontalGradient(
    colors = listOf(Color(0xFF1D63ED), Color(0xFF2563EB))
)

private val CinemaSuccessGradient = Brush.horizontalGradient(
    colors = listOf(Color(0xFF059669), Color(0xFF10B981))
)

/**
 * Primary vibrant royal-blue CTA button matching Screenshot 1's clean light studio aesthetic.
 */
@Composable
fun CinemaPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    loading: Boolean = false,
    height: Dp = 50.dp,
    shape: Shape = RoundedCornerShape(14.dp),
    brush: Brush = CinemaPrimaryGradient,
    contentColor: Color = Color.White,
    testTag: String? = null
) {
    val active = enabled && !loading
    val appliedShape = shape
    val outerModifier = modifier
        .height(height)
        .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
        .then(
            if (enabled) Modifier.shadow(elevation = 2.dp, shape = appliedShape, clip = false)
            else Modifier
        )
        .clip(appliedShape)
        .then(
            if (enabled) {
                Modifier.background(brush)
            } else {
                Modifier
                    .background(DarkBlueHighest)
                    .border(1.dp, OutlineCyanGlow, appliedShape)
            }
        )
        .clickable(enabled = active, role = Role.Button, onClick = onClick)
        .alpha(if (enabled) 1f else 0.78f)

    Box(
        modifier = outerModifier.padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        val ink = if (enabled) contentColor else MutedBlueText
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (loading) {
                CircularProgressIndicator(
                    color = ink,
                    strokeWidth = 2.2.dp,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
            } else if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = ink,
                    modifier = Modifier.size(19.dp)
                )
                Spacer(Modifier.width(8.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Vibrant blue accent CTA button with crisp white ink for high legibility on white backgrounds.
 */
@Composable
fun CinemaCyanButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    loading: Boolean = false,
    height: Dp = 50.dp,
    testTag: String? = null
) {
    CinemaPrimaryButton(
        text = text,
        onClick = onClick,
        modifier = modifier,
        icon = icon,
        enabled = enabled,
        loading = loading,
        height = height,
        brush = CinemaCyanGradient,
        contentColor = Color.White,
        testTag = testTag
    )
}

/**
 * Crisp emerald CTA button for completed downloads & opening finished renders.
 */
@Composable
fun CinemaSuccessButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    loading: Boolean = false,
    height: Dp = 50.dp,
    testTag: String? = null
) {
    CinemaPrimaryButton(
        text = text,
        onClick = onClick,
        modifier = modifier,
        icon = icon,
        enabled = enabled,
        loading = loading,
        height = height,
        brush = CinemaSuccessGradient,
        contentColor = Color.White,
        testTag = testTag
    )
}

/**
 * Clean white secondary button with crisp slate/accent hairline border.
 */
@Composable
fun CinemaSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    loading: Boolean = false,
    accentColor: Color = NeonCyan,
    height: Dp = 48.dp,
    horizontalPadding: Dp = 12.dp,
    testTag: String? = null
) {
    Surface(
        onClick = onClick,
        enabled = enabled && !loading,
        shape = RoundedCornerShape(12.dp),
        color = if (enabled) Color.White else DarkBlueSurface,
        border = BorderStroke(
            width = 1.dp,
            color = if (enabled) {
                if (accentColor == SoftBlueText) OutlineCyanGlow else accentColor.copy(alpha = 0.5f)
            } else OutlineCyanSubtle
        ),
        modifier = modifier
            .height(height)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
    ) {
        val ink = if (enabled) {
            if (accentColor == SoftBlueText) TextWhite else accentColor
        } else MutedBlueText.copy(alpha = 0.6f)
        Row(
            modifier = Modifier.padding(horizontal = horizontalPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (loading) {
                CircularProgressIndicator(
                    color = ink,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
            } else if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = ink,
                    modifier = Modifier.size(17.dp)
                )
                Spacer(Modifier.width(6.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = if (enabled) {
                    if (accentColor == EmeraldSuccess || accentColor == ErrorCrimson) accentColor else TextWhite
                } else MutedBlueText.copy(alpha = 0.6f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Clean light-tinted crimson button for destructive or cancel actions.
 */
@Composable
fun CinemaDangerButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    height: Dp = 48.dp,
    testTag: String? = null
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFFFEF2F2),
        border = BorderStroke(1.dp, ErrorCrimson.copy(alpha = if (enabled) 0.55f else 0.25f)),
        modifier = modifier
            .height(height)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = ErrorCrimson,
                    modifier = Modifier.size(17.dp)
                )
                Spacer(Modifier.width(6.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = ErrorCrimson,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Tactile 48.dp icon button with a clean white rounded-square container and crisp hairline border.
 */
@Composable
fun CinemaIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = TextWhite,
    containerColor: Color = Color.White,
    borderColor: Color = OutlineCyanGlow,
    enabled: Boolean = true,
    size: Dp = 40.dp,
    testTag: String? = null
) {
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = if (enabled) containerColor else DarkBlueSurface,
            border = BorderStroke(1.dp, if (enabled) borderColor else OutlineCyanSubtle),
            modifier = Modifier.size(size)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = if (enabled) tint else MutedBlueText.copy(alpha = 0.4f),
                    modifier = Modifier.size(19.dp)
                )
            }
        }
    }
}

/**
 * Clean tinted rounded icon container used in section headers, tiles, and badges.
 */
@Composable
fun CinemaIconWell(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    tint: Color = NeonCyan,
    size: Dp = 36.dp,
    iconSize: Dp = 19.dp,
    circular: Boolean = false
) {
    val shape = if (circular) CircleShape else RoundedCornerShape(11.dp)
    Surface(
        shape = shape,
        color = tint.copy(alpha = 0.11f),
        border = BorderStroke(0.85.dp, tint.copy(alpha = 0.25f)),
        modifier = modifier.size(size)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(iconSize)
            )
        }
    }
}

/**
 * Crisp pill chip matching Screenshot 1: solid royal-blue selected pill with white text,
 * crisp white unselected pill with light slate border and dark slate text.
 */
@Composable
fun CinemaChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    fillWidth: Boolean = false,
    testTag: String? = null
) {
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .semantics { this.semanticsSelected = selected }
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        val chipShape = RoundedCornerShape(11.dp)
        Row(
            modifier = Modifier
                .then(if (fillWidth) Modifier.fillMaxWidth() else Modifier)
                .clip(chipShape)
                .then(
                    if (selected) {
                        Modifier.background(ElectricBlue)
                    } else {
                        Modifier
                            .background(Color.White)
                            .border(1.dp, OutlineCyanGlow, chipShape)
                    }
                )
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (selected) Color.White else SoftBlueText,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(Modifier.width(5.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                    fontSize = 11.5.sp
                ),
                color = if (selected) Color.White else TextWhite,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Compact crisp status pill badge.
 */
@Composable
fun CinemaStatusBadge(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null
) {
    Surface(
        shape = RoundedCornerShape(9.dp),
        color = color.copy(alpha = 0.11f),
        border = BorderStroke(0.9.dp, color.copy(alpha = 0.35f)),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(12.dp)
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Crisp white elevated card panel with clean slate border.
 */
@Composable
fun CinemaSectionCard(
    modifier: Modifier = Modifier,
    borderColor: Color = OutlineCyanGlow,
    containerColor: Color = DarkBlueCard,
    contentPadding: PaddingValues = PaddingValues(14.dp),
    verticalSpacing: Dp = 10.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        shadowElevation = 0.5.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(contentPadding),
            verticalArrangement = Arrangement.spacedBy(verticalSpacing),
            content = content
        )
    }
}

/**
 * Clean subtle hairline divider anchored beneath top chrome or above bottom docks.
 */
@Composable
fun CinemaGlowDivider(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(OutlineCyanSubtle)
    )
}

/**
 * Unified crisp light text-field colors for every form field in NT Recap.
 */
@Composable
fun cinemaTextFieldColors(): TextFieldColors = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = ElectricBlue,
    unfocusedBorderColor = OutlineCyanGlow,
    focusedContainerColor = Color.White,
    unfocusedContainerColor = DarkBlueSurface,
    focusedTextColor = TextWhite,
    unfocusedTextColor = TextWhite,
    focusedLabelColor = ElectricBlue,
    unfocusedLabelColor = SoftBlueText,
    cursorColor = ElectricBlue,
    focusedPlaceholderColor = MutedBlueText,
    unfocusedPlaceholderColor = MutedBlueText
)

/**
 * Unified clean royal-blue switch palette.
 */
@Composable
fun cinemaSwitchColors(): SwitchColors = SwitchDefaults.colors(
    checkedThumbColor = Color.White,
    checkedTrackColor = ElectricBlue,
    checkedBorderColor = ElectricBlue,
    uncheckedThumbColor = Color.White,
    uncheckedTrackColor = Color(0xFFCBD5E1),
    uncheckedBorderColor = Color(0xFF94A3B8)
)

/**
 * Unified clean royal-blue slider palette.
 */
@Composable
fun cinemaSliderColors(): SliderColors = SliderDefaults.colors(
    thumbColor = ElectricBlue,
    activeTrackColor = ElectricBlue,
    inactiveTrackColor = Color(0xFFDBEAFE),
    activeTickColor = Color.White,
    inactiveTickColor = OutlineCyanGlow
)

/**
 * Utility for consistent standard Material Button colors when a compact M3 Button is used.
 */
@Composable
fun cinemaPrimaryButtonColors(): ButtonColors = ButtonDefaults.buttonColors(
    containerColor = ElectricBlue,
    contentColor = Color.White,
    disabledContainerColor = DarkBlueHighest,
    disabledContentColor = MutedBlueText
)
