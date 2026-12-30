package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.media.ThumbnailGenerator
import com.example.model.SubtitleFontFamily
import com.example.model.ThumbnailDesignConfig
import com.example.model.ThumbnailTitlePosition
import com.example.model.ThumbnailTitleStyle
import com.example.subtitle.MyanmarSubtitleConverter
import com.example.ui.theme.DarkBlueCard
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.OutlineCyanGlow
import com.example.ui.theme.SoftBlueText
import com.example.ui.theme.TextWhite

private val GoldAccent = Color(0xFFFFD24C)
private val FireAccent = Color(0xFFFF7A1A)

/**
 * Matching Compose [ColorFilter] for the live thumbnail preview when `posterColorBoost` is on,
 * mirroring `ThumbnailGenerator.applyPosterColorBoost` on exported 1080x1920 JPEGs.
 */
@Composable
fun rememberPosterColorFilter(enabled: Boolean): ColorFilter? {
    return remember(enabled) {
        if (!enabled) return@remember null
        val sat = ColorMatrix().apply { setToSaturation(1.26f) }
        val contrast = 1.12f
        val translate = (-0.5f * contrast + 0.5f) * 255f
        val grade = ColorMatrix(
            floatArrayOf(
                contrast * 1.03f, 0f, 0f, 0f, translate + 4f,
                0f, contrast * 1.01f, 0f, 0f, translate + 2f,
                0f, 0f, contrast * 0.97f, 0f, translate,
                0f, 0f, 0f, 1f, 0f
            )
        )
        sat.timesAssign(grade)
        ColorFilter.colorMatrix(sat)
    }
}

/**
 * Live 9:16 poster-style Myanmar caption overlay matching `ThumbnailGenerator.renderFinalThumbnailWithCaption`.
 * Renders embossed 3D shadow + dark rounded stroke + vertical metallic gradient fill with zero broken glyphs.
 */
@Composable
fun PosterCaptionOverlay(
    caption: String,
    fontFamily: SubtitleFontFamily,
    designConfig: ThumbnailDesignConfig,
    modifier: Modifier = Modifier
) {
    val trimmed = caption.trim()
    val palette = remember(designConfig.titleStyle) { resolveComposePosterPalette(designConfig.titleStyle) }

    Box(modifier = modifier.fillMaxSize()) {
        // Subtle cinematic vignette when Color Boost is enabled
        if (designConfig.posterColorBoost) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color(0x22000000),
                                Color(0x78080502)
                            )
                        )
                    )
            )
        }

        if (trimmed.isEmpty()) return@Box

        // Directional scrim behind title zone
        when (designConfig.titlePosition) {
            ThumbnailTitlePosition.TOP -> Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxSize(0.40f)
                    .align(Alignment.TopCenter)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0xA6000000), Color(0x45000000), Color.Transparent)
                        )
                    )
            )
            ThumbnailTitlePosition.CENTER -> Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxSize(0.44f)
                    .align(Alignment.Center)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color(0x88000000), Color(0x88000000), Color.Transparent)
                        )
                    )
            )
            ThumbnailTitlePosition.BOTTOM -> Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxSize(0.44f)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color(0x7A000000), Color(0xCC000000))
                        )
                    )
            )
        }

        val composeFont = resolveComposeSubtitleFont(fontFamily)
        val rawLines = remember(trimmed, designConfig.stackedTitle) {
            if (designConfig.stackedTitle) {
                ThumbnailGenerator.splitTitleLinesForPoster(trimmed, maxLines = 3)
            } else {
                listOf(trimmed)
            }
        }
        val baseSp = when {
            trimmed.length <= 16 -> 17.5f
            trimmed.length <= 28 -> 15.0f
            trimmed.length <= 44 -> 13.0f
            else -> 11.5f
        }

        val contentAlignment = when (designConfig.titlePosition) {
            ThumbnailTitlePosition.TOP -> Alignment.TopCenter
            ThumbnailTitlePosition.CENTER -> Alignment.Center
            ThumbnailTitlePosition.BOTTOM -> Alignment.BottomCenter
        }
        val padModifier = when (designConfig.titlePosition) {
            ThumbnailTitlePosition.TOP -> Modifier.padding(top = 18.dp, start = 10.dp, end = 10.dp)
            ThumbnailTitlePosition.CENTER -> Modifier.padding(horizontal = 10.dp)
            ThumbnailTitlePosition.BOTTOM -> Modifier.padding(bottom = 26.dp, start = 10.dp, end = 10.dp)
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(contentAlignment)
                .then(padModifier),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            rawLines.forEachIndexed { idx, rawLine ->
                val displayLine = remember(rawLine, fontFamily) {
                    MyanmarSubtitleConverter.toDisplayText(rawLine, fontFamily)
                }
                val scale = when {
                    !designConfig.stackedTitle || rawLines.size == 1 -> 1.0f
                    idx == rawLines.lastIndex -> 1.12f
                    else -> 0.80f
                }
                val lineSp = (baseSp * scale).coerceIn(10f, 20.5f)
                val strokeWidthPx = (lineSp * 0.34f).coerceIn(3.5f, 7.2f)

                Box(contentAlignment = Alignment.Center) {
                    // Pass 1: embossed 3D shadow + colored glow
                    Text(
                        text = displayLine,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.offset(x = 1.dp, y = 2.dp),
                        style = TextStyle(
                            fontFamily = composeFont,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = lineSp.sp,
                            lineHeight = (lineSp * 1.24f).sp,
                            color = Color(0xD8000000),
                            drawStyle = Stroke(width = strokeWidthPx, join = StrokeJoin.Round),
                            shadow = Shadow(
                                color = palette.glowColor,
                                offset = Offset(0f, 2f),
                                blurRadius = 8f
                            )
                        )
                    )
                    // Pass 2: thick dark outline stroke
                    Text(
                        text = displayLine,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(
                            fontFamily = composeFont,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = lineSp.sp,
                            lineHeight = (lineSp * 1.24f).sp,
                            color = palette.strokeColor,
                            drawStyle = Stroke(width = strokeWidthPx, join = StrokeJoin.Round)
                        )
                    )
                    // Pass 3: glossy vertical metallic gradient fill
                    Text(
                        text = displayLine,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(
                            fontFamily = composeFont,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = lineSp.sp,
                            lineHeight = (lineSp * 1.24f).sp,
                            brush = Brush.verticalGradient(palette.gradientColors),
                            shadow = Shadow(
                                color = Color(0x88000000),
                                offset = Offset(0f, 1f),
                                blurRadius = 2f
                            )
                        )
                    )
                }
            }
        }
    }
}

