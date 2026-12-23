package com.pixel.aicompanion

import android.content.Context
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.concurrent.atomic.AtomicLong

/** Offline-first speech output. Pixel never silently selects a network voice. */
class PixelVoiceOutput(
    context: Context,
    private val onReady: (Boolean, String) -> Unit,
    private val onStarted: () -> Unit,
    private val onCompleted: (Long) -> Unit,
    private val onStopped: () -> Unit,
    private val onFailure: (String) -> Unit
) {
    private val appContext = context.applicationContext
    private val ids = AtomicLong(0L)
    private var engine: TextToSpeech? = null
    private var ready = false
    private var pendingText: String? = null
    private var speechStartedAt = 0L
    private var activeUtteranceId: String? = null

    init {
        engine = TextToSpeech(appContext) { status ->
            if (status != TextToSpeech.SUCCESS) {
                ready = false
                onReady(false, "Android could not initialise text-to-speech.")
                return@TextToSpeech
            }
            val tts = engine ?: return@TextToSpeech
            tts.setOnUtteranceProgressListener(progressListener)
            configureOfflineVoice()
        }
    }

    fun availabilityMessage(): String = if (ready) {
        "An offline English voice is ready."
    } else {
        "No offline English voice is ready. Install an English voice in Android Text-to-Speech settings."
    }

    private fun configureOfflineVoice() {
        val tts = engine ?: return
        val voices = runCatching { tts.voices.orEmpty() }.getOrDefault(emptySet())
        val offlineEnglish = voices.filter {
            it.locale.language.equals("en", ignoreCase = true) && !it.isNetworkConnectionRequired
        }
        val selected = offlineEnglish.firstOrNull {
            it.locale.country.equals("GB", ignoreCase = true)
        } ?: offlineEnglish.firstOrNull()

        if (selected == null) {
            ready = false
            onReady(false, "No offline English voice is installed. Install an English voice in Android Text-to-Speech settings. Pixel will not use a network voice.")
            return
        }

        val result = runCatching {
            tts.voice = selected
            tts.setSpeechRate(1.0f)
            tts.setPitch(1.0f)
        }.isSuccess
        ready = result
        val languageLabel = if (selected.locale.country.equals("GB", true)) "UK English" else selected.locale.displayName
        onReady(result, if (result) "Offline $languageLabel voice ready." else "Pixel could not select the installed offline voice.")

        if (ready) {
            pendingText?.let { text ->
                pendingText = null
                speak(text)
            }
        }
    }

    fun speak(rawText: String) {
        val text = cleanForSpeech(rawText)
        if (text.isBlank()) return
        if (!ready) {
            pendingText = text
            onFailure(availabilityMessage())
            return
        }
        val tts = engine ?: return
        val id = "pixel-voice-" + ids.incrementAndGet()
        activeUtteranceId = id
        val result = runCatching { tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, id) }
            .getOrDefault(TextToSpeech.ERROR)
        if (result == TextToSpeech.ERROR) {
            activeUtteranceId = null
            onFailure("Android could not start Pixel speech output.")
        }
    }

    fun stop() {
        pendingText = null
        val wasSpeaking = activeUtteranceId != null
        activeUtteranceId = null
        runCatching { engine?.stop() }
        if (wasSpeaking) onStopped()
    }

    fun shutdown() {
        stop()
        ready = false
        engine?.shutdown()
        engine = null
    }

    private fun cleanForSpeech(raw: String): String = raw
        .replace(Regex("(?s)\\x60\\x60\\x60.*?\\x60\\x60\\x60"), " Code omitted. ")
        .replace(Regex("!\\[([^]]*)]\\([^)]*\\)"), "$1")
        .replace(Regex("\\[([^]]+)]\\([^)]*\\)"), "$1")
        .replace(Regex("^#{1,6}\\s*", RegexOption.MULTILINE), "")
        .replace(Regex("^[*+-]\\s+", RegexOption.MULTILINE), "")
        .replace(Regex("^[0-9]+[.)]\\s+", RegexOption.MULTILINE), "")
        .replace(Regex("[*_~]+"), "")
        .replace(Regex("\\s+"), " ")
        .trim()

    private val progressListener = object : UtteranceProgressListener() {
        override fun onStart(utteranceId: String?) {
            if (utteranceId != activeUtteranceId) return
            speechStartedAt = SystemClock.elapsedRealtime()
            onStarted()
        }

        override fun onDone(utteranceId: String?) {
            if (utteranceId != activeUtteranceId) return
            val elapsed = (SystemClock.elapsedRealtime() - speechStartedAt).coerceAtLeast(0L)
            activeUtteranceId = null
            onCompleted(elapsed)
        }

        @Deprecated("Deprecated in Java")
        override fun onError(utteranceId: String?) {
            if (utteranceId != activeUtteranceId) return
            activeUtteranceId = null
            onFailure("Android reported an error while Pixel was speaking.")
        }

        override fun onError(utteranceId: String?, errorCode: Int) {
            if (utteranceId != activeUtteranceId) return
            activeUtteranceId = null
            onFailure("Android speech output failed (error $errorCode).")
        }
    }
}
