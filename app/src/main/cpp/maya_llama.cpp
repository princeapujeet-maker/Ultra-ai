#include <jni.h>
#include <android/log.h>

#include "llama.h"

#include <algorithm>
#include <atomic>
#include <cstdint>
#include <cstring>
#include <mutex>
#include <string>
#include <vector>

#define LOG_TAG "MayaLlamaJNI"
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)

namespace {

struct MayaLlamaHolder {
    std::mutex mutex;
    llama_model * model = nullptr;
    llama_context * ctx = nullptr;
    const llama_vocab * vocab = nullptr;
    int32_t n_threads = 4;
    int32_t n_ctx = 2048;
    std::atomic<bool> abort_flag{false};
    std::string last_error;
};

bool abortCallback(void * user_data) {
    auto * holder = static_cast<MayaLlamaHolder *>(user_data);
    return holder != nullptr && holder->abort_flag.load(std::memory_order_relaxed);
}

std::string jstringToUtf8(JNIEnv * env, jstring jstr) {
    if (!jstr) return "";
    const jsize charLen = env->GetStringLength(jstr);
    if (charLen <= 0) return "";
    const jchar * chars = env->GetStringChars(jstr, nullptr);
    if (!chars) return "";

    std::string out;
    out.reserve(static_cast<size_t>(charLen) * 3);
    for (jsize i = 0; i < charLen; ++i) {
        uint32_t cp = chars[i];
        if (cp >= 0xD800 && cp <= 0xDBFF && (i + 1) < charLen) {
            uint32_t low = chars[i + 1];
            if (low >= 0xDC00 && low <= 0xDFFF) {
                cp = 0x10000 + (((cp - 0xD800) << 10) | (low - 0xDC00));
                ++i;
            }
        }
        if (cp <= 0x7F) {
            out.push_back(static_cast<char>(cp));
        } else if (cp <= 0x7FF) {
            out.push_back(static_cast<char>(0xC0 | ((cp >> 6) & 0x1F)));
            out.push_back(static_cast<char>(0x80 | (cp & 0x3F)));
        } else if (cp <= 0xFFFF) {
            out.push_back(static_cast<char>(0xE0 | ((cp >> 12) & 0x0F)));
            out.push_back(static_cast<char>(0x80 | ((cp >> 6) & 0x3F)));
            out.push_back(static_cast<char>(0x80 | (cp & 0x3F)));
        } else {
            out.push_back(static_cast<char>(0xF0 | ((cp >> 18) & 0x07)));
            out.push_back(static_cast<char>(0x80 | ((cp >> 12) & 0x3F)));
            out.push_back(static_cast<char>(0x80 | ((cp >> 6) & 0x3F)));
            out.push_back(static_cast<char>(0x80 | (cp & 0x3F)));
        }
    }
    env->ReleaseStringChars(jstr, chars);
    return out;
}

jstring utf8ToJstring(JNIEnv * env, const std::string & utf8) {
    if (utf8.empty()) return env->NewStringUTF("");
    std::vector<jchar> utf16;
    utf16.reserve(utf8.size());
    size_t i = 0;
    const size_t n = utf8.size();
    while (i < n) {
        const uint8_t c = static_cast<uint8_t>(utf8[i]);
        uint32_t cp = 0xFFFD;
        size_t adv = 1;
        if (c < 0x80) {
            cp = c;
            adv = 1;
        } else if ((c & 0xE0) == 0xC0 && i + 1 < n) {
            cp = ((c & 0x1F) << 6) | (static_cast<uint8_t>(utf8[i + 1]) & 0x3F);
            adv = 2;
        } else if ((c & 0xF0) == 0xE0 && i + 2 < n) {
            cp = ((c & 0x0F) << 12) |
                 ((static_cast<uint8_t>(utf8[i + 1]) & 0x3F) << 6) |
                 (static_cast<uint8_t>(utf8[i + 2]) & 0x3F);
            adv = 3;
        } else if ((c & 0xF8) == 0xF0 && i + 3 < n) {
            cp = ((c & 0x07) << 18) |
                 ((static_cast<uint8_t>(utf8[i + 1]) & 0x3F) << 12) |
                 ((static_cast<uint8_t>(utf8[i + 2]) & 0x3F) << 6) |
                 (static_cast<uint8_t>(utf8[i + 3]) & 0x3F);
            adv = 4;
        }
        i += adv;
        if (cp <= 0xFFFF) {
            utf16.push_back(static_cast<jchar>(cp));
        } else {
            cp -= 0x10000;
            utf16.push_back(static_cast<jchar>(0xD800 + (cp >> 10)));
            utf16.push_back(static_cast<jchar>(0xDC00 + (cp & 0x3FF)));
        }
    }
    return env->NewString(utf16.data(), static_cast<jsize>(utf16.size()));
}

size_t utf8CompletePrefixLength(const std::string & buf) {
    if (buf.empty()) return 0;
    size_t i = 0;
    const size_t n = buf.size();
    while (i < n) {
        const uint8_t c = static_cast<uint8_t>(buf[i]);
        size_t need = 1;
        if (c < 0x80) need = 1;
        else if ((c & 0xE0) == 0xC0) need = 2;
        else if ((c & 0xF0) == 0xE0) need = 3;
        else if ((c & 0xF8) == 0xF0) need = 4;
        else need = 1;
        if (i + need > n) break;
        i += need;
    }
    return i;
}

std::string buildChatMlPrompt(
    const llama_model * model,
    const std::string & systemPrompt,
    const std::vector<std::pair<std::string, std::string>> & history,
    const std::string & userPrompt
) {
    std::vector<llama_chat_message> msgs;
    std::vector<std::string> storage;
    storage.reserve(history.size() * 2 + 4);

    if (!systemPrompt.empty()) {
        msgs.push_back({"system", systemPrompt.c_str()});
    }
    for (const auto & item : history) {
        storage.push_back(item.first);
        storage.push_back(item.second);
    }
    for (size_t i = 0; i + 1 < storage.size(); i += 2) {
        msgs.push_back({storage[i].c_str(), storage[i + 1].c_str()});
    }
    msgs.push_back({"user", userPrompt.c_str()});

    const char * tmpl = llama_model_chat_template(model, nullptr);
    if (tmpl != nullptr) {
        size_t estSize = systemPrompt.size() + userPrompt.size() + 256;
        for (const auto & item : history) {
            estSize += item.second.size() + 48;
        }
        std::vector<char> formatted(estSize * 2, '\0');
        int32_t written = llama_chat_apply_template(
            tmpl,
            msgs.data(),
            msgs.size(),
            true,
            formatted.data(),
            static_cast<int32_t>(formatted.size())
        );
        if (written > static_cast<int32_t>(formatted.size())) {
            formatted.resize(static_cast<size_t>(written) + 8);
            written = llama_chat_apply_template(
                tmpl,
                msgs.data(),
                msgs.size(),
                true,
                formatted.data(),
                static_cast<int32_t>(formatted.size())
            );
        }
        if (written > 0) {
            return std::string(formatted.data(), static_cast<size_t>(written));
        }
    }

    // Fallback ChatML format compatible with Qwen3
    std::string fallback;
    if (!systemPrompt.empty()) {
        fallback += "<|im_start|>system\n" + systemPrompt + "<|im_end|>\n";
    }
    for (const auto & item : history) {
        fallback += "<|im_start|>" + item.first + "\n" + item.second + "<|im_end|>\n";
    }
    fallback += "<|im_start|>user\n" + userPrompt + "<|im_end|>\n<|im_start|>assistant\n";
    return fallback;
}

std::once_flag g_backendOnce;

} // namespace

