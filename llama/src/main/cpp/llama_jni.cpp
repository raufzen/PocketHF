#include <android/log.h>
#include <jni.h>
#include <algorithm>
#include <cmath>
#include <sstream>
#include <string>
#include <unistd.h>
#include <vector>

#include "logging.h"
#include "chat.h"
#include "common.h"
#include "llama.h"
#include "sampling.h"

constexpr int N_THREADS_MIN       = 2;
constexpr int N_THREADS_MAX       = 6;
constexpr int N_THREADS_HEADROOM  = 2;

constexpr int DEFAULT_CONTEXT_SIZE = 2048;
constexpr int OVERFLOW_HEADROOM    = 8;
constexpr int BATCH_SIZE           = 256;

constexpr const char *ROLE_SYSTEM    = "system";
constexpr const char *ROLE_USER      = "user";
constexpr const char *ROLE_ASSISTANT = "assistant";

static llama_model             *g_model          = nullptr;
static llama_context           *g_context        = nullptr;
static common_batch             g_batch;
static common_chat_templates_ptr g_chat_templates;
static common_sampler          *g_sampler        = nullptr;

static int                      g_n_ctx          = DEFAULT_CONTEXT_SIZE;
static std::vector<common_chat_msg> g_chat_msgs;
static llama_pos                g_system_prompt_pos = 0;
static llama_pos                g_current_pos       = 0;
static llama_pos                g_stop_gen_pos      = 0;
static std::string              g_cached_token_chars;
static std::ostringstream       g_assistant_ss;
static bool                     g_assistant_committed = false;

static void reset_short_term_states() {
    g_stop_gen_pos = 0;
    g_cached_token_chars.clear();
    g_assistant_ss.str("");
    g_assistant_ss.clear();
    g_assistant_committed = false;
}

static void reset_long_term_states(const bool clear_kv_cache = true) {
    g_chat_msgs.clear();
    g_system_prompt_pos = 0;
    g_current_pos = 0;
    if (clear_kv_cache && g_context != nullptr) {
        llama_memory_clear(llama_get_memory(g_context), false);
    }
}

static void shift_context() {
    if (!g_context) return;
    const int n_discard = std::max(1, (g_current_pos - g_system_prompt_pos) / 2);
    LOGi("%s: Discarding %d tokens from KV cache", __func__, n_discard);
    llama_memory_seq_rm(
            llama_get_memory(g_context),
            0,
            g_system_prompt_pos,
            g_system_prompt_pos + n_discard
    );
    llama_memory_seq_add(
            llama_get_memory(g_context),
            0,
            g_system_prompt_pos + n_discard,
            g_current_pos,
            -n_discard
    );
    g_current_pos = std::max(g_system_prompt_pos, g_current_pos - n_discard);
    LOGi("%s: Context shift complete, current_pos=%d", __func__, g_current_pos);
}

static std::string format_fallback_chatml(const std::string &role, const std::string &content, bool add_ass) {
    std::ostringstream ss;
    ss << "<|im_start|>" << role << "\n" << content << "<|im_end|>\n";
    if (add_ass) {
        ss << "<|im_start|>assistant\n";
    }
    return ss.str();
}

static std::string chat_add_and_format(const std::string &role, const std::string &content, bool add_ass) {
    common_chat_msg new_msg;
    new_msg.role = role;
    new_msg.content = content;
    const bool has_template = g_chat_templates && common_chat_templates_was_explicit(g_chat_templates.get());
    std::string formatted;
    if (has_template) {
        formatted = common_chat_format_single(
                g_chat_templates.get(), g_chat_msgs, new_msg, add_ass, /* use_jinja */ false);
    } else {
        formatted = format_fallback_chatml(role, content, add_ass);
    }
    g_chat_msgs.push_back(std::move(new_msg));
    return formatted;
}

