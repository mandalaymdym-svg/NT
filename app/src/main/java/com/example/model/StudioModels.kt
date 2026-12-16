package com.example.model

import android.net.Uri

enum class SttEngine(val label: String) {
    ASSEMBLY_AI("AssemblyAI")
}

enum class LlmEngine(val label: String) {
    GROQ_LLAMA("Groq Llama")
}

enum class VoiceEngine(val label: String) {
    ELEVENLABS("ElevenLabs (Free Plan)"),
    EDGE_TTS_UNIVERSAL("Edge TTS Universal (Free)")
}

enum class TtsProviderMode(val label: String, val shortLabel: String) {
    AUTO("Auto (ElevenLabs Key 1 → Key 2 → Edge TTS)", "Auto"),
    ELEVENLABS_ONLY("ElevenLabs Free Only", "ElevenLabs"),
    EDGE_TTS_ONLY("Edge TTS Universal (Free)", "Edge TTS")
}

enum class VoiceGender(val label: String) {
    FEMALE("Adult Female")
}

enum class EnglishAccent(val label: String, val localeCode: String) {
    AMERICAN("American", "en-US"),
    BRITISH("British", "en-GB")
}

enum class DetectedLanguage(val label: String, val localeTag: String) {
    MYANMAR("Myanmar", "my-MM"),
    AMERICAN_ENGLISH("American English", "en-US"),
    BRITISH_ENGLISH("British English", "en-GB")
}

data class EdgeVoiceOption(
    val id: String,
    val displayName: String,
    val locale: String,
    val language: DetectedLanguage,
    val gender: VoiceGender,
    val description: String
)

data class ElevenLabsFemaleVoicePreset(
    val voiceId: String,
    val displayName: String,
    val description: String
)

object EdgeVoiceCatalog {
    val myanmarVoices = listOf(
        EdgeVoiceOption(
            id = "my-MM-NilarNeural",
            displayName = "Nilar (Myanmar Female)",
            locale = "my-MM",
            language = DetectedLanguage.MYANMAR,
            gender = VoiceGender.FEMALE,
            description = "Natural adult Myanmar female storyteller"
        )
    )

    val englishVoices = listOf(
        EdgeVoiceOption(
            id = "en-US-AriaNeural",
            displayName = "Aria (US Female)",
            locale = "en-US",
            language = DetectedLanguage.AMERICAN_ENGLISH,
            gender = VoiceGender.FEMALE,
            description = "Warm expressive female narrator"
        )
    )

    val elevenLabsFemalePresets = listOf(
        ElevenLabsFemaleVoicePreset(
            voiceId = "EXAVITQu4vr4xnSDxMaL",
            displayName = "Sarah (Warm Storytelling)",
            description = "Consistent mature youthful female voice"
        ),
        ElevenLabsFemaleVoicePreset(
            voiceId = "21m00Tcm4TlvDq8ikWAM",
            displayName = "Rachel (Clear Narrative)",
            description = "Calm natural female recap narrator"
        ),
        ElevenLabsFemaleVoicePreset(
            voiceId = "Xb7hH8MSUJpSbSDYk0k2",
            displayName = "Alice (Expressive)",
            description = "Warm expressive female storytelling voice"
        )
    )

    val allVoices = myanmarVoices + englishVoices

    fun findById(id: String): EdgeVoiceOption? = allVoices.firstOrNull { it.id == id }

    fun defaultEnglishVoice(accent: EnglishAccent, gender: VoiceGender = VoiceGender.FEMALE): EdgeVoiceOption {
        return englishVoices[0]
    }

    fun defaultMyanmarVoice(gender: VoiceGender = VoiceGender.FEMALE): EdgeVoiceOption {
        return myanmarVoices[0]
    }
}

data class ElevenLabsUsageInfo(
    val tier: String = "free",
    val characterCount: Int = 0,
    val characterLimit: Int = 0,
    val statusLabel: String = "Not checked",
    val isExhausted: Boolean = false,
    val isPaidPlan: Boolean = false,
    val checkedAtMs: Long = 0L
) {
    val remainingCharacters: Int
        get() = (characterLimit - characterCount).coerceAtLeast(0)
}

