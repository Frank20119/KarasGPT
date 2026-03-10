package com.example.voiceassistant.llm

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max

class LlamaLocalLlm(
    private val contextSize: Int = 2048,
    private val maxTokens: Int = 256,
    private val temperature: Float = 0.7f,
    private val topP: Float = 0.9f,
    private val repeatPenalty: Float = 1.1f
) : LocalLlm {

    private var ctxPtr: Long = 0L
    private var loaded = false
    private val threads: Int = max(1, Runtime.getRuntime().availableProcessors() / 2)

    override fun isLoaded(): Boolean = loaded

    override suspend fun load(modelPath: String): Boolean = withContext(Dispatchers.Default) {
        if (!LlamaBridge.isNativeAvailable()) return@withContext false
        if (ctxPtr == 0L) {
            ctxPtr = LlamaBridge.init()
        }
        loaded = LlamaBridge.loadModel(ctxPtr, modelPath, contextSize, threads)
        loaded
    }

    override suspend fun generate(prompt: String): String = withContext(Dispatchers.Default) {
        if (!loaded) return@withContext ""
        if (!LlamaBridge.isNativeAvailable()) return@withContext ""
        LlamaBridge.generate(
            ctxPtr = ctxPtr,
            prompt = prompt,
            maxTokens = maxTokens,
            temperature = temperature,
            topP = topP,
            repeatPenalty = repeatPenalty,
            stop = STOP_SEQUENCES
        )
    }

    override fun abort() {
        if (ctxPtr != 0L && LlamaBridge.isNativeAvailable()) {
            LlamaBridge.abort(ctxPtr)
        }
    }

    override fun unload() {
        if (ctxPtr != 0L && LlamaBridge.isNativeAvailable()) {
            LlamaBridge.unloadModel(ctxPtr)
        }
        loaded = false
        ctxPtr = 0L
    }

    companion object {
        val STOP_SEQUENCES = arrayOf(
            "\n\nПользователь:",
            "\n\nUser:",
            "\n\nAssistant:",
            "\n\nАссистент:"
        )
    }
}
