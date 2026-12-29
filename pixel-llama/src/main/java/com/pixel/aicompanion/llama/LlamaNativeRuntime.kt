package com.pixel.aicompanion.llama

import java.io.ByteArrayOutputStream
import java.io.File

/** Receives raw UTF-8 bytes emitted by llama.cpp for one generated token. */
fun interface NativeTokenCallback {
    fun onTokenBytes(bytes: ByteArray)
}

/**
 * JNI access to the pinned llama.cpp runtime.
 *
 * Model loading and generation run on the calling thread. Call them from
 * Dispatchers.IO. Generation uses the GGUF model's own chat template.
 */
object LlamaNativeRuntime {
    init {
        System.loadLibrary("pixel_llama_jni")
    }

    external fun nativeRuntimeInfo(): String
    private external fun nativeLoadModel(path: String, contextSize: Int): String
    private external fun nativeGenerateStreaming(
        roles: Array<String>,
        contents: Array<String>,
        maxTokens: Int,
        temperature: Float,
        callback: NativeTokenCallback
    ): String
    private external fun nativeCancelGeneration()
    private external fun nativeUnloadModel()

    fun runtimeInfo(): String = nativeRuntimeInfo()

    fun loadModel(file: File, contextSize: Int = 512): Result<String> {
        require(file.isFile) { "The selected model file does not exist." }
        require(file.extension.equals("gguf", ignoreCase = true)) {
            "Select a GGUF model file."
        }
        return runCatching { nativeLoadModel(file.absolutePath, contextSize) }
            .mapCatching { message ->
                if (message.startsWith("Loaded model:")) message
                else throw IllegalStateException(message)
            }
    }

    /**
     * Runs synchronous JNI generation and forwards each token's original UTF-8
     * bytes. Consumers must decode incrementally because a code point can span
     * adjacent llama.cpp token pieces.
     */
    fun generateStreaming(
        messages: List<Pair<String, String>>,
        maxTokens: Int = 128,
        temperature: Float = 0.7f,
        callback: NativeTokenCallback
    ): Result<Unit> {
        require(messages.isNotEmpty()) { "Add at least one message." }
        require(maxTokens in 1..256) {
            "The response limit must be between 1 and 256 tokens."
        }
        return runCatching {
            val status = nativeGenerateStreaming(
                messages.map { it.first }.toTypedArray(),
                messages.map { it.second }.toTypedArray(),
                maxTokens,
                temperature.coerceIn(0f, 1.5f),
                callback
            )
            when {
                status == "COMPLETED" -> Unit
                status == "CANCELLED" -> throw GenerationCancelledException()
                status.startsWith("ERROR: ") ->
                    throw IllegalStateException(status.removePrefix("ERROR: "))
                else -> throw IllegalStateException("The native runtime returned an unknown generation status.")
            }
        }
    }

    /** Compatibility helper for callers that still need a complete response. */
    fun generate(
        messages: List<Pair<String, String>>,
        maxTokens: Int = 128,
        temperature: Float = 0.7f
    ): Result<String> {
        val output = ByteArrayOutputStream()
        val result = generateStreaming(messages, maxTokens, temperature) { bytes ->
            output.write(bytes)
        }
        return result.map { output.toString(Charsets.UTF_8.name()) }
            .mapCatching { answer ->
                if (answer.isBlank()) throw IllegalStateException("The model returned an empty answer.")
                answer
            }
    }

    fun cancelGeneration() = nativeCancelGeneration()

    fun unloadModel() = nativeUnloadModel()
}

class GenerationCancelledException : Exception("Generation was cancelled.")
