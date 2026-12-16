package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.BuildConfig
import com.example.model.APP_BRAND_NAME
import com.example.model.ApiSettings
import com.example.model.LlmEngine
import com.example.model.SttEngine
import com.example.model.SubtitleFontFamily
import com.example.model.VideoAspectRatioOption
import com.example.model.VideoQualityOption
import com.example.model.VoiceEngine
import com.example.model.VoiceGender
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.studioDataStore: DataStore<Preferences> by preferencesDataStore(name = "nt_recap_encrypted_prefs")

data class ResolvedBackendCredentials(
    val assemblyAiKey: String,
    val groqPrimaryKey: String,
    val groqBackupKey: String?,
    val huggingFaceToken: String,
    val naraBaseUrlOverride: String
)

class SettingsRepository(private val context: Context) {

    private val pkg = context.packageName

    private object Keys {
        val GROQ_KEY_1_ENC = stringPreferencesKey("groq_key_1_enc")
        val GROQ_KEY_2_ENC = stringPreferencesKey("groq_key_2_enc")
        val ASSEMBLY_KEY_ENC = stringPreferencesKey("assembly_key_enc")
        val HF_TOKEN_ENC = stringPreferencesKey("hf_token_enc")
        val VOICE_GENDER = stringPreferencesKey("voice_gender")
        val SPEAKING_SPEED = floatPreferencesKey("speaking_speed")
        val VOICE_VOLUME = floatPreferencesKey("voice_volume")
        val SUBTITLE_ENABLED = booleanPreferencesKey("subtitle_enabled")
        val SUBTITLE_FONT = stringPreferencesKey("subtitle_font")
        val SUBTITLE_SIZE_SP = floatPreferencesKey("subtitle_size_sp")
        val SUBTITLE_VERTICAL_POS = floatPreferencesKey("subtitle_vertical_pos")
        val VIDEO_ASPECT_RATIO = stringPreferencesKey("video_aspect_ratio")
        val VIDEO_QUALITY = stringPreferencesKey("video_quality")
        val WATERMARK_NAME = stringPreferencesKey("watermark_name")
        val ORIGINAL_AUDIO_MIX = floatPreferencesKey("original_audio_mix")
    }

    // Frontend UI state receives ONLY readiness booleans and user-editable preferences — never env API keys!
    val apiSettingsFlow: Flow<ApiSettings> = context.studioDataStore.data.map { prefs ->
        val gender = prefs[Keys.VOICE_GENDER]?.let { runCatching { VoiceGender.valueOf(it) }.getOrNull() }
            ?: VoiceGender.FEMALE
        val subFont = prefs[Keys.SUBTITLE_FONT]?.let { runCatching { SubtitleFontFamily.valueOf(it) }.getOrNull() }
            ?: SubtitleFontFamily.ZAWGYI_ONE
        val aspect = prefs[Keys.VIDEO_ASPECT_RATIO]?.let { runCatching { VideoAspectRatioOption.valueOf(it) }.getOrNull() }
            ?: VideoAspectRatioOption.ORIGINAL
        val quality = prefs[Keys.VIDEO_QUALITY]?.let { runCatching { VideoQualityOption.valueOf(it) }.getOrNull() }
            ?: VideoQualityOption.FHD_1080P

        val envGroq = readBuildConfigValue("GROQ_API_KEY")
        val envAssembly = readBuildConfigValue("ASSEMBLYAI_API_KEY")

        val storedGroq1 = SecureKeyCrypto.decrypt(prefs[Keys.GROQ_KEY_1_ENC], pkg)
        val storedGroq2 = SecureKeyCrypto.decrypt(prefs[Keys.GROQ_KEY_2_ENC], pkg)
        val storedAsm = SecureKeyCrypto.decrypt(prefs[Keys.ASSEMBLY_KEY_ENC], pkg)
        val storedHf = SecureKeyCrypto.decrypt(prefs[Keys.HF_TOKEN_ENC], pkg)

        ApiSettings(
            hasEnvAssemblyKey = envAssembly.isNotBlank(),
            hasEnvGroqKey = envGroq.isNotBlank(),
            groqKey1 = storedGroq1,
            groqKey2 = storedGroq2,
            assemblyKey = storedAsm,
            huggingFaceToken = storedHf,
            sttEngine = SttEngine.ASSEMBLY_AI,
            llmEngine = LlmEngine.GROQ_LLAMA,
            voiceEngine = VoiceEngine.NARA_MINI_V1,
            voiceGender = gender,
            speakingSpeed = (prefs[Keys.SPEAKING_SPEED] ?: 1.0f).coerceIn(0.75f, 1.35f),
            voiceVolume = (prefs[Keys.VOICE_VOLUME] ?: 1.0f).coerceIn(0f, 1f),
            subtitleEnabled = prefs[Keys.SUBTITLE_ENABLED] ?: true,
            subtitleFont = subFont,
            subtitleSizeSp = (prefs[Keys.SUBTITLE_SIZE_SP] ?: 22f).coerceIn(14f, 36f),
            subtitleVerticalPosition = (prefs[Keys.SUBTITLE_VERTICAL_POS] ?: 0.80f).coerceIn(0.08f, 0.92f),
            videoAspectRatio = aspect,
            videoQuality = quality
        )
    }

