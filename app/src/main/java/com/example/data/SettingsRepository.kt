package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.ApiSettings
import com.example.model.LlmEngine
import com.example.model.SttEngine
import com.example.model.VoiceEngine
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
        val WATERMARK_NAME = stringPreferencesKey("watermark_name")
        val LOGO_URI = stringPreferencesKey("logo_uri")
    }

    val apiSettingsFlow: Flow<ApiSettings> = context.studioDataStore.data.map { prefs ->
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
            voiceEngine = prefs[Keys.VOICE_ENGINE]?.let { runCatching { VoiceEngine.valueOf(it) }.getOrNull() }
                ?: VoiceEngine.ELEVENLABS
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
            prefs[Keys.VOICE_ENGINE] = settings.voiceEngine.name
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
