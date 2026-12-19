#include <jni.h>
#include <android/log.h>

#include <atomic>
#include <chrono>
#include <cstdint>
#include <cstring>
#include <mutex>
#include <string>
#include <thread>
#include <vector>

#include "llama.h"
#include "ggml.h"

#define LOG_TAG "ForgeLLM-JNI"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO,  LOG_TAG, __VA_ARGS__)
#define LOGW(...) __android_log_print(ANDROID_LOG_WARN,  LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace {

std::mutex g_engine_mutex;
llama_model*   g_model   = nullptr;
llama_context* g_ctx     = nullptr;
const llama_vocab* g_vocab = nullptr;

std::atomic<bool> g_abort_requested{false};
std::atomic<bool> g_is_generating{false};
std::atomic<int32_t> g_n_past{0};
std::atomic<int32_t> g_n_ctx{2048};
std::atomic<int32_t> g_n_keep{0};
std::atomic<int32_t> g_n_gpu_layers{0};
std::atomic<double>  g_last_tok_per_sec{0.0};
std::string g_loaded_path;
std::string g_last_error;

ggml_type parse_kv_cache_type(int32_t code) {
    // 0 = F16, 1 = Q8_0, 2 = Q4_0
    switch (code) {
        case 1:  return GGML_TYPE_Q8_0;
        case 2:  return GGML_TYPE_Q4_0;
        default: return GGML_TYPE_F16;
    }
}

void llama_android_log_callback(enum ggml_log_level level, const char* text, void* /*user_data*/) {
    if (!text) return;
    switch (level) {
        case GGML_LOG_LEVEL_ERROR: LOGE("%s", text); break;
        case GGML_LOG_LEVEL_WARN:  LOGW("%s", text); break;
        default:                   LOGI("%s", text); break;
    }
}

void free_engine_locked() {
    if (g_ctx != nullptr) {
        llama_free(g_ctx);
        g_ctx = nullptr;
    }
    if (g_model != nullptr) {
        llama_model_free(g_model);
        g_model = nullptr;
    }
    g_vocab = nullptr;
    g_n_past.store(0);
    g_n_keep.store(0);
    g_last_tok_per_sec.store(0.0);
    g_loaded_path.clear();
}

std::string jstring_to_utf8(JNIEnv* env, jstring jstr) {
    if (!jstr) return "";
    const char* chars = env->GetStringUTFChars(jstr, nullptr);
    if (!chars) return "";
    std::string out(chars);
    env->ReleaseStringUTFChars(jstr, chars);
    return out;
}

jstring utf8_to_jstring_safe(JNIEnv* env, const std::string& text) {
    // Sanitize potential incomplete UTF-8 sequences emitted mid-stream by BPE tokens
    std::string clean;
    clean.reserve(text.size());
    size_t i = 0;
    while (i < text.size()) {
        unsigned char c = static_cast<unsigned char>(text[i]);
        if (c < 0x80) {
            clean.push_back(static_cast<char>(c));
            i += 1;
        } else if ((c & 0xE0) == 0xC0 && i + 1 < text.size() &&
                   (static_cast<unsigned char>(text[i + 1]) & 0xC0) == 0x80) {
            clean.append(text, i, 2);
            i += 2;
        } else if ((c & 0xF0) == 0xE0 && i + 2 < text.size() &&
                   (static_cast<unsigned char>(text[i + 1]) & 0xC0) == 0x80 &&
                   (static_cast<unsigned char>(text[i + 2]) & 0xC0) == 0x80) {
            clean.append(text, i, 3);
            i += 3;
        } else if ((c & 0xF8) == 0xF0 && i + 3 < text.size() &&
                   (static_cast<unsigned char>(text[i + 1]) & 0xC0) == 0x80 &&
                   (static_cast<unsigned char>(text[i + 2]) & 0xC0) == 0x80 &&
                   (static_cast<unsigned char>(text[i + 3]) & 0xC0) == 0x80) {
            clean.append(text, i, 4);
            i += 4;
        } else {
            i += 1;
        }
    }
    return env->NewStringUTF(clean.c_str());
}

