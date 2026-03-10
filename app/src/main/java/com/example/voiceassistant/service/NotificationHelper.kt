package com.example.voiceassistant.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.voiceassistant.R
import com.example.voiceassistant.ui.MainActivity

class NotificationHelper(private val context: Context) {

    private val notificationManager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = context.getString(R.string.notification_channel_description)
            }
            notificationManager.createNotificationChannel(channel)
        }
    }

    fun statusNotification(state: ServiceState): Notification {
        ensureChannel()
        val title = when (state) {
            ServiceState.AlwaysListening -> context.getString(R.string.notification_title_listening)
            ServiceState.Recognizing -> context.getString(R.string.notification_title_recognizing)
            ServiceState.Generating -> context.getString(R.string.notification_title_generating)
            ServiceState.Speaking -> context.getString(R.string.notification_title_speaking)
            ServiceState.Idle -> context.getString(R.string.app_name)
        }
        val content = when (state) {
            ServiceState.Generating -> context.getString(R.string.notification_content_generating)
            ServiceState.AlwaysListening -> context.getString(R.string.notification_content_listening)
            ServiceState.Recognizing -> context.getString(R.string.notification_content_recognizing)
            ServiceState.Speaking -> context.getString(R.string.notification_content_speaking)
            ServiceState.Idle -> context.getString(R.string.wake_word_hint)
        }
        val intent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            context,
            1,
            Intent(context, AssistantService::class.java).apply { action = AssistantService.ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE
        )
        val abortIntent = PendingIntent.getService(
            context,
            4,
            Intent(context, AssistantService::class.java).apply { action = AssistantService.ACTION_ABORT },
            PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(content)
            .setContentIntent(intent)
            .setOngoing(true)
            .addAction(
                R.drawable.ic_launcher_foreground,
                context.getString(R.string.notification_action_stop),
                stopIntent
            )
            .apply {
                if (state == ServiceState.Generating) {
                    addAction(
                        R.drawable.ic_launcher_foreground,
                        context.getString(R.string.notification_action_abort),
                        abortIntent
                    )
                }
            }
            .build()
    }

    fun confirmationNotification(description: String): Notification {
        ensureChannel()
        val executeIntent = PendingIntent.getService(
            context,
            2,
            Intent(context, AssistantService::class.java).apply {
                action = AssistantService.ACTION_CONFIRM
            },
            PendingIntent.FLAG_IMMUTABLE
        )
        val cancelIntent = PendingIntent.getService(
            context,
            3,
            Intent(context, AssistantService::class.java).apply {
                action = AssistantService.ACTION_CANCEL
            },
            PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(description)
            .addAction(0, context.getString(R.string.notification_action_execute), executeIntent)
            .addAction(0, context.getString(R.string.notification_action_cancel), cancelIntent)
            .setOngoing(true)
            .build()
    }

    companion object {
        const val CHANNEL_ID = "assistant_channel"
        const val NOTIFICATION_ID = 42
    }
}
