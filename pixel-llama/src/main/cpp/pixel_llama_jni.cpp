#include <jni.h>
#include "llama.h"

extern "C"
JNIEXPORT jstring JNICALL
Java_com_pixel_aicompanion_llama_LlamaNativeRuntime_nativeRuntimeInfo(
        JNIEnv *env,
        jobject /* receiver */) {
    const char *info = llama_print_system_info();
    if (info == nullptr) {
        info = "llama.cpp native runtime is available.";
    }
    return env->NewStringUTF(info);
}
