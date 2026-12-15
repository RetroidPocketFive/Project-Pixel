package com.pixel.aicompanion.llama

/**
 * Minimal JNI smoke-test entry point.
 *
 * Loading this object verifies that Android packaged the native library.
 * runtimeInfo() calls the pinned llama.cpp library. Model loading and
 * generation are intentionally not implemented in this first native step.
 */
object LlamaNativeRuntime {
    init {
        System.loadLibrary("pixel_llama_jni")
    }

    external fun nativeRuntimeInfo(): String

    fun runtimeInfo(): String = nativeRuntimeInfo()
}
