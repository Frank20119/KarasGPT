package com.example.voiceassistant.llm

import org.json.JSONArray
import org.json.JSONObject

data class LlmCommandPayload(
    val mode: String?,
    val say: String?,
    val needConfirmation: Boolean,
    val actions: List<LlmActionPayload>
)

sealed class LlmActionPayload {
    data class OpenApp(val packageName: String?, val label: String?) : LlmActionPayload()
    data class OpenSettings(val screen: String?, val label: String?) : LlmActionPayload()
    data class AccessibilityClickText(val text: String?, val label: String?) : LlmActionPayload()
    data class AccessibilityInputText(val text: String?, val label: String?) : LlmActionPayload()
    data class SendSms(val number: String?, val text: String?) : LlmActionPayload()
    data class StartCall(val number: String?, val label: String?) : LlmActionPayload()
}

fun parseLlmJson(raw: String): LlmCommandPayload? = runCatching {
    val obj = JSONObject(raw)
    val mode = obj.optString("mode").takeIf { it.isNotBlank() }
    val say = obj.optString("say").takeIf { it.isNotBlank() }
    val needConfirmation = obj.optBoolean("need_confirmation", false)
    val actionsJson = obj.optJSONArray("actions") ?: JSONArray()
    val actions = mutableListOf<LlmActionPayload>()
    for (i in 0 until actionsJson.length()) {
        val actionObj = actionsJson.optJSONObject(i) ?: continue
        when (actionObj.optString("type")) {
            "open_app" -> actions += LlmActionPayload.OpenApp(
                packageName = actionObj.optString("package").takeIf { it.isNotBlank() },
                label = actionObj.optString("label").takeIf { it.isNotBlank() }
            )
            "open_settings" -> actions += LlmActionPayload.OpenSettings(
                screen = actionObj.optString("screen").takeIf { it.isNotBlank() },
                label = actionObj.optString("label").takeIf { it.isNotBlank() }
            )
            "accessibility_click_text" -> actions += LlmActionPayload.AccessibilityClickText(
                text = actionObj.optString("text").takeIf { it.isNotBlank() },
                label = actionObj.optString("label").takeIf { it.isNotBlank() }
            )
            "accessibility_input_text" -> actions += LlmActionPayload.AccessibilityInputText(
                text = actionObj.optString("text").takeIf { it.isNotBlank() },
                label = actionObj.optString("label").takeIf { it.isNotBlank() }
            )
            "send_sms" -> actions += LlmActionPayload.SendSms(
                number = actionObj.optString("number").takeIf { it.isNotBlank() },
                text = actionObj.optString("text").takeIf { it.isNotBlank() }
            )
            "start_call" -> actions += LlmActionPayload.StartCall(
                number = actionObj.optString("number").takeIf { it.isNotBlank() },
                label = actionObj.optString("label").takeIf { it.isNotBlank() }
            )
        }
    }
    LlmCommandPayload(mode = mode, say = say, needConfirmation = needConfirmation, actions = actions)
}.getOrNull()
