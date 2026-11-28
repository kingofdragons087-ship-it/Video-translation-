#include <jni.h>
#include <string>
#include <vector>
#include <mutex>
#include "whisper.h"

static whisper_context *g_ctx = nullptr;
static std::mutex g_mutex;

extern "C" JNIEXPORT jboolean JNICALL
Java_com_videotranslation_ai_WhisperNative_loadModel(JNIEnv *env, jclass, jstring path) {
    const char *p = env->GetStringUTFChars(path, nullptr);
    if (!p) return JNI_FALSE;
    std::lock_guard<std::mutex> lock(g_mutex);
    if (g_ctx) { whisper_free(g_ctx); g_ctx = nullptr; }
    whisper_context_params cp = whisper_context_default_params();
    cp.use_gpu = false;
    g_ctx = whisper_init_from_file_with_params(p, cp);
    env->ReleaseStringUTFChars(path, p);
    return g_ctx ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_videotranslation_ai_WhisperNative_transcribe(JNIEnv *env, jclass, jfloatArray samples, jstring language, jboolean translate) {
    std::lock_guard<std::mutex> lock(g_mutex);
    if (!g_ctx) return env->NewStringUTF("{\"error\":\"model_not_loaded\"}");
    jsize n = env->GetArrayLength(samples);
    if (n <= 0) return env->NewStringUTF("[]");
    std::vector<float> pcm((size_t)n);
    env->GetFloatArrayRegion(samples, 0, n, pcm.data());
    const char *lang = env->GetStringUTFChars(language, nullptr);\n    const char *language_arg = (lang && std::string(lang) != "auto") ? lang : nullptr;
    whisper_full_params params = whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
    params.n_threads = 2;
    params.language = language_arg;
    params.translate = translate == JNI_TRUE;
    params.print_progress = false;
    params.print_realtime = false;
    params.print_timestamps = false;
    params.single_segment = false;
    params.no_context = true;
    params.token_timestamps = false;
    params.max_len = 0;
    int rc = whisper_full(g_ctx, params, pcm.data(), n);
    if (lang) env->ReleaseStringUTFChars(language, lang);
    if (rc != 0) return env->NewStringUTF("{\"error\":\"transcription_failed\"}");
    std::string out = "[";
    int count = whisper_full_n_segments(g_ctx);
    for (int i = 0; i < count; ++i) {
        const auto *seg = whisper_full_get_segment(g_ctx, i);
        if (i) out += ",";
        out += "{\"start\":" + std::to_string(whisper_full_get_segment_t0(g_ctx, i) * 0.01);
        out += ",\"end\":" + std::to_string(whisper_full_get_segment_t1(g_ctx, i) * 0.01);
        out += ",\"text\":\"";
        const char *txt = whisper_full_get_segment_text(g_ctx, i);
        for (const char *c = txt; c && *c; ++c) {
            if (*c == '\\' || *c == '"') out += '\\';
            if (*c == '\n') out += "\\n";
            else if (*c != '\r') out += *c;
        }
        out += "\"}";
    }
    out += "]";
    return env->NewStringUTF(out.c_str());
}

extern "C" JNIEXPORT void JNICALL
Java_com_videotranslation_ai_WhisperNative_unload(JNIEnv *, jclass) {
    std::lock_guard<std::mutex> lock(g_mutex);
    if (g_ctx) { whisper_free(g_ctx); g_ctx = nullptr; }
}