static int decode_tokens_in_batches(
        llama_context *context,
        common_batch &batch,
        const llama_tokens &tokens,
        const bool compute_last_logit = false) {
    for (int i = 0; i < (int) tokens.size(); i += BATCH_SIZE) {
        const int cur_batch_size = std::min((int) tokens.size() - i, BATCH_SIZE);
        if (g_current_pos + cur_batch_size >= g_n_ctx - OVERFLOW_HEADROOM) {
            shift_context();
        }
        batch.clear();
        for (int j = 0; j < cur_batch_size; j++) {
            const llama_token token_id = tokens[i + j];
            const bool want_logit = compute_last_logit && (i + j == (int) tokens.size() - 1);
            batch.add(token_id, g_current_pos + j, 0, want_logit);
        }
        const int decode_result = llama_process(context, LLAMA_PROCESS_TYPE_DECODE, batch.get());
        if (decode_result != 0) {
            LOGe("%s: llama_process failed with %d", __func__, decode_result);
            return 1;
        }
        g_current_pos += cur_batch_size;
    }
    return 0;
}

static common_sampler *new_sampler(float temp, float top_p) {
    common_params_sampling sparams;
    sparams.temp = temp;
    sparams.top_p = top_p;
    return common_sampler_init(g_model, sparams);
}

static bool is_valid_utf8(const char *string) {
    if (!string) { return true; }
    const auto *bytes = (const unsigned char *) string;
    int num = 0;
    while (*bytes != 0x00) {
        if ((*bytes & 0x80) == 0x00) num = 1;
        else if ((*bytes & 0xE0) == 0xC0) num = 2;
        else if ((*bytes & 0xF0) == 0xE0) num = 3;
        else if ((*bytes & 0xF8) == 0xF0) num = 4;
        else return false;
        bytes += 1;
        for (int i = 1; i < num; ++i) {
            if ((*bytes & 0xC0) != 0x80) return false;
            bytes += 1;
        }
    }
    return true;
}

extern "C"
JNIEXPORT void JNICALL
Java_com_localhf_llama_internal_LlamaEngineImpl_nativeInit(JNIEnv *env, jobject /*unused*/, jstring nativeLibDir) {
    llama_log_set(llama_android_log_callback, nullptr);
    const auto *path_to_backend = env->GetStringUTFChars(nativeLibDir, nullptr);
    if (!path_to_backend) {
        LOGe("GetStringUTFChars failed for nativeLibDir");
        return;
    }
    LOGi("Loading GGML backends from %s", path_to_backend);
    ggml_backend_load_all_from_path(path_to_backend);
    env->ReleaseStringUTFChars(nativeLibDir, path_to_backend);
    llama_backend_init();
    LOGi("Llama backend initialized.");
}

extern "C"
JNIEXPORT jint JNICALL
Java_com_localhf_llama_internal_LlamaEngineImpl_nativeLoadModel(JNIEnv *env, jobject /*unused*/, jstring jmodel_path) {
    if (g_model != nullptr) {
        LOGw("Unloading previously loaded model before loading new one");
        reset_long_term_states(false);
        reset_short_term_states();
        if (g_sampler) { common_sampler_free(g_sampler); g_sampler = nullptr; }
        g_chat_templates.reset();
        g_batch = common_batch();
        if (g_context) { llama_free(g_context); g_context = nullptr; }
        llama_model_free(g_model);
        g_model = nullptr;
    }

    llama_model_params model_params = llama_model_default_params();
    model_params.n_gpu_layers = 0; // Keep weights on CPU/NEON mmap to prevent mobile GPU driver OOM crashes
    const auto *model_path = env->GetStringUTFChars(jmodel_path, nullptr);
    if (!model_path) {
        LOGe("GetStringUTFChars failed for jmodel_path");
        return 1;
    }
    LOGi("Loading GGUF model (mmap=true, ngl=0): %s", model_path);
    auto *model = llama_model_load_from_file(model_path, model_params);
    env->ReleaseStringUTFChars(jmodel_path, model_path);
    if (!model) {
        LOGe("Failed to load model");
        return 1;
    }
    g_model = model;
    return 0;
}

