package com.example.model

import android.net.Uri

const val APP_BRAND_NAME = "NT Recap"
val APP_VERSION_LABEL: String
    get() = "v${com.example.BuildConfig.VERSION_NAME} (#${com.example.BuildConfig.VERSION_CODE})"
const val NARA_MINI_MODEL_ID = "YeeNyunn/nara-mini-v1"

const val ROUTE_SETTINGS = "settings"
const val ROUTE_SCRIPT_PROCESSING = "script_processing"
const val ROUTE_SCRIPT_RESULT = "script_result"

enum class AppTab(val route: String, val label: String) {
    HOME("home", "ပင်မစာမျက်နှာ"),
    STUDIO("studio", "Studio"),
    PROCESSING("processing", "လုပ်ဆောင်မှု"),
    PROJECTS("projects", "Projects"),
    SCRIPT("script", "Script")
}

enum class SttEngine(val label: String) {
    ASSEMBLY_AI("AssemblyAI / Backup")
}

enum class LlmEngine(val label: String) {
    GEMINI_FREE("Gemini (Primary)"),
    GROQ_LLAMA("Groq Llama (Backup)")
}

// Nara Mini v1 (YeeNyunn/nara-mini-v1) is the ONLY TTS engine for NT Recap.
enum class VoiceEngine(val label: String, val modelId: String) {
    NARA_MINI_V1("Nara Mini v1", NARA_MINI_MODEL_ID)
}

enum class NaraVoicePreset(
    val voiceId: String,
    val displayName: String,
    val gender: VoiceGender
) {
    SHOON("shoon", "Shoon", VoiceGender.FEMALE),
    THAZIN("thazin", "Thazin", VoiceGender.FEMALE),
    KO_BANYAR("ko-banyar", "Ko Banyar", VoiceGender.MALE),
    HTET_MYAT("htet-myat", "Htet Myat", VoiceGender.MALE);

    companion object {
        fun forGender(gender: VoiceGender): NaraVoicePreset = when (gender) {
            VoiceGender.FEMALE -> SHOON
            VoiceGender.MALE -> KO_BANYAR
        }

        fun fromVoiceId(voiceId: String?): NaraVoicePreset {
            val trimmed = voiceId?.trim().orEmpty()
            return entries.firstOrNull { it.voiceId.equals(trimmed, ignoreCase = true) || it.name.equals(trimmed, ignoreCase = true) }
                ?: SHOON
        }
    }
}

enum class OverlayGridPosition(
    val xFraction: Float,
    val yFraction: Float,
    val arrowLabel: String,
    val label: String
) {
    TOP_LEFT(0.14f, 0.09f, "↖", "ဘယ်အပေါ်"),
    TOP_CENTER(0.50f, 0.09f, "↑", "အလယ်အပေါ်"),
    TOP_RIGHT(0.86f, 0.09f, "↗", "ညာအပေါ်"),
    MIDDLE_LEFT(0.14f, 0.50f, "←", "ဘယ်အလယ်"),
    CENTER(0.50f, 0.50f, "●", "ဗဟို"),
    MIDDLE_RIGHT(0.86f, 0.50f, "→", "ညာအလယ်"),
    BOTTOM_LEFT(0.14f, 0.89f, "↙", "ဘယ်အောက်"),
    BOTTOM_CENTER(0.50f, 0.89f, "↓", "အလယ်အောက်"),
    BOTTOM_RIGHT(0.86f, 0.89f, "↘", "ညာအောက်");

    companion object {
        fun fromName(name: String?, default: OverlayGridPosition): OverlayGridPosition {
            return entries.firstOrNull { it.name == name } ?: default
        }

        fun nearestTo(x: Float, y: Float): OverlayGridPosition {
            return entries.minByOrNull { pos ->
                val dx = pos.xFraction - x
                val dy = pos.yFraction - y
                dx * dx + dy * dy
            } ?: TOP_RIGHT
        }
    }
}

enum class VoiceGender(val label: String) {
    FEMALE("အမျိုးသမီးအသံ (Female)"),
    MALE("အမျိုးသားအသံ (Male)")
}

enum class DetectedLanguage(val label: String, val localeTag: String) {
    MYANMAR("မြန်မာ (Unicode)", "my-MM"),
    AMERICAN_ENGLISH("English (US)", "en-US"),
    BRITISH_ENGLISH("English (UK)", "en-GB")
}

