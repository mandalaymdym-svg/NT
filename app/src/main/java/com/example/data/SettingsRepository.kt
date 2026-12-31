package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.APP_BRAND_NAME
import com.example.model.ApiKeyField
import com.example.model.ApiSettings
import com.example.model.AppLanguage
import com.example.model.BlurOverlayConfig
import com.example.model.CopyrightSafeConfig
import com.example.model.EdgeVoicePreset
import com.example.model.LlmEngine
import com.example.model.NaraVoicePreset
import com.example.model.OverlayGridPosition
import com.example.model.SttEngine
import com.example.model.SubtitleAnimationStyle
import com.example.model.SubtitleConfig
import com.example.model.SubtitleFontFamily
import com.example.model.SubtitleTextAlign
import com.example.model.ThumbnailDesignConfig
import com.example.model.ThumbnailTitlePosition
import com.example.model.ThumbnailTitleStyle
import com.example.model.VideoAspectRatioOption
import com.example.model.VideoQualityOption
import com.example.model.VoiceEngine
import com.example.model.VoiceGender
import com.example.model.WatermarkConfig
import com.example.model.WatermarkFontWeight
import com.example.network.RecapApiClient
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONObject

private val Context.studioDataStore: DataStore<Preferences> by preferencesDataStore(name = "nt_recap_encrypted_prefs")

data class ResolvedBackendCredentials(
    val assemblyAiKey: String,
    val groqPrimaryKey: String,
    val groqBackupKey: String?,
    val geminiKey: String = "",
    val huggingFaceToken: String,
    val naraBaseUrlOverride: String
)

/**
 * Per-user UID-isolated personal API key vault & preference store.
 * Every Firebase UID writes and reads under its own isolated DataStore key prefix,
 * ensuring switching accounts on the same phone never shares API keys across users.
 */
