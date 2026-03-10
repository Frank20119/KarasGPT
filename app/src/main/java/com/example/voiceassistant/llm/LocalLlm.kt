package com.example.voiceassistant.llm

interface LocalLlm {
    fun isLoaded(): Boolean
    suspend fun load(modelPath: String): Boolean
    suspend fun generate(prompt: String): String
    fun abort()
    fun unload()
}
