package com.example.ai.providers

import android.graphics.Bitmap
import android.util.Base64
import com.example.security.ProviderKeyConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit

internal object ProviderHttpParser {
    val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

    fun classifyHttpFailure(
        providerId: AiProviderId,
        code: Int,
        body: String
    ): ProviderCallException {
        val lower = body.lowercase()
        val isQuotaZero = "limit: 0" in lower || "free_tier" in lower || "quota exceeded for metric" in lower
        val reason = when {
            code == 401 -> ProviderFailureReason.AUTH_ERROR
            code == 403 && ("app check" in lower || "appcheck" in lower) -> ProviderFailureReason.APP_CHECK_ERROR
            code == 403 -> ProviderFailureReason.AUTH_ERROR
            code == 429 && isQuotaZero -> ProviderFailureReason.QUOTA_ZERO
            code == 429 -> ProviderFailureReason.RATE_LIMITED
            code == 408 || code == 504 -> ProviderFailureReason.TIMEOUT
            code in 400..499 -> ProviderFailureReason.BAD_REQUEST
            else -> ProviderFailureReason.SERVER_ERROR
        }
        val msgBn = when (reason) {
            ProviderFailureReason.AUTH_ERROR ->
                "${providerId.displayNameBn} API Key সঠিক নয় বা অনুমতি নেই (HTTP $code)।"
            ProviderFailureReason.APP_CHECK_ERROR ->
                "${providerId.displayNameBn} App Check যাচাই ব্যর্থ (HTTP $code)।"
            ProviderFailureReason.QUOTA_ZERO ->
                "${providerId.displayNameBn} ফ্রি কোটা শেষ বা limit=0 (HTTP 429)।"
            ProviderFailureReason.RATE_LIMITED ->
                "${providerId.displayNameBn} সাময়িক রেট-লিমিটে পৌঁছেছে (HTTP 429)।"
            ProviderFailureReason.TIMEOUT ->
                "${providerId.displayNameBn} থেকে উত্তর আসতে সময় বেশি লেগেছে।"
            ProviderFailureReason.BAD_REQUEST ->
                "${providerId.displayNameBn} অনুরোধে ত্রুটি (HTTP $code): ${extractErrorDetail(body)}"
            else ->
                "${providerId.displayNameBn} সার্ভারে সাময়িক সমস্যা (HTTP $code)।"
        }
        return ProviderCallException(providerId, reason, code, msgBn)
    }

    fun classifyIoFailure(providerId: AiProviderId, t: Throwable): ProviderCallException {
        return if (t is SocketTimeoutException) {
            ProviderCallException(
                providerId = providerId,
                reason = ProviderFailureReason.TIMEOUT,
                httpCode = 408,
                userMessageBn = "${providerId.displayNameBn} সংযোগ টাইমআউট হয়েছে।",
                cause = t
            )
        } else {
            ProviderCallException(
                providerId = providerId,
                reason = ProviderFailureReason.NETWORK_OFFLINE,
                httpCode = 0,
                userMessageBn = "${providerId.displayNameBn} নেটওয়ার্ক সংযোগ পাওয়া যাচ্ছে না।",
                cause = t
            )
        }
    }

    fun extractErrorDetail(body: String): String {
        return try {
            val obj = JSONObject(body)
            when {
                obj.has("error") -> {
                    val err = obj.get("error")
                    if (err is JSONObject) err.optString("message", body.take(140)) else err.toString().take(140)
                }
                obj.has("errors") -> obj.getJSONArray("errors").optJSONObject(0)?.optString("message", body.take(140))
                    ?: body.take(140)
                else -> body.take(140)
            }
        } catch (_: Throwable) {
            body.take(140)
        }
    }

    fun bitmapToBase64Jpeg(bitmap: Bitmap, quality: Int = 82): String {
        val baos = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality, baos)
        return Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
    }
}

