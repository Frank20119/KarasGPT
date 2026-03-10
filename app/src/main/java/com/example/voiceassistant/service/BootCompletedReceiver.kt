package com.example.voiceassistant.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.voiceassistant.data.preferences.PreferencesRepository
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.runBlocking

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return
        val prefs = PreferencesRepository(context.applicationContext)
        val enabled = runBlocking { prefs.alwaysListening.firstOrNull() ?: false }
        if (enabled) {
            context.startForegroundService(Intent(context, AssistantService::class.java).apply {
                action = AssistantService.ACTION_START
            })
        }
    }
}
