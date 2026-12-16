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
import com.example.model.LlmEngine
import com.example.model.SttEngine
import com.example.model.SubtitleFontFamily
import com.example.model.VideoAspectRatioOption
import com.example.model.VideoQualityOption
import com.example.model.VoiceEngine
import com.example.model.VoiceGender
import com.example.network.RecapApiClient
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

    // Per-device user credentials ONLY — zero developer or build-time shared API keys are ever read or embedded.
    val apiSettingsFlow: Flow<ApiSettings> = context.studioDataStore.data.map { prefs ->
        val gender = prefs[Keys.VOICE_GENDER]?.let { runCatching { VoiceGender.valueOf(it) }.getOrNull() }
            ?: VoiceGender.FEMALE
        val subFont = prefs[Keys.SUBTITLE_FONT]?.let { runCatching { SubtitleFontFamily.valueOf(it) }.getOrNull() }
            ?: SubtitleFontFamily.ZAWGYI_ONE
        val aspect = prefs[Keys.VIDEO_ASPECT_RATIO]?.let { runCatching { VideoAspectRatioOption.valueOf(it) }.getOrNull() }
            ?: VideoAspectRatioOption.ORIGINAL
        val quality = prefs[Keys.VIDEO_QUALITY]?.let { runCatching { VideoQualityOption.valueOf(it) }.getOrNull() }
            ?: VideoQualityOption.FHD_1080P

        val storedGroq1 = SecureKeyCrypto.decrypt(prefs[Keys.GROQ_KEY_1_ENC], pkg)
        val storedGroq2 = SecureKeyCrypto.decrypt(prefs[Keys.GROQ_KEY_2_ENC], pkg)
        val storedAsm = SecureKeyCrypto.decrypt(prefs[Keys.ASSEMBLY_KEY_ENC], pkg)
        val storedHf = SecureKeyCrypto.decrypt(prefs[Keys.HF_TOKEN_ENC], pkg)

        ApiSettings(
            hasEnvAssemblyKey = false,
            hasEnvGroqKey = false,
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
     * Resolves stateless per-request credentials strictly from this device's encrypted personal user vault.
     * Never injects hardcoded or build-time developer keys into shared APKs.
     */
    fun resolveBackendCredentials(settings: ApiSettings): ResolvedBackendCredentials {
        val assembly = settings.assemblyKey.trim()
        val groqPrimary = settings.activeGroqKey()
        val groqBackup = settings.backupGroqKey()
        val hf = settings.huggingFaceToken.trim()

        return ResolvedBackendCredentials(
            assemblyAiKey = assembly,
            groqPrimaryKey = groqPrimary,
            groqBackupKey = groqBackup,
            huggingFaceToken = hf,
            naraBaseUrlOverride = RecapApiClient.NARA_PRIMARY_SPACE_URL
        )
    }

    suspend fun saveApiSettings(settings: ApiSettings) {
        context.studioDataStore.edit { prefs ->
            writeOrRemoveEncryptedKey(prefs, Keys.GROQ_KEY_1_ENC, settings.groqKey1)
            writeOrRemoveEncryptedKey(prefs, Keys.GROQ_KEY_2_ENC, settings.groqKey2)
            writeOrRemoveEncryptedKey(prefs, Keys.ASSEMBLY_KEY_ENC, settings.assemblyKey)
            writeOrRemoveEncryptedKey(prefs, Keys.HF_TOKEN_ENC, settings.huggingFaceToken)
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
            prefs.remove(Keys.ASSEMBLY_KEY_ENC)
            prefs.remove(Keys.GROQ_KEY_1_ENC)
            prefs.remove(Keys.GROQ_KEY_2_ENC)
            prefs.remove(Keys.HF_TOKEN_ENC)
        }
    }

    private fun prefKeyFor(field: ApiKeyField): Preferences.Key<String> = when (field) {
        ApiKeyField.ASSEMBLY_AI -> Keys.ASSEMBLY_KEY_ENC
        ApiKeyField.GROQ_PRIMARY -> Keys.GROQ_KEY_1_ENC
        ApiKeyField.GROQ_BACKUP -> Keys.GROQ_KEY_2_ENC
        ApiKeyField.HUGGING_FACE -> Keys.HF_TOKEN_ENC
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

    suspend fun saveBrandingDefaults(watermarkName: String, audioMix: Float? = null) {
        context.studioDataStore.edit { prefs ->
            prefs[Keys.WATERMARK_NAME] = watermarkName.ifBlank { APP_BRAND_NAME }
            if (audioMix != null) {
                prefs[Keys.ORIGINAL_AUDIO_MIX] = audioMix.coerceIn(0f, 0.5f)
            }
        }
    }
}
