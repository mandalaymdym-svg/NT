package com.example.model

import android.net.Uri

const val APP_BRAND_NAME = "NT Recap"
val APP_VERSION_LABEL: String
    get() = "v${com.example.BuildConfig.VERSION_NAME} (#${com.example.BuildConfig.VERSION_CODE})"
const val NARA_MINI_MODEL_ID = "YeeNyunn/nara-mini-v1"
const val EDGE_TTS_MODEL_ID = "edge-neural-my-mm"
const val DEFAULT_CLOUDFLARE_WORKER_URL = "https://ntrecap.naunttoe-one-minute-recap.workers.dev"

const val ROUTE_SETTINGS = "settings"
const val ROUTE_PROCESSING = "processing"
const val ROUTE_SCRIPT_PROCESSING = "script_processing"
const val ROUTE_SCRIPT_RESULT = "script_result"

enum class AppTab(val route: String, val label: String) {
    HOME("home", "ပင်မစာမျက်နှာ"),
    STUDIO("studio", "Create Recap"),
    SCRIPT("script", "Create Script"),
    PROJECTS("projects", "Projects")
}

enum class SttEngine(val label: String) {
    ASSEMBLY_AI("AssemblyAI / Backup")
}

enum class LlmEngine(val label: String) {
    GEMINI_FREE("Engine A (Standard)"),
    GROQ_LLAMA("Engine B (Fast)")
}

enum class VoiceEngine(val label: String, val modelId: String, val shortLabel: String) {
    NARA_MINI_V1("Nara Mini v1", NARA_MINI_MODEL_ID, "Nara Mini"),
    EDGE_TTS("Microsoft Edge TTS", EDGE_TTS_MODEL_ID, "Edge TTS");

    fun alternateEngine(): VoiceEngine = when (this) {
        NARA_MINI_V1 -> EDGE_TTS
        EDGE_TTS -> NARA_MINI_V1
    }

    companion object {
        fun fromName(raw: String?): VoiceEngine {
            val trimmed = raw?.trim().orEmpty()
            return entries.firstOrNull { it.name.equals(trimmed, ignoreCase = true) } ?: NARA_MINI_V1
        }
    }
}

