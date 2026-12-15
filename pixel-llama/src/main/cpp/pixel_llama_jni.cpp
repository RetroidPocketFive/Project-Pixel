#include <jni.h>
#include <mutex>
#include <string>
#include "llama.h"

namespace {
std::mutex g_mutex;
bool g_backend_initialized = false;
llama_model * g_model = nullptr;
llama_context * g_context = nullptr;

void release_model_locked() {
    if (g_context != nullptr) {
        llama_free(g_context);
        g_context = nullptr;
    }
    if (g_model != nullptr) {
        llama_model_free(g_model);
        g_model = nullptr;
    }
}
}

extern "C"
JNIEXPORT jstring JNICALL
Java_com_pixel_aicompanion_llama_LlamaNativeRuntime_nativeRuntimeInfo(
        JNIEnv *env, jobject) {
    const char *info = llama_print_system_info();
    return env->NewStringUTF(info != nullptr ? info : "llama.cpp native runtime is available.");
}

extern "C"
JNIEXPORT jstring JNICALL
Java_com_pixel_aicompanion_llama_LlamaNativeRuntime_nativeLoadModel(
        JNIEnv *env, jobject, jstring jmodel_path, jint requested_context) {
    if (jmodel_path == nullptr) {
        return env->NewStringUTF("No model path was supplied.");
    }

    const char *path = env->GetStringUTFChars(jmodel_path, nullptr);
    if (path == nullptr) {
        return env->NewStringUTF("Android could not read the model path.");
    }
    const std::string model_path(path);
    env->ReleaseStringUTFChars(jmodel_path, path);

    std::lock_guard<std::mutex> lock(g_mutex);
    release_model_locked();

    if (!g_backend_initialized) {
        llama_backend_init();
        g_backend_initialized = true;
    }

    llama_model_params model_params = llama_model_default_params();
    model_params.n_gpu_layers = 0;

    g_model = llama_model_load_from_file(model_path.c_str(), model_params);
    if (g_model == nullptr) {
        return env->NewStringUTF("llama.cpp could not load this GGUF model. Check the file and available memory.");
    }

    llama_context_params context_params = llama_context_default_params();
    const uint32_t safe_context = static_cast<uint32_t>(
        requested_context < 128 ? 128 : (requested_context > 1024 ? 1024 : requested_context));
    context_params.n_ctx = safe_context;
    context_params.n_batch = 128;
    context_params.n_ubatch = 128;
    context_params.n_threads = 2;
    context_params.n_threads_batch = 2;

    g_context = llama_init_from_model(g_model, context_params);
    if (g_context == nullptr) {
        release_model_locked();
        return env->NewStringUTF("The model loaded, but Pixel could not allocate its context. Try a smaller model or lower context size.");
    }

    char description[256] = {};
    llama_model_desc(g_model, description, sizeof(description));
    const std::string result = std::string("Loaded model: ") + description +
        " | context: " + std::to_string(safe_context) +
        " | CPU mode. Model is loaded; text generation is not connected yet.";
    return env->NewStringUTF(result.c_str());
}

extern "C"
JNIEXPORT void JNICALL
Java_com_pixel_aicompanion_llama_LlamaNativeRuntime_nativeUnloadModel(
        JNIEnv *, jobject) {
    std::lock_guard<std::mutex> lock(g_mutex);
    release_model_locked();
}
