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
    ELEVENLABS("ElevenLabs (Su • Burmese Female)"),
    EDGE_TTS_UNIVERSAL("Edge TTS Universal (Nilar • Myanmar Female)")
}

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
    val voiceEngine: VoiceEngine = VoiceEngine.ELEVENLABS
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
    TRANSLATE("Translate", "Everyday spoken Burmese aligned to video seconds"),
    TIMELINE_CAPTION("Timeline & Caption", "Syncing timeline + TikTok hook & hashtags"),
    SUBTITLES_VOICEOVER("Subtitles", "Synthesizing 25yo mature female voiceover & subtitles"),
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
    val voiceAudioPath: String? = null
)

data class RecapExportResult(
    val outputVideoPath: String,
    val durationMs: Long,
    val thumbnailPath: String,
    val thumbnailHeadline: String,
    val tiktokCaption: String,
    val hashtags: List<String>,
    val segments: List<TranscriptSegment>,
    val savedVideoUri: String? = null,
    val savedThumbnailUri: String? = null
)