    val savedWatermarkFlow: Flow<String?> = context.studioDataStore.data.map { it[Keys.WATERMARK_NAME] }
    val savedAudioMixFlow: Flow<Float?> = context.studioDataStore.data.map { it[Keys.ORIGINAL_AUDIO_MIX] }

    /**
     * Resolves backend credentials strictly on the processing layer from environment Secrets (BuildConfig)
     * first, falling back to AndroidKeyStore-encrypted user entries if env secrets are unset.
     * Env secrets are never pushed into frontend UI state.
     */
    fun resolveBackendCredentials(settings: ApiSettings): ResolvedBackendCredentials {
        val envAssembly = readBuildConfigValue("ASSEMBLYAI_API_KEY")
        val envGroq = readBuildConfigValue("GROQ_API_KEY")
        val envHf = readBuildConfigValue("HUGGINGFACE_TOKEN")
        val envNaraUrl = readBuildConfigValue("NARA_TTS_BASE_URL")

        val assembly = envAssembly.ifBlank { settings.assemblyKey.trim() }
        val groqPrimary = envGroq.ifBlank { settings.activeGroqKey() }
        val groqBackup = settings.backupGroqKey()
            ?: settings.groqKey1.trim().takeIf { it.isNotBlank() && it != groqPrimary }
            ?: settings.groqKey2.trim().takeIf { it.isNotBlank() && it != groqPrimary }
        val hf = envHf.ifBlank { settings.huggingFaceToken.trim() }

        return ResolvedBackendCredentials(
            assemblyAiKey = assembly,
            groqPrimaryKey = groqPrimary,
            groqBackupKey = groqBackup,
            huggingFaceToken = hf,
            naraBaseUrlOverride = envNaraUrl
        )
    }

    suspend fun saveApiSettings(settings: ApiSettings) {
        context.studioDataStore.edit { prefs ->
            prefs[Keys.GROQ_KEY_1_ENC] = SecureKeyCrypto.encrypt(settings.groqKey1, pkg)
            prefs[Keys.GROQ_KEY_2_ENC] = SecureKeyCrypto.encrypt(settings.groqKey2, pkg)
            prefs[Keys.ASSEMBLY_KEY_ENC] = SecureKeyCrypto.encrypt(settings.assemblyKey, pkg)
            prefs[Keys.HF_TOKEN_ENC] = SecureKeyCrypto.encrypt(settings.huggingFaceToken, pkg)
            prefs[Keys.VOICE_GENDER] = settings.voiceGender.name
            prefs[Keys.SPEAKING_SPEED] = settings.speakingSpeed.coerceIn(0.75f, 1.35f)
            prefs[Keys.VOICE_VOLUME] = settings.voiceVolume.coerceIn(0f, 1f)
            prefs[Keys.SUBTITLE_ENABLED] = settings.subtitleEnabled
            prefs[Keys.SUBTITLE_FONT] = settings.subtitleFont.name
            prefs[Keys.SUBTITLE_SIZE_SP] = settings.subtitleSizeSp.coerceIn(14f, 36f)
            prefs[Keys.SUBTITLE_VERTICAL_POS] = settings.subtitleVerticalPosition.coerceIn(0.08f, 0.92f)
            prefs[Keys.VIDEO_ASPECT_RATIO] = settings.videoAspectRatio.name
            prefs[Keys.VIDEO_QUALITY] = settings.videoQuality.name
        }
    }

    suspend fun saveBrandingDefaults(watermarkName: String, audioMix: Float? = null) {
        context.studioDataStore.edit { prefs ->
            prefs[Keys.WATERMARK_NAME] = watermarkName.ifBlank { APP_BRAND_NAME }
            if (audioMix != null) {
                prefs[Keys.ORIGINAL_AUDIO_MIX] = audioMix.coerceIn(0f, 0.5f)
            }
        }
    }

    private fun readBuildConfigValue(fieldName: String): String {
        return runCatching {
            val field = BuildConfig::class.java.getField(fieldName)
            val v = field.get(null) as? String
            v?.takeIf { it.isNotBlank() && !it.startsWith("MY_") }.orEmpty()
        }.getOrDefault("")
    }
}
