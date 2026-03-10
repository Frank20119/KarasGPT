package com.example.voiceassistant.llm

interface LlmClient {
    suspend fun complete(prompt: String): LlmResponse
}

data class LlmResponse(
    val text: String,
    val commandJson: String? = null
)

object NoopLlmClient : LlmClient {
    override suspend fun complete(prompt: String): LlmResponse = LlmResponse(text = "LLM disabled")
}