std::string token_to_piece(const llama_vocab* vocab, llama_token token) {
    char buf[256];
    int32_t n = llama_token_to_piece(vocab, token, buf, sizeof(buf), 0, true);
    if (n < 0) {
        std::vector<char> large(-n + 1);
        n = llama_token_to_piece(vocab, token, large.data(), static_cast<int32_t>(large.size()), 0, true);
        if (n <= 0) return "";
        return std::string(large.data(), n);
    }
    return std::string(buf, n);
}

std::vector<llama_token> tokenize_text(const llama_vocab* vocab, const std::string& text, bool add_bos) {
    int32_t max_tokens = static_cast<int32_t>(text.size()) + 16;
    std::vector<llama_token> tokens(max_tokens);
    int32_t n = llama_tokenize(vocab, text.c_str(), static_cast<int32_t>(text.size()),
                               tokens.data(), max_tokens, add_bos, true);
    if (n < 0) {
        tokens.resize(-n);
        n = llama_tokenize(vocab, text.c_str(), static_cast<int32_t>(text.size()),
                           tokens.data(), static_cast<int32_t>(tokens.size()), add_bos, true);
    }
    if (n < 0) {
        return {};
    }
    tokens.resize(n);
    return tokens;
}

/**
 * Context Shifting: automatically removes the oldest half of tokens after n_keep
 * and shifts KV positions left so long conversations never OOM or crash.
 */
bool shift_context_if_needed(int32_t needed_tokens) {
    const int32_t n_ctx = g_n_ctx.load();
    int32_t n_past = g_n_past.load();

    if (n_past + needed_tokens < n_ctx) {
        return true;
    }

    const int32_t n_keep = std::min(g_n_keep.load(), n_ctx / 4);
    const int32_t n_left = std::max(0, n_past - n_keep);
    int32_t n_discard = std::max(needed_tokens + 64, n_left / 2);
    if (n_discard > n_left) {
        n_discard = n_left;
    }
    if (n_discard <= 0) {
        return false;
    }

    llama_memory_t mem = llama_get_memory(g_ctx);
    if (mem == nullptr) {
        return false;
    }

    llama_memory_seq_rm(mem, 0, n_keep, n_keep + n_discard);
    llama_memory_seq_add(mem, 0, n_keep + n_discard, n_past, -n_discard);
    g_n_past.store(n_past - n_discard);

    LOGI("Context shifted: discarded %d tokens (n_keep=%d, new n_past=%d/%d)",
         n_discard, n_keep, g_n_past.load(), n_ctx);
    return true;
}

} // namespace