extern "C" {

JNIEXPORT void JNICALL
Java_com_example_ai_local_LlamaNativeBridge_nativeInitBackend(JNIEnv * /*env*/, jclass /*clazz*/) {
    std::call_once(g_backendOnce, []() {
        llama_backend_init();
        LOGI("llama_backend_init completed");
    });
}

JNIEXPORT jlong JNICALL
Java_com_example_ai_local_LlamaNativeBridge_nativeLoadModel(
    JNIEnv * env,
    jclass /*clazz*/,
    jstring modelPath,
    jint nThreads,
    jint nCtx
) {
    std::call_once(g_backendOnce, []() {
        llama_backend_init();
    });

    const std::string path = jstringToUtf8(env, modelPath);
    if (path.empty()) {
        return 0L;
    }

    auto * holder = new MayaLlamaHolder();
    holder->n_threads = std::max<int32_t>(1, std::min<int32_t>(8, nThreads));
    holder->n_ctx = std::max<int32_t>(512, std::min<int32_t>(4096, nCtx));

    llama_model_params mparams = llama_model_default_params();
    mparams.n_gpu_layers = 0;

    holder->model = llama_model_load_from_file(path.c_str(), mparams);
    if (!holder->model) {
        LOGE("Failed to load GGUF model at %s", path.c_str());
        delete holder;
        return 0L;
    }

    holder->vocab = llama_model_get_vocab(holder->model);

    llama_context_params cparams = llama_context_default_params();
    cparams.n_ctx = static_cast<uint32_t>(holder->n_ctx);
    cparams.n_batch = 512;
    cparams.n_ubatch = 256;
    cparams.n_threads = holder->n_threads;
    cparams.n_threads_batch = holder->n_threads;
    cparams.no_perf = true;
    cparams.abort_callback = abortCallback;
    cparams.abort_callback_data = holder;

    holder->ctx = llama_init_from_model(holder->model, cparams);
    if (!holder->ctx) {
        LOGE("Failed to create llama_context for %s", path.c_str());
        llama_model_free(holder->model);
        delete holder;
        return 0L;
    }

    LOGI("Loaded Qwen3/GGUF model %s (ctx=%d threads=%d)", path.c_str(), holder->n_ctx, holder->n_threads);
    return reinterpret_cast<jlong>(holder);
}

JNIEXPORT void JNICALL
Java_com_example_ai_local_LlamaNativeBridge_nativeUnloadModel(JNIEnv * /*env*/, jclass /*clazz*/, jlong handle) {
    auto * holder = reinterpret_cast<MayaLlamaHolder *>(handle);
    if (!holder) return;
    holder->abort_flag.store(true);
    std::lock_guard<std::mutex> lock(holder->mutex);
    if (holder->ctx) {
        llama_free(holder->ctx);
        holder->ctx = nullptr;
    }
    if (holder->model) {
        llama_model_free(holder->model);
        holder->model = nullptr;
    }
    delete holder;
}

JNIEXPORT jstring JNICALL
Java_com_example_ai_local_LlamaNativeBridge_nativeGenerate(
    JNIEnv * env,
    jclass /*clazz*/,
    jlong handle,
    jstring jSystemPrompt,
    jobjectArray jRoles,
    jobjectArray jContents,
    jstring jUserPrompt,
    jfloat temperature,
    jint maxTokens,
    jobject callback
) {
    auto * holder = reinterpret_cast<MayaLlamaHolder *>(handle);
    if (!holder) {
        return utf8ToJstring(env, "");
    }

    std::lock_guard<std::mutex> lock(holder->mutex);
    holder->abort_flag.store(false);
    holder->last_error.clear();

    if (!holder->model || !holder->ctx || !holder->vocab) {
        holder->last_error = "Model context is not initialized";
        return utf8ToJstring(env, "");
    }

    const std::string systemPrompt = jstringToUtf8(env, jSystemPrompt);
    const std::string userPrompt = jstringToUtf8(env, jUserPrompt);
    std::vector<std::pair<std::string, std::string>> history;

    if (jRoles && jContents) {
        const jsize len = std::min(env->GetArrayLength(jRoles), env->GetArrayLength(jContents));
        for (jsize i = 0; i < len; ++i) {
            auto rObj = static_cast<jstring>(env->GetObjectArrayElement(jRoles, i));
            auto cObj = static_cast<jstring>(env->GetObjectArrayElement(jContents, i));
            history.emplace_back(jstringToUtf8(env, rObj), jstringToUtf8(env, cObj));
            if (rObj) env->DeleteLocalRef(rObj);
            if (cObj) env->DeleteLocalRef(cObj);
        }
    }

    llama_memory_clear(llama_get_memory(holder->ctx), true);

    const std::string formattedPrompt = buildChatMlPrompt(holder->model, systemPrompt, history, userPrompt);

    int32_t maxPromptTokens = static_cast<int32_t>(formattedPrompt.size()) + 16;
    std::vector<llama_token> promptTokens(static_cast<size_t>(maxPromptTokens));
    int32_t nPromptTokens = llama_tokenize(
        holder->vocab,
        formattedPrompt.c_str(),
        static_cast<int32_t>(formattedPrompt.size()),
        promptTokens.data(),
        maxPromptTokens,
        true,
        true
    );
    if (nPromptTokens < 0) {
        maxPromptTokens = -nPromptTokens + 8;
        promptTokens.resize(static_cast<size_t>(maxPromptTokens));
        nPromptTokens = llama_tokenize(
            holder->vocab,
            formattedPrompt.c_str(),
            static_cast<int32_t>(formattedPrompt.size()),
            promptTokens.data(),
            maxPromptTokens,
            true,
            true
        );
    }
    if (nPromptTokens <= 0) {
        holder->last_error = "Prompt tokenization failed";
        return utf8ToJstring(env, "");
    }
    promptTokens.resize(static_cast<size_t>(nPromptTokens));

    const int32_t reservedOut = std::min<int32_t>(std::max<int32_t>(64, maxTokens), holder->n_ctx / 2);
    const int32_t maxAllowedPrompt = std::max<int32_t>(128, holder->n_ctx - reservedOut);
    if (static_cast<int32_t>(promptTokens.size()) > maxAllowedPrompt) {
        const size_t drop = promptTokens.size() - static_cast<size_t>(maxAllowedPrompt);
        promptTokens.erase(promptTokens.begin(), promptTokens.begin() + static_cast<ptrdiff_t>(drop));
    }

    const int32_t batchLimit = 512;
    for (int32_t offset = 0; offset < static_cast<int32_t>(promptTokens.size()); offset += batchLimit) {
        if (holder->abort_flag.load()) {
            holder->last_error = "Aborted";
            return utf8ToJstring(env, "");
        }
        const int32_t chunk = std::min<int32_t>(batchLimit, static_cast<int32_t>(promptTokens.size()) - offset);
        llama_batch batch = llama_batch_get_one(promptTokens.data() + offset, chunk);
        const int32_t rc = llama_decode(holder->ctx, batch);
        if (rc != 0) {
            holder->last_error = "Prompt decode failed (code=" + std::to_string(rc) + ")";
            return utf8ToJstring(env, "");
        }
    }

    auto sparams = llama_sampler_chain_default_params();
    sparams.no_perf = true;
    llama_sampler * smpl = llama_sampler_chain_init(sparams);
    llama_sampler_chain_add(smpl, llama_sampler_init_top_k(40));
    llama_sampler_chain_add(smpl, llama_sampler_init_top_p(0.90f, 1));
    llama_sampler_chain_add(smpl, llama_sampler_init_min_p(0.05f, 1));
    llama_sampler_chain_add(
        smpl,
        llama_sampler_init_penalties(llama_vocab_n_tokens(holder->vocab), 64, 1.08f, 0.0f, 0.0f)
    );
    if (temperature <= 0.05f) {
        llama_sampler_chain_add(smpl, llama_sampler_init_greedy());
    } else {
        llama_sampler_chain_add(smpl, llama_sampler_init_temp(temperature));
        llama_sampler_chain_add(smpl, llama_sampler_init_dist(LLAMA_DEFAULT_SEED));
    }

    jmethodID onTokenMethod = nullptr;
    if (callback != nullptr) {
        jclass cbClass = env->GetObjectClass(callback);
        if (cbClass != nullptr) {
            onTokenMethod = env->GetMethodID(cbClass, "onToken", "(Ljava/lang/String;)V");
            env->DeleteLocalRef(cbClass);
        }
    }

    std::string fullOutput;
    std::string pendingUtf8;
    const int32_t tokenBudget = std::min<int32_t>(
        std::max<int32_t>(32, maxTokens),
        std::max<int32_t>(32, holder->n_ctx - static_cast<int32_t>(promptTokens.size()) - 4)
    );

    for (int32_t step = 0; step < tokenBudget; ++step) {
        if (holder->abort_flag.load()) {
            break;
        }
        const llama_token nextToken = llama_sampler_sample(smpl, holder->ctx, -1);
        if (llama_vocab_is_eog(holder->vocab, nextToken)) {
            break;
        }
        llama_sampler_accept(smpl, nextToken);

        char pieceBuf[256];
        const int32_t nPiece = llama_token_to_piece(
            holder->vocab,
            nextToken,
            pieceBuf,
            sizeof(pieceBuf),
            0,
            false
        );
        if (nPiece > 0) {
            fullOutput.append(pieceBuf, static_cast<size_t>(nPiece));
            pendingUtf8.append(pieceBuf, static_cast<size_t>(nPiece));
            const size_t validLen = utf8CompletePrefixLength(pendingUtf8);
            if (validLen > 0 && callback != nullptr && onTokenMethod != nullptr) {
                std::string chunk = pendingUtf8.substr(0, validLen);
                pendingUtf8.erase(0, validLen);
                jstring jChunk = utf8ToJstring(env, chunk);
                env->CallVoidMethod(callback, onTokenMethod, jChunk);
                env->DeleteLocalRef(jChunk);
                if (env->ExceptionCheck()) {
                    env->ExceptionClear();
                    break;
                }
            }
        }

        llama_token tok = nextToken;
        llama_batch nextBatch = llama_batch_get_one(&tok, 1);
        const int32_t decRc = llama_decode(holder->ctx, nextBatch);
        if (decRc != 0) {
            holder->last_error = "Token decode interrupted (code=" + std::to_string(decRc) + ")";
            break;
        }
    }

    if (!pendingUtf8.empty() && callback != nullptr && onTokenMethod != nullptr) {
        jstring jTail = utf8ToJstring(env, pendingUtf8);
        env->CallVoidMethod(callback, onTokenMethod, jTail);
        env->DeleteLocalRef(jTail);
        if (env->ExceptionCheck()) {
            env->ExceptionClear();
        }
    }

    llama_sampler_free(smpl);
    return utf8ToJstring(env, fullOutput);
}

JNIEXPORT void JNICALL
Java_com_example_ai_local_LlamaNativeBridge_nativeAbort(JNIEnv * /*env*/, jclass /*clazz*/, jlong handle) {
    auto * holder = reinterpret_cast<MayaLlamaHolder *>(handle);
    if (holder) {
        holder->abort_flag.store(true);
    }
}

JNIEXPORT jstring JNICALL
Java_com_example_ai_local_LlamaNativeBridge_nativeGetLastError(JNIEnv * env, jclass /*clazz*/, jlong handle) {
    auto * holder = reinterpret_cast<MayaLlamaHolder *>(handle);
    if (!holder) return utf8ToJstring(env, "");
    return utf8ToJstring(env, holder->last_error);
}

JNIEXPORT jstring JNICALL
Java_com_example_ai_local_LlamaNativeBridge_nativeGetSystemInfo(JNIEnv * env, jclass /*clazz*/) {
    const char * ver = llama_version();
    std::string info = std::string("llama.cpp ") + (ver ? ver : "native");
    return utf8ToJstring(env, info);
}

} // extern "C"
