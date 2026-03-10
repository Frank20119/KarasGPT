package com.example.voiceassistant.llm

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

class GeminiLlmClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .build()

    @Volatile
    private var runningCall: Call? = null

    suspend fun generate(prompt: String, apiKey: String, model: String = DEFAULT_MODEL): String =
        withContext(Dispatchers.IO) {
            if (apiKey.isBlank()) return@withContext ""
            val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey"
            val payload = JSONObject().apply {
                put("contents", JSONArray().put(
                    JSONObject().apply {
                        put("role", "user")
                        put("parts", JSONArray().put(JSONObject().put("text", prompt)))
                    }
                ))
                put("generationConfig", JSONObject().apply {
                    put("temperature", 0.7)
                    put("topP", 0.9)
                    put("maxOutputTokens", 512)
                })
            }
            val body = payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
            val request = Request.Builder().url(url).post(body).build()
            val call = client.newCall(request)
            runningCall = call
            call.execute().use { response ->
                runningCall = null
                if (!response.isSuccessful) throw IOException("Gemini error: HTTP ${'$'}{response.code}")
                val content = response.body?.string().orEmpty()
                if (content.isBlank()) return@use ""
                val json = JSONObject(content)
                val candidates = json.optJSONArray("candidates") ?: return@use ""
                val first = candidates.optJSONObject(0)?.optJSONObject("content") ?: return@use ""
                val parts = first.optJSONArray("parts") ?: return@use ""
                buildString {
                    for (i in 0 until parts.length()) {
                        val partObj = parts.optJSONObject(i) ?: continue
                        append(partObj.optString("text"))
                    }
                }
            }
        }

    fun abort() {
        runningCall?.cancel()
    }

    companion object {
        const val DEFAULT_MODEL = "gemini-2.5-flash"
    }
}