class GeminiDirectTextAdapter(
    private val defaultBaseUrl: String = AiProviderId.GEMINI_DIRECT.defaultBaseUrl,
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()
) : OnlineTextProviderAdapter {

    override val providerId: AiProviderId = AiProviderId.GEMINI_DIRECT

    private fun resolveEndpoint(config: ProviderKeyConfig, streaming: Boolean): Pair<String, String> {
        val key = config.apiKey.trim()
        if (key.isBlank()) {
            throw ProviderCallException(
                providerId,
                ProviderFailureReason.NO_CREDENTIALS,
                0,
                "Google Gemini Direct API Key সেট করা নেই।"
            )
        }
        val base = config.baseUrl.ifBlank { defaultBaseUrl }.trimEnd('/')
        val model = config.modelId.ifBlank { providerId.defaultModelId }.trim()
        val action = if (streaming) "streamGenerateContent?alt=sse&key=$key" else "generateContent?key=$key"
        val url = "$base/v1beta/models/$model:$action"
        return url to model
    }

    private fun buildPayload(request: OnlineChatRequest): String {
        val contents = JSONArray()
        request.historyPairs.takeLast(12).forEach { (role, text) ->
            if (text.isNotBlank()) {
                val mappedRole = if (role == "model" || role == "assistant") "model" else "user"
                contents.put(
                    JSONObject()
                        .put("role", mappedRole)
                        .put("parts", JSONArray().put(JSONObject().put("text", text)))
                )
            }
        }

        val userParts = JSONArray()
        request.attachedImages.forEach { bmp ->
            val b64 = ProviderHttpParser.bitmapToBase64Jpeg(bmp)
            userParts.put(
                JSONObject().put(
                    "inlineData",
                    JSONObject()
                        .put("mimeType", "image/jpeg")
                        .put("data", b64)
                )
            )
        }
        userParts.put(JSONObject().put("text", request.userMessage))
        contents.put(
            JSONObject()
                .put("role", "user")
                .put("parts", userParts)
        )

        val genCfg = JSONObject()
            .put("temperature", request.temperature.toDouble())
            .put("maxOutputTokens", request.maxTokens)
        if (request.jsonMode) {
            genCfg.put("responseMimeType", "application/json")
        }

        val root = JSONObject()
            .put("contents", contents)
            .put("generationConfig", genCfg)

        if (request.systemPrompt.isNotBlank()) {
            root.put(
                "systemInstruction",
                JSONObject().put(
                    "parts",
                    JSONArray().put(JSONObject().put("text", request.systemPrompt))
                )
            )
        }
        return root.toString()
    }

    private fun extractGeminiText(obj: JSONObject): String {
        val candidates = obj.optJSONArray("candidates") ?: return ""
        val first = candidates.optJSONObject(0) ?: return ""
        val content = first.optJSONObject("content") ?: return ""
        val parts = content.optJSONArray("parts") ?: return ""
        val sb = StringBuilder()
        for (i in 0 until parts.length()) {
            val t = parts.optJSONObject(i)?.optString("text").orEmpty()
            sb.append(t)
        }
        return sb.toString()
    }

    override fun streamChat(config: ProviderKeyConfig, request: OnlineChatRequest): Flow<String> = flow {
        val (url, _) = resolveEndpoint(config, streaming = true)
        val reqBody = buildPayload(request).toRequestBody(ProviderHttpParser.JSON_MEDIA)
        val httpReq = Request.Builder()
            .url(url)
            .post(reqBody)
            .header("Accept", "text/event-stream")
            .build()

        val accumulated = StringBuilder()
        try {
            httpClient.newCall(httpReq).execute().use { resp ->
                if (!resp.isSuccessful) {
                    val errBody = resp.body?.string().orEmpty()
                    throw ProviderHttpParser.classifyHttpFailure(providerId, resp.code, errBody)
                }
                val source = resp.body?.source()
                    ?: throw ProviderCallException(
                        providerId,
                        ProviderFailureReason.SERVER_ERROR,
                        resp.code,
                        "Gemini Direct থেকে স্ট্রিম ডাটা পাওয়া যায়নি।"
                    )
                while (!source.exhausted()) {
                    val line = source.readUtf8Line() ?: break
                    if (line.startsWith("data:")) {
                        val payload = line.removePrefix("data:").trim()
                        if (payload == "[DONE]" || payload.isBlank()) continue
                        val json = runCatching { JSONObject(payload) }.getOrNull() ?: continue
                        val delta = extractGeminiText(json)
                        if (delta.isNotEmpty()) {
                            accumulated.append(delta)
                            emit(accumulated.toString())
                        }
                    }
                }
            }
            if (accumulated.isBlank()) {
                val full = completeChat(config, request)
                emit(full)
            }
        } catch (e: ProviderCallException) {
            throw e
        } catch (e: IOException) {
            throw ProviderHttpParser.classifyIoFailure(providerId, e)
        }
    }.flowOn(Dispatchers.IO)

    override suspend fun completeChat(config: ProviderKeyConfig, request: OnlineChatRequest): String =
        withContext(Dispatchers.IO) {
            val (url, _) = resolveEndpoint(config, streaming = false)
            val httpReq = Request.Builder()
                .url(url)
                .post(buildPayload(request).toRequestBody(ProviderHttpParser.JSON_MEDIA))
                .build()
            try {
                httpClient.newCall(httpReq).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        throw ProviderHttpParser.classifyHttpFailure(providerId, resp.code, body)
                    }
                    val text = extractGeminiText(JSONObject(body)).trim()
                    if (text.isBlank()) {
                        throw ProviderCallException(
                            providerId,
                            ProviderFailureReason.SERVER_ERROR,
                            resp.code,
                            "Gemini Direct থেকে খালি উত্তর এসেছে।"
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
            val (_, model) = resolveEndpoint(config, streaming = false)
            val reply = completeChat(
                config,
                OnlineChatRequest(
                    systemPrompt = "Reply with only OK.",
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
                messageBn = "Gemini Direct সংযোগ সফল (${latency} ms)।",
                resolvedModel = model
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
                messageBn = "Gemini Direct সংযোগ ব্যর্থ: ${t.message ?: "অজানা ত্রুটি"}"
            )
        }
    }
}