extern "C"
JNIEXPORT jint JNICALL
Java_com_localhf_llama_internal_LlamaEngineImpl_nativePrepare(
        JNIEnv * /*env*/,
        jobject /*unused*/,
        jint requested_ctx,
        jint requested_threads,
        jfloat temp,
        jfloat top_p) {
    if (!g_model) {
        LOGe("%s: model is null", __func__);
        return 1;
    }

    const int cpu_cores = std::max(1, (int) sysconf(_SC_NPROCESSORS_ONLN));
    const int n_threads = (requested_threads > 0)
            ? std::min(requested_threads, cpu_cores)
            : std::max(N_THREADS_MIN, std::min(N_THREADS_MAX, cpu_cores - N_THREADS_HEADROOM));

    const int trained_ctx = llama_model_n_ctx_train(g_model);
    int target_ctx = std::max(512, (int) requested_ctx);
    if (trained_ctx > 0 && target_ctx > trained_ctx) {
        target_ctx = std::max(512, trained_ctx);
    }

    llama_context_params ctx_params = llama_context_default_params();
    ctx_params.n_batch = BATCH_SIZE;
    ctx_params.n_ubatch = BATCH_SIZE;
    ctx_params.n_threads = n_threads;
    ctx_params.n_threads_batch = n_threads;
    ctx_params.type_k = GGML_TYPE_Q8_0;
    ctx_params.type_v = GGML_TYPE_Q8_0;
    ctx_params.offload_kqv = false;
    ctx_params.op_offload = false;
    ctx_params.swa_full = false; // Prevent Gemma-2 / SWA models from allocating huge full-context KV buffers

    llama_context *context = nullptr;
    int attempt_ctx = target_ctx;
    while (attempt_ctx >= 512) {
        ctx_params.n_ctx = attempt_ctx;
        context = llama_init_from_model(g_model, ctx_params);
        if (context != nullptr) {
            break;
        }
        LOGw("%s: llama_init_from_model failed at n_ctx=%d, retrying smaller context", __func__, attempt_ctx);
        if (attempt_ctx == 512) break;
        attempt_ctx = std::max(512, attempt_ctx / 2);
    }
    if (!context) {
        LOGe("%s: llama_init_from_model returned null even at minimum context", __func__);
        return 2;
    }

    g_context = context;
    g_n_ctx = (int) llama_n_ctx(g_context);
    g_batch = common_batch(g_context);
    g_chat_templates = common_chat_templates_init(g_model, "");
    g_sampler = new_sampler(temp, top_p);

    reset_long_term_states(false);
    reset_short_term_states();
    LOGi("Context prepared: n_ctx=%d, threads=%d", g_n_ctx, n_threads);
    return 0;
}

extern "C"
JNIEXPORT void JNICALL
Java_com_localhf_llama_internal_LlamaEngineImpl_nativeUpdateSampler(
        JNIEnv * /*env*/,
        jobject /*unused*/,
        jfloat temp,
        jfloat top_p) {
    if (g_sampler) {
        common_sampler_free(g_sampler);
        g_sampler = nullptr;
    }
    if (g_model) {
        g_sampler = new_sampler(temp, top_p);
    }
}

extern "C"
JNIEXPORT jstring JNICALL
Java_com_localhf_llama_internal_LlamaEngineImpl_nativeSystemInfo(JNIEnv *env, jobject /*unused*/) {
    return env->NewStringUTF(llama_print_system_info());
}

extern "C"
JNIEXPORT void JNICALL
Java_com_localhf_llama_internal_LlamaEngineImpl_nativeResetChat(JNIEnv * /*env*/, jobject /*unused*/) {
    reset_long_term_states(true);
    reset_short_term_states();
}

