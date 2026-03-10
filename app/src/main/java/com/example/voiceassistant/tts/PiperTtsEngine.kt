package com.example.voiceassistant.tts

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.util.Log
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

class PiperTtsEngine(private val context: Context) {

    private var tts: OfflineTts? = null
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(180, TimeUnit.SECONDS)
        .build()

    private val modelBase =
        "https://huggingface.co/rhasspy/piper-voices/resolve/main/ru/ru_RU/dmitry/high/"
    private val modelFiles = listOf(
        "ru_RU-dmitry-high.onnx",
        "ru_RU-dmitry-high.onnx.json",
        "ru_RU-dmitry-high.onnx.txt"
    )

    suspend fun speak(text: String, onDone: () -> Unit) = withContext(Dispatchers.IO) {
        try {
            ensureModel()
            val engine = ensureEngine() ?: throw IllegalStateException("Piper not ready")
            val audio = engine.generate(text, /*speakerId*/0)
            val pcm = floatToPcm16(audio.samples)
            play(pcm, audio.sampleRate, onDone)
        } catch (e: Exception) {
            Log.e(TAG, "Piper speak failed", e)
            onDone()
        }
    }

    fun shutdown() {
        tts?.release()
        tts = null
    }

    private suspend fun ensureEngine(): OfflineTts? = withContext(Dispatchers.IO) {
        if (tts != null) return@withContext tts
        val dir = modelDir()
        val model = File(dir, "ru_RU-dmitry-high.onnx").absolutePath
        val tokens = File(dir, "ru_RU-dmitry-high.onnx.txt").absolutePath
        val config = OfflineTtsConfig(
            model = OfflineTtsModelConfig(
                vits = OfflineTtsVitsModelConfig(
                    model = model,
                    tokens = tokens,
                    lexicon = "",
                    lengthScale = 1.0f,
                    noiseScale = 0.667f,
                    noiseScaleW = 0.8f
                ),
                numThreads = Runtime.getRuntime().availableProcessors(),
                provider = "cpu",
                debug = false
            ),
            maxNumSentences = 1
        )
        tts = OfflineTts(null, config)
        tts
    }

    private suspend fun ensureModel() = withContext(Dispatchers.IO) {
        val dir = modelDir()
        dir.mkdirs()
        modelFiles.forEach { file ->
            val target = File(dir, file)
            if (target.exists() && target.length() > 0) return@forEach
            download(modelBase + file, target)
        }
    }

    private fun modelDir(): File = File(context.filesDir, "piper")

    private fun download(url: String, target: File) {
        val request = Request.Builder().url(url).build()
        client.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
            target.outputStream().use { out ->
                resp.body?.byteStream()?.copyTo(out) ?: throw IOException("Empty body")
            }
        }
    }

    private fun play(samples: ShortArray, sampleRate: Int, onDone: () -> Unit) {
        val bufferSize = samples.size * 2
        val audioTrack = AudioTrack(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build(),
            AudioFormat.Builder()
                .setSampleRate(sampleRate)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .build(),
            bufferSize,
            AudioTrack.MODE_STATIC,
            AudioManager.AUDIO_SESSION_ID_GENERATE
        )
        audioTrack.write(samples, 0, samples.size)
        audioTrack.setNotificationMarkerPosition(samples.size)
        audioTrack.setPlaybackPositionUpdateListener(object : AudioTrack.OnPlaybackPositionUpdateListener {
            override fun onMarkerReached(track: AudioTrack?) {
                track?.release()
                onDone()
            }

            override fun onPeriodicNotification(track: AudioTrack?) {}
        })
        audioTrack.play()
    }

    private fun floatToPcm16(data: FloatArray): ShortArray {
        val out = ShortArray(data.size)
        for (i in data.indices) {
            val v = (data[i].coerceIn(-1f, 1f) * 32767f).toInt()
            out[i] = v.toShort()
        }
        return out
    }

    companion object {
        private const val TAG = "PiperTtsEngine"
    }
}
