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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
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
import com.example.model.GeneratedImageItem
import com.example.model.ImageAspectRatio
import com.example.model.ImageGenState
import com.example.model.ImageStylePreset
import com.example.ui.components.CinemaChip
import com.example.ui.components.CinemaIconButton
import com.example.ui.components.CinemaIconWell
import com.example.ui.components.CinemaPrimaryButton
import com.example.ui.components.CinemaSecondaryButton
import com.example.ui.components.CinemaSectionCard
import com.example.ui.components.cinemaTextFieldColors
import com.example.ui.theme.AmberWarning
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

@Composable
fun CreateImageScreen(
    state: ImageGenState,
    apiSettings: ApiSettings,
    onPromptChange: (String) -> Unit,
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
    val hasGeminiKey = apiSettings.geminiKey.isNotBlank()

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
                            icon = Icons.Rounded.Image,
                            tint = ElectricBlue,
                            size = 40.dp,
                            iconSize = 21.dp
                        )
                        Column {
                            Text(
                                text = "Create Image",
                                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                color = TextWhite
                            )
                            Text(
                                text = if (isEnglish) "Describe any image and generate with AI"
                                else "လိုချင်တဲ့ ပုံကို စာသားရေးပြီး AI ဖြင့် ထုတ်လုပ်ပါ",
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

            // Missing Gemini API Key notice
            if (!hasGeminiKey) {
                item {
                    CinemaSectionCard(
                        borderColor = AmberWarning.copy(alpha = 0.5f),
                        containerColor = Color(0xFFFFFBEB),
                        contentPadding = PaddingValues(14.dp),
                        verticalSpacing = 8.dp
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CinemaIconWell(
                                icon = Icons.Rounded.Key,
                                tint = AmberWarning,
                                size = 34.dp,
                                iconSize = 18.dp
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isEnglish) "Gemini API Key Required" else "Gemini API Key ထည့်ရန် လိုအပ်ပါသည်",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = TextWhite
                                )
                                Text(
                                    text = if (isEnglish) "Add your personal Gemini API key in Settings → API Key to generate images."
                                    else "ပုံထုတ်လုပ်ရန် Settings → API Key တွင် မိမိ၏ Gemini Key ကို ထည့်သွင်းပေးပါ။",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SoftBlueText
                                )
                            }
                        }
                        CinemaSecondaryButton(
                            text = if (isEnglish) "Open Settings" else "Settings ဖွင့်မည်",
                            icon = Icons.Rounded.Settings,
                            onClick = onOpenSettings,
                            accentColor = ElectricBlue,
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "create_image_open_settings_button"
                        )
                    }
                }
            }

            // Prompt & Options Card
            item {
                CinemaSectionCard(
                    contentPadding = PaddingValues(14.dp),
                    verticalSpacing = 12.dp
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isEnglish) "Image Prompt" else "ထုတ်လိုသည့် ပုံအကြောင်းအရာ (Prompt)",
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
                                text = if (isEnglish) "Example: Cinematic rainy night in Yangon with neon lights..."
                                else "ဥပမာ - မိုးရွာနေတဲ့ ရန်ကုန်ညလမ်းမပေါ်မှာ နီယွန်မီးရောင်တွေ လက်နေတဲ့ပုံ...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MutedBlueText
                            )
                        },
                        minLines = 3,
                        maxLines = 5,
                        shape = RoundedCornerShape(14.dp),
                        colors = cinemaTextFieldColors()
                    )

                    // Quick Sample Prompts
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
                                text = if (isEnglish) "Style" else "ပုံစံ (Style)",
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

                    CinemaPrimaryButton(
                        text = if (state.isGenerating) {
                            if (isEnglish) "Generating Image..." else "ပုံထုတ်လုပ်နေပါသည်..."
                        } else {
                            "Create Image"
                        },
                        icon = Icons.Rounded.AutoAwesome,
                        loading = state.isGenerating,
                        enabled = !state.isGenerating && state.prompt.isNotBlank(),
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
                                text = if (isEnglish) "Creating your AI artwork..." else "AI ဖြင့် ပုံဆွဲပေးနေပါသည်...",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = TextWhite
                            )
                        }
                    }
                }
            }

            // Active Generated Image Preview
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
                                    text = "${item.aspectRatio.label} • AI Image",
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
                                contentDescription = item.prompt,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(item.aspectRatio.previewRatio.coerceIn(0.56f, 1.85f))
                            )
                        }

                        if (item.prompt.isNotBlank()) {
                            Text(
                                text = item.prompt,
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
                                        caption = item.prompt,
                                        chooserTitle = if (isEnglish) "Share AI Image" else "AI ပုံ Share လုပ်ရန်"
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
                            text = if (isEnglish) "Recent Images (${state.history.size})"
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
                                        contentDescription = historyItem.prompt,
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
