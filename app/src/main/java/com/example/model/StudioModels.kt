package com.example.model

import android.net.Uri

const val APP_BRAND_NAME = "NT Recap"
const val APP_VERSION_LABEL = "v1.0.0"

enum class AppTab(val route: String, val label: String) {
    HOME("home", "ပင်မစာမျက်နှာ"),
    STUDIO("studio", "Studio"),
    PROCESSING("processing", "လုပ်ဆောင်မှု"),
    PROJECTS("projects", "Projects"),
    SETTINGS("settings", "Settings")
}

enum class SttEngine(val label: String) {
    ASSEMBLY_AI("AssemblyAI")
}

enum class LlmEngine(val label: String) {
    GROQ_LLAMA("Groq Llama")
}

// Gemini TTS is the designated Part 2 TTS provider; no ElevenLabs, Edge TTS, or Nara TTS.
enum class VoiceEngine(val label: String) {
    GEMINI_TTS("Gemini TTS")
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

data class ProviderDiagnosticState(
    val groqConnected: Boolean? = null,
    val groqStatus: String = "စစ်ဆေးမထားပါ",
    val assemblyConnected: Boolean? = null,
    val assemblyStatus: String = "စစ်ဆေးမထားပါ",
    val geminiTtsConnected: Boolean? = null,
    val geminiTtsStatus: String = "Part 2 တွင် ချိတ်ဆက်ရန် အသင့်ဖြစ်သည်",
    val isTesting: Boolean = false
)

data class ApiSettings(
    val groqKey1: String = "",
    val groqKey2: String = "",
    val assemblyKey: String = "",
    val geminiTtsKey: String = "",
    val sttEngine: SttEngine = SttEngine.ASSEMBLY_AI,
    val llmEngine: LlmEngine = LlmEngine.GROQ_LLAMA,
    val voiceEngine: VoiceEngine = VoiceEngine.GEMINI_TTS,
    val voiceGender: VoiceGender = VoiceGender.FEMALE,
    val speakingSpeed: Float = 1.0f,
    val voiceVolume: Float = 1.0f,
    val subtitleEnabled: Boolean = true,
    val subtitleFont: SubtitleFontFamily = SubtitleFontFamily.ZAWGYI_ONE,
    val subtitleSizeSp: Float = 22f,
    val subtitleVerticalPosition: Float = 0.80f,
    val videoAspectRatio: VideoAspectRatioOption = VideoAspectRatioOption.ORIGINAL,
    val videoQuality: VideoQualityOption = VideoQualityOption.FHD_1080P
) {
    fun activeGroqKey(): String = groqKey1.trim().ifBlank { groqKey2.trim() }

    fun backupGroqKey(): String? {
        val primary = activeGroqKey()
        val other = if (primary == groqKey1.trim()) groqKey2.trim() else groqKey1.trim()
        return other.takeIf { it.isNotBlank() && it != primary }
    }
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
    val verticalPosition: Float = 0.80f,
    val horizontalPosition: Float = 0.50f,
    val backgroundOpacity: Float = 0.25f,
    val shadowEnabled: Boolean = true,
    val lineSpacingMultiplier: Float = 1.25f,
    val maxWidthFraction: Float = 0.86f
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
    val xFraction: Float = 0.76f,
    val yFraction: Float = 0.10f,
    val fontSizeSp: Float = 15f,
    val opacity: Float = 0.85f,
    val fontWeight: WatermarkFontWeight = WatermarkFontWeight.BOLD,
    val outlineEnabled: Boolean = true,
    val shadowEnabled: Boolean = true
)

data class StudioOverlayConfig(
    val subtitleConfig: SubtitleConfig = SubtitleConfig(),
    val blurConfig: BlurOverlayConfig = BlurOverlayConfig(),
    val watermarkConfig: WatermarkConfig = WatermarkConfig(),
    val originalAudioMixLevel: Float = 0.15f,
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
    UPLOAD("ဗီဒီယို စစ်ဆေးခြင်း", "ရွေးချယ်ထားသော ဗီဒီယိုဖိုင်နှင့် Metadata စစ်ဆေးနေသည်"),
    EXTRACT_AUDIO("အသံဖိုင် ထုတ်ယူခြင်း", "ဗီဒီယိုမှ 16kHz WAV အသံဖိုင် ထုတ်ယူနေသည်"),
    TRANSCRIBE("Dialogue ဖတ်ရှုခြင်း", "AssemblyAI ဖြင့် စကားပြောချိန်နှင့် စာသားများ ဖမ်းယူနေသည်"),
    TRANSLATE("မြန်မာဘာသာပြန်ခြင်း", "Groq ဖြင့် သဘာဝကျသော မြန်မာ Unicode စာသားပြောင်းနေသည်"),
    VOICEOVER("မြန်မာ Voiceover ဖန်တီးခြင်း", "Gemini TTS ဖြင့် မြန်မာအသံ ဖန်တီးနေသည်"),
    SYNC_TIMELINE("Subtitle နှင့် အသံချိန်ညှိခြင်း", "စာတန်းနှင့် Voiceover အချိန်ကိုက် ညှိနှိုင်းနေသည်"),
    RENDER_VIDEO("MP4 Video ထုတ်လုပ်ခြင်း", "H.264 / AAC MP4 ဗီဒီယို ထုတ်လုပ်စစ်ဆေးနေသည်")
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

data class TranscriptSegment(
    val index: Int,
    val startMs: Long,
    val endMs: Long,
    val originalText: String,
    val speakerLabel: String? = null,
    val burmeseText: String = "",
    val voiceAudioPath: String? = null,
    val measuredAudioDurationMs: Long = 0L,
    val detectedLanguage: DetectedLanguage = DetectedLanguage.MYANMAR,
    val providerUsed: String = "",
    val voiceIdUsed: String = ""
)

data class RecapExportResult(
    val jobId: String = "",
    val outputVideoPath: String,
    val durationMs: Long,
    val fileSizeBytes: Long = 0L,
    val videoWidth: Int = 1080,
    val videoHeight: Int = 1920,
    val codecSummary: String = "H.264 / AAC MP4",
    val aspectRatioOption: VideoAspectRatioOption = VideoAspectRatioOption.ORIGINAL,
    val qualityOption: VideoQualityOption = VideoQualityOption.FHD_1080P,
    val segments: List<TranscriptSegment> = emptyList(),
    val voiceoverProviderSummary: String = "Gemini TTS",
    val savedVideoUri: String? = null
)