extern "C"
JNIEXPORT jint JNICALL
Java_com_localhf_llama_internal_LlamaEngineImpl_nativeProcessSystemPrompt(
        JNIEnv *env,
        jobject /*unused*/,
        jstring jsystem_prompt) {
    if (!g_context || !g_model) return 1;
    reset_long_term_states(true);
    reset_short_term_states();

    const auto *system_prompt = env->GetStringUTFChars(jsystem_prompt, nullptr);
    const std::string prompt_str = system_prompt ? system_prompt : "";
    env->ReleaseStringUTFChars(jsystem_prompt, system_prompt);

    if (prompt_str.empty()) {
        g_system_prompt_pos = 0;
        return 0;
    }

    const std::string formatted = chat_add_and_format(ROLE_SYSTEM, prompt_str, false);
    const auto tokens = common_tokenize(g_context, formatted, true, true);
    const int max_tokens = g_n_ctx - OVERFLOW_HEADROOM;
    if ((int) tokens.size() > max_tokens) {
        LOGe("System prompt exceeds context window (%d > %d)", (int) tokens.size(), max_tokens);
        return 2;
    }

    if (decode_tokens_in_batches(g_context, g_batch, tokens, false) != 0) {
        return 3;
    }
    g_system_prompt_pos = g_current_pos;
    return 0;
}

extern "C"
JNIEXPORT jint JNICALL
Java_com_localhf_llama_internal_LlamaEngineImpl_nativeReplayMessage(
        JNIEnv *env,
        jobject /*unused*/,
        jstring jrole,
        jstring jcontent) {
    if (!g_context || !g_model) return 1;

    const auto *c_role = env->GetStringUTFChars(jrole, nullptr);
    const auto *c_content = env->GetStringUTFChars(jcontent, nullptr);
    const std::string role = c_role ? c_role : ROLE_USER;
    const std::string content = c_content ? c_content : "";
    env->ReleaseStringUTFChars(jrole, c_role);
    env->ReleaseStringUTFChars(jcontent, c_content);

    const std::string formatted = chat_add_and_format(role, content, false);
    auto tokens = common_tokenize(g_context, formatted, g_current_pos == 0, true);
    const int max_batch_size = g_n_ctx - OVERFLOW_HEADROOM;
    if ((int) tokens.size() > max_batch_size) {
        tokens.resize(max_batch_size);
    }

    if (decode_tokens_in_batches(g_context, g_batch, tokens, false) != 0) {
        return 2;
    }
    return 0;
}

extern "C"
JNIEXPORT jint JNICALL
Java_com_localhf_llama_internal_LlamaEngineImpl_nativeProcessUserPrompt(
        JNIEnv *env,
        jobject /*unused*/,
        jstring juser_prompt,
        jint n_predict) {
    if (!g_context || !g_model) return 1;
    reset_short_term_states();

    const auto *c_prompt = env->GetStringUTFChars(juser_prompt, nullptr);
    const std::string prompt_str = c_prompt ? c_prompt : "";
    env->ReleaseStringUTFChars(juser_prompt, c_prompt);

    const std::string formatted = chat_add_and_format(ROLE_USER, prompt_str, true);
    auto tokens = common_tokenize(g_context, formatted, g_current_pos == 0, true);

    const int max_tokens = g_n_ctx - OVERFLOW_HEADROOM;
    if ((int) tokens.size() > max_tokens) {
        tokens.resize(max_tokens);
    }

    if (decode_tokens_in_batches(g_context, g_batch, tokens, true) != 0) {
        return 2;
    }

    g_stop_gen_pos = g_current_pos + std::max(1, (int) n_predict);
    return 0;
}