data class ProviderDiagnosticState(
    val groq1Status: String = "Not tested",
    val groq2Status: String = "Not tested",
    val assemblyStatus: String = "Not tested",
    val elevenLabs1Status: String = "Not tested",
    val elevenLabs2Status: String = "Not tested",
    val elevenLabsStatus: String = "Idle",
    val edgeTtsStatus: String = "Ready (Free • my-MM-NilarNeural)",
    val groq1Connected: Boolean? = null,
    val groq2Connected: Boolean? = null,
    val assemblyConnected: Boolean? = null,
    val elevenLabs1Connected: Boolean? = null,
    val elevenLabs2Connected: Boolean? = null,
    val elevenLabsConnected: Boolean? = null,
    val edgeTtsConnected: Boolean? = null,
    val usageInfo: ElevenLabsUsageInfo? = null,
    val isTesting: Boolean = false,
    val testingProvider: String? = null,
    val isPreviewing: Boolean = false,
    val lastPreviewMessage: String? = null
)

data class ApiSettings(
    val groqKey1: String = "",
    val groqKey2: String = "",
    val assemblyKey: String = "",
    val elevenLabsKey1: String = "",
    val elevenLabsKey2: String = "",
    val edgeTtsUniversalEnabled: Boolean = true,
    val activeGroqIndex: Int = 1,
    val activeElevenLabsIndex: Int = 1,
    val sttEngine: SttEngine = SttEngine.ASSEMBLY_AI,
    val llmEngine: LlmEngine = LlmEngine.GROQ_LLAMA,
    val voiceEngine: VoiceEngine = VoiceEngine.ELEVENLABS,
    val ttsProviderMode: TtsProviderMode = TtsProviderMode.AUTO,
    val voiceGender: VoiceGender = VoiceGender.FEMALE,
    val englishAccent: EnglishAccent = EnglishAccent.AMERICAN,
    val selectedEnglishVoiceId: String = "en-US-AriaNeural",
    val selectedMyanmarVoiceId: String = "my-MM-NilarNeural",
    val selectedElevenLabsVoiceId: String = "EXAVITQu4vr4xnSDxMaL",
    val speakingSpeed: Float = 1.0f
) {
    fun activeGroqKey(): String =
        if (activeGroqIndex == 2 && groqKey2.isNotBlank()) groqKey2.trim()
        else groqKey1.trim().ifBlank { groqKey2.trim() }

    fun activeElevenLabsKey(): String =
        if (activeElevenLabsIndex == 2 && elevenLabsKey2.isNotBlank()) elevenLabsKey2.trim()
        else elevenLabsKey1.trim().ifBlank { elevenLabsKey2.trim() }

    fun backupElevenLabsKey(): String? {
        val primary = activeElevenLabsKey()
        val other = if (primary == elevenLabsKey1.trim()) elevenLabsKey2.trim() else elevenLabsKey1.trim()
        return other.takeIf { it.isNotBlank() && it != primary }
    }

    fun backupGroqKey(): String? {
        val primary = activeGroqKey()
        val other = if (primary == groqKey1.trim()) groqKey2.trim() else groqKey1.trim()
        return other.takeIf { it.isNotBlank() && it != primary }
    }

    fun effectiveTtsMode(): TtsProviderMode {
        return when {
            ttsProviderMode == TtsProviderMode.EDGE_TTS_ONLY -> TtsProviderMode.EDGE_TTS_ONLY
            ttsProviderMode == TtsProviderMode.ELEVENLABS_ONLY -> TtsProviderMode.ELEVENLABS_ONLY
            activeElevenLabsKey().isBlank() -> TtsProviderMode.EDGE_TTS_ONLY
            else -> TtsProviderMode.AUTO
        }
    }
}

enum class SubtitleFontFamily(val label: String) {
    NOTO_SANS_MYANMAR("Noto Sans Myanmar"),
    PADAUK("Padauk"),
    NOTO_SERIF_MYANMAR("Noto Serif Myanmar")
}

enum class SubtitleTextAlign(val label: String) {
    LEFT("Left"),
    CENTER("Center"),
    RIGHT("Right")
}

enum class WatermarkFontWeight(val label: String) {
    NORMAL("Normal"),
    MEDIUM("Medium"),
    BOLD("Bold")
}

data class SubtitleConfig(
    val textColorArgb: Int = 0xFFFFFFFF.toInt(),
    val outlineColorArgb: Int = 0xFF000000.toInt(),
    val outlineThickness: Float = 6f,
    val fontSizeSp: Float = 22f,
    val fontFamily: SubtitleFontFamily = SubtitleFontFamily.NOTO_SANS_MYANMAR,
    val isBold: Boolean = true,
    val textAlignment: SubtitleTextAlign = SubtitleTextAlign.CENTER,
    val verticalPosition: Float = 0.76f,
    val horizontalPosition: Float = 0.50f,
    val backgroundOpacity: Float = 0.0f,
    val shadowEnabled: Boolean = true,
    val lineSpacingMultiplier: Float = 1.25f,
    val maxWidthFraction: Float = 0.86f
)

