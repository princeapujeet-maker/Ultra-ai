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

class CloudflareImageAdapter(
    private val defaultBaseUrl: String = AiProviderId.CLOUDFLARE_FLUX.defaultBaseUrl,
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(75, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()
) : OnlineImageProviderAdapter {

    override val providerId: AiProviderId = AiProviderId.CLOUDFLARE_FLUX

    private fun resolveTarget(config: ProviderKeyConfig): Triple<String, String?, String> {
        val model = config.modelId.ifBlank { providerId.defaultModelId }.trim()
        val customUrl = config.baseUrl.trim().trimEnd('/')
        val isWorker = customUrl.startsWith("http", ignoreCase = true) &&
            customUrl != defaultBaseUrl.trimEnd('/') &&
            "api.cloudflare.com" !in customUrl.lowercase()

        if (isWorker) {
            val token = config.extraToken.trim().ifBlank { config.apiKey.trim() }
            val auth = if (token.isNotBlank()) "Bearer $token" else null
            return Triple(customUrl, auth, model)
        }

        val token = config.apiKey.trim()
        val accountId = config.secondaryId.trim()
        if (token.isBlank() || accountId.isBlank()) {
            throw ProviderCallException(
                providerId,
                ProviderFailureReason.NO_CREDENTIALS,
                0,
                "Cloudflare FLUX.1 ব্যবহার করতে Account ID ও Token অথবা Worker Proxy URL দিন।"
            )
        }
        val base = customUrl.ifBlank { defaultBaseUrl.trimEnd('/') }
        return Triple("$base/accounts/$accountId/ai/run/$model", "Bearer $token", model)
    }

    override suspend fun generateImage(
        config: ProviderKeyConfig,
        prompt: String,
        aspectRatioLabel: String,
        styleLabel: String
    ): Bitmap = withContext(Dispatchers.IO) {
        val (url, auth, model) = resolveTarget(config)
        val fullPrompt = "$prompt, $styleLabel style, aspect ratio $aspectRatioLabel, high detail"
        val bodyJson = JSONObject()
            .put("model", model)
            .put("prompt", fullPrompt)
            .put("num_steps", 4)
            .toString()

        val reqBuilder = Request.Builder()
            .url(url)
            .post(bodyJson.toRequestBody(ProviderHttpParser.JSON_MEDIA))
        if (!auth.isNullOrBlank()) {
            reqBuilder.header("Authorization", auth)
        }

        try {
            httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                val rawBytes = resp.body?.bytes() ?: ByteArray(0)
                if (!resp.isSuccessful) {
                    val errText = rawBytes.decodeToString()
                    throw ProviderHttpParser.classifyHttpFailure(providerId, resp.code, errText)
                }
                val contentType = resp.header("Content-Type").orEmpty().lowercase()
                val bitmap: Bitmap? = if ("image/" in contentType || (rawBytes.size > 4 && rawBytes[0] == 0x89.toByte())) {
                    BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size)
                } else {
                    val json = JSONObject(rawBytes.decodeToString())
                    val result = json.optJSONObject("result")
                    val b64 = result?.optString("image").orEmpty()
                        .ifBlank { json.optString("image").orEmpty() }
                    if (b64.isBlank()) null else {
                        val decoded = Base64.decode(b64, Base64.DEFAULT)
                        BitmapFactory.decodeByteArray(decoded, 0, decoded.size)
                    }
                }

                bitmap ?: throw ProviderCallException(
                    providerId,
                    ProviderFailureReason.SERVER_ERROR,
                    resp.code,
                    "Cloudflare FLUX.1 থেকে ছবি ডিকোড করা যায়নি।"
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
        return try {
            val (_, _, model) = resolveTarget(config)
            val bmp = generateImage(config, "neon cyberpunk lantern icon", "1:1", "minimal")
            val latency = (System.currentTimeMillis() - start).coerceAtLeast(1L)
            ProviderTestResult(
                providerId = providerId,
                success = bmp.width > 0,
                latencyMs = latency,
                messageBn = "Cloudflare FLUX.1 সংযোগ সফল (${latency} ms)।",
                resolvedModel = model
            )
        } catch (e: ProviderCallException) {
            ProviderTestResult(
                providerId,
                false,
                (System.currentTimeMillis() - start).coerceAtLeast(1L),
                e.userMessageBn
            )
        } catch (t: Throwable) {
            ProviderTestResult(
                providerId,
                false,
                (System.currentTimeMillis() - start).coerceAtLeast(1L),
                "Cloudflare FLUX.1 পরীক্ষা ব্যর্থ: ${t.message ?: "অজানা ত্রুটি"}"
            )
        }
    }
}
