package com.pixel.aicompanion

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import java.util.Locale

/**
 * Speech-to-text using Android's on-device recognizer only.
 *
 * No network-capable recognizer fallback is used. Availability depends on
 * Android and an installed speech service with on-device recognition support.
 */
class PixelVoiceInput(
    context: Context,
    private val onStateChanged: (PixelInteractionState) -> Unit,
    private val onPartialResult: (String) -> Unit,
    private val onFinalResult: (String) -> Unit,
    private val onFailure: (String) -> Unit
) {
    private val appContext = context.applicationContext
    private var recognizer: SpeechRecognizer? = null

    @Volatile
    var isListening: Boolean = false
        private set

    val isAvailable: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            SpeechRecognizer.isRecognitionAvailable(appContext) &&
            SpeechRecognizer.isOnDeviceRecognitionAvailable(appContext)

    fun availabilityMessage(): String = when {
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ->
            "On-device voice input requires Android 12 or later."
        !SpeechRecognizer.isRecognitionAvailable(appContext) ->
            "No Android speech recognition service is installed. Install or enable a speech recognition service in Android settings."
        !SpeechRecognizer.isOnDeviceRecognitionAvailable(appContext) ->
            "The installed speech service does not provide offline recognition. Enable or install an offline speech language pack, then try again."
        else -> "On-device voice recognition is available."
    }

    fun start(): Boolean {
        if (isListening) return true
        if (!isAvailable) {
            onFailure(availabilityMessage())
            onStateChanged(PixelInteractionState.ERROR)
            return false
        }

        return try {
            val speechRecognizer = recognizer
                ?: SpeechRecognizer.createOnDeviceSpeechRecognizer(appContext).also {
                    it.setRecognitionListener(listener)
                    recognizer = it
                }

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            }
            onPartialResult("")
            onStateChanged(PixelInteractionState.LISTENING)
            isListening = true
            speechRecognizer.startListening(intent)
            true
        } catch (error: Exception) {
            isListening = false
            onFailure(error.localizedMessage ?: "Unable to start on-device speech recognition.")
            onStateChanged(PixelInteractionState.ERROR)
            false
        }
    }

    /** Ask Android to finish the current utterance and return its transcript. */
    fun stop() {
        if (!isListening) return
        try {
            recognizer?.stopListening()
        } catch (error: Exception) {
            isListening = false
            onFailure(error.localizedMessage ?: "Pixel could not stop voice recognition.")
            onStateChanged(PixelInteractionState.ERROR)
        }
    }

    fun cancel() {
        if (!isListening) return
        isListening = false
        runCatching { recognizer?.cancel() }
        onStateChanged(PixelInteractionState.IDLE)
    }

    fun destroy() {
        isListening = false
        recognizer?.destroy()
        recognizer = null
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            onStateChanged(PixelInteractionState.LISTENING)
        }

        override fun onBeginningOfSpeech() {
            onStateChanged(PixelInteractionState.LISTENING)
        }

        override fun onRmsChanged(rmsdB: Float) = Unit
        override fun onBufferReceived(buffer: ByteArray?) = Unit

        override fun onEndOfSpeech() {
            onStateChanged(PixelInteractionState.THINKING)
        }

        override fun onError(error: Int) {
            isListening = false
            val message = when (error) {
                SpeechRecognizer.ERROR_AUDIO -> "There was an audio recording problem. Check the microphone and try again."
                SpeechRecognizer.ERROR_CLIENT -> "Speech recognition was interrupted. Press Talk to Pixel and try again."
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is required."
                SpeechRecognizer.ERROR_NETWORK,
                SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                    "The offline speech service reported a network-related error. Pixel did not switch to cloud recognition."
                SpeechRecognizer.ERROR_NO_MATCH -> "I didn't catch that. Please try again."
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Speech recognition is busy. Wait a moment and try again."
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "I didn't hear anything. Press Talk to Pixel and speak after the listening prompt."
                else -> "Speech recognition failed (error $error)."
            }
            onFailure(message)
            onStateChanged(PixelInteractionState.ERROR)
        }

        override fun onResults(results: Bundle?) {
            isListening = false
            val text = results
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                .orEmpty()
            if (text.isBlank()) {
                onFailure("No speech was recognised. Please try again.")
                onStateChanged(PixelInteractionState.ERROR)
            } else {
                // Move to THINKING before submitting. The model response will
                // set RESPONDING only after it has generated an answer.
                onStateChanged(PixelInteractionState.THINKING)
                onFinalResult(text)
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            partialResults
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                ?.let(onPartialResult)
        }

        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }
}
