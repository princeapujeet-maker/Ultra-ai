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

class CloudflareTextAdapter(
    private val defaultBaseUrl: String = AiProviderId.CLOUDFLARE_TEXT.defaultBaseUrl,
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()
) : OnlineTextProviderAdapter {

    override val providerId: AiProviderId = AiProviderId.CLOUDFLARE_TEXT

    private data class ResolvedTarget(
        val url: String,
        val authHeader: String?,
        val modelId: String,
        val isWorkerProxy: Boolean
    )

    private fun resolveTarget(config: ProviderKeyConfig): ResolvedTarget {
        val model = config.modelId.ifBlank { providerId.defaultModelId }.trim()
        val customUrl = config.baseUrl.trim().trimEnd('/')
        val isWorker = customUrl.startsWith("http", ignoreCase = true) &&
            customUrl != defaultBaseUrl.trimEnd('/') &&
            "api.cloudflare.com" !in customUrl.lowercase()

        if (isWorker) {
            val token = config.extraToken.trim().ifBlank { config.apiKey.trim() }
            val auth = if (token.isNotBlank()) "Bearer $token" else null
            return ResolvedTarget(
                url = customUrl,
                authHeader = auth,
                modelId = model,
                isWorkerProxy = true
            )
        }

        val token = config.apiKey.trim()
        val accountId = config.secondaryId.trim()
        if (token.isBlank() || accountId.isBlank()) {
            throw ProviderCallException(
                providerId,
                ProviderFailureReason.NO_CREDENTIALS,
                0,
                "Cloudflare Account ID এবং API Token অথবা Worker Proxy URL সেট করুন।"
            )
        }
        val base = customUrl.ifBlank { defaultBaseUrl.trimEnd('/') }
        return ResolvedTarget(
            url = "$base/accounts/$accountId/ai/run/$model",
            authHeader = "Bearer $token",
            modelId = model,
            isWorkerProxy = false
        )
    }

    private fun buildPayload(target: ResolvedTarget, request: OnlineChatRequest, stream: Boolean): String {
        val messages = JSONArray()
        if (request.systemPrompt.isNotBlank()) {
            messages.put(JSONObject().put("role", "system").put("content", request.systemPrompt))
        }
        request.historyPairs.takeLast(10).forEach { (role, text) ->
            if (text.isNotBlank()) {
                val mappedRole = if (role == "model" || role == "assistant") "assistant" else "user"
                messages.put(JSONObject().put("role", mappedRole).put("content", text))
            }
        }
        messages.put(JSONObject().put("role", "user").put("content", request.userMessage))

        return JSONObject().apply {
            if (target.isWorkerProxy) {
                put("model", target.modelId)
            }
            put("messages", messages)
            put("stream", stream)
            put("max_tokens", request.maxTokens)
            put("temperature", request.temperature.toDouble())
        }.toString()
    }

    private fun extractCloudflareResponseText(body: String): String {
        val obj = runCatching { JSONObject(body) }.getOrNull() ?: return ""
        val resultObj = obj.optJSONObject("result")
        if (resultObj != null) {
            val direct = resultObj.optString("response", "")
            if (direct.isNotBlank()) return direct
            val choices = resultObj.optJSONArray("choices")
            val msg = choices?.optJSONObject(0)?.optJSONObject("message")?.optString("content", "").orEmpty()
            if (msg.isNotBlank()) return msg
        }
        val directResp = obj.optString("response", "")
        if (directResp.isNotBlank()) return directResp
        val choices = obj.optJSONArray("choices")
        if (choices != null) {
            val delta = choices.optJSONObject(0)?.optJSONObject("delta")?.optString("content", "").orEmpty()
            if (delta.isNotBlank()) return delta
            val msg = choices.optJSONObject(0)?.optJSONObject("message")?.optString("content", "").orEmpty()
            if (msg.isNotBlank()) return msg
        }
        return ""
    }

    override fun streamChat(config: ProviderKeyConfig, request: OnlineChatRequest): Flow<String> = flow {
        val target = resolveTarget(config)
        val payload = buildPayload(target, request, stream = true)
        val reqBuilder = Request.Builder()
            .url(target.url)
            .header("Accept", "text/event-stream")
            .post(payload.toRequestBody(ProviderHttpParser.JSON_MEDIA))
        if (!target.authHeader.isNullOrBlank()) {
            reqBuilder.header("Authorization", target.authHeader)
        }

        val accumulated = StringBuilder()
        try {
            httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful) {
                    val err = resp.body?.string().orEmpty()
                    throw ProviderHttpParser.classifyHttpFailure(providerId, resp.code, err)
                }
                val contentType = resp.header("Content-Type").orEmpty().lowercase()
                if ("application/json" in contentType) {
                    val text = extractCloudflareResponseText(resp.body?.string().orEmpty()).trim()
                    if (text.isNotBlank()) {
                        emit(text)
                        return@flow
                    }
                } else {
                    val source = resp.body?.source()
                    if (source != null) {
                        while (!source.exhausted()) {
                            val line = source.readUtf8Line() ?: break
                            if (line.startsWith("data:")) {
                                val raw = line.removePrefix("data:").trim()
                                if (raw == "[DONE]" || raw.isBlank()) continue
                                val piece = extractCloudflareResponseText(raw)
                                if (piece.isNotEmpty()) {
                                    accumulated.append(piece)
                                    emit(accumulated.toString())
                                }
                            }
                        }
                    }
                }
            }
            if (accumulated.isBlank()) {
                val complete = completeChat(config, request)
                emit(complete)
            }
        } catch (e: ProviderCallException) {
            throw e
        } catch (e: IOException) {
            throw ProviderHttpParser.classifyIoFailure(providerId, e)
        }
    }.flowOn(Dispatchers.IO)

    override suspend fun completeChat(config: ProviderKeyConfig, request: OnlineChatRequest): String =
        withContext(Dispatchers.IO) {
            val target = resolveTarget(config)
            val payload = buildPayload(target, request, stream = false)
            val reqBuilder = Request.Builder()
                .url(target.url)
                .post(payload.toRequestBody(ProviderHttpParser.JSON_MEDIA))
            if (!target.authHeader.isNullOrBlank()) {
                reqBuilder.header("Authorization", target.authHeader)
            }
            try {
                httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        throw ProviderHttpParser.classifyHttpFailure(providerId, resp.code, body)
                    }
                    val text = extractCloudflareResponseText(body).trim()
                    if (text.isBlank()) {
                        throw ProviderCallException(
                            providerId,
                            ProviderFailureReason.SERVER_ERROR,
                            resp.code,
                            "Cloudflare Workers AI থেকে খালি উত্তর এসেছে।"
                        )
                    }
                    text
                }
            } catch (e: ProviderCallException) {
                throw e
            } catch (e: IOException) {
                throw ProviderHttpParser.classifyIoFailure(providerId, e)
            }
        }

    override suspend fun testConnection(config: ProviderKeyConfig): ProviderTestResult {
        val start = System.currentTimeMillis()
        return try {
            val target = resolveTarget(config)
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
                providerId = providerId,
                success = reply.isNotBlank(),
                latencyMs = latency,
                messageBn = "Cloudflare Workers AI সংযোগ সফল (${latency} ms)।",
                resolvedModel = target.modelId
            )
        } catch (e: ProviderCallException) {
            ProviderTestResult(
                providerId = providerId,
                success = false,
                latencyMs = (System.currentTimeMillis() - start).coerceAtLeast(1L),
                messageBn = e.userMessageBn
            )
        } catch (t: Throwable) {
            ProviderTestResult(
                providerId = providerId,
                success = false,
                latencyMs = (System.currentTimeMillis() - start).coerceAtLeast(1L),
                messageBn = "Cloudflare সংযোগ ব্যর্থ: ${t.message ?: "অজানা ত্রুটি"}"
            )
        }
    }
}
