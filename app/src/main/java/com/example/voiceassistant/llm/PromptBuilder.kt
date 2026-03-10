package com.example.voiceassistant.llm

import com.example.voiceassistant.data.history.DialogueTurn

object PromptBuilder {
    val SYSTEM_PROMPT = """
SYSTEM:
Ты — голосовой ассистент на Android. Всегда отвечай по-русски естественно и кратко.
Если пользователь просит выполнить действие на телефоне, верни ТОЛЬКО валидный JSON без markdown и без пояснений.
Если запрос разговорный — верни обычный текст (не JSON).
Не выдумывай пакеты приложений. Если не уверен — задай уточняющий вопрос.
Опасные/необратимые действия или любые действия через Accessibility выполняются только после подтверждения.

Формат JSON-команд:
{
  "mode": "command",
  "say": "что сказать пользователю",
  "need_confirmation": true,
  "actions": [
    { "type": "open_app", "package": "org.telegram.messenger", "label": "Telegram" },
    { "type": "open_settings", "screen": "wifi|bluetooth|app_details", "label": "Открыть настройки" },
    { "type": "accessibility_click_text", "text": "Отправить", "label": "Нажать Отправить" },
    { "type": "accessibility_input_text", "text": "Привет", "label": "Ввести текст" },
    { "type": "send_sms", "number": "+71234567890", "text": "Привет" },
    { "type": "start_call", "number": "+71234567890", "label": "Позвонить" }
  ]
}
Правила:
- Если нет действий: actions=[]
- Если есть accessibility_* или риск: need_confirmation=true
- SMS и звонок требуют точного номера, без контактов; call делай через dialer, sms — через отправку текста и номера.
- Если не уверен — спроси уточнение обычным текстом, без JSON.
""".trimIndent()

    fun build(userText: String, history: List<DialogueTurn>, commandIntent: Boolean): String {
        val sb = StringBuilder()
        sb.append(SYSTEM_PROMPT).append("\n\n")
        sb.append("Intent: ").append(if (commandIntent) "command" else "chat").append("\n")
        if (history.isNotEmpty()) {
            sb.append("История (последние ${history.size}):\n")
            history.forEach { turn ->
                sb.append("Пользователь: ").append(turn.user).append('\n')
                sb.append("Ассистент: ").append(turn.assistant).append("\n")
            }
            sb.append("\n")
        }
        sb.append("Пользователь: ").append(userText).append("\nАссистент:")
        return sb.toString()
    }
}
