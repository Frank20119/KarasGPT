package com.example.voiceassistant.llm

object LlamaBridge {
    private val loaded: Boolean = try {
        System.loadLibrary("llama")
        true
    } catch (t: Throwable) {
        false
    }

    fun isNativeAvailable(): Boolean = loaded

    external fun init(): Long
    external fun loadModel(ctxPtr: Long, modelPath: String, contextSize: Int, threads: Int): Boolean
    external fun unloadModel(ctxPtr: Long)
    external fun generate(
        ctxPtr: Long,
        prompt: String,
        maxTokens: Int,
        temperature: Float,
        topP: Float,
        repeatPenalty: Float,
        stop: Array<String>
    ): String

    external fun abort(ctxPtr: Long)
}
