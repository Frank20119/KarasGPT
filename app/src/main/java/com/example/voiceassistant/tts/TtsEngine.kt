package com.example.voiceassistant.tts

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import java.util.Locale

class TtsEngine(private val context: Context) : TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = null
    private var pendingSpeak: (() -> Unit)? = null
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                .build()
        )
        .build()
    private val preferredEngine: String? = resolvePreferredEngine()

    init {
        tts = TextToSpeech(context, this, preferredEngine)
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            pendingSpeak?.invoke()
        }
    }

    fun speak(text: String, locale: Locale, onDone: () -> Unit) {
        pendingSpeak = {
            audioManager.requestAudioFocus(focusRequest)
            val voice = chooseVoice(locale)
            if (voice != null) {
                tts?.voice = voice
            } else {
                tts?.language = locale
            }
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "utterance")
            tts?.setOnUtteranceProgressListener(@Suppress("DEPRECATION") object : android.speech.tts.UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {}
                override fun onDone(utteranceId: String?) {
                    audioManager.abandonAudioFocusRequest(focusRequest)
                    onDone()
                }
                override fun onError(utteranceId: String?) {
                    audioManager.abandonAudioFocusRequest(focusRequest)
                    onDone()
                }
            })
        }
        if (tts == null) {
            tts = TextToSpeech(context, this, preferredEngine)
        } else {
            pendingSpeak?.invoke()
        }
    }

    fun shutdown() {
        tts?.shutdown()
        audioManager.abandonAudioFocusRequest(focusRequest)
    }

    private fun chooseVoice(locale: Locale): Voice? {
        val voices = tts?.voices?.filter { it.locale.language == locale.language } ?: return null
        val offline = voices.filter { !it.isNetworkConnectionRequired }
        val nonGoogle = offline.filterNot { it.name.contains("google", ignoreCase = true) }
        val male = nonGoogle.firstOrNull { it.name.contains("male", ignoreCase = true) || it.name.contains("m1", ignoreCase = true) }
        return male
            ?: nonGoogle.firstOrNull { it.quality >= Voice.QUALITY_NORMAL }
            ?: offline.firstOrNull()
            ?: voices.firstOrNull()
    }

    private fun resolvePreferredEngine(): String? {
        return try {
            val probe = TextToSpeech(context) { }
            val candidate = probe.engines.firstOrNull { !it.name.contains("google", ignoreCase = true) }?.name
            probe.shutdown()
            candidate
        } catch (_: Exception) {
            null
        }
    }
}
