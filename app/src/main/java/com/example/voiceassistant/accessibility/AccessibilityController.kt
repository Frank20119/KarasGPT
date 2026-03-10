package com.example.voiceassistant.accessibility

object AccessibilityController {
    fun inputText(text: String): Boolean {
        val service = AssistantAccessibilityService.instance ?: return false
        return service.inputText(text)
    }

    fun clickByText(text: String): Boolean {
        val service = AssistantAccessibilityService.instance ?: return false
        return service.clickByText(text)
    }
}
