package com.example.model

import android.net.Uri

enum class SttEngine(val label: String) {
    ASSEMBLY_AI("AssemblyAI"),
    GROQ_WHISPER("Groq Whisper")
}

enum class LlmEngine(val label: String) {
    GROQ_LLAMA("Groq Llama 3.3"),
    GEMINI_FREE("Gemini Free Plan")
}

enum class VoiceEngine(val label: String) {
    ELEVENLABS("ElevenLabs (Free Plan)"),
    EDGE_TTS_UNIVERSAL("Edge TTS Universal (Free)")
}

enum class TtsProviderMode(val label: String, val shortLabel: String) {
    AUTO("Auto (ElevenLabs Free → Edge TTS)", "Auto"),
    ELEVENLABS_ONLY("ElevenLabs (Free Only)", "ElevenLabs"),
    EDGE_TTS_ONLY("Edge TTS (Free Only)", "Edge TTS")
}

enum class VoiceGender(val label: String) {
    FEMALE("Female"),
    MALE("Male")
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

object EdgeVoiceCatalog {
    val englishVoices = listOf(
        EdgeVoiceOption(
            id = "en-US-AriaNeural",
            displayName = "Aria (US)",
            locale = "en-US",
            language = DetectedLanguage.AMERICAN_ENGLISH,
            gender = VoiceGender.FEMALE,
            description = "Warm, expressive American narrator"
        ),
        EdgeVoiceOption(
            id = "en-US-JennyNeural",
            displayName = "Jenny (US)",
            locale = "en-US",
            language = DetectedLanguage.AMERICAN_ENGLISH,
            gender = VoiceGender.FEMALE,
            description = "Clear conversational American voice"
        ),
        EdgeVoiceOption(
            id = "en-US-GuyNeural",
            displayName = "Guy (US)",
            locale = "en-US",
            language = DetectedLanguage.AMERICAN_ENGLISH,
            gender = VoiceGender.MALE,
            description = "Confident American movie recap narrator"
        ),
        EdgeVoiceOption(
            id = "en-GB-SoniaNeural",
            displayName = "Sonia (UK)",
            locale = "en-GB",
            language = DetectedLanguage.BRITISH_ENGLISH,
            gender = VoiceGender.FEMALE,
            description = "Warm British narrator"
        ),
        EdgeVoiceOption(
            id = "en-GB-RyanNeural",
            displayName = "Ryan (UK)",
            locale = "en-GB",
            language = DetectedLanguage.BRITISH_ENGLISH,
            gender = VoiceGender.MALE,
            description = "Crisp British male narrator"
        )
    )

    val myanmarVoices = listOf(
        EdgeVoiceOption(
            id = "my-MM-NilarNeural",
            displayName = "Nilar (Myanmar)",
            locale = "my-MM",
            language = DetectedLanguage.MYANMAR,
            gender = VoiceGender.FEMALE,
            description = "Natural Myanmar female voice"
        ),
        EdgeVoiceOption(
            id = "my-MM-ThihaNeural",
            displayName = "Thiha (Myanmar)",
            locale = "my-MM",
            language = DetectedLanguage.MYANMAR,
            gender = VoiceGender.MALE,
            description = "Natural Myanmar male voice"
        )
    )

    val allVoices = englishVoices + myanmarVoices

    fun findById(id: String): EdgeVoiceOption? = allVoices.firstOrNull { it.id == id }

    fun defaultEnglishVoice(accent: EnglishAccent, gender: VoiceGender): EdgeVoiceOption {
        return when (accent) {
            EnglishAccent.AMERICAN -> when (gender) {
                VoiceGender.FEMALE -> englishVoices[0] // en-US-AriaNeural
                VoiceGender.MALE -> englishVoices[2]   // en-US-GuyNeural
            }
            EnglishAccent.BRITISH -> when (gender) {
                VoiceGender.FEMALE -> englishVoices[3] // en-GB-SoniaNeural
                VoiceGender.MALE -> englishVoices[4]   // en-GB-RyanNeural
            }
        }
    }