enum class EdgeVoicePreset(
    val voiceId: String,
    val displayName: String,
    val gender: VoiceGender
) {
    NILAR("my-MM-NilarNeural", "Nilar", VoiceGender.FEMALE),
    THIHA("my-MM-ThihaNeural", "Thiha", VoiceGender.MALE);

    companion object {
        fun forGender(gender: VoiceGender): EdgeVoicePreset = when (gender) {
            VoiceGender.FEMALE -> NILAR
            VoiceGender.MALE -> THIHA
        }

        fun fromVoiceId(voiceId: String?): EdgeVoicePreset {
            val trimmed = voiceId?.trim().orEmpty()
            return entries.firstOrNull {
                it.voiceId.equals(trimmed, ignoreCase = true) ||
                    it.name.equals(trimmed, ignoreCase = true) ||
                    it.displayName.equals(trimmed, ignoreCase = true)
            } ?: NILAR
        }
    }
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

enum class SubtitleAnimationStyle(val label: String) {
    STATIC("ပုံမှန်"),
    KARAOKE_HIGHLIGHT("Karaoke"),
    POP_IN("Pop-up"),
    FADE_IN("Fade")
}

data class CopyrightSafeConfig(
    val enabled: Boolean = false,
    val mirrorFlip: Boolean = true,
    val zoomFactor: Float = 1.05f,
    val colorShift: Boolean = true,
    val speedFactor: Float = 1.03f
) {
    val activeZoomFactor: Float
        get() = if (enabled) zoomFactor.coerceIn(1.00f, 1.12f) else 1.0f

    val activeMirrorFlip: Boolean
        get() = enabled && mirrorFlip

    val activeColorShift: Boolean
        get() = enabled && colorShift

    val activeSpeedFactor: Float
        get() = if (enabled) speedFactor.coerceIn(1.00f, 1.08f) else 1.0f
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
    val naraStatus: String = "အသင့်ဖြစ်ပါပြီ",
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
    val edgeVoicePreset: EdgeVoicePreset = EdgeVoicePreset.NILAR,
    val voiceGender: VoiceGender = VoiceGender.FEMALE,
    val speakingSpeed: Float = 1.15f,
    val voiceVolume: Float = 1.0f,
    val subtitleEnabled: Boolean = true,
    val subtitleFont: SubtitleFontFamily = SubtitleFontFamily.ZAWGYI_ONE,
    val subtitleSizeSp: Float = 22f,
    val subtitleVerticalPosition: Float = 0.80f,
    val videoAspectRatio: VideoAspectRatioOption = VideoAspectRatioOption.ORIGINAL,
    val videoQuality: VideoQualityOption = VideoQualityOption.FHD_1080P,
    val appLanguage: AppLanguage = AppLanguage.MYANMAR,
    val contentTone: ContentTone = ContentTone.STANDARD,
    val cloudflareWorkerUrl: String = DEFAULT_CLOUDFLARE_WORKER_URL,
    val multiSpeakerVoiceEnabled: Boolean = false,
    val secondaryVoiceId: String = ""
) {
    fun activeVoiceLabel(): String = when (voiceEngine) {
        VoiceEngine.NARA_MINI_V1 -> naraVoicePreset.displayName
        VoiceEngine.EDGE_TTS -> "${edgeVoicePreset.displayName} (Edge)"
    }

    fun activeVoiceId(): String = when (voiceEngine) {
        VoiceEngine.NARA_MINI_V1 -> naraVoicePreset.voiceId
        VoiceEngine.EDGE_TTS -> edgeVoicePreset.voiceId
    }

    fun resolvedSecondaryVoiceId(): String {
        val explicit = secondaryVoiceId.trim()
        return when (voiceEngine) {
            VoiceEngine.EDGE_TTS -> {
                if (explicit.isNotBlank() && EdgeVoicePreset.entries.any { it.voiceId.equals(explicit, ignoreCase = true) }) {
                    val preset = EdgeVoicePreset.fromVoiceId(explicit)
                    if (preset != edgeVoicePreset) return preset.voiceId
                }
                val opp = if (edgeVoicePreset.gender == VoiceGender.FEMALE) VoiceGender.MALE else VoiceGender.FEMALE
                EdgeVoicePreset.forGender(opp).voiceId
            }
            VoiceEngine.NARA_MINI_V1 -> {
                if (explicit.isNotBlank() && NaraVoicePreset.entries.any { it.voiceId.equals(explicit, ignoreCase = true) }) {
                    val preset = NaraVoicePreset.fromVoiceId(explicit)
                    if (preset != naraVoicePreset) return preset.voiceId
                }
                val opp = if (naraVoicePreset.gender == VoiceGender.FEMALE) VoiceGender.MALE else VoiceGender.FEMALE
                NaraVoicePreset.forGender(opp).voiceId
            }
        }
    }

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
    val maxWidthFraction: Float = 0.88f,
    val animationStyle: SubtitleAnimationStyle = SubtitleAnimationStyle.STATIC,
    val highlightColorArgb: Int = 0xFFFFD600.toInt()
)

data class BlurOverlayConfig(
    val enabled: Boolean = false,
    val centerX: Float = 0.50f,
    val centerY: Float = 0.86f,
    val widthFraction: Float = 0.88f,
    val heightFraction: Float = 0.11f,
    val opacity: Float = 0.55f,
    val frostIntensity: Float = 0.70f,
    val cornerRadiusFraction: Float = 0.25f,
    val topMaskEnabled: Boolean = false,
    val topMaskHeightFraction: Float = DEFAULT_EDGE_MASK_HEIGHT,
    val bottomMaskEnabled: Boolean = false,
    val bottomMaskHeightFraction: Float = DEFAULT_EDGE_MASK_HEIGHT,
    val edgeMaskSolidBlack: Boolean = true,
    val secondaryEnabled: Boolean = false,
    val secondaryCenterX: Float = 0.86f,
    val secondaryCenterY: Float = 0.12f,
    val secondaryWidthFraction: Float = 0.22f,
    val secondaryHeightFraction: Float = 0.10f
) {
    val hasAnyEdgeMask: Boolean
        get() = topMaskEnabled || bottomMaskEnabled

    fun clampedTopMaskHeight(): Float =
        topMaskHeightFraction.coerceIn(EDGE_MASK_MIN_HEIGHT, EDGE_MASK_MAX_HEIGHT)

    fun clampedBottomMaskHeight(): Float =
        bottomMaskHeightFraction.coerceIn(EDGE_MASK_MIN_HEIGHT, EDGE_MASK_MAX_HEIGHT)

    fun effectiveShaderTopMaskHeight(): Float =
        if (topMaskEnabled) clampedTopMaskHeight() else 0f

    fun effectiveShaderBottomMaskHeight(): Float =
        if (bottomMaskEnabled) clampedBottomMaskHeight() else 0f

    companion object {
        const val EDGE_MASK_MIN_HEIGHT = 0.04f
        const val EDGE_MASK_MAX_HEIGHT = 0.28f
        const val DEFAULT_EDGE_MASK_HEIGHT = 0.12f

        fun clampEdgeMaskHeight(value: Float): Float =
            value.coerceIn(EDGE_MASK_MIN_HEIGHT, EDGE_MASK_MAX_HEIGHT)
    }
}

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
    val copyrightSafeConfig: CopyrightSafeConfig = CopyrightSafeConfig(),
    // Original video audio is completely muted (0% = Burmese voiceover only)
    val originalAudioMixLevel: Float = 0.0f,
    val voiceVolumeLevel: Float = 1.0f,
    val aspectRatioOption: VideoAspectRatioOption = VideoAspectRatioOption.ORIGINAL,
    val qualityOption: VideoQualityOption = VideoQualityOption.FHD_1080P
)

