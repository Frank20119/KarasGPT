package com.example.voiceassistant.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

val Context.settingsDataStore by preferencesDataStore(name = "settings")

class PreferencesRepository(private val appContext: Context) {

    private val dataStore = appContext.settingsDataStore

    val alwaysListening: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[ALWAYS_LISTENING] ?: false
    }

    val modelPath: Flow<String?> = dataStore.data.map { prefs ->
        prefs[MODEL_PATH]
    }

    val language: Flow<String> = dataStore.data.map { prefs ->
        prefs[LANGUAGE] ?: "ru"
    }

    val llmProvider: Flow<String> = dataStore.data.map { prefs ->
        prefs[LLM_PROVIDER] ?: "gemini"
    }

    val geminiApiKey: Flow<String?> = dataStore.data.map { prefs ->
        prefs[GEMINI_API_KEY]
    }

    val geminiModel: Flow<String> = dataStore.data.map { prefs ->
        prefs[GEMINI_MODEL] ?: "gemini-2.5-flash"
    }

    val ttsEngine: Flow<String> = dataStore.data.map { prefs ->
        prefs[TTS_ENGINE] ?: "piper"
    }

    suspend fun setAlwaysListening(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[ALWAYS_LISTENING] = enabled }
    }

    suspend fun setModelPath(path: String?) {
        dataStore.edit { prefs ->
            if (path == null) prefs.remove(MODEL_PATH) else prefs[MODEL_PATH] = path
        }
    }

    suspend fun setLanguage(code: String) {
        dataStore.edit { prefs -> prefs[LANGUAGE] = code }
    }

    suspend fun setLlmProvider(provider: String) {
        dataStore.edit { prefs -> prefs[LLM_PROVIDER] = provider }
    }

    suspend fun setGeminiApiKey(key: String) {
        dataStore.edit { prefs ->
            if (key.isBlank()) prefs.remove(GEMINI_API_KEY) else prefs[GEMINI_API_KEY] = key
        }
    }

    suspend fun setGeminiModel(model: String) {
        dataStore.edit { prefs -> prefs[GEMINI_MODEL] = model }
    }

    suspend fun setTtsEngine(engine: String) {
        // оставлено для совместимости, но движок всегда Piper
        dataStore.edit { prefs -> prefs[TTS_ENGINE] = "piper" }
    }

    companion object {
        private val ALWAYS_LISTENING = booleanPreferencesKey("always_listening")
        private val MODEL_PATH = stringPreferencesKey("model_path")
        private val LANGUAGE = stringPreferencesKey("language")
        private val LLM_PROVIDER = stringPreferencesKey("llm_provider")
        private val GEMINI_API_KEY = stringPreferencesKey("gemini_api_key")
        private val GEMINI_MODEL = stringPreferencesKey("gemini_model")
        private val TTS_ENGINE = stringPreferencesKey("tts_engine")
    }
}
