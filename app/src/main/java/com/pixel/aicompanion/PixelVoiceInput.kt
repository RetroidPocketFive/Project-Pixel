package com.pixel.aicompanion

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

/**
 * Speech-to-text using Android's on-device recognizer only.
 *
 * No network-capable recognizer fallback is used. Availability depends on
 * the Android version and an installed on-device speech recognition service.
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

    val isAvailable: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            SpeechRecognizer.isOnDeviceRecognitionAvailable(appContext)

    fun start(): Boolean {
        if (!isAvailable) {
            onFailure("On-device speech recognition is unavailable. Android 12 or later and an installed offline speech service are required.")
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
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            }
            onPartialResult("")
            onStateChanged(PixelInteractionState.LISTENING)
            speechRecognizer.startListening(intent)
            true
        } catch (error: Exception) {
            onFailure(error.localizedMessage ?: "Unable to start on-device speech recognition.")
            onStateChanged(PixelInteractionState.ERROR)
            false
        }
    }

    fun destroy() {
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
            val message = when (error) {
                SpeechRecognizer.ERROR_AUDIO -> "There was an audio recording problem."
                SpeechRecognizer.ERROR_CLIENT -> "Speech recognition was interrupted."
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is required."
                SpeechRecognizer.ERROR_NETWORK,
                SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "The on-device speech service reported a network-related error."
                SpeechRecognizer.ERROR_NO_MATCH -> "I didn't catch that. Please try again."
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Speech recognition is busy. Please try again."
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "I didn't hear anything."
                else -> "Speech recognition failed (error $error)."
            }
            onFailure(message)
            onStateChanged(PixelInteractionState.ERROR)
        }

        override fun onResults(results: Bundle?) {
            val text = results
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                .orEmpty()
            if (text.isBlank()) {
                onFailure("No speech was recognised. Please try again.")
                onStateChanged(PixelInteractionState.ERROR)
            } else {
                onFinalResult(text)
                onStateChanged(PixelInteractionState.RESPONDING)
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
