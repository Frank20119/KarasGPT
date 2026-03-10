package com.example.voiceassistant.llm

sealed class ParsedCommand {
    data class OpenApp(val appName: String) : ParsedCommand()
    data class OpenSettings(val target: SettingsTarget) : ParsedCommand()
    data class TypeText(val text: String) : ParsedCommand()
    data class SmallTalk(val text: String) : ParsedCommand()
    data class SendSms(val number: String, val text: String?) : ParsedCommand()
    data class StartCall(val number: String) : ParsedCommand()
    object Unknown : ParsedCommand()
}

enum class SettingsTarget { WIFI, BLUETOOTH, GENERAL }

class RuleBasedNlu {
    private val numberRegex = Regex("\\+?\\d{5,}")

    fun parse(raw: String): ParsedCommand {
        val text = raw.trim().lowercase()
        return when {
            text.startsWith("открой ") -> {
                val subject = text.removePrefix("открой ").trim()
                when {
                    subject.contains("wifi") || subject.contains("вайфай") -> ParsedCommand.OpenSettings(SettingsTarget.WIFI)
                    subject.contains("bluetooth") || subject.contains("блютус") -> ParsedCommand.OpenSettings(SettingsTarget.BLUETOOTH)
                    else -> ParsedCommand.OpenApp(subject)
                }
            }
            text.startsWith("open ") -> ParsedCommand.OpenApp(text.removePrefix("open ").trim())
            text.contains("настройки wifi") || text.contains("wifi settings") -> ParsedCommand.OpenSettings(SettingsTarget.WIFI)
            text.contains("настройки bluetooth") || text.contains("bluetooth settings") -> ParsedCommand.OpenSettings(SettingsTarget.BLUETOOTH)
            text.startsWith("напиши ") || text.startsWith("введи ") || text.startsWith("type ") -> {
                val content = text.substringAfter(" ").trim()
                ParsedCommand.TypeText(content)
            }
            text.startsWith("скажи ") || text.startsWith("say ") -> ParsedCommand.SmallTalk(text.substringAfter(" ").trim())
            text.contains("смс") || text.startsWith("sms") -> {
                val number = numberRegex.find(text)?.value
                val body = text.substringAfter(number ?: "", "").removePrefix("смс").trim().ifBlank { null }
                if (number != null) ParsedCommand.SendSms(number, body) else ParsedCommand.Unknown
            }
            text.startsWith("позвони") || text.startsWith("call") || text.startsWith("набери") -> {
                val number = numberRegex.find(text)?.value
                if (number != null) ParsedCommand.StartCall(number) else ParsedCommand.Unknown
            }
            else -> ParsedCommand.Unknown
        }
    }
}