enum class StudioToolTab(val title: String, val subtitle: String) {
    SUBTITLE("စာတန်းပုံစံ", "Font, အရောင်နှင့် နေရာ"),
    BLUR("စာတန်း Blur", "စာတန်း / Logo ဖုံး"),
    VIDEO_OUTPUT("Video အပြင်အဆင်", "Aspect Ratio & 720p/1080p"),
    WATERMARK("Watermark", "စာသားနှင့် တည်နေရာ")
}

enum class ContentTone(
    val shortLabel: String,
    val label: String,
    val promptDirective: String
) {
    STANDARD(
        "ပုံမှန်",
        "ပုံမှန် စကားပြော",
        "Keep a warm, natural, everyday spoken Burmese storytelling tone that feels relatable and clear."
    ),
    COMEDY(
        "ဟာသ",
        "ဟာသ လေသံ",
        "Adopt a lively, playful, witty everyday spoken Burmese tone with natural light humor and punchy comedic timing (never forced or rude)."
    ),
    THRILLER(
        "သည်းထိတ်ရင်ဖို",
        "သည်းထိတ်ရင်ဖို လေသံ",
        "Adopt a suspenseful, tense, gripping spoken Burmese storytelling tone that builds mystery and keeps viewers on the edge of their seat."
    ),
    ROMANCE(
        "အချစ်",
        "အချစ်/ခံစားချက် လေသံ",
        "Adopt a heartfelt, soft, emotionally touching spoken Burmese tone that resonates warmly with love and drama."
    ),
    EDUCATIONAL(
        "ဗဟုသုတ",
        "ဗဟုသုတ/သတင်း လေသံ",
        "Adopt a crisp, trustworthy, informative everyday spoken Burmese explainer tone that breaks down key facts and takeaways clearly."
    );

    companion object {
        fun fromName(name: String?): ContentTone =
            entries.firstOrNull { it.name.equals(name?.trim(), ignoreCase = true) } ?: STANDARD
    }
}

