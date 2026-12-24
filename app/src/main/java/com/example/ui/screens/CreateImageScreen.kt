package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.MovieFilter
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Title
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.model.ApiSettings
import com.example.model.AppLanguage
import com.example.model.CreateImageMode
import com.example.model.GeneratedImageItem
import com.example.model.ImageAspectRatio
import com.example.model.ImageGenState
import com.example.model.ImageStylePreset
import com.example.model.PosterTheme
import com.example.model.SubtitleFontFamily
import com.example.ui.components.CinemaChip
import com.example.ui.components.CinemaIconButton
import com.example.ui.components.CinemaIconWell
import com.example.ui.components.CinemaPrimaryButton
import com.example.ui.components.CinemaSecondaryButton
import com.example.ui.components.CinemaSectionCard
import com.example.ui.components.cinemaTextFieldColors
import com.example.ui.theme.DarkBlueSurface
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.MutedBlueText
import com.example.ui.theme.OutlineCyanGlow
import com.example.ui.theme.SoftBlueText
import com.example.ui.theme.TextWhite
import com.example.util.ShareHelper
import java.io.File

private val SAMPLE_PROMPTS_MM = listOf(
    "မိုးရွာနေတဲ့ ရန်ကုန်ည မြင်ကွင်း" to "A cinematic rainy night street in Yangon with neon reflections on wet asphalt, golden pagoda glowing in the distance",
    "Action ဇာတ်ကား Poster" to "Dramatic movie poster of a lone hero standing on a futuristic rooftop at sunset, fiery orange clouds, blue rim lighting",
    "Cute 3D ကာတွန်း ကြောင်လေး" to "Adorable 3D Pixar-style fluffy cat wearing tiny filmmaker headphones inside a cozy glowing studio"
)

private val POSTER_BADGE_PRESETS = listOf(
    "ဇာတ်လမ်းအကျဉ်း",
    "PART 1",
    "PLOT TWIST",
    "MUST WATCH",
    "ဗျူဟာ"
)

