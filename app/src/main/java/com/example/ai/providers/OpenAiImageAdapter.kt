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
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

class OpenAiImageAdapter(
    private val defaultBaseUrl: String = AiProviderId.OPENAI_IMAGE.defaultBaseUrl,
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(75, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()
) : OnlineImageProviderAdapter {

    override val providerId: AiProviderId = AiProviderId.OPENAI_IMAGE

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
                "OpenAI-Compatible Image API Key সেট করা নেই।"
            )
        }
        val base = config.baseUrl.ifBlank { defaultBaseUrl }.trimEnd('/')
        if (!base.startsWith("http", ignoreCase = true)) {
            throw ProviderCallException(
                providerId,
                ProviderFailureReason.NO_CREDENTIALS,
                0,
                "OpenAI Image সঠিক Base URL দিন।"
            )
        }
        val model = config.modelId.ifBlank { providerId.defaultModelId }.trim()
        val endpoint = if (base.endsWith("/images/generations")) base else "$base/images/generations"

        val size = when (aspectRatioLabel) {
            "16:9", "4:3" -> "1536x1024"
            "9:16", "3:4" -> "1024x1536"
            else -> "1024x1024"
        }

        val payload = JSONObject()
            .put("model", model)
            .put("prompt", "$prompt. Style: $styleLabel")
            .put("size", size)
            .put("n", 1)
            .put("response_format", "b64_json")
            .toString()

        val httpReq = Request.Builder()
            .url(endpoint)
            .header("Authorization", "Bearer $key")
            .post(payload.toRequestBody(ProviderHttpParser.JSON_MEDIA))
            .build()

        try {
            httpClient.newCall(httpReq).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw ProviderHttpParser.classifyHttpFailure(providerId, resp.code, body)
                }
                val dataArr = JSONObject(body).optJSONArray("data")
                val first = dataArr?.optJSONObject(0)
                val b64 = first?.optString("b64_json").orEmpty()
                val bitmap = if (b64.isNotBlank()) {
                    val bytes = Base64.decode(b64, Base64.DEFAULT)
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                } else {
                    val imgUrl = first?.optString("url").orEmpty()
                    if (imgUrl.startsWith("http")) {
                        val dlReq = Request.Builder().url(imgUrl).get().build()
                        httpClient.newCall(dlReq).execute().use { dlResp ->
                            val dlBytes = dlResp.body?.bytes() ?: ByteArray(0)
                            if (dlResp.isSuccessful && dlBytes.isNotEmpty()) {
                                BitmapFactory.decodeByteArray(dlBytes, 0, dlBytes.size)
                            } else null
                        }
                    } else null
                }

                bitmap ?: throw ProviderCallException(
                    providerId,
                    ProviderFailureReason.SERVER_ERROR,
                    resp.code,
                    "OpenAI Image থেকে কোনো ছবি ডিকোড করা যায়নি।"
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
        val base = config.baseUrl.ifBlank { defaultBaseUrl }.trimEnd('/')
        if (key.isBlank() || !base.startsWith("http", ignoreCase = true)) {
            return ProviderTestResult(providerId, false, 1L, "API Key ও Base URL সঠিকভাবে দিন।")
        }
        return withContext(Dispatchers.IO) {
            try {
                val req = Request.Builder()
                    .url("$base/models")
                    .header("Authorization", "Bearer $key")
                    .get()
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    val latency = (System.currentTimeMillis() - start).coerceAtLeast(1L)
                    if (resp.isSuccessful) {
                        ProviderTestResult(
                            providerId,
                            true,
                            latency,
                            "OpenAI Image এন্ডপয়েন্ট প্রস্তুত (${latency} ms)।",
                            config.modelId.ifBlank { providerId.defaultModelId }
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
                    "সংযোগ ব্যর্থ: ${t.message ?: "অজানা ত্রুটি"}"
                )
            }
        }
    }
}
