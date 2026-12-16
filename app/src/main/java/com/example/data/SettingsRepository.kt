package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.ApiSettings
import com.example.model.EnglishAccent
import com.example.model.LlmEngine
import com.example.model.SttEngine
import com.example.model.TtsProviderMode
import com.example.model.VoiceEngine
import com.example.model.VoiceGender
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.studioDataStore: DataStore<Preferences> by preferencesDataStore(name = "naunttoe_encrypted_prefs")

class SettingsRepository(private val context: Context) {

    private val pkg = context.packageName

    private object Keys {
        val GROQ_KEY_1_ENC = stringPreferencesKey("groq_key_1_enc")
        val GROQ_KEY_2_ENC = stringPreferencesKey("groq_key_2_enc")
        val ASSEMBLY_KEY_ENC = stringPreferencesKey("assembly_key_enc")
        val ELEVENLABS_KEY_1_ENC = stringPreferencesKey("elevenlabs_key_1_enc")
        val ELEVENLABS_KEY_2_ENC = stringPreferencesKey("elevenlabs_key_2_enc")
        val EDGE_TTS_ENABLED = booleanPreferencesKey("edge_tts_enabled")
        val ACTIVE_GROQ_INDEX = intPreferencesKey("active_groq_index")
        val ACTIVE_ELEVEN_INDEX = intPreferencesKey("active_eleven_index")
        val TTS_PROVIDER_MODE = stringPreferencesKey("tts_provider_mode")
        val SELECTED_ELEVENLABS_VOICE_ID = stringPreferencesKey("selected_elevenlabs_voice_id")
        val SELECTED_MYANMAR_VOICE_ID = stringPreferencesKey("selected_myanmar_voice_id")
        val SPEAKING_SPEED = floatPreferencesKey("speaking_speed")
        val WATERMARK_NAME = stringPreferencesKey("watermark_name")
        val LOGO_URI = stringPreferencesKey("logo_uri")
        val ORIGINAL_AUDIO_MIX = floatPreferencesKey("original_audio_mix")
    }

    val apiSettingsFlow: Flow<ApiSettings> = context.studioDataStore.data.map { prefs ->
        val providerMode = prefs[Keys.TTS_PROVIDER_MODE]?.let { runCatching { TtsProviderMode.valueOf(it) }.getOrNull() }
            ?: TtsProviderMode.AUTO
        ApiSettings(
            groqKey1 = SecureKeyCrypto.decrypt(prefs[Keys.GROQ_KEY_1_ENC], pkg),
            groqKey2 = SecureKeyCrypto.decrypt(prefs[Keys.GROQ_KEY_2_ENC], pkg),
            assemblyKey = SecureKeyCrypto.decrypt(prefs[Keys.ASSEMBLY_KEY_ENC], pkg),
            elevenLabsKey1 = SecureKeyCrypto.decrypt(prefs[Keys.ELEVENLABS_KEY_1_ENC], pkg),
            elevenLabsKey2 = SecureKeyCrypto.decrypt(prefs[Keys.ELEVENLABS_KEY_2_ENC], pkg),
            edgeTtsUniversalEnabled = prefs[Keys.EDGE_TTS_ENABLED] ?: true,
            activeGroqIndex = prefs[Keys.ACTIVE_GROQ_INDEX] ?: 1,
            activeElevenLabsIndex = prefs[Keys.ACTIVE_ELEVEN_INDEX] ?: 1,
            sttEngine = SttEngine.ASSEMBLY_AI,
            llmEngine = LlmEngine.GROQ_LLAMA,
            voiceEngine = if (providerMode == TtsProviderMode.EDGE_TTS_ONLY) VoiceEngine.EDGE_TTS_UNIVERSAL else VoiceEngine.ELEVENLABS,
            ttsProviderMode = providerMode,
            voiceGender = VoiceGender.FEMALE,
            englishAccent = EnglishAccent.AMERICAN,
            selectedEnglishVoiceId = "en-US-AriaNeural",
            selectedMyanmarVoiceId = prefs[Keys.SELECTED_MYANMAR_VOICE_ID] ?: "my-MM-NilarNeural",
            selectedElevenLabsVoiceId = prefs[Keys.SELECTED_ELEVENLABS_VOICE_ID] ?: "EXAVITQu4vr4xnSDxMaL",
            speakingSpeed = (prefs[Keys.SPEAKING_SPEED] ?: 1.0f).coerceIn(0.80f, 1.25f)
        )
    }

    val savedWatermarkFlow: Flow<String?> = context.studioDataStore.data.map { it[Keys.WATERMARK_NAME] }
    val savedLogoUriFlow: Flow<String?> = context.studioDataStore.data.map { it[Keys.LOGO_URI] }
    val savedAudioMixFlow: Flow<Float?> = context.studioDataStore.data.map { it[Keys.ORIGINAL_AUDIO_MIX] }

    suspend fun saveApiSettings(settings: ApiSettings) {
        context.studioDataStore.edit { prefs ->
            prefs[Keys.GROQ_KEY_1_ENC] = SecureKeyCrypto.encrypt(settings.groqKey1, pkg)
            prefs[Keys.GROQ_KEY_2_ENC] = SecureKeyCrypto.encrypt(settings.groqKey2, pkg)
            prefs[Keys.ASSEMBLY_KEY_ENC] = SecureKeyCrypto.encrypt(settings.assemblyKey, pkg)
            prefs[Keys.ELEVENLABS_KEY_1_ENC] = SecureKeyCrypto.encrypt(settings.elevenLabsKey1, pkg)
            prefs[Keys.ELEVENLABS_KEY_2_ENC] = SecureKeyCrypto.encrypt(settings.elevenLabsKey2, pkg)
            prefs[Keys.EDGE_TTS_ENABLED] = settings.edgeTtsUniversalEnabled
            prefs[Keys.ACTIVE_GROQ_INDEX] = settings.activeGroqIndex.coerceIn(1, 2)
            prefs[Keys.ACTIVE_ELEVEN_INDEX] = settings.activeElevenLabsIndex.coerceIn(1, 2)
            prefs[Keys.TTS_PROVIDER_MODE] = settings.ttsProviderMode.name
            prefs[Keys.SELECTED_ELEVENLABS_VOICE_ID] = settings.selectedElevenLabsVoiceId
            prefs[Keys.SELECTED_MYANMAR_VOICE_ID] = settings.selectedMyanmarVoiceId
            prefs[Keys.SPEAKING_SPEED] = settings.speakingSpeed.coerceIn(0.80f, 1.25f)
        }
    }

    suspend fun saveBrandingDefaults(watermarkName: String, logoUri: String?, audioMix: Float? = null) {
        context.studioDataStore.edit { prefs ->
            prefs[Keys.WATERMARK_NAME] = watermarkName
            if (logoUri != null) {
                prefs[Keys.LOGO_URI] = logoUri
            }
            if (audioMix != null) {
                prefs[Keys.ORIGINAL_AUDIO_MIX] = audioMix.coerceIn(0f, 0.5f)
            }
        }
    }
}
