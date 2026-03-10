package com.example.voiceassistant.actions

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import com.example.voiceassistant.accessibility.AccessibilityController
import com.example.voiceassistant.llm.LlmActionPayload
import com.example.voiceassistant.llm.LlmCommandPayload
import com.example.voiceassistant.llm.ParsedCommand
import com.example.voiceassistant.llm.SettingsTarget

class ActionExecutor(private val context: Context) {

    sealed class Result {
        data class Immediate(val reply: String) : Result()
        data class RequiresConfirmation(
            val description: String,
            val action: () -> Boolean,
            val successReply: String,
            val failureReply: String
        ) : Result()
    }

    fun executeLlm(command: LlmCommandPayload): Result {
        val actions = command.actions
        val needsConfirmation =
            command.needConfirmation || actions.any {
                it is LlmActionPayload.AccessibilityClickText ||
                    it is LlmActionPayload.AccessibilityInputText ||
                    it is LlmActionPayload.SendSms ||
                    it is LlmActionPayload.StartCall
            }
        val description = command.say ?: "Выполнить действие?"
        val perform: () -> Boolean = {
            actions.fold(true) { acc, action -> acc && performAction(action) }
        }
        val successReply = command.say ?: "Готово"
        val failureReply = "Не удалось выполнить команду"

        return if (actions.isEmpty()) {
            Result.Immediate((command.say ?: "").ifBlank { "Готово" })
        } else if (needsConfirmation) {
            Result.RequiresConfirmation(
                description = description,
                action = perform,
                successReply = successReply,
                failureReply = failureReply
            )
        } else {
            val ok = perform()
            Result.Immediate(if (ok) successReply else failureReply)
        }
    }

    fun execute(command: ParsedCommand): Result = when (command) {
        is ParsedCommand.OpenApp -> {
            val opened = openApp(command.appName)
            Result.Immediate(if (opened) "Открываю ${command.appName}" else "Не нашел ${command.appName}")
        }
        is ParsedCommand.OpenSettings -> {
            val opened = openSettings(command.target)
            Result.Immediate(if (opened) "Открываю настройки" else "Не удалось открыть настройки")
        }
        is ParsedCommand.TypeText -> {
            Result.RequiresConfirmation(
                description = "Вставить текст?",
                action = { AccessibilityController.inputText(command.text) },
                successReply = "Вставляю текст",
                failureReply = "Не удалось вставить текст"
            )
        }
        is ParsedCommand.SendSms -> {
            Result.RequiresConfirmation(
                description = "Отправить SMS на ${command.number}?",
                action = { sendSms(command.number, command.text) },
                successReply = "Открываю SMS на ${command.number}",
                failureReply = "Не удалось отправить SMS"
            )
        }
        is ParsedCommand.StartCall -> {
            val opened = startCall(command.number)
            Result.Immediate(if (opened) "Открываю номер ${command.number}" else "Не удалось набрать номер")
        }
        is ParsedCommand.SmallTalk -> Result.Immediate(command.text)
        ParsedCommand.Unknown -> Result.Immediate("Не понял команду")
    }

    private fun performAction(action: LlmActionPayload): Boolean = when (action) {
        is LlmActionPayload.OpenApp -> {
            val pkg = action.packageName
            if (!pkg.isNullOrBlank()) openAppByPackage(pkg) else false
        }
        is LlmActionPayload.OpenSettings -> openSettingsScreen(action.screen)
        is LlmActionPayload.AccessibilityClickText -> AccessibilityController.clickByText(action.text.orEmpty())
        is LlmActionPayload.AccessibilityInputText -> AccessibilityController.inputText(action.text.orEmpty())
        is LlmActionPayload.SendSms -> sendSms(action.number, action.text)
        is LlmActionPayload.StartCall -> startCall(action.number)
    }

    private fun openApp(appName: String): Boolean {
        val pm = context.packageManager
        val packages = pm.getInstalledApplications(PackageManager.MATCH_DISABLED_COMPONENTS)
        val target = packages.firstOrNull {
            val label = pm.getApplicationLabel(it).toString().lowercase()
            label.contains(appName.lowercase())
        } ?: return false
        val launchIntent = pm.getLaunchIntentForPackage(target.packageName) ?: return false
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(launchIntent)
        return true
    }

    private fun openAppByPackage(packageName: String): Boolean {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(launchIntent)
        return true
    }

    private fun openSettings(target: SettingsTarget): Boolean {
        val action = when (target) {
            SettingsTarget.WIFI -> Settings.ACTION_WIFI_SETTINGS
            SettingsTarget.BLUETOOTH -> Settings.ACTION_BLUETOOTH_SETTINGS
            SettingsTarget.GENERAL -> Settings.ACTION_SETTINGS
        }
        val intent = Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(intent)
            true
        } catch (e: Exception) {
            false
        }
    }

    private fun openSettingsScreen(screen: String?): Boolean {
        val action = when (screen) {
            "wifi" -> Settings.ACTION_WIFI_SETTINGS
            "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
            "app_details" -> Settings.ACTION_APPLICATION_DETAILS_SETTINGS
            else -> Settings.ACTION_SETTINGS
        }
        val intent = Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (action == Settings.ACTION_APPLICATION_DETAILS_SETTINGS) {
            intent.data = android.net.Uri.parse("package:${context.packageName}")
        }
        return try {
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun sendSms(number: String?, text: String?): Boolean {
        val target = number?.trim().orEmpty()
        if (target.isBlank()) return false
        val intent = Intent(Intent.ACTION_SENDTO).apply {
            data = Uri.parse("smsto:$target")
            putExtra("sms_body", text.orEmpty())
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching { context.startActivity(intent); true }.getOrElse { false }
    }

    private fun startCall(number: String?): Boolean {
        val target = number?.trim().orEmpty()
        if (target.isBlank()) return false
        val intent = Intent(Intent.ACTION_DIAL).apply {
            data = Uri.parse("tel:$target")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching { context.startActivity(intent); true }.getOrElse { false }
    }
}