enum class VideoAspectRatioOption(val label: String, val targetAspect: Float?) {
    ORIGINAL("မူရင်းအတိုင်း (Original)", null),
    RATIO_9_16("9:16 (Vertical)", 9f / 16f),
    RATIO_16_9("16:9 (Landscape)", 16f / 9f)
}

enum class VideoQualityOption(val label: String, val shortEdgePx: Int, val bitrateBps: Int) {
    HD_720P("720p HD", 720, 4_200_000),
    FHD_1080P("1080p Full HD", 1080, 6_500_000)
}

enum class SubtitleFontFamily(val label: String) {
    ZAWGYI_ONE("Zawgyi-One"),
    NOTO_SANS_MYANMAR("Noto Sans Myanmar"),
    PADAUK("Padauk")
}

enum class SubtitleTextAlign(val label: String) {
    LEFT("ဘယ်"),
    CENTER("အလယ်"),
    RIGHT("ညာ")
}

enum class WatermarkFontWeight(val label: String) {
    NORMAL("ပုံမှန်"),
    MEDIUM("အလတ်"),
    BOLD("အထူ")
}

enum class ApiKeyField {
    ASSEMBLY_AI,
    GROQ_PRIMARY,
    GROQ_BACKUP,
    GEMINI,
    HUGGING_FACE
}

data class ProviderDiagnosticState(
    val groqConnected: Boolean? = null,
    val groqStatus: String = "စစ်ဆေးမထားပါ",
    val geminiConnected: Boolean? = null,
    val geminiStatus: String = "စစ်ဆေးမထားပါ",
    val assemblyConnected: Boolean? = null,
    val assemblyStatus: String = "စစ်ဆေးမထားပါ",
    val naraConnected: Boolean? = null,
    val naraStatus: String = "API Key မလိုအပ်ပါ ($NARA_MINI_MODEL_ID)",
    val isTesting: Boolean = false
)

data class ApiSettings(
    val hasEnvAssemblyKey: Boolean = false,
    val hasEnvGroqKey: Boolean = false,
    val groqKey1: String = "",
    val groqKey2: String = "",
    val geminiKey: String = "",
    val assemblyKey: String = "",
    val huggingFaceToken: String = "",
    val sttEngine: SttEngine = SttEngine.ASSEMBLY_AI,
    val llmEngine: LlmEngine = LlmEngine.GEMINI_FREE,
    val voiceEngine: VoiceEngine = VoiceEngine.NARA_MINI_V1,
    val naraVoicePreset: NaraVoicePreset = NaraVoicePreset.SHOON,
    val voiceGender: VoiceGender = VoiceGender.FEMALE,
    val speakingSpeed: Float = 1.15f,
    val voiceVolume: Float = 1.0f,
    val subtitleEnabled: Boolean = true,
    val subtitleFont: SubtitleFontFamily = SubtitleFontFamily.ZAWGYI_ONE,
    val subtitleSizeSp: Float = 22f,
    val subtitleVerticalPosition: Float = 0.80f,
    val videoAspectRatio: VideoAspectRatioOption = VideoAspectRatioOption.ORIGINAL,
    val videoQuality: VideoQualityOption = VideoQualityOption.FHD_1080P,
    val appLanguage: AppLanguage = AppLanguage.MYANMAR
) {
    fun activeGroqKey(): String = groqKey1.trim().ifBlank { groqKey2.trim() }

    fun backupGroqKey(): String? {
        val primary = activeGroqKey()
        val other = if (primary == groqKey1.trim()) groqKey2.trim() else groqKey1.trim()
        return other.takeIf { it.isNotBlank() && it != primary }
    }

    fun hasTranslationKey(): Boolean = activeGroqKey().isNotBlank() || geminiKey.isNotBlank()

    fun hasSttKey(): Boolean = assemblyKey.isNotBlank() || activeGroqKey().isNotBlank() || geminiKey.isNotBlank()

    fun missingRequiredProviders(): List<String> = buildList {
        if (!hasSttKey() || !hasTranslationKey()) {
            add("Gemini / Groq")
        }
    }

    fun hasAllRequiredKeys(): Boolean = missingRequiredProviders().isEmpty()
}

