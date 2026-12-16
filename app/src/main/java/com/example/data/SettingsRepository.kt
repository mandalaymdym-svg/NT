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

private val Context.studioDataStore: DataStore<Preferences> by preferencesDataStore(name = "nt_recap_studio_prefs")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val GROQ_KEY_1 = stringPreferencesKey("groq_key_1")
        val GROQ_KEY_2 = stringPreferencesKey("groq_key_2")
        val ASSEMBLY_KEY = stringPreferencesKey("assembly_key")
        val ELEVENLABS_KEY_1 = stringPreferencesKey("elevenlabs_key_1")
        val ELEVENLABS_KEY_2 = stringPreferencesKey("elevenlabs_key_2")
        val GEMINI_API_KEY = stringPreferencesKey("gemini_api_key")
        val EDGE_TTS_ENABLED = booleanPreferencesKey("edge_tts_enabled")
        val ACTIVE_GROQ_INDEX = intPreferencesKey("active_groq_index")
        val ACTIVE_ELEVEN_INDEX = intPreferencesKey("active_eleven_index")
        val STT_ENGINE = stringPreferencesKey("stt_engine")
        val LLM_ENGINE = stringPreferencesKey("llm_engine")
        val VOICE_ENGINE = stringPreferencesKey("voice_engine")
        val TTS_PROVIDER_MODE = stringPreferencesKey("tts_provider_mode")
        val VOICE_GENDER = stringPreferencesKey("voice_gender")
        val ENGLISH_ACCENT = stringPreferencesKey("english_accent")
        val SELECTED_ENGLISH_VOICE_ID = stringPreferencesKey("selected_english_voice_id")
        val SELECTED_MYANMAR_VOICE_ID = stringPreferencesKey("selected_myanmar_voice_id")
        val SPEAKING_SPEED = floatPreferencesKey("speaking_speed")
        val WATERMARK_NAME = stringPreferencesKey("watermark_name")
        val LOGO_URI = stringPreferencesKey("logo_uri")
    }

    val apiSettingsFlow: Flow<ApiSettings> = context.studioDataStore.data.map { prefs ->
        val legacyVoice = prefs[Keys.VOICE_ENGINE]?.let { runCatching { VoiceEngine.valueOf(it) }.getOrNull() }
            ?: VoiceEngine.ELEVENLABS
        val providerMode = prefs[Keys.TTS_PROVIDER_MODE]?.let { runCatching { TtsProviderMode.valueOf(it) }.getOrNull() }
            ?: if (legacyVoice == VoiceEngine.EDGE_TTS_UNIVERSAL) TtsProviderMode.EDGE_TTS_ONLY else TtsProviderMode.AUTO
        ApiSettings(
            groqKey1 = prefs[Keys.GROQ_KEY_1] ?: "",
            groqKey2 = prefs[Keys.GROQ_KEY_2] ?: "",
            assemblyKey = prefs[Keys.ASSEMBLY_KEY] ?: "",
            elevenLabsKey1 = prefs[Keys.ELEVENLABS_KEY_1] ?: "",
            elevenLabsKey2 = prefs[Keys.ELEVENLABS_KEY_2] ?: "",
            geminiApiKey = prefs[Keys.GEMINI_API_KEY] ?: "",
            edgeTtsUniversalEnabled = prefs[Keys.EDGE_TTS_ENABLED] ?: true,
            activeGroqIndex = prefs[Keys.ACTIVE_GROQ_INDEX] ?: 1,
            activeElevenLabsIndex = prefs[Keys.ACTIVE_ELEVEN_INDEX] ?: 1,
            sttEngine = prefs[Keys.STT_ENGINE]?.let { runCatching { SttEngine.valueOf(it) }.getOrNull() }
                ?: SttEngine.GROQ_WHISPER,
            llmEngine = prefs[Keys.LLM_ENGINE]?.let { runCatching { LlmEngine.valueOf(it) }.getOrNull() }
                ?: LlmEngine.GROQ_LLAMA,
            voiceEngine = legacyVoice,
            ttsProviderMode = providerMode,
            voiceGender = prefs[Keys.VOICE_GENDER]?.let { runCatching { VoiceGender.valueOf(it) }.getOrNull() }
                ?: VoiceGender.FEMALE,
            englishAccent = prefs[Keys.ENGLISH_ACCENT]?.let { runCatching { EnglishAccent.valueOf(it) }.getOrNull() }
                ?: EnglishAccent.AMERICAN,
            selectedEnglishVoiceId = prefs[Keys.SELECTED_ENGLISH_VOICE_ID] ?: "en-US-AriaNeural",
            selectedMyanmarVoiceId = prefs[Keys.SELECTED_MYANMAR_VOICE_ID] ?: "my-MM-NilarNeural",
            speakingSpeed = (prefs[Keys.SPEAKING_SPEED] ?: 1.0f).coerceIn(0.75f, 1.35f)
        )
    }

    val savedWatermarkFlow: Flow<String?> = context.studioDataStore.data.map { it[Keys.WATERMARK_NAME] }
    val savedLogoUriFlow: Flow<String?> = context.studioDataStore.data.map { it[Keys.LOGO_URI] }

    suspend fun saveApiSettings(settings: ApiSettings) {
        context.studioDataStore.edit { prefs ->
            prefs[Keys.GROQ_KEY_1] = settings.groqKey1.trim()
            prefs[Keys.GROQ_KEY_2] = settings.groqKey2.trim()
            prefs[Keys.ASSEMBLY_KEY] = settings.assemblyKey.trim()
            prefs[Keys.ELEVENLABS_KEY_1] = settings.elevenLabsKey1.trim()
            prefs[Keys.ELEVENLABS_KEY_2] = settings.elevenLabsKey2.trim()
            prefs[Keys.GEMINI_API_KEY] = settings.geminiApiKey.trim()
            prefs[Keys.EDGE_TTS_ENABLED] = settings.edgeTtsUniversalEnabled
            prefs[Keys.ACTIVE_GROQ_INDEX] = settings.activeGroqIndex
            prefs[Keys.ACTIVE_ELEVEN_INDEX] = settings.activeElevenLabsIndex
            prefs[Keys.STT_ENGINE] = settings.sttEngine.name
            prefs[Keys.LLM_ENGINE] = settings.llmEngine.name
            val syncedLegacyVoice = if (settings.ttsProviderMode == TtsProviderMode.EDGE_TTS_ONLY) {
                VoiceEngine.EDGE_TTS_UNIVERSAL
            } else {
                VoiceEngine.ELEVENLABS
            }
            prefs[Keys.VOICE_ENGINE] = syncedLegacyVoice.name
            prefs[Keys.TTS_PROVIDER_MODE] = settings.ttsProviderMode.name
            prefs[Keys.VOICE_GENDER] = settings.voiceGender.name
            prefs[Keys.ENGLISH_ACCENT] = settings.englishAccent.name
            prefs[Keys.SELECTED_ENGLISH_VOICE_ID] = settings.selectedEnglishVoiceId
            prefs[Keys.SELECTED_MYANMAR_VOICE_ID] = settings.selectedMyanmarVoiceId
            prefs[Keys.SPEAKING_SPEED] = settings.speakingSpeed.coerceIn(0.75f, 1.35f)
        }
    }

    suspend fun saveBrandingDefaults(watermarkName: String, logoUri: String?) {
        context.studioDataStore.edit { prefs ->
            prefs[Keys.WATERMARK_NAME] = watermarkName
            if (logoUri != null) {
                prefs[Keys.LOGO_URI] = logoUri
            }
        }
    }
}