private data class ComposePosterPalette(
    val gradientColors: List<Color>,
    val strokeColor: Color,
    val glowColor: Color,
    val chipAccent: Color
)

private fun resolveComposePosterPalette(style: ThumbnailTitleStyle): ComposePosterPalette = when (style) {
    ThumbnailTitleStyle.GOLD_POSTER -> ComposePosterPalette(
        gradientColors = listOf(Color(0xFFFFF8C4), Color(0xFFFFD24C), Color(0xFFDF860C)),
        strokeColor = Color(0xFF2B1103),
        glowColor = Color(0xB4FFA81C),
        chipAccent = GoldAccent
    )
    ThumbnailTitleStyle.FIRE_DRAMA -> ComposePosterPalette(
        gradientColors = listOf(Color(0xFFFFF0A6), Color(0xFFFF8C1A), Color(0xFFD31F16)),
        strokeColor = Color(0xFF240502),
        glowColor = Color(0xBEFF5514),
        chipAccent = FireAccent
    )
    ThumbnailTitleStyle.CYAN_NEON -> ComposePosterPalette(
        gradientColors = listOf(Color(0xFFFFFFFF), Color(0xFF73F4FF), Color(0xFF18A8FF)),
        strokeColor = Color(0xFF041A2E),
        glowColor = Color(0xB400D4FF),
        chipAccent = NeonCyan
    )
    ThumbnailTitleStyle.CLASSIC_WHITE -> ComposePosterPalette(
        gradientColors = listOf(Color(0xFFFFFFFF), Color(0xFFF5F7FA), Color(0xFFDCE3EC)),
        strokeColor = Color.Black,
        glowColor = Color(0xC8000000),
        chipAccent = TextWhite
    )
}

/**
 * Reusable poster-style controls shared by both Create Recap (`ProcessExportScreen`)
 * and Create Script (`ScriptResultScreen`).
 */