data class SubtitleConfig(
    val enabled: Boolean = true,
    val textColorArgb: Int = 0xFFFFFFFF.toInt(),
    val outlineColorArgb: Int = 0xFF000000.toInt(),
    val outlineThickness: Float = 6f,
    val fontSizeSp: Float = 22f,
    val fontFamily: SubtitleFontFamily = SubtitleFontFamily.ZAWGYI_ONE,
    val isBold: Boolean = true,
    val textAlignment: SubtitleTextAlign = SubtitleTextAlign.CENTER,
    val verticalPosition: Float = 0.82f,
    val horizontalPosition: Float = 0.50f,
    // Part 3 Section 3: Background is transparent by default (no solid black rectangle)
    val backgroundOpacity: Float = 0.0f,
    val shadowEnabled: Boolean = true,
    val lineSpacingMultiplier: Float = 1.25f,
    val maxWidthFraction: Float = 0.88f
)

data class BlurOverlayConfig(
    val enabled: Boolean = false,
    val centerX: Float = 0.50f,
    val centerY: Float = 0.86f,
    val widthFraction: Float = 0.88f,
    val heightFraction: Float = 0.11f,
    val opacity: Float = 0.55f,
    val frostIntensity: Float = 0.70f,
    val cornerRadiusFraction: Float = 0.25f
)

data class WatermarkConfig(
    val text: String = APP_BRAND_NAME,
    val textColorArgb: Int = 0xFFFFFFFF.toInt(),
    val xFraction: Float = OverlayGridPosition.TOP_RIGHT.xFraction,
    val yFraction: Float = OverlayGridPosition.TOP_RIGHT.yFraction,
    val textGridPosition: OverlayGridPosition = OverlayGridPosition.TOP_RIGHT,
    val fontSizeSp: Float = 15f,
    val opacity: Float = 0.85f,
    val fontWeight: WatermarkFontWeight = WatermarkFontWeight.BOLD,
    val outlineEnabled: Boolean = true,
    val shadowEnabled: Boolean = true,
    val logoImagePath: String = "",
    val logoEnabled: Boolean = false,
    val logoSizeFraction: Float = 0.12f,
    val logoOpacity: Float = 0.92f,
    val logoGridPosition: OverlayGridPosition = OverlayGridPosition.TOP_LEFT
)

data class StudioOverlayConfig(
    val subtitleConfig: SubtitleConfig = SubtitleConfig(),
    val blurConfig: BlurOverlayConfig = BlurOverlayConfig(),
    val watermarkConfig: WatermarkConfig = WatermarkConfig(),
    // Dialogue-removed original BGM & SFX mix level (0% = voiceover only, 35% default = balanced BGM/SFX bed)
    val originalAudioMixLevel: Float = 0.35f,
    val voiceVolumeLevel: Float = 1.0f,
    val aspectRatioOption: VideoAspectRatioOption = VideoAspectRatioOption.ORIGINAL,
    val qualityOption: VideoQualityOption = VideoQualityOption.FHD_1080P
)

enum class StudioToolTab(val title: String, val subtitle: String) {
    SUBTITLE("စာတန်းပုံစံ", "Font, အရောင်နှင့် နေရာ"),
    BLUR("စာတန်း Blur", "မူရင်းစာတန်း ဖုံးအုပ်ရန်"),
    VIDEO_OUTPUT("Video အပြင်အဆင်", "Aspect Ratio & 720p/1080p"),
    WATERMARK("Watermark", "စာသားနှင့် တည်နေရာ")
}

enum class ClipTransitionEffect(val label: String, val shortLabel: String) {
    CROSSFADE("ချောမွေ့မှိန်ပျောက်", "Fade"),
    SLIDE_LEFT("ဘေးသို့လျှော", "Slide"),
    ZOOM_PULSE("ချဲ့/ချုံ့ Zoom", "Zoom"),
    FLASH_CUT("အလင်းဖျတ် Flash", "Flash")
}

enum class PromoSourceMode(val shortLabel: String) {
    RECORDING_VIDEO("Video"),
    SCREENSHOTS("Photos")
}

enum class RecordingSyncMode(val label: String, val shortLabel: String) {
    AUTO_FIT("အချိန်ကိုက် အလိုအလျောက်ခုတ်/ညှိ", "Auto-Sync"),
    TRIM_END("ပုံမှန်မြန်နှုန်း • အဆုံးဖြတ်", "Trim End")
}

