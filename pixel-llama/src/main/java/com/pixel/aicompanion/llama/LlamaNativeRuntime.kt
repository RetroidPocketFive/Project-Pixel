package com.pixel.aicompanion.llama

import java.io.File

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
    private external fun nativeGenerate(
        roles: Array<String>,
        contents: Array<String>,
        maxTokens: Int,
        temperature: Float
    ): String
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

    fun generate(
        messages: List<Pair<String, String>>,
        maxTokens: Int = 128,
        temperature: Float = 0.7f
    ): Result<String> {
        require(messages.isNotEmpty()) { "Add at least one message." }
        require(maxTokens in 1..256) { "The response limit must be between 1 and 256 tokens." }
        return runCatching {
            nativeGenerate(
                messages.map { it.first }.toTypedArray(),
                messages.map { it.second }.toTypedArray(),
                maxTokens,
                temperature.coerceIn(0f, 1.5f)
            )
        }.mapCatching { answer ->
            if (answer.startsWith("ERROR: ")) throw IllegalStateException(answer.removePrefix("ERROR: "))
            if (answer.isBlank()) throw IllegalStateException("The model returned an empty answer.")
            answer
        }
    }

    fun unloadModel() = nativeUnloadModel()
}
