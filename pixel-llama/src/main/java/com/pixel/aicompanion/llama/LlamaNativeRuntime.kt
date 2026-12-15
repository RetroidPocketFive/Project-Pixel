package com.pixel.aicompanion.llama

import java.io.File

/**
 * JNI access to the pinned llama.cpp runtime.
 *
 * The first model operation loads a GGUF model and allocates a small context.
 * Generation is a separate milestone and is not exposed yet.
 */
object LlamaNativeRuntime {
    init {
        System.loadLibrary("pixel_llama_jni")
    }

    external fun nativeRuntimeInfo(): String
    private external fun nativeLoadModel(path: String, contextSize: Int): String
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

    fun unloadModel() = nativeUnloadModel()
}