@Composable
fun ThumbnailPosterStyleControls(
    designConfig: ThumbnailDesignConfig,
    hasReferenceFrame: Boolean,
    isGeneratingAiPoster: Boolean,
    onConfigChange: (ThumbnailDesignConfig) -> Unit,
    onGenerateAiPoster: () -> Unit,
    modifier: Modifier = Modifier,
    testTagPrefix: String = "poster"
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(DarkBlueCard.copy(alpha = 0.65f))
            .border(1.dp, OutlineCyanGlow.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // 1. Title Style Chips
        Text(
            text = "Poster စာလုံးဒီဇိုင်း (Title Style)",
            style = MaterialTheme.typography.labelSmall,
            color = SoftBlueText,
            fontWeight = FontWeight.SemiBold
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ThumbnailTitleStyle.entries.forEach { style ->
                val selected = designConfig.titleStyle == style
                val accent = resolveComposePosterPalette(style).chipAccent
                FilterChip(
                    selected = selected,
                    onClick = { onConfigChange(designConfig.copy(titleStyle = style)) },
                    label = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(accent)
                            )
                            Text(
                                text = style.label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = DeepNavy.copy(alpha = 0.7f),
                        labelColor = SoftBlueText,
                        selectedContainerColor = accent.copy(alpha = 0.22f),
                        selectedLabelColor = TextWhite
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = selected,
                        borderColor = OutlineCyanGlow.copy(alpha = 0.30f),
                        selectedBorderColor = accent
                    ),
                    modifier = Modifier.testTag("${testTagPrefix}_style_${style.name.lowercase()}")
                )
            }
        }

        // 2. Position + Poster Boost / Stacked toggles
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ThumbnailTitlePosition.entries.forEach { pos ->
                val selected = designConfig.titlePosition == pos
                FilterChip(
                    selected = selected,
                    onClick = { onConfigChange(designConfig.copy(titlePosition = pos)) },
                    label = {
                        Text(
                            text = pos.label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = DeepNavy.copy(alpha = 0.7f),
                        labelColor = SoftBlueText,
                        selectedContainerColor = NeonCyan.copy(alpha = 0.20f),
                        selectedLabelColor = NeonCyan
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = selected,
                        borderColor = OutlineCyanGlow.copy(alpha = 0.28f),
                        selectedBorderColor = NeonCyan
                    ),
                    modifier = Modifier.testTag("${testTagPrefix}_pos_${pos.name.lowercase()}")
                )
            }

            FilterChip(
                selected = designConfig.posterColorBoost,
                onClick = { onConfigChange(designConfig.copy(posterColorBoost = !designConfig.posterColorBoost)) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.ColorLens,
                        contentDescription = "Color Boost",
                        modifier = Modifier.size(16.dp)
                    )
                },
                label = {
                    Text(
                        text = "အရောင်ကြွ",
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = DeepNavy.copy(alpha = 0.7f),
                    labelColor = SoftBlueText,
                    iconColor = SoftBlueText,
                    selectedContainerColor = GoldAccent.copy(alpha = 0.20f),
                    selectedLabelColor = GoldAccent,
                    selectedLeadingIconColor = GoldAccent
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = designConfig.posterColorBoost,
                    borderColor = OutlineCyanGlow.copy(alpha = 0.28f),
                    selectedBorderColor = GoldAccent
                ),
                modifier = Modifier.testTag("${testTagPrefix}_toggle_boost")
            )

            FilterChip(
                selected = designConfig.stackedTitle,
                onClick = { onConfigChange(designConfig.copy(stackedTitle = !designConfig.stackedTitle)) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Layers,
                        contentDescription = "Stacked Title",
                        modifier = Modifier.size(16.dp)
                    )
                },
                label = {
                    Text(
                        text = "၂-၃ တန်းခွဲ",
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = DeepNavy.copy(alpha = 0.7f),
                    labelColor = SoftBlueText,
                    iconColor = SoftBlueText,
                    selectedContainerColor = GoldAccent.copy(alpha = 0.20f),
                    selectedLabelColor = GoldAccent,
                    selectedLeadingIconColor = GoldAccent
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = designConfig.stackedTitle,
                    borderColor = OutlineCyanGlow.copy(alpha = 0.28f),
                    selectedBorderColor = GoldAccent
                ),
                modifier = Modifier.testTag("${testTagPrefix}_toggle_stacked")
            )

            FilterChip(
                selected = designConfig.autoGenerate3DPosterOnRender,
                onClick = {
                    onConfigChange(designConfig.copy(autoGenerate3DPosterOnRender = !designConfig.autoGenerate3DPosterOnRender))
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = "Auto generate 3D poster after render",
                        modifier = Modifier.size(16.dp)
                    )
                },
                label = {
                    Text(
                        text = "Render ပြီး Auto 3D",
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = DeepNavy.copy(alpha = 0.7f),
                    labelColor = SoftBlueText,
                    iconColor = SoftBlueText,
                    selectedContainerColor = GoldAccent.copy(alpha = 0.24f),
                    selectedLabelColor = GoldAccent,
                    selectedLeadingIconColor = GoldAccent
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = designConfig.autoGenerate3DPosterOnRender,
                    borderColor = OutlineCyanGlow.copy(alpha = 0.28f),
                    selectedBorderColor = GoldAccent
                ),
                modifier = Modifier.testTag("${testTagPrefix}_toggle_auto_3d")
            )
        }

        // 3. Manual re-generate 3D AI Poster button (auto-runs after Render Video when toggle is ON)
        Surface(
            color = Color.Transparent,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(
                    Brush.horizontalGradient(
                        if (!isGeneratingAiPoster) {
                            listOf(Color(0xFF422306), Color(0xFF5C3208), Color(0xFF28190A))
                        } else {
                            listOf(Color(0xFF2A2116), Color(0xFF2A2116))
                        }
                    )
                )
                .border(
                    width = 1.2.dp,
                    brush = Brush.horizontalGradient(
                        listOf(GoldAccent.copy(alpha = 0.85f), FireAccent.copy(alpha = 0.75f), GoldAccent.copy(alpha = 0.85f))
                    ),
                    shape = RoundedCornerShape(12.dp)
                )
                .clickable(enabled = !isGeneratingAiPoster, onClick = onGenerateAiPoster)
                .testTag("generate_ai_poster_btn")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                if (isGeneratingAiPoster) {
                    CircularProgressIndicator(
                        color = GoldAccent,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (hasReferenceFrame) {
                            "Video ဇာတ်ကောင်များကို 3D Model ထုတ်နေ..."
                        } else {
                            "AI 3D Poster ပုံထုတ်နေ..."
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = GoldAccent,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = "Generate 3D Character Poster",
                        tint = GoldAccent,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (hasReferenceFrame) {
                            "Video ဇာတ်ကောင်များအတိုင်း 3D Poster ထုတ်"
                        } else {
                            "AI 3D Poster ပုံထုတ်"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFFFFF3C2),
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Text(
            text = if (designConfig.autoGenerate3DPosterOnRender) {
                "Render Video ပြီးတာနဲ့ ရွေးထားတဲ့ Style အတိုင်း Video ဇာတ်ကောင်များကို 3D Poster အလိုအလျောက် တန်းထုတ်ပေးပါမည် (ခလုတ်ထပ်နှိပ်စရာမလိုပါ)။"
            } else if (hasReferenceFrame) {
                "Auto 3D ပိတ်ထားပါသည်။ လိုအပ်မှသာ အပေါ်ကခလုတ်ကို နှိပ်ပြီး 3D Poster ထုတ်နိုင်ပါသည်။"
            } else {
                "Gemini API Key ရှိပါက Video ဇာတ်ကောင်များကို ပိုမိုတူညီစွာ 3D Model ပြောင်းထုတ်ပေးနိုင်ပါသည်။"
            },
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp, lineHeight = 14.sp),
            color = SoftBlueText.copy(alpha = 0.85f)
        )
    }
}

/**
 * Translucent status badge overlaid at the bottom of the 9:16 preview while
 * the character-faithful 3D poster is automatically generating right after Render Video.
 */
@Composable
fun AutoPosterGeneratingBadge(
    visible: Boolean,
    modifier: Modifier = Modifier
) {
    if (!visible) return
    Surface(
        color = Color(0xD6261402),
        shape = RoundedCornerShape(999.dp),
        modifier = modifier
            .padding(bottom = 10.dp, start = 8.dp, end = 8.dp)
            .border(1.dp, GoldAccent.copy(alpha = 0.85f), RoundedCornerShape(999.dp))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            CircularProgressIndicator(
                color = GoldAccent,
                strokeWidth = 2.dp,
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = "3D Poster Auto ထုတ်နေ...",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                color = Color(0xFFFFF3C2),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
