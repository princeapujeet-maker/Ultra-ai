package com.example.ai.providers

import com.example.security.ProviderKeyConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

open class OpenAiStyleChatClient(
    protected val targetProviderId: AiProviderId,
    private val defaultBaseUrl: String,
    private val httpClient: OkHttpClient
) : OnlineTextProviderAdapter {

    override val providerId: AiProviderId
        get() = targetProviderId

    protected fun resolveEndpointAndHeaders(config: ProviderKeyConfig): Triple<String, String, String> {
        val key = config.apiKey.trim()
        if (key.isBlank()) {
            throw ProviderCallException(
                targetProviderId,
                ProviderFailureReason.NO_CREDENTIALS,
                0,
                "${targetProviderId.displayNameBn} API Key সেট করা নেই।"
            )
        }
        val rawBase = config.baseUrl.ifBlank { defaultBaseUrl }.trim().trimEnd('/')
        if (!rawBase.startsWith("http", ignoreCase = true)) {
            throw ProviderCallException(
                targetProviderId,
                ProviderFailureReason.NO_CREDENTIALS,
                0,
                "${targetProviderId.displayNameBn} সঠিক Base URL দেওয়া হয়নি।"
            )
        }
        val endpoint = if (rawBase.endsWith("/chat/completions")) rawBase else "$rawBase/chat/completions"
        val model = config.modelId.ifBlank { targetProviderId.defaultModelId }.trim()
        return Triple(endpoint, key, model)
    }

    protected fun buildRequestJson(
        model: String,
        request: OnlineChatRequest,
        stream: Boolean,
        supportsVision: Boolean
    ): String {
        val messages = JSONArray()
        if (request.systemPrompt.isNotBlank()) {
            messages.put(JSONObject().put("role", "system").put("content", request.systemPrompt))
        }
        request.historyPairs.takeLast(12).forEach { (role, text) ->
            if (text.isNotBlank()) {
                val mappedRole = if (role == "model" || role == "assistant") "assistant" else "user"
                messages.put(JSONObject().put("role", mappedRole).put("content", text))
            }
        }
        if (supportsVision && request.attachedImages.isNotEmpty()) {
            val contentParts = JSONArray()
            contentParts.put(JSONObject().put("type", "text").put("text", request.userMessage))
            request.attachedImages.forEach { bmp ->
                val b64 = ProviderHttpParser.bitmapToBase64Jpeg(bmp)
                contentParts.put(
                    JSONObject()
                        .put("type", "image_url")
                        .put("image_url", JSONObject().put("url", "data:image/jpeg;base64,$b64"))
                )
            }
            messages.put(JSONObject().put("role", "user").put("content", contentParts))
        } else {
            messages.put(JSONObject().put("role", "user").put("content", request.userMessage))
        }

        val root = JSONObject()
            .put("model", model)
            .put("messages", messages)
            .put("stream", stream)
            .put("temperature", request.temperature.toDouble())
            .put("max_tokens", request.maxTokens)

        if (request.jsonMode) {
            root.put("response_format", JSONObject().put("type", "json_object"))
        }
        return root.toString()
    }

    private fun extractDelta(json: JSONObject): String {
        val choices = json.optJSONArray("choices") ?: return ""
        val first = choices.optJSONObject(0) ?: return ""
        val delta = first.optJSONObject("delta")
        if (delta != null) {
            return delta.optString("content", "")
        }
        val message = first.optJSONObject("message")
        return message?.optString("content", "").orEmpty()
    }

    protected open fun allowsVisionForModel(model: String): Boolean = false

    override fun streamChat(config: ProviderKeyConfig, request: OnlineChatRequest): Flow<String> = flow {
        val (endpoint, key, model) = resolveEndpointAndHeaders(config)
        val payload = buildRequestJson(
            model = model,
            request = request,
            stream = true,
            supportsVision = allowsVisionForModel(model)
        )
        val httpReq = Request.Builder()
            .url(endpoint)
            .header("Authorization", "Bearer $key")
            .header("Accept", "text/event-stream")
            .post(payload.toRequestBody(ProviderHttpParser.JSON_MEDIA))
            .build()

        val accumulated = StringBuilder()
        try {
            httpClient.newCall(httpReq).execute().use { resp ->
                if (!resp.isSuccessful) {
                    val err = resp.body?.string().orEmpty()
                    throw ProviderHttpParser.classifyHttpFailure(targetProviderId, resp.code, err)
                }
                val source = resp.body?.source()
                    ?: throw ProviderCallException(
                        targetProviderId,
                        ProviderFailureReason.SERVER_ERROR,
                        resp.code,
                        "${targetProviderId.displayNameBn} থেকে স্ট্রিম ডাটা পাওয়া যায়নি।"
                    )
                while (!source.exhausted()) {
                    val line = source.readUtf8Line() ?: break
                    if (line.startsWith("data:")) {
                        val raw = line.removePrefix("data:").trim()
                        if (raw == "[DONE]" || raw.isBlank()) continue
                        val json = runCatching { JSONObject(raw) }.getOrNull() ?: continue
                        val piece = extractDelta(json)
                        if (piece.isNotEmpty()) {
                            accumulated.append(piece)
                            emit(accumulated.toString())
                        }
                    }
                }
            }
            if (accumulated.isBlank()) {
                val fallback = completeChat(config, request)
                emit(fallback)
            }
        } catch (e: ProviderCallException) {
            throw e
        } catch (e: IOException) {
            throw ProviderHttpParser.classifyIoFailure(targetProviderId, e)
        }
    }.flowOn(Dispatchers.IO)

    override suspend fun completeChat(config: ProviderKeyConfig, request: OnlineChatRequest): String =
        withContext(Dispatchers.IO) {
            val (endpoint, key, model) = resolveEndpointAndHeaders(config)
            val payload = buildRequestJson(
                model = model,
                request = request,
                stream = false,
                supportsVision = allowsVisionForModel(model)
            )
            val httpReq = Request.Builder()
                .url(endpoint)
                .header("Authorization", "Bearer $key")
                .post(payload.toRequestBody(ProviderHttpParser.JSON_MEDIA))
                .build()
            try {
                httpClient.newCall(httpReq).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        throw ProviderHttpParser.classifyHttpFailure(targetProviderId, resp.code, body)
                    }
                    val text = extractDelta(JSONObject(body)).trim()
                    if (text.isBlank()) {
                        throw ProviderCallException(
                            targetProviderId,
                            ProviderFailureReason.SERVER_ERROR,
                            resp.code,
                            "${targetProviderId.displayNameBn} থেকে খালি উত্তর এসেছে।"
                        )
                    }
                    text
                }
            } catch (e: ProviderCallException) {
                throw e
            } catch (e: IOException) {
                throw ProviderHttpParser.classifyIoFailure(targetProviderId, e)
            }
        }

    override suspend fun testConnection(config: ProviderKeyConfig): ProviderTestResult {
        val start = System.currentTimeMillis()
        return try {
            val (_, _, model) = resolveEndpointAndHeaders(config)
            val reply = completeChat(
                config,
                OnlineChatRequest(
                    systemPrompt = "Reply with OK.",
                    historyPairs = emptyList(),
                    userMessage = "ping",
                    maxTokens = 16,
                    temperature = 0.0f
                )
            )
            val latency = (System.currentTimeMillis() - start).coerceAtLeast(1L)
            ProviderTestResult(
                providerId = targetProviderId,
                success = reply.isNotBlank(),
                latencyMs = latency,
                messageBn = "${targetProviderId.displayNameBn} সংযোগ সফল (${latency} ms)।",
                resolvedModel = model
            )
        } catch (e: ProviderCallException) {
            ProviderTestResult(
                providerId = targetProviderId,
                success = false,
                latencyMs = (System.currentTimeMillis() - start).coerceAtLeast(1L),
                messageBn = e.userMessageBn
            )
        } catch (t: Throwable) {
            ProviderTestResult(
                providerId = targetProviderId,
                success = false,
                latencyMs = (System.currentTimeMillis() - start).coerceAtLeast(1L),
                messageBn = "${targetProviderId.displayNameBn} সংযোগ ব্যর্থ: ${t.message ?: "অজানা ত্রুটি"}"
            )
        }
    }
}

class GroqTextAdapter(
    defaultBaseUrl: String = AiProviderId.GROQ.defaultBaseUrl,
    httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(40, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()
) : OpenAiStyleChatClient(AiProviderId.GROQ, defaultBaseUrl, httpClient) {
    override fun allowsVisionForModel(model: String): Boolean {
        val lower = model.lowercase()
        return "llama-4" in lower || "vision" in lower
    }
}