extern "C"
JNIEXPORT jstring JNICALL
Java_com_localhf_llama_internal_LlamaEngineImpl_nativeGenerateNextToken(
        JNIEnv *env,
        jobject /*unused*/) {
    if (!g_context || !g_model || !g_sampler) return nullptr;

    if (g_current_pos >= g_n_ctx - OVERFLOW_HEADROOM) {
        const int before = g_current_pos;
        shift_context();
        const int shifted = before - g_current_pos;
        g_stop_gen_pos = std::max(g_current_pos + 1, g_stop_gen_pos - shifted);
    }

    if (g_current_pos >= g_stop_gen_pos) {
        if (!g_assistant_committed && !g_assistant_ss.str().empty()) {
            chat_add_and_format(ROLE_ASSISTANT, g_assistant_ss.str(), false);
            g_assistant_committed = true;
        }
        return nullptr;
    }

    const auto new_token_id = common_sampler_sample(g_sampler, g_context, -1);
    common_sampler_accept(g_sampler, new_token_id, true);

    g_batch.clear();
    g_batch.add(new_token_id, g_current_pos, 0, true);
    if (llama_process(g_context, LLAMA_PROCESS_TYPE_DECODE, g_batch.get()) != 0) {
        LOGe("%s: llama_process failed during generation", __func__);
        return nullptr;
    }
    g_current_pos++;

    if (llama_vocab_is_eog(llama_model_get_vocab(g_model), new_token_id)) {
        if (!g_assistant_committed) {
            chat_add_and_format(ROLE_ASSISTANT, g_assistant_ss.str(), false);
            g_assistant_committed = true;
        }
        return nullptr;
    }

    const auto new_token_chars = common_token_to_piece(g_context, new_token_id);
    g_cached_token_chars += new_token_chars;

    if (is_valid_utf8(g_cached_token_chars.c_str())) {
        // Convert standard UTF-8 to UTF-16 so 4-byte emojis (> U+FFFF) don't crash ART's NewStringUTF
        std::vector<jchar> utf16;
        const auto *s = reinterpret_cast<const unsigned char *>(g_cached_token_chars.data());
        const size_t len = g_cached_token_chars.size();
        utf16.reserve(len);
        size_t i = 0;
        while (i < len) {
            uint32_t cp = 0;
            if ((s[i] & 0x80) == 0) {
                cp = s[i++];
            } else if ((s[i] & 0xE0) == 0xC0 && i + 1 < len) {
                cp = ((s[i] & 0x1F) << 6) | (s[i + 1] & 0x3F);
                i += 2;
            } else if ((s[i] & 0xF0) == 0xE0 && i + 2 < len) {
                cp = ((s[i] & 0x0F) << 12) | ((s[i + 1] & 0x3F) << 6) | (s[i + 2] & 0x3F);
                i += 3;
            } else if ((s[i] & 0xF8) == 0xF0 && i + 3 < len) {
                cp = ((s[i] & 0x07) << 18) | ((s[i + 1] & 0x3F) << 12) | ((s[i + 2] & 0x3F) << 6) | (s[i + 3] & 0x3F);
                i += 4;
            } else {
                cp = 0xFFFD;
                ++i;
            }
            if (cp <= 0xFFFF) {
                utf16.push_back(static_cast<jchar>(cp));
            } else {
                cp -= 0x10000;
                utf16.push_back(static_cast<jchar>(0xD800 | (cp >> 10)));
                utf16.push_back(static_cast<jchar>(0xDC00 | (cp & 0x3FF)));
            }
        }
        jstring result = env->NewString(utf16.data(), static_cast<jsize>(utf16.size()));
        g_assistant_ss << g_cached_token_chars;
        g_cached_token_chars.clear();
        return result;
    }
    return env->NewStringUTF("");
}

extern "C"
JNIEXPORT void JNICALL
Java_com_localhf_llama_internal_LlamaEngineImpl_nativeFinishGeneration(
        JNIEnv * /*env*/,
        jobject /*unused*/) {
    if (!g_assistant_committed && !g_assistant_ss.str().empty() && g_model) {
        chat_add_and_format(ROLE_ASSISTANT, g_assistant_ss.str(), false);
        g_assistant_committed = true;
    }
    reset_short_term_states();
}

extern "C"
JNIEXPORT void JNICALL
Java_com_localhf_llama_internal_LlamaEngineImpl_nativeUnload(JNIEnv * /*env*/, jobject /*unused*/) {
    reset_long_term_states(true);
    reset_short_term_states();

    if (g_sampler) {
        common_sampler_free(g_sampler);
        g_sampler = nullptr;
    }
    g_chat_templates.reset();
    g_batch = common_batch();
    if (g_context) {
        llama_free(g_context);
        g_context = nullptr;
    }
    if (g_model) {
        llama_model_free(g_model);
        g_model = nullptr;
    }
}

extern "C"
JNIEXPORT void JNICALL
Java_com_localhf_llama_internal_LlamaEngineImpl_nativeShutdown(JNIEnv * /*env*/, jobject /*unused*/) {
    llama_backend_free();
}