data class StylePreset(
    val id: String,
    val name: String,
    val overlayConfig: StudioOverlayConfig
) {
    companion object {
        fun encodeList(presets: List<StylePreset>): String {
            val arr = org.json.JSONArray()
            presets.forEach { preset ->
                val sub = preset.overlayConfig.subtitleConfig
                val blur = preset.overlayConfig.blurConfig
                val wm = preset.overlayConfig.watermarkConfig
                arr.put(org.json.JSONObject().apply {
                    put("id", preset.id)
                    put("name", preset.name)
                    put("aspect", preset.overlayConfig.aspectRatioOption.name)
                    put("quality", preset.overlayConfig.qualityOption.name)
                    put("bgMix", preset.overlayConfig.originalAudioMixLevel.toDouble())
                    put("voiceVol", preset.overlayConfig.voiceVolumeLevel.toDouble())
                    val cs = preset.overlayConfig.copyrightSafeConfig
                    put("sub", org.json.JSONObject().apply {
                        put("enabled", sub.enabled)
                        put("textColor", sub.textColorArgb)
                        put("outlineColor", sub.outlineColorArgb)
                        put("outlineThick", sub.outlineThickness.toDouble())
                        put("fontSize", sub.fontSizeSp.toDouble())
                        put("font", sub.fontFamily.name)
                        put("bold", sub.isBold)
                        put("align", sub.textAlignment.name)
                        put("vPos", sub.verticalPosition.toDouble())
                        put("hPos", sub.horizontalPosition.toDouble())
                        put("bgOpacity", sub.backgroundOpacity.toDouble())
                        put("shadow", sub.shadowEnabled)
                        put("anim", sub.animationStyle.name)
                        put("highlightColor", sub.highlightColorArgb)
                    })
                    put("cs", org.json.JSONObject().apply {
                        put("enabled", cs.enabled)
                        put("mirror", cs.mirrorFlip)
                        put("zoom", cs.zoomFactor.toDouble())
                        put("color", cs.colorShift)
                        put("speed", cs.speedFactor.toDouble())
                    })
                    put("blur", org.json.JSONObject().apply {
                        put("enabled", blur.enabled)
                        put("cx", blur.centerX.toDouble())
                        put("cy", blur.centerY.toDouble())
                        put("w", blur.widthFraction.toDouble())
                        put("h", blur.heightFraction.toDouble())
                        put("opacity", blur.opacity.toDouble())
                        put("frost", blur.frostIntensity.toDouble())
                        put("corner", blur.cornerRadiusFraction.toDouble())
                        put("topMaskOn", blur.topMaskEnabled)
                        put("topMaskH", blur.clampedTopMaskHeight().toDouble())
                        put("botMaskOn", blur.bottomMaskEnabled)
                        put("botMaskH", blur.clampedBottomMaskHeight().toDouble())
                        put("edgeSolid", blur.edgeMaskSolidBlack)
                        put("secOn", blur.secondaryEnabled)
                        put("secCx", blur.secondaryCenterX.toDouble())
                        put("secCy", blur.secondaryCenterY.toDouble())
                        put("secW", blur.secondaryWidthFraction.toDouble())
                        put("secH", blur.secondaryHeightFraction.toDouble())
                    })
                    put("wm", org.json.JSONObject().apply {
                        put("text", wm.text)
                        put("color", wm.textColorArgb)
                        put("textGrid", wm.textGridPosition.name)
                        put("fontSize", wm.fontSizeSp.toDouble())
                        put("opacity", wm.opacity.toDouble())
                        put("weight", wm.fontWeight.name)
                        put("outline", wm.outlineEnabled)
                        put("shadow", wm.shadowEnabled)
                        put("logoPath", wm.logoImagePath)
                        put("logoEnabled", wm.logoEnabled)
                        put("logoSize", wm.logoSizeFraction.toDouble())
                        put("logoOpacity", wm.logoOpacity.toDouble())
                        put("logoGrid", wm.logoGridPosition.name)
                    })
                })
            }
            return arr.toString()
        }

        fun decodeList(raw: String?): List<StylePreset> {
            if (raw.isNullOrBlank()) return emptyList()
            return runCatching {
                val arr = org.json.JSONArray(raw)
                buildList {
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        val id = o.optString("id").ifBlank { continue }
                        val name = o.optString("name").ifBlank { continue }
                        val s = o.optJSONObject("sub")
                        val b = o.optJSONObject("blur")
                        val w = o.optJSONObject("wm")
                        val textGrid = OverlayGridPosition.fromName(w?.optString("textGrid"), OverlayGridPosition.TOP_RIGHT)
                        val logoGrid = OverlayGridPosition.fromName(w?.optString("logoGrid"), OverlayGridPosition.TOP_LEFT)
                        val sub = if (s != null) {
                            SubtitleConfig(
                                enabled = s.optBoolean("enabled", true),
                                textColorArgb = s.optInt("textColor", 0xFFFFFFFF.toInt()),
                                outlineColorArgb = s.optInt("outlineColor", 0xFF000000.toInt()),
                                outlineThickness = s.optDouble("outlineThick", 6.0).toFloat(),
                                fontSizeSp = s.optDouble("fontSize", 22.0).toFloat(),
                                fontFamily = runCatching { SubtitleFontFamily.valueOf(s.optString("font")) }.getOrDefault(SubtitleFontFamily.ZAWGYI_ONE),
                                isBold = s.optBoolean("bold", true),
                                textAlignment = runCatching { SubtitleTextAlign.valueOf(s.optString("align")) }.getOrDefault(SubtitleTextAlign.CENTER),
                                verticalPosition = s.optDouble("vPos", 0.82).toFloat(),
                                horizontalPosition = s.optDouble("hPos", 0.50).toFloat(),
                                backgroundOpacity = s.optDouble("bgOpacity", 0.0).toFloat(),
                                shadowEnabled = s.optBoolean("shadow", true),
                                animationStyle = runCatching { SubtitleAnimationStyle.valueOf(s.optString("anim")) }.getOrDefault(SubtitleAnimationStyle.STATIC),
                                highlightColorArgb = s.optInt("highlightColor", 0xFFFFD600.toInt())
                            )
                        } else SubtitleConfig()
                        val csObj = o.optJSONObject("cs")
                        val cs = if (csObj != null) {
                            CopyrightSafeConfig(
                                enabled = csObj.optBoolean("enabled", false),
                                mirrorFlip = csObj.optBoolean("mirror", true),
                                zoomFactor = csObj.optDouble("zoom", 1.05).toFloat().coerceIn(1.00f, 1.12f),
                                colorShift = csObj.optBoolean("color", true),
                                speedFactor = csObj.optDouble("speed", 1.03).toFloat().coerceIn(1.00f, 1.08f)
                            )
                        } else CopyrightSafeConfig()
                        val blur = if (b != null) {
                            BlurOverlayConfig(
                                enabled = b.optBoolean("enabled", false),
                                centerX = b.optDouble("cx", 0.50).toFloat(),
                                centerY = b.optDouble("cy", 0.86).toFloat(),
                                widthFraction = b.optDouble("w", 0.88).toFloat(),
                                heightFraction = b.optDouble("h", 0.11).toFloat(),
                                opacity = b.optDouble("opacity", 0.55).toFloat(),
                                frostIntensity = b.optDouble("frost", 0.70).toFloat(),
                                cornerRadiusFraction = b.optDouble("corner", 0.25).toFloat().coerceIn(0f, 0.5f),
                                topMaskEnabled = b.optBoolean("topMaskOn", false),
                                topMaskHeightFraction = BlurOverlayConfig.clampEdgeMaskHeight(
                                    b.optDouble("topMaskH", BlurOverlayConfig.DEFAULT_EDGE_MASK_HEIGHT.toDouble()).toFloat()
                                ),
                                bottomMaskEnabled = b.optBoolean("botMaskOn", false),
                                bottomMaskHeightFraction = BlurOverlayConfig.clampEdgeMaskHeight(
                                    b.optDouble("botMaskH", BlurOverlayConfig.DEFAULT_EDGE_MASK_HEIGHT.toDouble()).toFloat()
                                ),
                                edgeMaskSolidBlack = b.optBoolean("edgeSolid", true),
                                secondaryEnabled = b.optBoolean("secOn", false),
                                secondaryCenterX = b.optDouble("secCx", 0.86).toFloat().coerceIn(0.05f, 0.95f),
                                secondaryCenterY = b.optDouble("secCy", 0.12).toFloat().coerceIn(0.05f, 0.95f),
                                secondaryWidthFraction = b.optDouble("secW", 0.22).toFloat().coerceIn(0.08f, 0.80f),
                                secondaryHeightFraction = b.optDouble("secH", 0.10).toFloat().coerceIn(0.04f, 0.40f)
                            )
                        } else BlurOverlayConfig()
                        val wm = if (w != null) {
                            WatermarkConfig(
                                text = w.optString("text", APP_BRAND_NAME).ifBlank { APP_BRAND_NAME },
                                textColorArgb = w.optInt("color", 0xFFFFFFFF.toInt()),
                                xFraction = textGrid.xFraction,
                                yFraction = textGrid.yFraction,
                                textGridPosition = textGrid,
                                fontSizeSp = w.optDouble("fontSize", 15.0).toFloat(),
                                opacity = w.optDouble("opacity", 0.85).toFloat(),
                                fontWeight = runCatching { WatermarkFontWeight.valueOf(w.optString("weight")) }.getOrDefault(WatermarkFontWeight.BOLD),
                                outlineEnabled = w.optBoolean("outline", true),
                                shadowEnabled = w.optBoolean("shadow", true),
                                logoImagePath = w.optString("logoPath", ""),
                                logoEnabled = w.optBoolean("logoEnabled", false),
                                logoSizeFraction = w.optDouble("logoSize", 0.12).toFloat(),
                                logoOpacity = w.optDouble("logoOpacity", 0.92).toFloat(),
                                logoGridPosition = logoGrid
                            )
                        } else WatermarkConfig()
                        add(
                            StylePreset(
                                id = id,
                                name = name,
                                overlayConfig = StudioOverlayConfig(
                                    subtitleConfig = sub,
                                    blurConfig = blur,
                                    watermarkConfig = wm,
                                    copyrightSafeConfig = cs,
                                    originalAudioMixLevel = o.optDouble("bgMix", 0.35).toFloat().coerceIn(0f, 1f),
                                    voiceVolumeLevel = o.optDouble("voiceVol", 1.0).toFloat().coerceIn(0f, 1f),
                                    aspectRatioOption = runCatching { VideoAspectRatioOption.valueOf(o.optString("aspect")) }.getOrDefault(VideoAspectRatioOption.ORIGINAL),
                                    qualityOption = runCatching { VideoQualityOption.valueOf(o.optString("quality")) }.getOrDefault(VideoQualityOption.FHD_1080P)
                                )
                            )
                        )
                    }
                }
            }.getOrDefault(emptyList())
        }
    }
}

