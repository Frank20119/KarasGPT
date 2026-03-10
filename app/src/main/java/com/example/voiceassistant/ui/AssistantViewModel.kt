package com.example.voiceassistant.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.voiceassistant.data.history.HistoryStore
import com.example.voiceassistant.data.history.HistoryEntry
import com.example.voiceassistant.data.preferences.PreferencesRepository
import com.example.voiceassistant.service.AssistantService
import com.example.voiceassistant.service.ServiceState
import com.example.voiceassistant.service.ServiceStateBus
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class UiState(
    val alwaysListening: Boolean = false,
    val serviceState: ServiceState = ServiceState.Idle,
    val history: List<com.example.voiceassistant.data.history.HistoryEntry> = emptyList(),
    val modelPath: String? = null,
    val copyingModel: Boolean = false,
    val modelMessage: String? = null,
    val language: String = "ru",
    val llmProvider: String = "gemini",
    val geminiApiKey: String = "",
    val geminiModel: String = "gemini-2.5-flash",
    val ttsEngine: String = "piper"
)

class AssistantViewModel(application: Application) : AndroidViewModel(application) {
    private val prefs = PreferencesRepository(application.applicationContext)
    private val history = HistoryStore.get(application.applicationContext)
    private val _copying = MutableStateFlow(false)
    private val _modelMessage = MutableStateFlow<String?>(null)
    val uiState: StateFlow<UiState> =
        combine(
            prefs.alwaysListening,
            ServiceStateBus.state,
            history.history,
            prefs.modelPath,
            _copying,
            _modelMessage,
            prefs.language,
            prefs.llmProvider,
            prefs.geminiApiKey,
            prefs.geminiModel,
            prefs.ttsEngine
        ) { values: Array<Any?> ->
            val always = values[0] as Boolean
            val state = values[1] as ServiceState
            val historyList = values[2] as List<HistoryEntry>
            val modelPath = values[3] as String? // kept for backward compatibility
            val copying = values[4] as Boolean
            val message = values[5] as String?
            val lang = values[6] as String
            val provider = values[7] as String
            val key = values[8] as String?
            val model = values[9] as String
            val tts = values[10] as String
            UiState(
                alwaysListening = always,
                serviceState = state,
                history = historyList,
                modelPath = modelPath,
                copyingModel = copying,
                modelMessage = message,
                language = lang,
                llmProvider = provider,
                geminiApiKey = key.orEmpty(),
                geminiModel = model,
                ttsEngine = tts
            )
        }.stateIn(viewModelScope, SharingStarted.Eagerly, UiState())

    fun setAlwaysListening(enabled: Boolean) {
        viewModelScope.launch {
            prefs.setAlwaysListening(enabled)
            if (enabled) startService() else stopService()
        }
    }

    fun ensureServiceRunning() {
        viewModelScope.launch {
            val enabled = prefs.alwaysListening.firstOrNull() ?: false
            if (enabled) startService()
        }
    }

    fun importModel(uri: Uri) {
        // GGUF отключены
    }

    private fun startService() {
        val context = getApplication<Application>()
        ContextCompat.startForegroundService(
            context,
            Intent(context, AssistantService::class.java).apply { action = AssistantService.ACTION_START }
        )
    }

    private fun stopService() {
        val context = getApplication<Application>()
        context.startService(Intent(context, AssistantService::class.java).apply { action = AssistantService.ACTION_STOP })
    }

    fun setLanguage(code: String) {
        viewModelScope.launch { prefs.setLanguage(code) }
    }

    fun setLlmProvider(provider: String) {
        viewModelScope.launch { prefs.setLlmProvider(provider) }
    }

    fun setGeminiApiKey(key: String) {
        viewModelScope.launch { prefs.setGeminiApiKey(key) }
    }

    fun setGeminiModel(model: String) {
        viewModelScope.launch { prefs.setGeminiModel(model) }
    }

    fun setTtsEngine(engine: String) {
        viewModelScope.launch { prefs.setTtsEngine(engine) }
    }

    private fun copyModel(uri: Uri): String? {
        return null
    }
}