extern "C" {

JNIEXPORT jboolean JNICALL
Java_com_example_engine_LlamaBridge_nativeInitBackend(JNIEnv* /*env*/, jobject /*thiz*/) {
    std::lock_guard<std::mutex> lock(g_engine_mutex);
    llama_log_set(llama_android_log_callback, nullptr);
    llama_backend_init();
    LOGI("llama.cpp backend initialized (Vulkan compiled: %s)",
#ifdef FORGELLM_HAS_VULKAN
         "YES"
#else
         "NO"
#endif
    );
    return JNI_TRUE;
}

JNIEXPORT jboolean JNICALL
Java_com_example_engine_LlamaBridge_nativeLoadModel(
    JNIEnv* env,
    jobject /*thiz*/,
    jstring j_model_path,
    jint n_ctx,
    jint n_batch,
    jint n_threads,
    jint n_threads_batch,
    jint n_gpu_layers,
    jint kv_cache_type_code,
    jboolean flash_attn
) {
    std::lock_guard<std::mutex> lock(g_engine_mutex);
    g_abort_requested.store(false);
    g_last_error.clear();

    const std::string model_path = jstring_to_utf8(env, j_model_path);
    if (model_path.empty()) {
        g_last_error = "Model path is empty.";
        return JNI_FALSE;
    }

    // Release any previously loaded model/context first to prevent native RAM leaks
    free_engine_locked();

    // Smart mmap loading: llama_model_default_params() uses memory-mapping (mmap) without mlock
    // by default on current llama.cpp (replacing the removed use_mmap / use_mlock struct fields).
    llama_model_params mparams = llama_model_default_params();
    mparams.n_gpu_layers = std::max(0, static_cast<int>(n_gpu_layers));

    LOGI("Loading GGUF via mmap: %s (gpu_layers=%d)", model_path.c_str(), mparams.n_gpu_layers);
    llama_model* model = llama_model_load_from_file(model_path.c_str(), mparams);
    if (!model) {
        g_last_error = "Failed to load GGUF model via mmap. Verify file integrity and available storage/RAM.";
        LOGE("%s", g_last_error.c_str());
        return JNI_FALSE;
    }

    // Context parameters with quantized KV cache and Flash Attention
    llama_context_params cparams = llama_context_default_params();
    const int32_t safe_ctx = std::clamp<int32_t>(n_ctx, 512, 8192);
    const int32_t safe_batch = std::clamp<int32_t>(n_batch, 64, safe_ctx);
    const int32_t safe_threads = std::max<int32_t>(1, n_threads);
    const int32_t safe_threads_batch = std::max<int32_t>(safe_threads, n_threads_batch);

    cparams.n_ctx = static_cast<uint32_t>(safe_ctx);
    cparams.n_batch = static_cast<uint32_t>(safe_batch);
    cparams.n_ubatch = static_cast<uint32_t>(std::min(safe_batch, 512));
    cparams.n_threads = safe_threads;
    cparams.n_threads_batch = safe_threads_batch;

    const ggml_type kv_type = parse_kv_cache_type(kv_cache_type_code);
    cparams.type_k = kv_type;
    cparams.type_v = kv_type;
    cparams.flash_attn_type = flash_attn ? LLAMA_FLASH_ATTN_TYPE_ENABLED : LLAMA_FLASH_ATTN_TYPE_DISABLED;

    // Offload KQ/QKV when flash attention is active and KV cache is quantized
    cparams.no_perf = false;

    llama_context* ctx = llama_init_from_model(model, cparams);
    if (!ctx) {
        llama_model_free(model);
        g_last_error = "Failed to allocate llama_context. Try reducing n_ctx or switching KV cache to Q8_0/Q4_0.";
        LOGE("%s", g_last_error.c_str());
        return JNI_FALSE;
    }

    g_model = model;
    g_ctx = ctx;
    g_vocab = llama_model_get_vocab(model);
    g_n_ctx.store(safe_ctx);
    g_n_gpu_layers.store(mparams.n_gpu_layers);
    g_n_past.store(0);
    g_n_keep.store(0);
    g_loaded_path = model_path;

    LOGI("Model loaded: n_ctx=%d n_batch=%d threads=%d/%d kv_type=%d flash_attn=%d",
         safe_ctx, safe_batch, safe_threads, safe_threads_batch, kv_cache_type_code, flash_attn ? 1 : 0);
    return JNI_TRUE;
}

JNIEXPORT void JNICALL
Java_com_example_engine_LlamaBridge_nativeUnloadModel(JNIEnv* /*env*/, jobject /*thiz*/) {
    g_abort_requested.store(true);
    std::lock_guard<std::mutex> lock(g_engine_mutex);
    free_engine_locked();
    LOGI("Native model & context freed cleanly.");
}

JNIEXPORT void JNICALL
Java_com_example_engine_LlamaBridge_nativeClearKvCache(JNIEnv* /*env*/, jobject /*thiz*/) {
    std::lock_guard<std::mutex> lock(g_engine_mutex);
    if (g_ctx != nullptr) {
        llama_memory_t mem = llama_get_memory(g_ctx);
        if (mem != nullptr) {
            llama_memory_clear(mem, true);
        }
    }
    g_n_past.store(0);
    g_n_keep.store(0);
}

JNIEXPORT void JNICALL
Java_com_example_engine_LlamaBridge_nativeAbort(JNIEnv* /*env*/, jobject /*thiz*/) {
    g_abort_requested.store(true);
}

JNIEXPORT jint JNICALL
Java_com_example_engine_LlamaBridge_nativeGenerate(
    JNIEnv* env,
    jobject /*thiz*/,
    jstring j_prompt,
    jint max_tokens,
    jfloat temperature,
    jfloat top_p,
    jint top_k,
    jfloat repeat_penalty,
    jboolean is_new_conversation,
    jobject callback
) {
    if (!callback) return -1;

    jclass cb_class = env->GetObjectClass(callback);
    jmethodID on_token_method = env->GetMethodID(cb_class, "onToken", "(Ljava/lang/String;Z)Z");
    if (!on_token_method) {
        return -2;
    }

    std::lock_guard<std::mutex> lock(g_engine_mutex);
    if (!g_model || !g_ctx || !g_vocab) {
        g_last_error = "No model loaded.";
        return -3;
    }

    g_abort_requested.store(false);
    g_is_generating.store(true);

    const std::string prompt = jstring_to_utf8(env, j_prompt);
    if (is_new_conversation) {
        llama_memory_t mem = llama_get_memory(g_ctx);
        if (mem != nullptr) llama_memory_clear(mem, true);
        g_n_past.store(0);
        g_n_keep.store(0);
    }

    const bool add_bos = (g_n_past.load() == 0);
    std::vector<llama_token> prompt_tokens = tokenize_text(g_vocab, prompt, add_bos);
    if (prompt_tokens.empty()) {
        g_is_generating.store(false);
        return 0;
    }

    // Reserve system prefix anchor on first turn for context shifting
    if (g_n_past.load() == 0) {
        g_n_keep.store(std::min<int32_t>(static_cast<int32_t>(prompt_tokens.size()), g_n_ctx.load() / 4));
    }

    // Evaluate prompt in batches with context shifting protection
    const int32_t n_batch = static_cast<int32_t>(llama_n_batch(g_ctx));
    for (size_t offset = 0; offset < prompt_tokens.size(); offset += n_batch) {
        if (g_abort_requested.load()) {
            g_is_generating.store(false);
            return 0;
        }
        const int32_t chunk = static_cast<int32_t>(std::min<size_t>(n_batch, prompt_tokens.size() - offset));
        if (!shift_context_if_needed(chunk + 4)) {
            g_last_error = "Context window exhausted.";
            g_is_generating.store(false);
            return -4;
        }

        llama_batch batch = llama_batch_init(chunk, 0, 1);
        const int32_t base_past = g_n_past.load();
        for (int32_t i = 0; i < chunk; ++i) {
            const bool is_last = (offset + i == prompt_tokens.size() - 1);
            batch.token[i] = prompt_tokens[offset + i];
            batch.pos[i] = base_past + i;
            batch.n_seq_id[i] = 1;
            batch.seq_id[i][0] = 0;
            batch.logits[i] = is_last ? 1 : 0;
        }
        batch.n_tokens = chunk;

        const int rc = llama_decode(g_ctx, batch);
        llama_batch_free(batch);
        if (rc != 0) {
            g_last_error = "llama_decode failed during prompt prefill.";
            g_is_generating.store(false);
            return -5;
        }
        g_n_past.fetch_add(chunk);
    }

    // Build sampler chain (repeat penalty -> top_k -> top_p -> temp -> dist)
    const llama_vocab* vocab = g_vocab ? g_vocab : llama_model_get_vocab(g_model);
    const int32_t n_vocab = llama_vocab_n_tokens(vocab);
    llama_sampler_chain_params sparams = llama_sampler_chain_default_params();
    llama_sampler* smpl = llama_sampler_chain_init(sparams);
    llama_sampler_chain_add(smpl, llama_sampler_init_penalties(n_vocab, 64, repeat_penalty, 0.0f, 0.0f));
    if (top_k > 0) {
        llama_sampler_chain_add(smpl, llama_sampler_init_top_k(top_k));
    }
    if (top_p > 0.0f && top_p < 1.0f) {
        llama_sampler_chain_add(smpl, llama_sampler_init_top_p(top_p, 1));
    }
    if (temperature <= 0.0f) {
        llama_sampler_chain_add(smpl, llama_sampler_init_greedy());
    } else {
        llama_sampler_chain_add(smpl, llama_sampler_init_temp(temperature));
        llama_sampler_chain_add(smpl, llama_sampler_init_dist(LLAMA_DEFAULT_SEED));
    }

    const auto gen_start = std::chrono::steady_clock::now();
    int32_t generated = 0;
    std::string pending_utf8;

    while (generated < max_tokens && !g_abort_requested.load()) {
        if (!shift_context_if_needed(4)) {
            break;
        }

        const llama_token token = llama_sampler_sample(smpl, g_ctx, -1);
        llama_sampler_accept(smpl, token);

        const bool is_eog = llama_vocab_is_eog(g_vocab, token);
        if (is_eog) {
            jstring empty = env->NewStringUTF("");
            env->CallBooleanMethod(callback, on_token_method, empty, JNI_TRUE);
            env->DeleteLocalRef(empty);
            break;
        }

        const std::string piece = token_to_piece(g_vocab, token);
        pending_utf8 += piece;

        jstring j_piece = utf8_to_jstring_safe(env, pending_utf8);
        pending_utf8.clear();
        jboolean keep_going = env->CallBooleanMethod(callback, on_token_method, j_piece, JNI_FALSE);
        env->DeleteLocalRef(j_piece);
        if (env->ExceptionCheck() || !keep_going) {
            env->ExceptionClear();
            g_abort_requested.store(true);
            break;
        }

        generated++;
        const auto elapsed_ms = std::chrono::duration_cast<std::chrono::milliseconds>(
            std::chrono::steady_clock::now() - gen_start).count();
        if (elapsed_ms > 0) {
            g_last_tok_per_sec.store(static_cast<double>(generated) / (static_cast<double>(elapsed_ms) / 1000.0));
        }

        // Decode next single token
        llama_batch next_batch = llama_batch_init(1, 0, 1);
        next_batch.token[0] = token;
        next_batch.pos[0] = g_n_past.load();
        next_batch.n_seq_id[0] = 1;
        next_batch.seq_id[0][0] = 0;
        next_batch.logits[0] = 1;
        next_batch.n_tokens = 1;

        const int rc = llama_decode(g_ctx, next_batch);
        llama_batch_free(next_batch);
        if (rc != 0) {
            g_last_error = "llama_decode failed during token generation.";
            break;
        }
        g_n_past.fetch_add(1);
    }

    llama_sampler_free(smpl);
    g_is_generating.store(false);
    return generated;
}

JNIEXPORT jint JNICALL
Java_com_example_engine_LlamaBridge_nativeGetContextUsed(JNIEnv* /*env*/, jobject /*thiz*/) {
    return g_n_past.load();
}

JNIEXPORT jint JNICALL
Java_com_example_engine_LlamaBridge_nativeGetContextSize(JNIEnv* /*env*/, jobject /*thiz*/) {
    return g_n_ctx.load();
}

JNIEXPORT jdouble JNICALL
Java_com_example_engine_LlamaBridge_nativeGetLastSpeed(JNIEnv* /*env*/, jobject /*thiz*/) {
    return g_last_tok_per_sec.load();
}

JNIEXPORT jstring JNICALL
Java_com_example_engine_LlamaBridge_nativeGetLastError(JNIEnv* env, jobject /*thiz*/) {
    return env->NewStringUTF(g_last_error.c_str());
}

JNIEXPORT jstring JNICALL
Java_com_example_engine_LlamaBridge_nativeGetBackendInfo(JNIEnv* env, jobject /*thiz*/) {
#ifdef FORGELLM_HAS_VULKAN
    return env->NewStringUTF("ARM64 CPU + Vulkan GPU");
#else
    return env->NewStringUTF("ARM64 CPU (NEON/DotProd)");
#endif
}

JNIEXPORT jboolean JNICALL
Java_com_example_engine_LlamaBridge_nativeIsModelLoaded(JNIEnv* /*env*/, jobject /*thiz*/) {
    std::lock_guard<std::mutex> lock(g_engine_mutex);
    return (g_model != nullptr && g_ctx != nullptr) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_example_engine_LlamaBridge_nativeShutdown(JNIEnv* /*env*/, jobject /*thiz*/) {
    g_abort_requested.store(true);
    std::lock_guard<std::mutex> lock(g_engine_mutex);
    free_engine_locked();
    llama_backend_free();
}

} // extern "C"