data class ScriptDraft(
    val topicPrompt: String = "",
    val scriptText: String = "",
    val thumbnailCaption: String = "",
    val postCaption: String = "",
    val hashtagsText: String = "",
    val tone: ContentTone = ContentTone.STANDARD,
    val hookTitleEnabled: Boolean = false,
    val hookTitleText: String = "",
    val outroCtaEnabled: Boolean = false,
    val outroCtaText: String = "",
    val customBgmPath: String? = null,
    val customBgmName: String = "",
    val customBgmVolume: Float = 0.25f,
    val aspectRatioOption: VideoAspectRatioOption = VideoAspectRatioOption.RATIO_9_16,
    val transitionEffect: ClipTransitionEffect = ClipTransitionEffect.CROSSFADE
) {
    fun encode(): String = org.json.JSONObject().apply {
        put("topicPrompt", topicPrompt)
        put("scriptText", scriptText)
        put("thumbnailCaption", thumbnailCaption)
        put("postCaption", postCaption)
        put("hashtagsText", hashtagsText)
        put("tone", tone.name)
        put("hookTitleEnabled", hookTitleEnabled)
        put("hookTitleText", hookTitleText)
        put("outroCtaEnabled", outroCtaEnabled)
        put("outroCtaText", outroCtaText)
        put("customBgmPath", customBgmPath.orEmpty())
        put("customBgmName", customBgmName)
        put("customBgmVolume", customBgmVolume.toDouble())
        put("aspectRatio", aspectRatioOption.name)
        put("transition", transitionEffect.name)
    }.toString()

    companion object {
        fun decode(raw: String?): ScriptDraft? {
            if (raw.isNullOrBlank()) return null
            return runCatching {
                val o = org.json.JSONObject(raw)
                ScriptDraft(
                    topicPrompt = o.optString("topicPrompt", ""),
                    scriptText = o.optString("scriptText", ""),
                    thumbnailCaption = o.optString("thumbnailCaption", ""),
                    postCaption = o.optString("postCaption", ""),
                    hashtagsText = o.optString("hashtagsText", ""),
                    tone = ContentTone.fromName(o.optString("tone")),
                    hookTitleEnabled = o.optBoolean("hookTitleEnabled", false),
                    hookTitleText = o.optString("hookTitleText", ""),
                    outroCtaEnabled = o.optBoolean("outroCtaEnabled", false),
                    outroCtaText = o.optString("outroCtaText", ""),
                    customBgmPath = o.optString("customBgmPath", "").takeIf { it.isNotBlank() },
                    customBgmName = o.optString("customBgmName", ""),
                    customBgmVolume = o.optDouble("customBgmVolume", 0.25).toFloat().coerceIn(0f, 1f),
                    aspectRatioOption = runCatching { VideoAspectRatioOption.valueOf(o.optString("aspect")) }.getOrDefault(VideoAspectRatioOption.RATIO_9_16),
                    transitionEffect = runCatching { ClipTransitionEffect.valueOf(o.optString("transition")) }.getOrDefault(ClipTransitionEffect.CROSSFADE)
                )
            }.getOrNull()
        }
    }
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
    VOICEOVER("မြန်မာအသံ ပြင်ဆင်ခြင်း", "မြန်မာအသံ ဖန်တီး/စစ်ဆေးနေသည်"),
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

enum class ThumbnailTitleStyle(val label: String) {
    GOLD_POSTER("ရွှေရောင် 3D"),
    FIRE_DRAMA("မီးတောက်"),
    CYAN_NEON("နီယွန်"),
    CLASSIC_WHITE("အဖြူ")
}

enum class ThumbnailTitlePosition(val label: String) {
    TOP("အပေါ်"),
    CENTER("အလယ်"),
    BOTTOM("အောက်")
}

data class ThumbnailDesignConfig(
    val titleStyle: ThumbnailTitleStyle = ThumbnailTitleStyle.GOLD_POSTER,
    val titlePosition: ThumbnailTitlePosition = ThumbnailTitlePosition.TOP,
    val posterColorBoost: Boolean = true,
    val stackedTitle: Boolean = true
)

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
    val postCaption: String = "",
    val hashtagsText: String = "",
    val thumbnailCandidatePaths: List<String> = emptyList(),
    val thumbnailRawFramePath: String = "",
    val isGeneratingThumbnail: Boolean = false,
    val isSavingThumbnail: Boolean = false,
    val savedThumbnailUri: String? = null,
    val thumbnailDesignConfig: ThumbnailDesignConfig = ThumbnailDesignConfig(),
    val scriptPipelineSteps: List<ScriptPipelineStepUi> = defaultScriptPipelineSteps(),
    val scriptPipelineError: String? = null,
    val shouldNavigateToScriptResult: Boolean = false,
    val contentTone: ContentTone = ContentTone.STANDARD,
    val customBgmPath: String? = null,
    val customBgmName: String = "",
    val customBgmVolume: Float = 0.25f,
    val hookTitleEnabled: Boolean = false,
    val hookTitleText: String = "",
    val outroCtaEnabled: Boolean = false,
    val outroCtaText: String = ""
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
    UPLOAD("ဗီဒီယို Upload", "ရွေးချယ်ထားသော ဗီဒီယိုဖိုင်ကို စစ်ဆေးနေသည်"),
    TRANSCRIBE("အသံမှ စာသားပြောင်းခြင်း", "အသံထုတ်ယူပြီး စကားပြောနှင့် အချိန်မှတ်တမ်းများ ဖမ်းယူနေသည်"),
    SELECT_DIALOGUE("Dialogue ရွေးချယ်ခြင်း", "ဇာတ်ကောင်စကားပြောများကိုသာ စစ်ထုတ်ရွေးချယ်နေသည်"),
    TRANSLATE("မြန်မာဘာသာ ပြောင်းလဲခြင်း", "နေ့စဉ်သုံး မြန်မာစကားပြောသို့ ပြောင်းလဲနေသည်"),
    VOICEOVER("မြန်မာအသံ ထုတ်လုပ်ခြင်း", "သဘာဝကျသော မြန်မာအသံ ဖန်တီးနေသည်"),
    SYNC_TIMELINE("စာတန်းထိုး ပြင်ဆင်ခြင်း", "အသံနှင့် စာတန်း Timing ချိန်ညှိနေသည်"),
    PREPARE_RENDER("ဗီဒီယို နှင့် TikTok အချက်အလက် ထုတ်လုပ်ခြင်း", "MP4 ဗီဒီယို၊ Thumbnail၊ Caption နှင့် Hashtags ပြင်ဆင်နေသည်")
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
