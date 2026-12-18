package com.aura.core.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.io.File
import java.util.Locale

/**
 * Plays assistant speech. Server audio (Inworld) is tried first by the caller; this controller
 * plays MP3 bytes when available and otherwise falls back to the Android device TTS.
 * stop() immediately ends speech for barge-in; text replies are never lost.
 */
class VoiceController(context: Context) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var ttsFailed = false
    private var pendingText: String? = null
    private var pendingDone: (() -> Unit)? = null
    private var mediaPlayer: MediaPlayer? = null
    private var audioFile: File? = null
    private var currentDone: (() -> Unit)? = null
    private var utterance = 0L

    init {
        try {
            tts = TextToSpeech(appContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    ttsReady = true
                    tts?.language = Locale.US
                    tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {}
                        override fun onDone(utteranceId: String?) {
                            finishCurrent()
                        }
                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            finishCurrent()
                        }
                        override fun onError(utteranceId: String?, errorCode: Int) {
                            finishCurrent()
                        }
                    })
                    pendingText?.let { text ->
                        val done = pendingDone
                        pendingText = null
                        pendingDone = null
                        speak(text, done)
                    }
                } else {
                    ttsFailed = true
                    finishCurrent()
                }
            }
        } catch (_: Exception) {
            ttsFailed = true
        }
    }

    private fun finishCurrent() {
        val callback = currentDone
        currentDone = null
        mainHandler.post { callback?.invoke() }
    }

    fun playAudio(bytes: ByteArray, onDone: (() -> Unit)? = null) {
        stopInternal(clearCallback = false)
        currentDone = onDone
        try {
            val file = File.createTempFile("aura_tts_", ".mp3", appContext.cacheDir)
            file.writeBytes(bytes)
            audioFile = file
            val player = MediaPlayer()
            mediaPlayer = player
            player.setAudioAttributes(
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
            )
            player.setDataSource(file.absolutePath)
            player.setOnCompletionListener {
                if (mediaPlayer === player) {
                    releaseAudio()
                    finishCurrent()
                }
            }
            player.setOnErrorListener { _, _, _ ->
                if (mediaPlayer === player) {
                    releaseAudio()
                    finishCurrent()
                }
                true
            }
            player.setOnPreparedListener { prepared ->
                if (mediaPlayer === prepared) {
                    try {
                        prepared.start()
                    } catch (_: Exception) {
                        releaseAudio()
                        finishCurrent()
                    }
                }
            }
            player.prepareAsync()
        } catch (_: Exception) {
            releaseAudio()
            finishCurrent()
        }
    }

    fun speak(text: String, onDone: (() -> Unit)? = null) {
        if (text.isBlank()) {
            onDone?.invoke()
            return
        }
        stopInternal(clearCallback = true)
        if (ttsFailed) {
            mainHandler.post { onDone?.invoke() }
            return
        }
        currentDone = onDone
        if (!ttsReady) {
            pendingText = text
            pendingDone = onDone
            return
        }
        utterance += 1
        val result = tts?.speak(text.take(3800), TextToSpeech.QUEUE_FLUSH, null, "aura-$utterance")
        if (result == TextToSpeech.ERROR) finishCurrent()
    }

    /** Stop any current speech/AI audio immediately. */
    fun stop() {
        stopInternal(clearCallback = true)
    }

    private fun stopInternal(clearCallback: Boolean) {
        if (clearCallback) {
            currentDone = null
            pendingText = null
            pendingDone = null
        }
        try {
            tts?.stop()
        } catch (_: Exception) {
        }
        releaseAudio()
    }

    private fun releaseAudio() {
        try {
            mediaPlayer?.stop()
        } catch (_: Exception) {
        }
        try {
            mediaPlayer?.release()
        } catch (_: Exception) {
        }
        mediaPlayer = null
        audioFile?.delete()
        audioFile = null
    }

    fun shutdown() {
        stopInternal(clearCallback = true)
        try {
            tts?.shutdown()
        } catch (_: Exception) {
        }
        tts = null
        ttsReady = false
    }
}