class SettingsRepository(
    private val context: Context,
    private val userId: String = ""
) {

    private val pkg = context.packageName
    private val userScopePrefix: String = userId
        .trim()
        .replace(Regex("[^a-zA-Z0-9_-]"), "_")
        .ifBlank { "default_local" }
        .let { "u_${it}__" }

    private fun scopedStringKey(name: String) = stringPreferencesKey("$userScopePrefix$name")
    private fun scopedFloatKey(name: String) = floatPreferencesKey("$userScopePrefix$name")
    private fun scopedBoolKey(name: String) = booleanPreferencesKey("$userScopePrefix$name")

    private val keyGroq1Enc = scopedStringKey("groq_key_1_enc")
    private val keyGroq2Enc = scopedStringKey("groq_key_2_enc")
    private val keyGeminiEnc = scopedStringKey("gemini_key_enc")
    private val keyAssemblyEnc = scopedStringKey("assembly_key_enc")
    private val keyHfTokenEnc = scopedStringKey("hf_token_enc")
    private val keyLlmEngine = scopedStringKey("llm_engine")
    private val keyVoiceEngine = scopedStringKey("voice_engine")
    private val keyNaraVoicePreset = scopedStringKey("nara_voice_preset")
    private val keyEdgeVoicePreset = scopedStringKey("edge_voice_preset")
    private val keyMultiSpeakerEnabled = scopedBoolKey("multi_speaker_enabled")
    private val keySecondaryVoiceId = scopedStringKey("secondary_voice_id")
    private val keyVoiceGender = scopedStringKey("voice_gender")
    private val keySpeakingSpeed = scopedFloatKey("speaking_speed")
    private val keyVoiceVolume = scopedFloatKey("voice_volume")
    private val keySubtitleEnabled = scopedBoolKey("subtitle_enabled")
    private val keySubtitleFont = scopedStringKey("subtitle_font")
    private val keySubtitleSizeSp = scopedFloatKey("subtitle_size_sp")
    private val keySubtitleVerticalPos = scopedFloatKey("subtitle_vertical_pos")
    private val keyVideoAspectRatio = scopedStringKey("video_aspect_ratio")
    private val keyVideoQuality = scopedStringKey("video_quality")
    private val keyWatermarkName = scopedStringKey("watermark_name")
    private val keyWatermarkTextGrid = scopedStringKey("watermark_text_grid")
    private val keyWatermarkLogoPath = scopedStringKey("watermark_logo_path")
    private val keyWatermarkLogoEnabled = scopedBoolKey("watermark_logo_enabled")
    private val keyWatermarkLogoSize = scopedFloatKey("watermark_logo_size")
    private val keyWatermarkLogoOpacity = scopedFloatKey("watermark_logo_opacity")
    private val keyWatermarkLogoGrid = scopedStringKey("watermark_logo_grid")
    private val keyOriginalAudioMix = scopedFloatKey("original_audio_mix")
    private val keyAppLanguage = scopedStringKey("app_language")
    private val keyContentTone = scopedStringKey("content_tone")
    private val keyStylePresetsJson = scopedStringKey("style_presets_json")
    private val keyScriptDraftJson = scopedStringKey("script_draft_json")
    private val keySubtitleConfigJson = scopedStringKey("subtitle_config_json")
    private val keyBlurConfigJson = scopedStringKey("blur_config_json")
    private val keyCopyrightSafeConfigJson = scopedStringKey("copyright_safe_config_json")
    private val keyWatermarkConfigJson = scopedStringKey("watermark_config_json")
    private val keyThumbnailDesignConfigJson = scopedStringKey("thumbnail_design_config_json")
    private val keyCloudflareWorkerUrl = scopedStringKey("cloudflare_worker_url")
    private val keyProStudioConfigJson = scopedStringKey("pro_studio_config_json")

    // Per-device + per-UID user credentials ONLY — zero developer or shared API keys are ever read or embedded.
    val apiSettingsFlow: Flow<ApiSettings> = context.studioDataStore.data.map { prefs ->
        val gender = prefs[keyVoiceGender]?.let { runCatching { VoiceGender.valueOf(it) }.getOrNull() }
            ?: VoiceGender.FEMALE
        val savedVoiceEngine = VoiceEngine.fromName(prefs[keyVoiceEngine])
        val naraVoice = prefs[keyNaraVoicePreset]?.let { NaraVoicePreset.fromVoiceId(it) }
            ?: NaraVoicePreset.forGender(gender)
        val edgeVoice = prefs[keyEdgeVoicePreset]?.let { EdgeVoicePreset.fromVoiceId(it) }
            ?: EdgeVoicePreset.forGender(gender)
        val subFont = prefs[keySubtitleFont]?.let { runCatching { SubtitleFontFamily.valueOf(it) }.getOrNull() }
            ?: SubtitleFontFamily.ZAWGYI_ONE
        val aspect = prefs[keyVideoAspectRatio]?.let { runCatching { VideoAspectRatioOption.valueOf(it) }.getOrNull() }
            ?: VideoAspectRatioOption.ORIGINAL
        val quality = prefs[keyVideoQuality]?.let { runCatching { VideoQualityOption.valueOf(it) }.getOrNull() }
            ?: VideoQualityOption.FHD_1080P

        val storedGroq1 = SecureKeyCrypto.decrypt(prefs[keyGroq1Enc], pkg)
        val storedGroq2 = SecureKeyCrypto.decrypt(prefs[keyGroq2Enc], pkg)
        val storedGemini = SecureKeyCrypto.decrypt(prefs[keyGeminiEnc], pkg)
        val storedAsm = SecureKeyCrypto.decrypt(prefs[keyAssemblyEnc], pkg)
        val storedHf = SecureKeyCrypto.decrypt(prefs[keyHfTokenEnc], pkg)
        val savedLlm = prefs[keyLlmEngine]?.let { runCatching { LlmEngine.valueOf(it) }.getOrNull() }
            ?: if (storedGemini.isBlank() && (storedGroq1.isNotBlank() || storedGroq2.isNotBlank())) {
                LlmEngine.GROQ_LLAMA
            } else {
                LlmEngine.GEMINI_FREE
            }

        ApiSettings(
            hasEnvAssemblyKey = false,
            hasEnvGroqKey = false,
            groqKey1 = storedGroq1,
            groqKey2 = storedGroq2,
            geminiKey = storedGemini,
            assemblyKey = storedAsm,
            huggingFaceToken = storedHf,
            sttEngine = SttEngine.ASSEMBLY_AI,
            llmEngine = savedLlm,
            voiceEngine = savedVoiceEngine,
            naraVoicePreset = naraVoice,
            edgeVoicePreset = edgeVoice,
            voiceGender = naraVoice.gender,
            speakingSpeed = (prefs[keySpeakingSpeed] ?: 1.15f).coerceIn(0.80f, 1.25f),
            voiceVolume = (prefs[keyVoiceVolume] ?: 1.0f).coerceIn(0f, 1f),
            subtitleEnabled = prefs[keySubtitleEnabled] ?: true,
            subtitleFont = subFont,
            subtitleSizeSp = (prefs[keySubtitleSizeSp] ?: 22f).coerceIn(14f, 36f),
            subtitleVerticalPosition = (prefs[keySubtitleVerticalPos] ?: 0.80f).coerceIn(0.08f, 0.92f),
            videoAspectRatio = aspect,
            videoQuality = quality,
            appLanguage = AppLanguage.fromCode(prefs[keyAppLanguage]),
            contentTone = com.example.model.ContentTone.fromName(prefs[keyContentTone]),
            cloudflareWorkerUrl = prefs[keyCloudflareWorkerUrl]
                ?.takeIf { it.isNotBlank() }
                ?: com.example.model.DEFAULT_CLOUDFLARE_WORKER_URL,
            multiSpeakerVoiceEnabled = prefs[keyMultiSpeakerEnabled] ?: false,
            secondaryVoiceId = prefs[keySecondaryVoiceId].orEmpty()
        )
    }

    val stylePresetsFlow: Flow<List<com.example.model.StylePreset>> = context.studioDataStore.data.map { prefs ->
        com.example.model.StylePreset.decodeList(prefs[keyStylePresetsJson])
    }

    val scriptDraftFlow: Flow<com.example.model.ScriptDraft?> = context.studioDataStore.data.map { prefs ->
        com.example.model.ScriptDraft.decode(prefs[keyScriptDraftJson])
    }

    val savedSubtitleConfigFlow: Flow<SubtitleConfig?> = context.studioDataStore.data.map { prefs ->
        decodeSubtitleConfig(prefs[keySubtitleConfigJson])
    }

    val savedBlurConfigFlow: Flow<BlurOverlayConfig> = context.studioDataStore.data.map { prefs ->
        decodeBlurConfig(prefs[keyBlurConfigJson]) ?: BlurOverlayConfig()
    }

    val savedCopyrightSafeConfigFlow: Flow<CopyrightSafeConfig> = context.studioDataStore.data.map { prefs ->
        decodeCopyrightSafeConfig(prefs[keyCopyrightSafeConfigJson]) ?: CopyrightSafeConfig()
    }

    val savedWatermarkFlow: Flow<String?> = context.studioDataStore.data.map { it[keyWatermarkName] }
    val savedWatermarkConfigFlow: Flow<WatermarkConfig> = context.studioDataStore.data.map { prefs ->
        decodeWatermarkConfig(prefs[keyWatermarkConfigJson]) ?: run {
            val textGrid = OverlayGridPosition.fromName(prefs[keyWatermarkTextGrid], OverlayGridPosition.TOP_RIGHT)
            val logoGrid = OverlayGridPosition.fromName(prefs[keyWatermarkLogoGrid], OverlayGridPosition.TOP_LEFT)
            val logoPath = prefs[keyWatermarkLogoPath].orEmpty()
            WatermarkConfig(
                text = prefs[keyWatermarkName]?.takeIf { it.isNotBlank() } ?: APP_BRAND_NAME,
                textGridPosition = textGrid,
                xFraction = textGrid.xFraction,
                yFraction = textGrid.yFraction,
                logoImagePath = logoPath,
                logoEnabled = (prefs[keyWatermarkLogoEnabled] ?: false) && logoPath.isNotBlank(),
                logoSizeFraction = (prefs[keyWatermarkLogoSize] ?: 0.12f).coerceIn(0.06f, 0.24f),
                logoOpacity = (prefs[keyWatermarkLogoOpacity] ?: 0.92f).coerceIn(0.20f, 1.0f),
                logoGridPosition = logoGrid
            )
        }
    }
    val savedAudioMixFlow: Flow<Float?> = context.studioDataStore.data.map { it[keyOriginalAudioMix] }
    val savedThumbnailDesignConfigFlow: Flow<ThumbnailDesignConfig> = context.studioDataStore.data.map { prefs ->
        decodeThumbnailDesignConfig(prefs[keyThumbnailDesignConfigJson]) ?: ThumbnailDesignConfig()
    }
    val savedProStudioConfigFlow: Flow<com.example.model.ProStudioConfig> = context.studioDataStore.data.map { prefs ->
        decodeProStudioConfig(prefs[keyProStudioConfigJson]) ?: com.example.model.ProStudioConfig()
    }

    /**
     * Resolves stateless per-request credentials strictly from this user's encrypted personal vault.
     * Never injects hardcoded or build-time developer keys into shared APKs.
     */
    fun resolveBackendCredentials(settings: ApiSettings): ResolvedBackendCredentials {
        val assembly = settings.assemblyKey.trim()
        val groqPrimary = settings.activeGroqKey()
        val groqBackup = settings.backupGroqKey()
        val gemini = settings.geminiKey.trim()
        val hf = settings.huggingFaceToken.trim()

        return ResolvedBackendCredentials(
            assemblyAiKey = assembly,
            groqPrimaryKey = groqPrimary,
            groqBackupKey = groqBackup,
            geminiKey = gemini,
            huggingFaceToken = hf,
            naraBaseUrlOverride = RecapApiClient.NARA_PRIMARY_SPACE_URL
        )
    }

    suspend fun saveApiSettings(settings: ApiSettings) {
        context.studioDataStore.edit { prefs ->
            writeOrRemoveEncryptedKey(prefs, keyGroq1Enc, settings.groqKey1)
            writeOrRemoveEncryptedKey(prefs, keyGroq2Enc, settings.groqKey2)
            writeOrRemoveEncryptedKey(prefs, keyGeminiEnc, settings.geminiKey)
            writeOrRemoveEncryptedKey(prefs, keyAssemblyEnc, settings.assemblyKey)
            writeOrRemoveEncryptedKey(prefs, keyHfTokenEnc, settings.huggingFaceToken)
            prefs[keyLlmEngine] = settings.llmEngine.name
            prefs[keyVoiceEngine] = settings.voiceEngine.name
            prefs[keyNaraVoicePreset] = settings.naraVoicePreset.voiceId
            prefs[keyEdgeVoicePreset] = settings.edgeVoicePreset.voiceId
            prefs[keyVoiceGender] = settings.naraVoicePreset.gender.name
            prefs[keySpeakingSpeed] = settings.speakingSpeed.coerceIn(0.80f, 1.25f)
            prefs[keyVoiceVolume] = settings.voiceVolume.coerceIn(0f, 1f)
            prefs[keySubtitleEnabled] = settings.subtitleEnabled
            prefs[keySubtitleFont] = settings.subtitleFont.name
            prefs[keySubtitleSizeSp] = settings.subtitleSizeSp.coerceIn(14f, 36f)
            prefs[keySubtitleVerticalPos] = settings.subtitleVerticalPosition.coerceIn(0.08f, 0.92f)
            prefs[keyVideoAspectRatio] = settings.videoAspectRatio.name
            prefs[keyVideoQuality] = settings.videoQuality.name
            prefs[keyAppLanguage] = settings.appLanguage.code
            prefs[keyContentTone] = settings.contentTone.name
            val cleanProxy = settings.cloudflareWorkerUrl.trim().trimEnd('/')
            if (cleanProxy.isEmpty()) {
                prefs.remove(keyCloudflareWorkerUrl)
            } else {
                prefs[keyCloudflareWorkerUrl] = RecapApiClient.normalizeProxyBaseUrl(cleanProxy)
            }
        }
    }

    suspend fun saveCloudflareWorkerUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim().trimEnd('/')
        if (trimmed.isEmpty()) {
            context.studioDataStore.edit { prefs ->
                prefs.remove(keyCloudflareWorkerUrl)
            }
            return ""
        }
        val normalized = RecapApiClient.normalizeProxyBaseUrl(trimmed)
        context.studioDataStore.edit { prefs ->
            prefs[keyCloudflareWorkerUrl] = normalized
        }
        return normalized
    }

    suspend fun saveAppLanguage(language: AppLanguage) {
        context.studioDataStore.edit { prefs ->
            prefs[keyAppLanguage] = language.code
        }
    }

    suspend fun saveContentTone(tone: com.example.model.ContentTone) {
        context.studioDataStore.edit { prefs ->
            prefs[keyContentTone] = tone.name
        }
    }

    suspend fun saveVoiceEngine(engine: VoiceEngine) {
        context.studioDataStore.edit { prefs ->
            prefs[keyVoiceEngine] = engine.name
        }
    }

    suspend fun saveEdgeVoicePreset(preset: EdgeVoicePreset) {
        context.studioDataStore.edit { prefs ->
            prefs[keyEdgeVoicePreset] = preset.voiceId
        }
    }

    suspend fun saveNaraVoicePreset(preset: NaraVoicePreset) {
        context.studioDataStore.edit { prefs ->
            prefs[keyNaraVoicePreset] = preset.voiceId
            prefs[keyVoiceGender] = preset.gender.name
        }
    }

    suspend fun saveMultiSpeakerVoice(enabled: Boolean, secondaryVoiceId: String) {
        context.studioDataStore.edit { prefs ->
            prefs[keyMultiSpeakerEnabled] = enabled
            prefs[keySecondaryVoiceId] = secondaryVoiceId
        }
    }

    suspend fun saveStylePresets(presets: List<com.example.model.StylePreset>) {
        context.studioDataStore.edit { prefs ->
            prefs[keyStylePresetsJson] = com.example.model.StylePreset.encodeList(presets)
        }
    }

    suspend fun saveScriptDraft(draft: com.example.model.ScriptDraft) {
        context.studioDataStore.edit { prefs ->
            prefs[keyScriptDraftJson] = draft.encode()
        }
    }

    suspend fun clearScriptDraft() {
        context.studioDataStore.edit { prefs ->
            prefs.remove(keyScriptDraftJson)
        }
    }

    suspend fun saveNonSecretPreferences(
        voiceGender: VoiceGender,
        speakingSpeed: Float,
        voiceVolume: Float,
        subtitleEnabled: Boolean,
        subtitleFont: SubtitleFontFamily,
        subtitleSizeSp: Float,
        subtitleVerticalPosition: Float,
        videoAspectRatio: VideoAspectRatioOption,
        videoQuality: VideoQualityOption,
        watermarkName: String
    ) {
        context.studioDataStore.edit { prefs ->
            prefs[keyVoiceGender] = voiceGender.name
            prefs[keySpeakingSpeed] = speakingSpeed.coerceIn(0.75f, 1.35f)
            prefs[keyVoiceVolume] = voiceVolume.coerceIn(0f, 1f)
            prefs[keySubtitleEnabled] = subtitleEnabled
            prefs[keySubtitleFont] = subtitleFont.name
            prefs[keySubtitleSizeSp] = subtitleSizeSp.coerceIn(14f, 36f)
            prefs[keySubtitleVerticalPos] = subtitleVerticalPosition.coerceIn(0.08f, 0.92f)
            prefs[keyVideoAspectRatio] = videoAspectRatio.name
            prefs[keyVideoQuality] = videoQuality.name
            prefs[keyWatermarkName] = watermarkName.ifBlank { APP_BRAND_NAME }
        }
    }

    suspend fun saveSingleApiKey(field: ApiKeyField, rawValue: String) {
        val prefKey = prefKeyFor(field)
        context.studioDataStore.edit { prefs ->
            writeOrRemoveEncryptedKey(prefs, prefKey, rawValue)
        }
    }

    suspend fun deleteApiKey(field: ApiKeyField) {
        val prefKey = prefKeyFor(field)
        context.studioDataStore.edit { prefs ->
            prefs.remove(prefKey)
        }
    }

    suspend fun deleteAllApiKeys() {
        context.studioDataStore.edit { prefs ->
            prefs.remove(keyAssemblyEnc)
            prefs.remove(keyGroq1Enc)
            prefs.remove(keyGroq2Enc)
            prefs.remove(keyGeminiEnc)
            prefs.remove(keyHfTokenEnc)
        }
    }

    private fun prefKeyFor(field: ApiKeyField): Preferences.Key<String> = when (field) {
        ApiKeyField.ASSEMBLY_AI -> keyAssemblyEnc
        ApiKeyField.GROQ_PRIMARY -> keyGroq1Enc
        ApiKeyField.GROQ_BACKUP -> keyGroq2Enc
        ApiKeyField.GEMINI -> keyGeminiEnc
        ApiKeyField.HUGGING_FACE -> keyHfTokenEnc
    }

    private fun writeOrRemoveEncryptedKey(
        prefs: MutablePreferences,
        key: Preferences.Key<String>,
        rawValue: String
    ) {
        val trimmed = rawValue.trim()
        if (trimmed.isEmpty()) {
            prefs.remove(key)
            return
        }
        val encrypted = SecureKeyCrypto.encrypt(trimmed, pkg)
        if (encrypted.isBlank()) {
            throw IllegalStateException("AndroidKeyStore ဖြင့် API Key ကုဒ်ဝှက်သိမ်းဆည်း၍ မရပါ။")
        }
        prefs[key] = encrypted
    }

    suspend fun saveOriginalAudioMix(audioMix: Float) {
        context.studioDataStore.edit { prefs ->
            prefs[keyOriginalAudioMix] = audioMix.coerceIn(0f, 1.0f)
        }
    }

    suspend fun saveBrandingDefaults(watermarkName: String, audioMix: Float? = null) {
        context.studioDataStore.edit { prefs ->
            prefs[keyWatermarkName] = watermarkName.ifBlank { APP_BRAND_NAME }
            if (audioMix != null) {
                prefs[keyOriginalAudioMix] = audioMix.coerceIn(0f, 1.0f)
            }
        }
    }

    suspend fun saveSubtitleConfig(config: SubtitleConfig) {
        context.studioDataStore.edit { prefs ->
            prefs[keySubtitleConfigJson] = encodeSubtitleConfig(config)
            prefs[keySubtitleEnabled] = config.enabled
            prefs[keySubtitleFont] = config.fontFamily.name
            prefs[keySubtitleSizeSp] = config.fontSizeSp.coerceIn(14f, 36f)
            prefs[keySubtitleVerticalPos] = config.verticalPosition.coerceIn(0.08f, 0.92f)
        }
    }

    suspend fun saveBlurConfig(config: BlurOverlayConfig) {
        context.studioDataStore.edit { prefs ->
            prefs[keyBlurConfigJson] = encodeBlurConfig(config)
        }
    }

    suspend fun saveCopyrightSafeConfig(config: CopyrightSafeConfig) {
        context.studioDataStore.edit { prefs ->
            prefs[keyCopyrightSafeConfigJson] = encodeCopyrightSafeConfig(config)
        }
    }

    suspend fun saveProStudioConfig(config: com.example.model.ProStudioConfig) {
        context.studioDataStore.edit { prefs ->
            prefs[keyProStudioConfigJson] = encodeProStudioConfig(config)
        }
    }

    suspend fun saveVideoOutputOptions(
        aspectRatio: VideoAspectRatioOption,
        quality: VideoQualityOption
    ) {
        context.studioDataStore.edit { prefs ->
            prefs[keyVideoAspectRatio] = aspectRatio.name
            prefs[keyVideoQuality] = quality.name
        }
    }

    suspend fun saveWatermarkConfig(config: WatermarkConfig) {
        context.studioDataStore.edit { prefs ->
            prefs[keyWatermarkConfigJson] = encodeWatermarkConfig(config)
            prefs[keyWatermarkName] = config.text.ifBlank { APP_BRAND_NAME }
            prefs[keyWatermarkTextGrid] = config.textGridPosition.name
            if (config.logoImagePath.isBlank()) {
                prefs.remove(keyWatermarkLogoPath)
                prefs[keyWatermarkLogoEnabled] = false
            } else {
                prefs[keyWatermarkLogoPath] = config.logoImagePath
                prefs[keyWatermarkLogoEnabled] = config.logoEnabled
            }
            prefs[keyWatermarkLogoSize] = config.logoSizeFraction.coerceIn(0.06f, 0.24f)
            prefs[keyWatermarkLogoOpacity] = config.logoOpacity.coerceIn(0.20f, 1.0f)
            prefs[keyWatermarkLogoGrid] = config.logoGridPosition.name
        }
    }

    suspend fun saveThumbnailDesignConfig(config: ThumbnailDesignConfig) {
        context.studioDataStore.edit { prefs ->
            prefs[keyThumbnailDesignConfigJson] = encodeThumbnailDesignConfig(config)
        }
    }

    private fun encodeThumbnailDesignConfig(c: ThumbnailDesignConfig): String = JSONObject().apply {
        put("titleStyle", c.titleStyle.name)
        put("titlePosition", c.titlePosition.name)
        put("posterColorBoost", c.posterColorBoost)
        put("stackedTitle", c.stackedTitle)
    }.toString()

    private fun decodeThumbnailDesignConfig(raw: String?): ThumbnailDesignConfig? {
        if (raw.isNullOrBlank()) return null
        return runCatching {
            val j = JSONObject(raw)
            ThumbnailDesignConfig(
                titleStyle = runCatching { ThumbnailTitleStyle.valueOf(j.optString("titleStyle")) }
                    .getOrDefault(ThumbnailTitleStyle.GOLD_POSTER),
                titlePosition = runCatching { ThumbnailTitlePosition.valueOf(j.optString("titlePosition")) }
                    .getOrDefault(ThumbnailTitlePosition.TOP),
                posterColorBoost = j.optBoolean("posterColorBoost", true),
                stackedTitle = j.optBoolean("stackedTitle", true)
            )
        }.getOrNull()
    }

    private fun encodeSubtitleConfig(c: SubtitleConfig): String = JSONObject().apply {
        put("enabled", c.enabled)
        put("textColor", c.textColorArgb)
        put("outlineColor", c.outlineColorArgb)
        put("outlineThick", c.outlineThickness.toDouble())
        put("fontSize", c.fontSizeSp.toDouble())
        put("font", c.fontFamily.name)
        put("bold", c.isBold)
        put("align", c.textAlignment.name)
        put("vPos", c.verticalPosition.toDouble())
        put("hPos", c.horizontalPosition.toDouble())
        put("bgOpacity", c.backgroundOpacity.toDouble())
        put("shadow", c.shadowEnabled)
        put("lineSpacing", c.lineSpacingMultiplier.toDouble())
        put("maxWidth", c.maxWidthFraction.toDouble())
        put("anim", c.animationStyle.name)
        put("highlightColor", c.highlightColorArgb)
    }.toString()

    private fun decodeSubtitleConfig(raw: String?): SubtitleConfig? {
        if (raw.isNullOrBlank()) return null
        return runCatching {
            val s = JSONObject(raw)
            SubtitleConfig(
                enabled = s.optBoolean("enabled", true),
                textColorArgb = s.optInt("textColor", 0xFFFFFFFF.toInt()),
                outlineColorArgb = s.optInt("outlineColor", 0xFF000000.toInt()),
                outlineThickness = s.optDouble("outlineThick", 6.0).toFloat().coerceIn(0f, 16f),
                fontSizeSp = s.optDouble("fontSize", 22.0).toFloat().coerceIn(14f, 36f),
                fontFamily = runCatching { SubtitleFontFamily.valueOf(s.optString("font")) }
                    .getOrDefault(SubtitleFontFamily.ZAWGYI_ONE),
                isBold = s.optBoolean("bold", true),
                textAlignment = runCatching { SubtitleTextAlign.valueOf(s.optString("align")) }
                    .getOrDefault(SubtitleTextAlign.CENTER),
                verticalPosition = s.optDouble("vPos", 0.82).toFloat().coerceIn(0.08f, 0.92f),
                horizontalPosition = s.optDouble("hPos", 0.50).toFloat().coerceIn(0.08f, 0.92f),
                backgroundOpacity = s.optDouble("bgOpacity", 0.0).toFloat().coerceIn(0f, 1f),
                shadowEnabled = s.optBoolean("shadow", true),
                lineSpacingMultiplier = s.optDouble("lineSpacing", 1.25).toFloat().coerceIn(0.9f, 2.0f),
                maxWidthFraction = s.optDouble("maxWidth", 0.88).toFloat().coerceIn(0.4f, 0.98f),
                animationStyle = runCatching { SubtitleAnimationStyle.valueOf(s.optString("anim")) }
                    .getOrDefault(SubtitleAnimationStyle.STATIC),
                highlightColorArgb = s.optInt("highlightColor", 0xFFFFD600.toInt())
            )
        }.getOrNull()
    }

    private fun encodeBlurConfig(b: BlurOverlayConfig): String = JSONObject().apply {
        put("enabled", b.enabled)
        put("cx", b.centerX.toDouble())
        put("cy", b.centerY.toDouble())
        put("w", b.widthFraction.toDouble())
        put("h", b.heightFraction.toDouble())
        put("opacity", b.opacity.toDouble())
        put("frost", b.frostIntensity.toDouble())
        put("corner", b.cornerRadiusFraction.toDouble())
        put("topMaskOn", b.topMaskEnabled)
        put("topMaskH", b.clampedTopMaskHeight().toDouble())
        put("botMaskOn", b.bottomMaskEnabled)
        put("botMaskH", b.clampedBottomMaskHeight().toDouble())
        put("edgeSolid", b.edgeMaskSolidBlack)
        put("secOn", b.secondaryEnabled)
        put("secCx", b.secondaryCenterX.toDouble())
        put("secCy", b.secondaryCenterY.toDouble())
        put("secW", b.secondaryWidthFraction.toDouble())
        put("secH", b.secondaryHeightFraction.toDouble())
    }.toString()

    private fun decodeBlurConfig(raw: String?): BlurOverlayConfig? {
        if (raw.isNullOrBlank()) return null
        return runCatching {
            val b = JSONObject(raw)
            BlurOverlayConfig(
                enabled = b.optBoolean("enabled", false),
                centerX = b.optDouble("cx", 0.50).toFloat().coerceIn(0.05f, 0.95f),
                centerY = b.optDouble("cy", 0.86).toFloat().coerceIn(0.05f, 0.95f),
                widthFraction = b.optDouble("w", 0.88).toFloat().coerceIn(0.10f, 1.0f),
                heightFraction = b.optDouble("h", 0.11).toFloat().coerceIn(0.03f, 0.50f),
                opacity = b.optDouble("opacity", 0.55).toFloat().coerceIn(0f, 1f),
                frostIntensity = b.optDouble("frost", 0.70).toFloat().coerceIn(0f, 1f),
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
        }.getOrNull()
    }

    private fun encodeProStudioConfig(c: com.example.model.ProStudioConfig): String = JSONObject().apply {
        put("bgmMood", c.bgmMood.name)
        put("bgmCustomPath", c.bgmCustomPath)
        put("bgmCustomName", c.bgmCustomName)
        put("bgmVolume", c.clampedBgmVolume().toDouble())
        put("bgmAutoDucking", c.bgmAutoDucking)
        put("pronEnabled", c.pronunciationEnabled)
        val rulesArr = org.json.JSONArray()
        c.pronunciationRules.forEach { r ->
            rulesArr.put(JSONObject().apply {
                put("id", r.id)
                put("match", r.match)
                put("replacement", r.replacement)
                put("enabled", r.enabled)
            })
        }
        put("pronRules", rulesArr)
        put("silenceTrimMode", c.silenceTrimMode.name)
        put("introEnabled", c.introEnabled)
        put("introClipPath", c.introClipPath)
        put("introClipName", c.introClipName)
        put("outroEnabled", c.outroEnabled)
        put("outroClipPath", c.outroClipPath)
        put("outroClipName", c.outroClipName)
        put("autoSfxEnabled", c.autoSfxEnabled)
        put("sfxVolume", c.clampedSfxVolume().toDouble())
    }.toString()

    private fun decodeProStudioConfig(raw: String?): com.example.model.ProStudioConfig? {
        if (raw.isNullOrBlank()) return null
        return runCatching {
            val o = JSONObject(raw)
            val rulesArr = o.optJSONArray("pronRules")
            val rules = buildList {
                if (rulesArr != null) {
                    for (i in 0 until rulesArr.length()) {
                        val r = rulesArr.optJSONObject(i) ?: continue
                        val m = r.optString("match").trim()
                        val rep = r.optString("replacement").trim()
                        if (m.isBlank() || rep.isBlank()) continue
                        add(
                            com.example.model.PronunciationRule(
                                id = r.optString("id").ifBlank { "rule_$i" },
                                match = m,
                                replacement = rep,
                                enabled = r.optBoolean("enabled", true)
                            )
                        )
                    }
                }
            }
            com.example.model.ProStudioConfig(
                bgmMood = com.example.model.BgmMood.fromName(o.optString("bgmMood")),
                bgmCustomPath = o.optString("bgmCustomPath", ""),
                bgmCustomName = o.optString("bgmCustomName", ""),
                bgmVolume = o.optDouble("bgmVolume", 0.22).toFloat().coerceIn(0f, 1f),
                bgmAutoDucking = o.optBoolean("bgmAutoDucking", true),
                pronunciationEnabled = o.optBoolean("pronEnabled", true),
                pronunciationRules = rules,
                silenceTrimMode = com.example.model.SilenceTrimMode.fromName(o.optString("silenceTrimMode")),
                introEnabled = o.optBoolean("introEnabled", false),
                introClipPath = o.optString("introClipPath", ""),
                introClipName = o.optString("introClipName", ""),
                outroEnabled = o.optBoolean("outroEnabled", false),
                outroClipPath = o.optString("outroClipPath", ""),
                outroClipName = o.optString("outroClipName", ""),
                autoSfxEnabled = o.optBoolean("autoSfxEnabled", false),
                sfxVolume = o.optDouble("sfxVolume", 0.35).toFloat().coerceIn(0f, 1f)
            )
        }.getOrNull()
    }

    private fun encodeCopyrightSafeConfig(cs: CopyrightSafeConfig): String = JSONObject().apply {
        put("enabled", cs.enabled)
        put("mirror", cs.mirrorFlip)
        put("zoom", cs.zoomFactor.toDouble())
        put("color", cs.colorShift)
        put("speed", cs.speedFactor.toDouble())
    }.toString()

    private fun decodeCopyrightSafeConfig(raw: String?): CopyrightSafeConfig? {
        if (raw.isNullOrBlank()) return null
        return runCatching {
            val cs = JSONObject(raw)
            CopyrightSafeConfig(
                enabled = cs.optBoolean("enabled", false),
                mirrorFlip = cs.optBoolean("mirror", true),
                zoomFactor = cs.optDouble("zoom", 1.05).toFloat().coerceIn(1.00f, 1.12f),
                colorShift = cs.optBoolean("color", true),
                speedFactor = cs.optDouble("speed", 1.03).toFloat().coerceIn(1.00f, 1.08f)
            )
        }.getOrNull()
    }

    private fun encodeWatermarkConfig(wm: WatermarkConfig): String = JSONObject().apply {
        put("text", wm.text.ifBlank { APP_BRAND_NAME })
        put("color", wm.textColorArgb)
        put("x", wm.xFraction.toDouble())
        put("y", wm.yFraction.toDouble())
        put("textGrid", wm.textGridPosition.name)
        put("fontSize", wm.fontSizeSp.toDouble())
        put("opacity", wm.opacity.toDouble())
        put("weight", wm.fontWeight.name)
        put("outline", wm.outlineEnabled)
        put("shadow", wm.shadowEnabled)
        put("logoPath", wm.logoImagePath)
        put("logoEnabled", wm.logoEnabled && wm.logoImagePath.isNotBlank())
        put("logoSize", wm.logoSizeFraction.toDouble())
        put("logoOpacity", wm.logoOpacity.toDouble())
        put("logoGrid", wm.logoGridPosition.name)
    }.toString()

    private fun decodeWatermarkConfig(raw: String?): WatermarkConfig? {
        if (raw.isNullOrBlank()) return null
        return runCatching {
            val w = JSONObject(raw)
            val textGrid = OverlayGridPosition.fromName(w.optString("textGrid"), OverlayGridPosition.TOP_RIGHT)
            val logoGrid = OverlayGridPosition.fromName(w.optString("logoGrid"), OverlayGridPosition.TOP_LEFT)
            val logoPath = w.optString("logoPath", "")
            WatermarkConfig(
                text = w.optString("text", APP_BRAND_NAME).ifBlank { APP_BRAND_NAME },
                textColorArgb = w.optInt("color", 0xFFFFFFFF.toInt()),
                xFraction = w.optDouble("x", textGrid.xFraction.toDouble()).toFloat().coerceIn(0.05f, 0.95f),
                yFraction = w.optDouble("y", textGrid.yFraction.toDouble()).toFloat().coerceIn(0.05f, 0.95f),
                textGridPosition = textGrid,
                fontSizeSp = w.optDouble("fontSize", 15.0).toFloat().coerceIn(8f, 36f),
                opacity = w.optDouble("opacity", 0.85).toFloat().coerceIn(0.10f, 1.0f),
                fontWeight = runCatching { WatermarkFontWeight.valueOf(w.optString("weight")) }
                    .getOrDefault(WatermarkFontWeight.BOLD),
                outlineEnabled = w.optBoolean("outline", true),
                shadowEnabled = w.optBoolean("shadow", true),
                logoImagePath = logoPath,
                logoEnabled = w.optBoolean("logoEnabled", false) && logoPath.isNotBlank(),
                logoSizeFraction = w.optDouble("logoSize", 0.12).toFloat().coerceIn(0.06f, 0.24f),
                logoOpacity = w.optDouble("logoOpacity", 0.92).toFloat().coerceIn(0.20f, 1.0f),
                logoGridPosition = logoGrid
            )
        }.getOrNull()
    }
}