enum class ScriptPipelineStepType(val label: String, val subtitle: String) {
    PREPARE_SOURCE("Source စစ်ဆေးခြင်း", "Recording Video သို့မဟုတ် Screenshot ပုံများနှင့် Script စစ်ဆေးနေသည်"),
    VOICEOVER("မြန်မာအသံ ပြင်ဆင်ခြင်း", "Nara Mini v1 မြန်မာအသံ ဖန်တီး/စစ်ဆေးနေသည်"),
    TIMING_SYNC("အချိန်ကိုက် ညှိနှိုင်းခြင်း", "Source ကြာချိန်နှင့် စာတန်း Timing ချိန်ညှိနေသည်"),
    RENDER_VIDEO("Clip Video (MP4) ထုတ်လုပ်ခြင်း", "အသံ၊ စာတန်းနှင့် Effect များ ပေါင်းစပ် Encoding ပြုလုပ်နေသည်"),
    GENERATE_ASSETS("Thumbnail & Hashtags", "9:16 Cover ပုံ 4 ပုံ၊ ခေါင်းစဉ်နှင့် Hashtags ပြင်ဆင်နေသည်")
}

data class ScriptPipelineStepUi(
    val type: ScriptPipelineStepType,
    val status: PipelineStepStatus = PipelineStepStatus.PENDING,
    val detail: String = type.subtitle
)

fun defaultScriptPipelineSteps(): List<ScriptPipelineStepUi> =
    ScriptPipelineStepType.entries.map { ScriptPipelineStepUi(type = it) }

data class PromoClipState(
    val sourceMode: PromoSourceMode = PromoSourceMode.RECORDING_VIDEO,
    val recordingVideoMeta: VideoMeta? = null,
    val recordingSyncMode: RecordingSyncMode = RecordingSyncMode.AUTO_FIT,
    val topicPrompt: String = "",
    val isGeneratingScript: Boolean = false,
    val scriptStatusText: String = "",
    val scriptText: String = "",
    val voiceWavPath: String? = null,
    val voiceDurationMs: Long = 0L,
    val isGeneratingVoice: Boolean = false,
    val voiceStatusText: String = "",
    val screenshotPaths: List<String> = emptyList(),
    val transitionEffect: ClipTransitionEffect = ClipTransitionEffect.CROSSFADE,
    val aspectRatioOption: VideoAspectRatioOption = VideoAspectRatioOption.RATIO_9_16,
    val burnScriptCaptions: Boolean = true,
    val isRenderingClip: Boolean = false,
    val clipRenderProgress: Float = 0f,
    val clipRenderStatus: String = "",
    val outputClipMp4Path: String? = null,
    val outputClipDurationMs: Long = 0L,
    val savedClipGalleryUri: String? = null,
    val savedWavPathLabel: String? = null,
    val thumbnailCaption: String = "",
    val hashtagsText: String = "",
    val thumbnailCandidatePaths: List<String> = emptyList(),
    val thumbnailRawFramePath: String = "",
    val isGeneratingThumbnail: Boolean = false,
    val isSavingThumbnail: Boolean = false,
    val savedThumbnailUri: String? = null,
    val scriptPipelineSteps: List<ScriptPipelineStepUi> = defaultScriptPipelineSteps(),
    val scriptPipelineError: String? = null,
    val shouldNavigateToScriptResult: Boolean = false
)

data class VideoMeta(
    val uri: Uri,
    val displayName: String,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val rotation: Int,
    val fileSizeBytes: Long = 0L,
    val mimeType: String = "video/mp4"
) {
    val effectiveWidth: Int
        get() = if (rotation == 90 || rotation == 270) height else width

    val effectiveHeight: Int
        get() = if (rotation == 90 || rotation == 270) width else height

    val aspectRatioFloat: Float
        get() = effectiveWidth.coerceAtLeast(1).toFloat() / effectiveHeight.coerceAtLeast(1).toFloat()

    val aspectRatioLabel: String
        get() {
            val w = effectiveWidth.coerceAtLeast(1)
            val h = effectiveHeight.coerceAtLeast(1)
            fun gcd(a: Int, b: Int): Int = if (b == 0) a else gcd(b, a % b)
            val d = gcd(w, h)
            val rw = w / d
            val rh = h / d
            return if (rw <= 21 && rh <= 21) "$rw:$rh"
            else String.format(java.util.Locale.US, "%.2f:1", w.toFloat() / h.toFloat())
        }
}