@Composable
fun CreateImageScreen(
    state: ImageGenState,
    apiSettings: ApiSettings,
    onModeChange: (CreateImageMode) -> Unit,
    onPromptChange: (String) -> Unit,
    onCharacterCountChange: (Int) -> Unit,
    onCharactersPromptChange: (String) -> Unit,
    onPosterTitleChange: (String) -> Unit,
    onPosterCaptionChange: (String) -> Unit,
    onPosterBadgeChange: (String) -> Unit,
    onPosterThemeChange: (PosterTheme) -> Unit,
    onPosterFontChange: (SubtitleFontFamily) -> Unit,
    onAutoFillFromStory: () -> Unit,
    onReapplyPosterText: () -> Unit,
    onSelectAspectRatio: (ImageAspectRatio) -> Unit,
    onSelectStylePreset: (ImageStylePreset) -> Unit,
    onGenerateClick: () -> Unit,
    onSelectHistoryItem: (GeneratedImageItem) -> Unit,
    onDownloadImage: (GeneratedImageItem) -> Unit,
    onDeleteImage: (String) -> Unit,
    onOpenSettings: () -> Unit
) {
    val context = LocalContext.current
    val isEnglish = apiSettings.appLanguage == AppLanguage.ENGLISH
    val isPosterMode = state.mode == CreateImageMode.POSTER

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DeepNavy),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .testTag("create_image_screen"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        CinemaIconWell(
                            icon = if (isPosterMode) Icons.Rounded.MovieFilter else Icons.Rounded.Image,
                            tint = ElectricBlue,
                            size = 40.dp,
                            iconSize = 21.dp
                        )
                        Column {
                            Text(
                                text = if (isPosterMode) "AI Poster" else "Create Image",
                                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                color = TextWhite
                            )
                            Text(
                                text = if (isPosterMode) {
                                    if (isEnglish) "3–4 character movie covers with Title & Caption"
                                    else "ဇာတ်ကောင် ၃/၄ ကောင်ပါ Title နှင့် Caption မျက်နှာဖုံး ထုတ်လုပ်ပါ"
                                } else {
                                    if (isEnglish) "Describe any image and generate with AI"
                                    else "လိုချင်တဲ့ ပုံကို စာသားရေးပြီး AI ဖြင့် ထုတ်လုပ်ပါ"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = SoftBlueText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    CinemaIconButton(
                        icon = Icons.Rounded.Settings,
                        contentDescription = if (isEnglish) "Settings" else "ဆက်တင်များ",
                        onClick = onOpenSettings,
                        testTag = "create_image_settings_button"
                    )
                }
            }

            // Mode Toggle: AI Poster vs AI Image
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CreateImageMode.entries.forEach { mode ->
                        val selected = state.mode == mode
                        Surface(
                            onClick = { onModeChange(mode) },
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) ElectricBlue else DarkBlueSurface,
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (selected) ElectricBlue else OutlineCyanGlow
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("create_image_mode_${mode.name.lowercase()}")
                        ) {
                            Row(
                                modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (mode == CreateImageMode.POSTER) Icons.Rounded.MovieFilter else Icons.Rounded.Image,
                                    contentDescription = null,
                                    tint = if (selected) Color.White else SoftBlueText,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.size(6.dp))
                                Text(
                                    text = if (isEnglish) mode.labelEn else mode.labelMm,
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (selected) Color.White else TextWhite,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // Story / Characters / Prompt Card
            item {
                CinemaSectionCard(
                    contentPadding = PaddingValues(14.dp),
                    verticalSpacing = 12.dp
                ) {
                    if (isPosterMode) {
                        // One-tap auto-fill from Recap story
                        CinemaSecondaryButton(
                            text = if (state.isExtractingStory) {
                                if (isEnglish) "Reading story..." else "ဇာတ်လမ်းမှ ဖတ်ယူနေသည်..."
                            } else {
                                if (isEnglish) "Auto-Fill from Story" else "ဇာတ်လမ်းမှ ၃/၄ ကောင် + Title ဖြည့်မည်"
                            },
                            icon = Icons.Rounded.AutoFixHigh,
                            accentColor = ElectricBlue,
                            enabled = !state.isExtractingStory && !state.isGenerating,
                            height = 48.dp,
                            onClick = onAutoFillFromStory,
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "poster_autofill_story_button"
                        )

                        // Character count selector (3 or 4)
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Group,
                                    contentDescription = null,
                                    tint = ElectricBlue,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = if (isEnglish) "Main Characters on Poster" else "မျက်နှာဖုံးပေါ်ပါမည့် ဇာတ်ကောင်အရေအတွက်",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = TextWhite
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(3, 4).forEach { count ->
                                    CinemaChip(
                                        label = if (isEnglish) "$count Characters" else "ဇာတ်ကောင် $count ကောင်",
                                        selected = state.characterCount == count,
                                        onClick = { onCharacterCountChange(count) },
                                        testTag = "poster_char_count_$count"
                                    )
                                }
                            }
                        }

                        // Characters visual description input
                        OutlinedTextField(
                            value = state.charactersPrompt,
                            onValueChange = onCharactersPromptChange,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("poster_characters_input"),
                            label = {
                                Text(if (isEnglish) "Characters (${state.characterCount} leads)" else "ဇာတ်ကောင် ${state.characterCount} ကောင် အကြောင်း (Optional)")
                            },
                            placeholder = {
                                Text(
                                    text = if (isEnglish) "e.g. young brave hero, mystery girl, masked villain, wise elder"
                                    else "ဥပမာ - ရဲရင့်တဲ့ လူငယ်၊ လျှို့ဝှက်မိန်းကလေး၊ မျက်နှာဖုံးတပ် လူဆိုး၊ ဆရာကြီး",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MutedBlueText
                                )
                            },
                            minLines = 2,
                            maxLines = 4,
                            shape = RoundedCornerShape(14.dp),
                            colors = cinemaTextFieldColors()
                        )
                    }

                    // Scene / Story Prompt
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isPosterMode) {
                                if (isEnglish) "Story Scene / Background" else "ဇာတ်လမ်း မြင်ကွင်း / နောက်ခံ"
                            } else {
                                if (isEnglish) "Image Prompt" else "ထုတ်လိုသည့် ပုံအကြောင်းအရာ (Prompt)"
                            },
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = TextWhite
                        )
                        if (state.prompt.isNotBlank()) {
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(role = Role.Button) { onPromptChange("") }
                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = if (isEnglish) "Clear prompt" else "စာသားရှင်းရန်",
                                        tint = SoftBlueText,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = if (isEnglish) "Clear" else "ရှင်းရန်",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SoftBlueText
                                    )
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = state.prompt,
                        onValueChange = onPromptChange,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("create_image_prompt_input"),
                        placeholder = {
                            Text(
                                text = if (isPosterMode) {
                                    if (isEnglish) "Example: Rainy neon city night with dramatic lightning behind them..."
                                    else "ဥပမာ - မိုးရွာနေတဲ့ မြို့ကြီးညမှာ လျှပ်စီးလက်နေတဲ့ အလွန်စိတ်လှုပ်ရှားစရာ မြင်ကွင်း..."
                                } else {
                                    if (isEnglish) "Example: Cinematic rainy night in Yangon with neon lights..."
                                    else "ဥပမာ - မိုးရွာနေတဲ့ ရန်ကုန်ညလမ်းမပေါ်မှာ နီယွန်မီးရောင်တွေ လက်နေတဲ့ပုံ..."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MutedBlueText
                            )
                        },
                        minLines = if (isPosterMode) 2 else 3,
                        maxLines = 5,
                        shape = RoundedCornerShape(14.dp),
                        colors = cinemaTextFieldColors()
                    )

                    if (!isPosterMode) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            SAMPLE_PROMPTS_MM.forEach { (label, promptText) ->
                                CinemaChip(
                                    label = label,
                                    selected = false,
                                    onClick = { onPromptChange(promptText) }
                                )
                            }
                        }
                    }
                }
            }

            // Poster Title, Caption, Badge & Theme Card
            if (isPosterMode) {
                item {
                    CinemaSectionCard(
                        contentPadding = PaddingValues(14.dp),
                        verticalSpacing = 12.dp
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Title,
                                contentDescription = null,
                                tint = ElectricBlue,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (isEnglish) "Title & Caption Overlay" else "Title နှင့် Caption စာသား",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = TextWhite
                            )
                        }

                        OutlinedTextField(
                            value = state.posterTitle,
                            onValueChange = onPosterTitleChange,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("poster_title_input"),
                            label = {
                                Text(if (isEnglish) "Poster Title" else "မျက်နှာဖုံး ခေါင်းစဉ် (Title)")
                            },
                            placeholder = {
                                Text(
                                    text = if (isEnglish) "e.g. Shadows of Revenge" else "ဥပမာ - လက်စားချေခြင်း၏ အရိပ်",
                                    color = MutedBlueText
                                )
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = cinemaTextFieldColors()
                        )

                        OutlinedTextField(
                            value = state.posterCaption,
                            onValueChange = onPosterCaptionChange,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("poster_caption_input"),
                            label = {
                                Text(if (isEnglish) "Caption / Tagline" else "အောက်စာတန်း / Hook (Caption)")
                            },
                            placeholder = {
                                Text(
                                    text = if (isEnglish) "e.g. One betrayal changed everything forever"
                                    else "ဥပမာ - သစ္စာဖောက်မှုတစ်ခုကြောင့် အားလုံးပြောင်းလဲသွားချိန်...",
                                    color = MutedBlueText
                                )
                            },
                            minLines = 1,
                            maxLines = 3,
                            shape = RoundedCornerShape(14.dp),
                            colors = cinemaTextFieldColors()
                        )

                        // Top Badge input + quick chips
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedTextField(
                                value = state.posterBadge,
                                onValueChange = onPosterBadgeChange,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("poster_badge_input"),
                                label = {
                                    Text(if (isEnglish) "Top Badge (Optional)" else "ထိပ်စည်း တံဆိပ် (Optional)")
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                colors = cinemaTextFieldColors()
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                CinemaChip(
                                    label = if (isEnglish) "None" else "မထည့်",
                                    selected = state.posterBadge.isBlank(),
                                    onClick = { onPosterBadgeChange("") }
                                )
                                POSTER_BADGE_PRESETS.forEach { badge ->
                                    CinemaChip(
                                        label = badge,
                                        selected = state.posterBadge == badge,
                                        onClick = { onPosterBadgeChange(badge) }
                                    )
                                }
                            }
                        }

                        // Theme Mood Selector
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = if (isEnglish) "Poster Theme" else "Poster အရောင်ဒီဇိုင်း",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = TextWhite
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                PosterTheme.entries.forEach { theme ->
                                    CinemaChip(
                                        label = theme.label,
                                        selected = state.posterTheme == theme,
                                        onClick = { onPosterThemeChange(theme) },
                                        testTag = "poster_theme_${theme.name.lowercase()}"
                                    )
                                }
                            }
                        }

                        // Font selector for sharp Myanmar Title/Caption
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = if (isEnglish) "Title Font" else "မြန်မာဖောင့်",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = TextWhite
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                SubtitleFontFamily.entries.forEach { font ->
                                    CinemaChip(
                                        label = font.label,
                                        selected = state.posterFont == font,
                                        onClick = { onPosterFontChange(font) },
                                        testTag = "poster_font_${font.name.lowercase()}"
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Ratio, Style & Generate Button Card
            item {
                CinemaSectionCard(
                    contentPadding = PaddingValues(14.dp),
                    verticalSpacing = 12.dp
                ) {
                    // Aspect Ratio Selector
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = if (isEnglish) "Aspect Ratio" else "ပုံအချိုး (Aspect Ratio)",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = TextWhite
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ImageAspectRatio.entries.forEach { ratio ->
                                CinemaChip(
                                    label = ratio.label,
                                    selected = state.aspectRatio == ratio,
                                    onClick = { onSelectAspectRatio(ratio) },
                                    testTag = "create_image_ratio_${ratio.name.lowercase()}"
                                )
                            }
                        }
                    }

                    // Style Preset Selector
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Palette,
                                contentDescription = null,
                                tint = ElectricBlue,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (isEnglish) "Art Style" else "ပုံစံ (Style)",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = TextWhite
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ImageStylePreset.entries.forEach { style ->
                                CinemaChip(
                                    label = style.label,
                                    selected = state.stylePreset == style,
                                    onClick = { onSelectStylePreset(style) },
                                    testTag = "create_image_style_${style.name.lowercase()}"
                                )
                            }
                        }
                    }

                    val canGenerate = !state.isGenerating && !state.isExtractingStory && (
                        state.prompt.isNotBlank() || (isPosterMode && state.charactersPrompt.isNotBlank())
                        )

                    CinemaPrimaryButton(
                        text = if (state.isGenerating) {
                            if (isPosterMode) {
                                if (isEnglish) "Creating AI Poster..." else "AI Poster ဖန်တီးနေပါသည်..."
                            } else {
                                if (isEnglish) "Generating Image..." else "ပုံထုတ်လုပ်နေပါသည်..."
                            }
                        } else {
                            if (isPosterMode) {
                                if (isEnglish) "Create AI Poster" else "AI Poster ထုတ်လုပ်မည်"
                            } else {
                                "Create Image"
                            }
                        },
                        icon = Icons.Rounded.AutoAwesome,
                        loading = state.isGenerating,
                        enabled = canGenerate,
                        onClick = onGenerateClick,
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "create_image_generate_button"
                    )
                }
            }

            // Error Card
            state.errorMessage?.let { errorMsg ->
                item {
                    CinemaSectionCard(
                        borderColor = ErrorCrimson.copy(alpha = 0.5f),
                        containerColor = Color(0xFFFEF2F2),
                        contentPadding = PaddingValues(14.dp),
                        verticalSpacing = 6.dp,
                        modifier = Modifier.testTag("create_image_error_card")
                    ) {
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = ErrorCrimson,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = errorMsg,
                                style = MaterialTheme.typography.bodySmall,
                                color = ErrorCrimson,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // Generating Placeholder
            if (state.isGenerating && state.currentImage == null) {
                item {
                    CinemaSectionCard(
                        contentPadding = PaddingValues(28.dp),
                        verticalSpacing = 12.dp
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(
                                color = ElectricBlue,
                                strokeWidth = 3.dp,
                                modifier = Modifier.size(36.dp)
                            )
                            Text(
                                text = if (isPosterMode) {
                                    if (isEnglish) "Drawing ${state.characterCount} characters & composing poster..."
                                    else "ဇာတ်ကောင် ${state.characterCount} ကောင် မျက်နှာဖုံး ဖန်တီးနေပါသည်..."
                                } else {
                                    if (isEnglish) "Creating your AI artwork..." else "AI ဖြင့် ပုံဆွဲပေးနေပါသည်..."
                                },
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = TextWhite
                            )
                        }
                    }
                }
            }

            // Active Generated Image / Poster Preview
            state.currentImage?.let { item ->
                item(key = "preview_${item.id}") {
                    CinemaSectionCard(
                        contentPadding = PaddingValues(12.dp),
                        verticalSpacing = 10.dp,
                        modifier = Modifier.testTag("create_image_result_card")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = EmeraldSuccess,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "${item.aspectRatio.label} • ${if (item.isPoster) "AI Poster" else "AI Image"}",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = TextWhite,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            CinemaIconButton(
                                icon = Icons.Rounded.DeleteOutline,
                                contentDescription = if (isEnglish) "Delete image" else "ပုံဖျက်ရန်",
                                onClick = { onDeleteImage(item.id) },
                                tint = ErrorCrimson,
                                borderColor = ErrorCrimson.copy(alpha = 0.35f),
                                size = 38.dp,
                                testTag = "create_image_delete_button"
                            )
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(DarkBlueSurface)
                                .border(1.dp, OutlineCyanGlow, RoundedCornerShape(14.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            AsyncImage(
                                model = File(item.filePath),
                                contentDescription = item.posterTitle.ifBlank { item.prompt },
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(item.aspectRatio.previewRatio.coerceIn(0.56f, 1.85f))
                            )
                        }

                        val canReapply = item.isPoster && !item.rawArtworkPath.isNullOrBlank() && File(item.rawArtworkPath).exists()
                        if (canReapply) {
                            CinemaSecondaryButton(
                                text = if (isEnglish) "Apply Updated Title / Caption" else "စာသား / Theme အသစ် ပြန်တင်မည်",
                                icon = Icons.Rounded.Refresh,
                                accentColor = ElectricBlue,
                                enabled = !state.isGenerating,
                                height = 48.dp,
                                onClick = onReapplyPosterText,
                                modifier = Modifier.fillMaxWidth(),
                                testTag = "poster_reapply_text_button"
                            )
                        }

                        val previewSubtitle = item.posterTitle.ifBlank { item.prompt }
                        if (previewSubtitle.isNotBlank()) {
                            Text(
                                text = previewSubtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = SoftBlueText,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val isSaved = !item.savedGalleryUri.isNullOrBlank()
                            CinemaPrimaryButton(
                                text = if (isSaved) {
                                    if (isEnglish) "Saved" else "သိမ်းပြီး"
                                } else {
                                    if (isEnglish) "Download" else "Gallery သိမ်းမည်"
                                },
                                icon = if (isSaved) Icons.Rounded.CheckCircle else Icons.Rounded.Download,
                                loading = state.isSaving,
                                enabled = !state.isSaving,
                                onClick = { onDownloadImage(item) },
                                modifier = Modifier.weight(1f),
                                testTag = "create_image_download_button"
                            )
                            CinemaSecondaryButton(
                                text = "Share",
                                icon = Icons.Rounded.Share,
                                accentColor = ElectricBlue,
                                height = 50.dp,
                                onClick = {
                                    val file = File(item.filePath)
                                    val mime = when {
                                        file.name.endsWith(".jpg", ignoreCase = true) -> "image/jpeg"
                                        file.name.endsWith(".webp", ignoreCase = true) -> "image/webp"
                                        else -> "image/png"
                                    }
                                    ShareHelper.shareMediaFile(
                                        context = context,
                                        file = file,
                                        mimeType = mime,
                                        caption = item.posterCaption.ifBlank { item.prompt },
                                        chooserTitle = if (isEnglish) "Share AI Poster" else "AI ပုံ Share လုပ်ရန်"
                                    )
                                },
                                modifier = Modifier.weight(1f),
                                testTag = "create_image_share_button"
                            )
                        }
                    }
                }
            }

            // History Strip
            if (state.history.size > 1) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = if (isEnglish) "Recent (${state.history.size})"
                            else "ထုတ်လုပ်ပြီးသား ပုံများ (${state.history.size})",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = TextWhite
                        )
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(state.history, key = { it.id }) { historyItem ->
                                val isCurrent = state.currentImage?.id == historyItem.id
                                Surface(
                                    onClick = { onSelectHistoryItem(historyItem) },
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(
                                        width = if (isCurrent) 2.dp else 1.dp,
                                        color = if (isCurrent) ElectricBlue else OutlineCyanGlow
                                    ),
                                    modifier = Modifier.size(78.dp)
                                ) {
                                    AsyncImage(
                                        model = File(historyItem.filePath),
                                        contentDescription = historyItem.posterTitle.ifBlank { historyItem.prompt },
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(12.dp)) }
        }
    }
}