    fun defaultMyanmarVoice(gender: VoiceGender): EdgeVoiceOption {
        return if (gender == VoiceGender.MALE) myanmarVoices[1] else myanmarVoices[0]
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
    val elevenLabsStatus: String = "Idle",
    val edgeTtsStatus: String = "Ready (Free)",
    val elevenLabsConnected: Boolean? = null,
    val edgeTtsConnected: Boolean? = null,
    val usageInfo: ElevenLabsUsageInfo? = null,
    val isTesting: Boolean = false,
    val isPreviewing: Boolean = false,
    val lastPreviewMessage: String? = null
)

data class ApiSettings(
    val groqKey1: String = "",
    val groqKey2: String = "",
    val assemblyKey: String = "",
    val elevenLabsKey1: String = "",
    val elevenLabsKey2: String = "",
    val geminiApiKey: String = "",
    val edgeTtsUniversalEnabled: Boolean = true,
    val activeGroqIndex: Int = 1,
    val activeElevenLabsIndex: Int = 1,
    val sttEngine: SttEngine = SttEngine.GROQ_WHISPER,
    val llmEngine: LlmEngine = LlmEngine.GROQ_LLAMA,
    val voiceEngine: VoiceEngine = VoiceEngine.ELEVENLABS,
    val ttsProviderMode: TtsProviderMode = TtsProviderMode.AUTO,
    val voiceGender: VoiceGender = VoiceGender.FEMALE,
    val englishAccent: EnglishAccent = EnglishAccent.AMERICAN,
    val selectedEnglishVoiceId: String = "en-US-AriaNeural",
    val selectedMyanmarVoiceId: String = "my-MM-NilarNeural",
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
            voiceEngine == VoiceEngine.EDGE_TTS_UNIVERSAL && ttsProviderMode == TtsProviderMode.AUTO && activeElevenLabsKey().isBlank() -> TtsProviderMode.EDGE_TTS_ONLY
            else -> ttsProviderMode
        }
    }
}

data class SubtitleConfig(
    val textColorArgb: Int = 0xFFFFFFFF.toInt(),
    val outlineColorArgb: Int = 0xFF000000.toInt(),
    val verticalPosition: Float = 0.76f,
    val fontSizeSp: Float = 22f,
    val isBold: Boolean = true,
    val outlineThickness: Float = 6f
)

data class BlurOverlayConfig(
    val enabled: Boolean = true,
    val centerX: Float = 0.50f,
    val centerY: Float = 0.85f,
    val widthFraction: Float = 0.88f,
    val heightFraction: Float = 0.11f,
    val frostIntensity: Float = 0.65f
)

data class LogoConfig(
    val imageUri: String? = null,
    val xFraction: Float = 0.14f,
    val yFraction: Float = 0.10f,
    val sizeFraction: Float = 0.14f
)

data class WatermarkConfig(
    val text: String = "NT Recap",
    val textColorArgb: Int = 0xFFFFFFFF.toInt(),
    val xFraction: Float = 0.78f,
    val yFraction: Float = 0.10f,
    val fontSizeSp: Float = 15f,
    val opacity: Float = 0.88f
)

enum class StudioToolTab(val titleMm: String, val titleEn: String) {
    SUBTITLE("စာတန်းထိုးအရောင်", "Subtitles"),
    BLUR("မူရင်းစာတန်းဝါး", "Blur Box"),
    KEY_SWITCH("Key ချိန်းရန်", "Key Switch"),
    LOGO_WATERMARK("Logo & Watermark", "Brand")
}

data class VideoMeta(
    val uri: Uri,
    val displayName: String,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val rotation: Int
)

enum class PipelineStepType(val label: String, val subtitle: String) {
    UPLOAD("Upload", "Preparing source video & full duration metadata"),
    EXTRACT_AUDIO("Extract Audio", "Extracting original audio track to WAV"),
    TRANSCRIBE("Transcribe", "Speech-to-text with exact timestamps"),
    TRANSLATE("Translate", "Natural spoken dialogue aligned to video seconds"),
    TIMELINE_CAPTION("Timeline & Caption", "Syncing timeline + TikTok hook & hashtags"),
    SUBTITLES_VOICEOVER("Subtitles", "Synthesizing voiceover & synced subtitles"),
    RENDER_VIDEO("Render Video", "Rendering full-length 9:16 MP4 with frosted blur & logo")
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
    val burmeseText: String = "",
    val voiceAudioPath: String? = null,
    val detectedLanguage: DetectedLanguage = DetectedLanguage.MYANMAR,
    val providerUsed: String = "",
    val voiceIdUsed: String = ""
)

data class RecapExportResult(
    val outputVideoPath: String,
    val durationMs: Long,
    val thumbnailPath: String,
    val thumbnailHeadline: String,
    val tiktokCaption: String,
    val hashtags: List<String>,
    val segments: List<TranscriptSegment>,
    val voiceoverProviderSummary: String = "ElevenLabs Free",
    val savedVideoUri: String? = null,
    val savedThumbnailUri: String? = null
)