enum class PipelineStepType(val label: String, val subtitle: String) {
    UPLOAD("ဗီဒီယို Upload", "ရွေးချယ်ထားသော ဗီဒီယိုဖိုင်နှင့် Metadata စစ်ဆေးနေသည်"),
    TRANSCRIBE("အသံမှ စာသားပြောင်းခြင်း", "အသံထုတ်ယူပြီး AssemblyAI / Groq / Gemini ဖြင့် Timestamp ဖမ်းယူနေသည်"),
    SELECT_DIALOGUE("Dialogue ရွေးချယ်ခြင်း", "ဇာတ်ကောင်စကားပြောများကိုသာ စစ်ထုတ်ရွေးချယ်နေသည်"),
    TRANSLATE("မြန်မာဘာသာ ပြောင်းလဲခြင်း", "Gemini / Groq ဖြင့် နေ့စဉ်သုံး မြန်မာ Unicode စကားပြော ပြောင်းနေသည်"),
    VOICEOVER("မြန်မာအသံ ထုတ်လုပ်ခြင်း", "Nara Mini v1 ($NARA_MINI_MODEL_ID) ဖြင့် မြန်မာအသံ ဖန်တီးနေသည်"),
    SYNC_TIMELINE("စာတန်းထိုး ပြင်ဆင်ခြင်း", "တကယ့် Audio Duration ဖြင့် Timeline နှင့် Timing တိုက်စစ်နေသည်"),
    PREPARE_RENDER("ဗီဒီယို Render အတွက် ပြင်ဆင်ခြင်း", "Dialogue ဖျောက်ပြီး BGM/SFX + မြန်မာအသံ Pipeline ပြင်ဆင်နေသည်")
}

enum class PipelineStepStatus {
    PENDING,
    IN_PROGRESS,
    COMPLETED,
    FAILED
}

data class PipelineStepUi(
    val type: PipelineStepType,
    val status: PipelineStepStatus = PipelineStepStatus.PENDING,
    val detail: String = type.subtitle
)

enum class RenderStage(val label: String) {
    IDLE("Render မစတင်ရသေးပါ"),
    STARTING("Render စတင်ခြင်း"),
    VIDEO_PROCESSING("Video Processing"),
    MERGING_VOICEOVER("Voiceover ပေါင်းစည်းခြင်း"),
    BURNING_SUBTITLES("Subtitle ထည့်သွင်းခြင်း"),
    MP4_ENCODING("MP4 Encoding"),
    VALIDATING("Validation"),
    COMPLETED("Render ပြီးဆုံးခြင်း"),
    FAILED("Render မအောင်မြင်ပါ")
}

data class SubtitleCue(
    val dialogueId: String,
    val subtitleText: String,
    val displaySubtitleText: String,
    val startTimeMs: Long,
    val endTimeMs: Long,
    val voiceAudioPath: String,
    val speakerLabel: String? = null
)

data class WordTimestamp(
    val text: String,
    val startMs: Long,
    val endMs: Long,
    val speakerLabel: String? = null
)

data class TranscriptSegment(
    val index: Int,
    val startMs: Long,
    val endMs: Long,
    val originalText: String,
    val speakerLabel: String? = null,
    val burmeseText: String = "",
    val voiceAudioPath: String? = null,
    val measuredAudioDurationMs: Long = 0L,
    val finalStartMs: Long = startMs,
    val finalEndMs: Long = endMs,
    val hasTimingConflict: Boolean = false,
    val timingConflictReason: String? = null,
    val words: List<WordTimestamp> = emptyList(),
    val detectedLanguage: DetectedLanguage = DetectedLanguage.MYANMAR,
    val providerUsed: String = "",
    val voiceIdUsed: String = ""
)

data class RecapExportResult(
    val jobId: String = "",
    val outputVideoPath: String = "",
    val preparedAudioPath: String = "",
    val timelineJsonPath: String = "",
    val durationMs: Long,
    val fileSizeBytes: Long = 0L,
    val videoWidth: Int = 1080,
    val videoHeight: Int = 1920,
    val codecSummary: String = "24kHz/44.1kHz AI Voiceover WAV (Original Audio Removed)",
    val aspectRatioOption: VideoAspectRatioOption = VideoAspectRatioOption.ORIGINAL,
    val qualityOption: VideoQualityOption = VideoQualityOption.FHD_1080P,
    val segments: List<TranscriptSegment> = emptyList(),
    val subtitleCues: List<SubtitleCue> = emptyList(),
    val subtitleFontUsed: String = SubtitleFontFamily.ZAWGYI_ONE.label,
    val timingConflictCount: Int = 0,
    val isValidated: Boolean = false,
    val validationSummary: String = "",
    val voiceoverProviderSummary: String = "Nara Mini v1 ($NARA_MINI_MODEL_ID)",
    val savedVideoUri: String? = null
)
