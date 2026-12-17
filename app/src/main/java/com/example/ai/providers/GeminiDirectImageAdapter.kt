package com.example.ai.providers

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import com.example.security.ProviderKeyConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

class GeminiDirectImageAdapter(
    private val defaultBaseUrl: String = AiProviderId.GEMINI_DIRECT_IMAGE.defaultBaseUrl,
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(65, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()
) : OnlineImageProviderAdapter {

    override val providerId: AiProviderId = AiProviderId.GEMINI_DIRECT_IMAGE

    override suspend fun generateImage(
        config: ProviderKeyConfig,
        prompt: String,
        aspectRatioLabel: String,
        styleLabel: String
    ): Bitmap = withContext(Dispatchers.IO) {
        val key = config.apiKey.trim()
        if (key.isBlank()) {
            throw ProviderCallException(
                providerId,
                ProviderFailureReason.NO_CREDENTIALS,
                0,
                "Gemini Direct Image API Key সেট করা নেই।"
            )
        }
        val base = config.baseUrl.ifBlank { defaultBaseUrl }.trimEnd('/')
        val model = config.modelId.ifBlank { providerId.defaultModelId }.trim()
        val fullPrompt = "$prompt. Visual style: $styleLabel, ultra crisp high quality. Aspect ratio: $aspectRatioLabel."

        val (url, payload) = if ("imagen" in model.lowercase()) {
            val ep = "$base/v1beta/models/$model:predict?key=$key"
            val json = JSONObject()
                .put("instances", JSONArray().put(JSONObject().put("prompt", fullPrompt)))
                .put(
                    "parameters",
                    JSONObject()
                        .put("sampleCount", 1)
                        .put("aspectRatio", normalizeAspectRatio(aspectRatioLabel))
                )
            ep to json.toString()
        } else {
            val ep = "$base/v1beta/models/$model:generateContent?key=$key"
            val json = JSONObject()
                .put(
                    "contents",
                    JSONArray().put(
                        JSONObject()
                            .put("role", "user")
                            .put("parts", JSONArray().put(JSONObject().put("text", fullPrompt)))
                    )
                )
                .put(
                    "generationConfig",
                    JSONObject().put("responseModalities", JSONArray().put("IMAGE").put("TEXT"))
                )
            ep to json.toString()
        }

        val httpReq = Request.Builder()
            .url(url)
            .post(payload.toRequestBody(ProviderHttpParser.JSON_MEDIA))
            .build()

        try {
            httpClient.newCall(httpReq).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw ProviderHttpParser.classifyHttpFailure(providerId, resp.code, body)
                }
                val b64 = extractBase64Image(JSONObject(body))
                if (b64.isBlank()) {
                    throw ProviderCallException(
                        providerId,
                        ProviderFailureReason.SERVER_ERROR,
                        resp.code,
                        "Gemini Direct Image থেকে কোনো ছবি পাওয়া যায়নি।"
                    )
                }
                val bytes = Base64.decode(b64, Base64.DEFAULT)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    ?: throw ProviderCallException(
                        providerId,
                        ProviderFailureReason.SERVER_ERROR,
                        resp.code,
                        "Gemini Direct ইমেজ ডিকোড করা যায়নি।"
                    )
            }
        } catch (e: ProviderCallException) {
            throw e
        } catch (e: IOException) {
            throw ProviderHttpParser.classifyIoFailure(providerId, e)
        }
    }

    override suspend fun testConnection(config: ProviderKeyConfig): ProviderTestResult {
        val start = System.currentTimeMillis()
        val key = config.apiKey.trim()
        if (key.isBlank()) {
            return ProviderTestResult(providerId, false, 1L, "Gemini Direct API Key সেট করা নেই।")
        }
        val base = config.baseUrl.ifBlank { defaultBaseUrl }.trimEnd('/')
        val model = config.modelId.ifBlank { providerId.defaultModelId }.trim()
        return withContext(Dispatchers.IO) {
            try {
                val req = Request.Builder().url("$base/v1beta/models/$model?key=$key").get().build()
                httpClient.newCall(req).execute().use { resp ->
                    val latency = (System.currentTimeMillis() - start).coerceAtLeast(1L)
                    if (resp.isSuccessful) {
                        ProviderTestResult(
                            providerId = providerId,
                            success = true,
                            latencyMs = latency,
                            messageBn = "Gemini Direct Image মডেল প্রস্তুত ($model)।",
                            resolvedModel = model
                        )
                    } else {
                        val err = ProviderHttpParser.classifyHttpFailure(providerId, resp.code, resp.body?.string().orEmpty())
                        ProviderTestResult(providerId, false, latency, err.userMessageBn)
                    }
                }
            } catch (t: Throwable) {
                ProviderTestResult(
                    providerId,
                    false,
                    (System.currentTimeMillis() - start).coerceAtLeast(1L),
                    "সংযোগ পরীক্ষা ব্যর্থ: ${t.message ?: "অজানা ত্রুটি"}"
                )
            }
        }
    }

    private fun extractBase64Image(root: JSONObject): String {
        val predictions = root.optJSONArray("predictions")
        if (predictions != null && predictions.length() > 0) {
            val b64 = predictions.optJSONObject(0)?.optString("bytesBase64Encoded").orEmpty()
            if (b64.isNotBlank()) return b64
        }
        val candidates = root.optJSONArray("candidates") ?: return ""
        val parts = candidates.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts") ?: return ""
        for (i in 0 until parts.length()) {
            val inline = parts.optJSONObject(i)?.optJSONObject("inlineData")
            val data = inline?.optString("data").orEmpty()
            if (data.isNotBlank()) return data
        }
        return ""
    }

    private fun normalizeAspectRatio(label: String): String = when (label) {
        "16:9", "9:16", "4:3", "3:4" -> label
        else -> "1:1"
    }
}