data class BlurOverlayConfig(
    val enabled: Boolean = true,
    val centerX: Float = 0.50f,
    val centerY: Float = 0.85f,
    val widthFraction: Float = 0.88f,
    val heightFraction: Float = 0.11f,
    val opacity: Float = 0.55f,
    val frostIntensity: Float = 0.70f,
    val cornerRadiusFraction: Float = 0.25f
)

data class LogoConfig(
    val imageUri: String? = null,
    val xFraction: Float = 0.14f,
    val yFraction: Float = 0.10f,
    val sizeFraction: Float = 0.14f,
    val opacity: Float = 1.0f
)

data class WatermarkConfig(
    val text: String = "NauntToe Recap",
    val textColorArgb: Int = 0xFFFFFFFF.toInt(),
    val xFraction: Float = 0.76f,
    val yFraction: Float = 0.10f,
    val fontSizeSp: Float = 15f,
    val opacity: Float = 0.88f,
    val fontWeight: WatermarkFontWeight = WatermarkFontWeight.BOLD,
    val outlineEnabled: Boolean = true,
    val shadowEnabled: Boolean = true
)

data class StudioOverlayConfig(
    val subtitleConfig: SubtitleConfig = SubtitleConfig(),
    val blurConfig: BlurOverlayConfig = BlurOverlayConfig(),
    val logoConfig: LogoConfig = LogoConfig(),
    val watermarkConfig: WatermarkConfig = WatermarkConfig(),
    val originalAudioMixLevel: Float = 0.15f
)

enum class StudioToolTab(val title: String, val subtitle: String) {
    SUBTITLE("Subtitle Style", "Color, Font & Align"),
    BLUR("Subtitle Blur", "Soft Translucent Cover"),
    LOGO("Logo Image", "Circular, Drag & Opacity"),
    WATERMARK("Watermark", "Text, Weight & Position")
}

data class VideoMeta(
    val uri: Uri,
    val displayName: String,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val rotation: Int,
    val fileSizeBytes: Long = 0L
) {
    val effectiveWidth: Int
        get() = if (rotation == 90 || rotation == 270) height else width

    val effectiveHeight: Int
        get() = if (rotation == 90 || rotation == 270) width else height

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
    UPLOAD("Upload", "Preparing source video & verifying stream metadata"),
    EXTRACT_AUDIO("Extract Audio", "Extracting original audio track to 16kHz WAV"),
    TRANSCRIBE("Transcribe", "AssemblyAI speech-to-text with speaker & utterance timestamps"),
    TRANSLATE("Translate", "Groq everyday spoken Myanmar Unicode localization"),
    TIMELINE_CAPTION("Timeline & Caption", "Syncing utterance timeline, TikTok caption & hashtags"),
    SUBTITLES("Subtitles", "Synthesizing female voiceover & measuring segment durations"),
    RENDER_VIDEO("Render Video", "Rendering verified 1080×1920 H.264/AAC MP4 & AI thumbnail")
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

data class ThumbnailFrameCandidate(
    val index: Int,
    val timestampMs: Long,
    val frameImagePath: String
)

data class ThumbnailOverlayConfig(
    val headlineText: String = "",
    val verticalPosition: Float = 0.14f,
    val fontSizeSp: Float = 26f,
    val textColorArgb: Int = 0xFFFFE066.toInt()
)

data class RecapExportResult(
    val jobId: String = "",
    val outputVideoPath: String,
    val durationMs: Long,
    val fileSizeBytes: Long = 0L,
    val videoWidth: Int = 1080,
    val videoHeight: Int = 1920,
    val codecSummary: String = "H.264 / AAC MP4",
    val thumbnailPath: String,
    val thumbnailHeadline: String,
    val thumbnailConfig: ThumbnailOverlayConfig = ThumbnailOverlayConfig(headlineText = thumbnailHeadline),
    val candidateFrames: List<ThumbnailFrameCandidate> = emptyList(),
    val selectedFrameIndex: Int = 0,
    val tiktokCaption: String,
    val hashtags: List<String>,
    val segments: List<TranscriptSegment>,
    val voiceoverProviderSummary: String = "ElevenLabs Free",
    val savedVideoUri: String? = null,
    val savedThumbnailUri: String? = null
)
