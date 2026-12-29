#include <jni.h>
#include <algorithm>
#include <atomic>
#include <mutex>
#include <string>
#include <vector>
#include "llama.h"

namespace {
std::mutex g_mutex;
bool g_backend_initialized = false;
std::atomic<bool> g_cancel_requested{false};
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

std::string jstring_to_string(JNIEnv * env, jstring value) {
    if (value == nullptr) return {};
    const char * chars = env->GetStringUTFChars(value, nullptr);
    if (chars == nullptr) return {};
    std::string result(chars);
    env->ReleaseStringUTFChars(value, chars);
    return result;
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
    if (jmodel_path == nullptr) return env->NewStringUTF("No model path was supplied.");
    const std::string model_path = jstring_to_string(env, jmodel_path);
    if (model_path.empty()) return env->NewStringUTF("Android could not read the model path.");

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
        " | context: " + std::to_string(safe_context) + " | CPU mode.";
    return env->NewStringUTF(result.c_str());
}

extern "C"
JNIEXPORT jstring JNICALL
Java_com_pixel_aicompanion_llama_LlamaNativeRuntime_nativeGenerateStreaming(
        JNIEnv * env, jobject, jobjectArray jroles, jobjectArray jcontents,
        jint requested_max_tokens, jfloat temperature, jobject callback) {
    std::lock_guard<std::mutex> lock(g_mutex);
    g_cancel_requested.store(false, std::memory_order_release);
    if (g_model == nullptr || g_context == nullptr) {
        return env->NewStringUTF("ERROR: No local model is loaded.");
    }
    if (jroles == nullptr || jcontents == nullptr) {
        return env->NewStringUTF("ERROR: No conversation was supplied.");
    }

    const jsize count = env->GetArrayLength(jroles);
    if (count == 0 || count != env->GetArrayLength(jcontents)) {
        return env->NewStringUTF("ERROR: The conversation data is invalid.");
    }

    std::vector<std::string> role_storage;
    std::vector<std::string> content_storage;
    role_storage.reserve(static_cast<size_t>(count));
    content_storage.reserve(static_cast<size_t>(count));
    for (jsize i = 0; i < count; ++i) {
        auto role = static_cast<jstring>(env->GetObjectArrayElement(jroles, i));
        auto content = static_cast<jstring>(env->GetObjectArrayElement(jcontents, i));
        role_storage.push_back(jstring_to_string(env, role));
        content_storage.push_back(jstring_to_string(env, content));
        if (role != nullptr) env->DeleteLocalRef(role);
        if (content != nullptr) env->DeleteLocalRef(content);
    }

    if (callback == nullptr) return env->NewStringUTF("ERROR: No token callback was supplied.");
    jclass callback_class = env->GetObjectClass(callback);
    if (callback_class == nullptr) return nullptr;
    jmethodID on_token_bytes = env->GetMethodID(callback_class, "onTokenBytes", "([B)V");
    if (on_token_bytes == nullptr) return nullptr;

    const char * chat_template = llama_model_chat_template(g_model, nullptr);
    if (chat_template == nullptr) {
        return env->NewStringUTF("ERROR: This model does not provide a chat template. Pixel cannot safely format its conversation.");
    }

    std::vector<llama_chat_message> chat;
    chat.reserve(static_cast<size_t>(count));
    size_t prompt_capacity = 2048;
    for (jsize i = 0; i < count; ++i) {
        chat.push_back({role_storage[static_cast<size_t>(i)].c_str(),
                        content_storage[static_cast<size_t>(i)].c_str()});
        prompt_capacity += content_storage[static_cast<size_t>(i)].size() * 2;
    }

    std::vector<char> prompt_buffer(prompt_capacity, '\0');
    int32_t prompt_length = llama_chat_apply_template(
        chat_template, chat.data(), chat.size(), true,
        prompt_buffer.data(), static_cast<int32_t>(prompt_buffer.size()));
    if (prompt_length < 0) {
        return env->NewStringUTF("ERROR: llama.cpp could not format the conversation with this model's chat template.");
    }
    if (static_cast<size_t>(prompt_length) >= prompt_buffer.size()) {
        prompt_buffer.resize(static_cast<size_t>(prompt_length) + 1, '\0');
        prompt_length = llama_chat_apply_template(
            chat_template, chat.data(), chat.size(), true,
            prompt_buffer.data(), static_cast<int32_t>(prompt_buffer.size()));
        if (prompt_length < 0 || static_cast<size_t>(prompt_length) >= prompt_buffer.size()) {
            return env->NewStringUTF("ERROR: The formatted conversation is too large.");
        }
    }

    const llama_vocab * vocab = llama_model_get_vocab(g_model);
    std::vector<llama_token> prompt_tokens(std::max<size_t>(prompt_buffer.size() + 16, 128));
    int32_t token_count = llama_tokenize(
        vocab, prompt_buffer.data(), prompt_length,
        prompt_tokens.data(), static_cast<int32_t>(prompt_tokens.size()), true, true);
    if (token_count < 0) {
        prompt_tokens.resize(static_cast<size_t>(-token_count));
        token_count = llama_tokenize(
            vocab, prompt_buffer.data(), prompt_length,
            prompt_tokens.data(), static_cast<int32_t>(prompt_tokens.size()), true, true);
    }
    if (token_count <= 0) {
        return env->NewStringUTF("ERROR: Pixel could not convert the conversation into model tokens.");
    }
    prompt_tokens.resize(static_cast<size_t>(token_count));
    const uint32_t context_limit = llama_n_ctx(g_context);
    // Reserve room for generation. The previous check only reserved one token,
    // which allowed generation to run beyond the context after a valid prompt.
    constexpr size_t generation_safety_margin = 8;
    if (prompt_tokens.size() + generation_safety_margin >= context_limit) {
        return env->NewStringUTF("ERROR: The instructions and conversation use the full model context. Reduce the prompt or load a model with a larger context.");
    }

    llama_memory_clear(llama_get_memory(g_context), true);
    for (size_t offset = 0; offset < prompt_tokens.size(); offset += 128) {
        const int32_t batch_size = static_cast<int32_t>(
            std::min<size_t>(128, prompt_tokens.size() - offset));
        llama_batch prompt_batch = llama_batch_get_one(prompt_tokens.data() + offset, batch_size);
        if (llama_decode(g_context, prompt_batch) != 0) {
            return env->NewStringUTF("ERROR: llama.cpp could not process the conversation. Try a shorter prompt.");
        }
    }

    const size_t available_tokens = context_limit - prompt_tokens.size() - generation_safety_margin;
    const int32_t max_tokens = static_cast<int32_t>(
        std::max<size_t>(1, std::min<size_t>(
            static_cast<size_t>(std::max(1, std::min(requested_max_tokens, 256))),
            available_tokens)));
    llama_sampler * sampler = llama_sampler_chain_init(llama_sampler_chain_default_params());
    if (sampler == nullptr) return env->NewStringUTF("ERROR: Pixel could not create a text sampler.");
    llama_sampler_chain_add(sampler, llama_sampler_init_top_k(40));
    llama_sampler_chain_add(sampler, llama_sampler_init_top_p(0.9f, 1));
    if (temperature > 0.01f) {
        llama_sampler_chain_add(sampler, llama_sampler_init_temp(std::min(temperature, 1.5f)));
        llama_sampler_chain_add(sampler, llama_sampler_init_dist(LLAMA_DEFAULT_SEED));
    } else {
        llama_sampler_chain_add(sampler, llama_sampler_init_greedy());
    }

    std::string answer;
    bool decode_failed = false;
    bool was_cancelled = false;
    for (int32_t step = 0; step < max_tokens; ++step) {
        if (g_cancel_requested.load(std::memory_order_acquire)) {
            was_cancelled = true;
            break;
        }
        const llama_token token = llama_sampler_sample(sampler, g_context, -1);
        if (llama_vocab_is_eog(vocab, token)) break;
        llama_sampler_accept(sampler, token);

        std::vector<char> piece(256, '\0');
        int32_t piece_length = llama_token_to_piece(vocab, token, piece.data(),
                                                     static_cast<int32_t>(piece.size()), 0, false);
        if (piece_length < 0) {
            piece.resize(static_cast<size_t>(-piece_length));
            piece_length = llama_token_to_piece(vocab, token, piece.data(),
                                                 static_cast<int32_t>(piece.size()), 0, false);
        }
        if (piece_length > 0) {
            answer.append(piece.data(), static_cast<size_t>(piece_length));
            jbyteArray chunk = env->NewByteArray(piece_length);
            if (chunk == nullptr) {
                llama_sampler_free(sampler);
                return env->NewStringUTF("ERROR: Pixel could not allocate a token callback buffer.");
            }
            env->SetByteArrayRegion(chunk, 0, piece_length,
                reinterpret_cast<const jbyte *>(piece.data()));
            if (!env->ExceptionCheck()) env->CallVoidMethod(callback, on_token_bytes, chunk);
            env->DeleteLocalRef(chunk);
            if (env->ExceptionCheck()) {
                llama_sampler_free(sampler);
                return nullptr;
            }
        }

        if (step + 1 < max_tokens) {
            llama_token next_token = token;
            llama_batch next_batch = llama_batch_get_one(&next_token, 1);
            if (llama_decode(g_context, next_batch) != 0) {
                decode_failed = true;
                break;
            }
        }
    }
    llama_sampler_free(sampler);
    if (decode_failed) return env->NewStringUTF("ERROR: Text generation stopped because llama.cpp could not process the next token.");
    if (was_cancelled || g_cancel_requested.load(std::memory_order_acquire)) return env->NewStringUTF("CANCELLED");
    if (answer.empty()) return env->NewStringUTF("ERROR: The model returned an empty answer. Try a different prompt or model.");
    return env->NewStringUTF("COMPLETED");
}

extern "C"
JNIEXPORT void JNICALL
Java_com_pixel_aicompanion_llama_LlamaNativeRuntime_nativeUnloadModel(
        JNIEnv *, jobject) {
    std::lock_guard<std::mutex> lock(g_mutex);
    release_model_locked();
}

extern "C"
JNIEXPORT void JNICALL
Java_com_pixel_aicompanion_llama_LlamaNativeRuntime_nativeCancelGeneration(
        JNIEnv *, jobject) {
    // Lock-free by design: generation owns g_mutex while using the llama context.
    g_cancel_requested.store(true, std::memory_order_release);
}
