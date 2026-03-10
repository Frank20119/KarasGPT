package com.example.voiceassistant.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.IBinder
import android.os.PowerManager
import android.os.Looper
import android.util.Log
import androidx.core.content.getSystemService
import com.example.voiceassistant.actions.ActionExecutor
import com.example.voiceassistant.data.history.DialogueTurn
import com.example.voiceassistant.data.history.HistoryStore
import com.example.voiceassistant.data.preferences.PreferencesRepository
import com.example.voiceassistant.llm.GeminiLlmClient
import com.example.voiceassistant.llm.LlamaLocalLlm
import com.example.voiceassistant.llm.PromptBuilder
import com.example.voiceassistant.llm.RuleBasedNlu
import com.example.voiceassistant.llm.parseLlmJson
import com.example.voiceassistant.stt.AndroidSpeechRecognizerEngine
import com.example.voiceassistant.tts.TtsEngine
import com.example.voiceassistant.tts.PiperTtsEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

class AssistantService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val prefs by lazy { PreferencesRepository(applicationContext) }
    private val history by lazy { HistoryStore.get(applicationContext) }
    private val notificationHelper by lazy { NotificationHelper(this) }
    private val sttEngine by lazy { AndroidSpeechRecognizerEngine(this) }
    private val systemTts by lazy { TtsEngine(this) }
    private val piperTts by lazy { PiperTtsEngine(this) }
    private val nlu = RuleBasedNlu()
    private val actionExecutor by lazy { ActionExecutor(this) }
    private val localLlm by lazy { LlamaLocalLlm() }
    private val geminiLlm by lazy { GeminiLlmClient() }

    private var wakeLock: PowerManager.WakeLock? = null
    private var pendingAction: (() -> Unit)? = null
    private var currentModelPath: String? = null
    private var currentLanguage: String = "ru"
    private var lastUtteranceLang: String = "ru"
    private var currentLlmProvider: String = "local"
    private var geminiApiKey: String? = null
    private var geminiModel: String = GeminiLlmClient.DEFAULT_MODEL
    private var currentTtsEngine: String = "piper"
    private var watchersStarted = false
    private val handler = Handler(Looper.getMainLooper())

    private val _state = MutableStateFlow<ServiceState>(ServiceState.Idle)
    val state = _state.asStateFlow()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startPreferenceWatchers()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startPreferenceWatchers()
        when (intent?.action) {
            ACTION_START -> startAssistant()
            ACTION_STOP -> stopAssistant()
            ACTION_CONFIRM -> executePending()
            ACTION_CANCEL -> cancelPending()
            ACTION_ABORT -> abortGeneration()
        }
        return START_STICKY
    }

    private fun startPreferenceWatchers() {
        if (watchersStarted) return
        watchersStarted = true
        scope.launch {
            prefs.alwaysListening.collect { enabled ->
                if (enabled) startAssistant() else stopAssistant()
            }
        }
        scope.launch {
            prefs.modelPath.collect { path -> currentModelPath = path }
        }
        scope.launch {
            prefs.language.collect { lang -> currentLanguage = lang }
        }
        scope.launch {
            prefs.llmProvider.collect { provider -> currentLlmProvider = provider }
        }
        scope.launch {
            prefs.geminiApiKey.collect { key -> geminiApiKey = key }
        }
        scope.launch {
            prefs.geminiModel.collect { model -> geminiModel = model }
        }
        scope.launch {
            prefs.ttsEngine.collect { _ -> currentTtsEngine = "piper" }
        }
    }

    private fun startAssistant() {
        if (_state.value != ServiceState.Idle) return
        acquireWakeLock()
        startForeground(NotificationHelper.NOTIFICATION_ID, notificationHelper.statusNotification(ServiceState.AlwaysListening))
        startWakeListening()
    }

    private fun stopAssistant() {
        if (_state.value == ServiceState.Idle) return
        sttEngine.stop()
        localLlm.abort()
        localLlm.unload()
        geminiLlm.abort()
        systemTts.shutdown()
        piperTts.shutdown()
        releaseWakeLock()
        setState(ServiceState.Idle)
        try {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } catch (e: Exception) {
            Log.w(TAG, "stopForeground warning: ${e.message}")
        }
        stopSelf()
    }

    private fun startWakeListening() {
        setState(ServiceState.AlwaysListening)
        updateNotification()
        sttEngine.stop()
        try {
            sttEngine.start(
                languagePref = currentLanguage,
                onResult = { text, lang ->
                    val stripped = stripWakeWord(text)
                    when {
                        stripped != null -> scope.launch { handleCommand(stripped, lang) }
                        containsWakeWord(text) -> startCommandListening(lang)
                        else -> startWakeListening()
                    }
                },
                onError = { _ -> startWakeListening() }
            )
        } catch (e: Exception) {
            Log.e(TAG, "Wake listening start failed", e)
            showToast("Ошибка прослушки: ${e.message}")
            stopAssistant()
        }
    }

    private fun startCommandListening(lang: String) {
        setState(ServiceState.Recognizing)
        updateNotification()
        sttEngine.stop()
        try {
            sttEngine.start(
                languagePref = lang,
                onResult = { text, detectedLang ->
                    scope.launch { handleCommand(text, detectedLang) }
                },
                onError = { _ -> resumeListening() }
            )
        } catch (e: Exception) {
            Log.e(TAG, "Command listening failed", e)
            showToast("Ошибка распознавания речи: ${e.message}")
            resumeListening()
        }
    }

    private suspend fun handleCommand(text: String, lang: String) {
        val command = text.trim()
        if (command.isEmpty()) {
            resumeListening()
            return
        }
        lastUtteranceLang = lang
        val commandIntent = isCommandIntent(command)
        val historyTurns: List<DialogueTurn> = history.lastDialogues()
        val prompt = PromptBuilder.build(command, historyTurns, commandIntent)

        if (currentLlmProvider == "gemini") {
            val key = geminiApiKey
            if (key.isNullOrBlank()) {
                speak("Добавь API-ключ Gemini в настройках.", lang)
                return
            }
            setState(ServiceState.Generating)
            updateNotification()
            val primary = try {
                geminiLlm.generate(prompt, key, geminiModel)
            } catch (e: Exception) {
                Log.e(TAG, "Gemini generate failed", e)
                handleRuleBased(command, lang, preface = "Ошибка Gemini: ${e.message}")
                return
            }
            handleLlmResponse(command, primary, lang) { retryPrompt ->
                geminiLlm.generate(retryPrompt, key, geminiModel)
            }
            return
        }

        val modelPath = currentModelPath
        if (modelPath.isNullOrBlank()) {
            handleRuleBased(command, lang, preface = "Модель не выбрана, использую упрощённые команды.")
            return
        }

        try {
            if (!localLlm.isLoaded()) {
                setState(ServiceState.Generating)
                updateNotification()
                val loaded = localLlm.load(modelPath)
                if (!loaded) {
                    handleRuleBased(command, lang, preface = "Не удалось загрузить модель, использую базовые команды.")
                    return
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "LLM load failed", e)
            handleRuleBased(command, lang, preface = "Ошибка загрузки модели: ${e.message}")
            return
        }

        setState(ServiceState.Generating)
        updateNotification()
        val primary = try {
            localLlm.generate(prompt)
        } catch (e: Exception) {
            Log.e(TAG, "LLM generate failed", e)
            handleRuleBased(command, lang, preface = "Ошибка генерации: ${e.message}")
            return
        }
        handleLlmResponse(command, primary, lang) { retryPrompt -> localLlm.generate(retryPrompt) }
    }

    private suspend fun handleRuleBased(command: String, lang: String, preface: String? = null) {
        val parsed = nlu.parse(command)
        when (val result = actionExecutor.execute(parsed)) {
            is ActionExecutor.Result.Immediate -> {
                val replyText = listOfNotNull(preface, result.reply).joinToString(" ")
                history.add(command, replyText)
                speak(replyText, lang)
            }
            is ActionExecutor.Result.RequiresConfirmation -> {
                pendingAction = {
                    val success = result.action()
                    val baseReply = if (success) result.successReply else result.failureReply
                    val reply = listOfNotNull(preface, baseReply).joinToString(" ")
                    runBlocking { history.add(command, reply) }
                    speak(reply, lang)
                }
                val description = listOfNotNull(preface, result.description).joinToString(" ")
                showConfirmation(description)
            }
        }
    }

    private fun showConfirmation(description: String) {
        notificationHelper.ensureChannel()
        val notification = notificationHelper.confirmationNotification(description)
        startForeground(NotificationHelper.NOTIFICATION_ID, notification)
    }

    private fun executePending() {
        val action = pendingAction ?: run {
            resumeListening()
            return
        }
        pendingAction = null
        action.invoke()
    }

    private fun cancelPending() {
        pendingAction = null
        resumeListening()
    }

    private fun speak(text: String, lang: String) {
        setState(ServiceState.Speaking)
        updateNotification()
        val locale = if (lang.startsWith("en")) java.util.Locale.US else java.util.Locale("ru", "RU")
        scope.launch {
            piperTts.speak(text) { resumeListening() }
        }
    }

    private fun resumeListening() {
        sttEngine.stop()
        localLlm.abort()
        geminiLlm.abort()
        val enabled = runBlocking { prefs.alwaysListening.firstOrNull() ?: false }
        if (!enabled) {
            stopAssistant()
            return
        }
        startWakeListening()
    }

    private fun setState(newState: ServiceState) {
        _state.value = newState
        ServiceStateBus.update(newState)
    }

    private fun updateNotification() {
        notificationHelper.ensureChannel()
        val notification = notificationHelper.statusNotification(_state.value)
        try {
            startForeground(NotificationHelper.NOTIFICATION_ID, notification)
        } catch (e: Exception) {
            Log.e(TAG, "startForeground failed", e)
        }
    }

    private fun acquireWakeLock() {
        val pm = getSystemService<PowerManager>() ?: return
        if (wakeLock == null || wakeLock?.isHeld == false) {
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "assistant:wakelock")
            wakeLock?.acquire()
        }
    }

    private fun releaseWakeLock() {
        wakeLock?.takeIf { it.isHeld }?.release()
        wakeLock = null
    }

    private fun showToast(message: String) {
        handler.post { android.widget.Toast.makeText(applicationContext, message, android.widget.Toast.LENGTH_SHORT).show() }
    }

    private fun isCommandIntent(text: String): Boolean {
        val lowered = text.lowercase()
        val starters = listOf("открой", "включи", "выключи", "напиши", "нажми", "перейди", "найди", "сделай")
        return starters.any { lowered.startsWith(it) }
    }

    private fun stripWakeWord(text: String): String? {
        val lowered = text.lowercase()
        val wakeWords = listOf("эй джон", "ей джон", "hey john")
        val matched = wakeWords.firstOrNull { lowered.contains(it) } ?: return null
        val idx = lowered.indexOf(matched)
        val remainder = text.drop(idx + matched.length).trim()
        return if (remainder.isBlank()) {
            null // ждём ещё одну фразу после ключевого слова
        } else remainder
    }

    private fun containsWakeWord(text: String): Boolean {
        val lowered = text.lowercase()
        return listOf("эй джон", "ей джон", "hey john").any { lowered.contains(it) }
    }

    private suspend fun handleLlmCommand(original: String, payload: com.example.voiceassistant.llm.LlmCommandPayload, lang: String) {
        val result = actionExecutor.executeLlm(payload)
        when (result) {
            is ActionExecutor.Result.Immediate -> {
                history.add(original, result.reply)
                speak(result.reply.ifBlank { "Готово" }, lang)
            }
            is ActionExecutor.Result.RequiresConfirmation -> {
                pendingAction = {
                    val success = result.action()
                    val reply = if (success) result.successReply else result.failureReply
                    runBlocking { history.add(original, reply) }
                    speak(reply, lang)
                    resumeListening()
                }
                showConfirmation(result.description)
            }
        }
    }

    private suspend fun handleLlmResponse(
        original: String,
        primary: String,
        lang: String,
        retryGenerator: suspend (String) -> String?
    ) {
        if (primary.isBlank()) {
            speak("Модель не ответила.", lang)
            return
        }
        val response = if (primary.trimStart().startsWith("{")) {
            parseOrRetryJson(primary, retryGenerator)
        } else {
            LlmTextResult(primary, null)
        }

        when (response) {
            is LlmTextResult -> {
                history.add(original, response.text)
                speak(response.text, lang)
            }
            is LlmCommandResult -> handleLlmCommand(original, response.command, lang)
        }
    }

    private suspend fun parseOrRetryJson(raw: String, retryGenerator: suspend (String) -> String?): LlmResponse {
        val parsed = parseLlmJson(raw)
        if (parsed != null) return LlmCommandResult(parsed)
        val retry = retryGenerator("Верни только валидный JSON по схеме без текста")
        val second = retry?.let { parseLlmJson(it) }
        return second?.let { LlmCommandResult(it) } ?: LlmTextResult(raw, retry)
    }

    private fun abortGeneration() {
        localLlm.abort()
        geminiLlm.abort()
        if (_state.value == ServiceState.Generating) {
            resumeListening()
        }
    }

    companion object {
        const val ACTION_START = "com.example.voiceassistant.action.START"
        const val ACTION_STOP = "com.example.voiceassistant.action.STOP"
        const val ACTION_CONFIRM = "com.example.voiceassistant.action.CONFIRM"
        const val ACTION_CANCEL = "com.example.voiceassistant.action.CANCEL"
        const val ACTION_ABORT = "com.example.voiceassistant.action.ABORT"
        private const val TAG = "AssistantService"
    }
}

private sealed interface LlmResponse
private data class LlmTextResult(val text: String, val retry: String?) : LlmResponse
private data class LlmCommandResult(val command: com.example.voiceassistant.llm.LlmCommandPayload) : LlmResponse
