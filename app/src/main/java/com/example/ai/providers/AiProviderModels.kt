package com.example.ai.providers

import android.graphics.Bitmap
import com.example.security.ProviderKeyConfig
import kotlinx.coroutines.flow.Flow

enum class AiProviderId(
    val id: String,
    val displayNameBn: String,
    val isImageProvider: Boolean,
    val defaultModelId: String,
    val defaultBaseUrl: String,
    val suggestedModels: List<String>
) {
    GEMINI_FIREBASE(
        id = "gemini_firebase",
        displayNameBn = "Google Gemini (Firebase)",
        isImageProvider = false,
        defaultModelId = "gemini-4-hydrogen",
        defaultBaseUrl = "",
        suggestedModels = listOf("gemini-4-hydrogen", "gemini-3.5-flash-lite")
    ),
    GEMINI_DIRECT(
        id = "gemini_direct",
        displayNameBn = "Google Gemini Direct API",
        isImageProvider = false,
        defaultModelId = "gemini-2.5-flash",
        defaultBaseUrl = "https://generativelanguage.googleapis.com",
        suggestedModels = listOf(
            "gemini-2.5-flash",
            "gemini-2.5-flash-lite",
            "gemini-2.5-pro",
            "gemini-2.0-flash"
        )
    ),
    GROQ(
        id = "groq",
        displayNameBn = "Groq Cloud API",
        isImageProvider = false,
        defaultModelId = "llama-3.3-70b-versatile",
        defaultBaseUrl = "https://api.groq.com/openai/v1",
        suggestedModels = listOf(
            "llama-3.3-70b-versatile",
            "llama-3.1-8b-instant",
            "qwen/qwen3-32b",
            "meta-llama/llama-4-scout-17b-16e-instruct"
        )
    ),
    CLOUDFLARE_TEXT(
        id = "cloudflare_text",
        displayNameBn = "Cloudflare Workers AI",
        isImageProvider = false,
        defaultModelId = "@cf/meta/llama-3.3-70b-instruct-fp8-fast",
        defaultBaseUrl = "https://api.cloudflare.com/client/v4",
        suggestedModels = listOf(
            "@cf/meta/llama-3.3-70b-instruct-fp8-fast",
            "@cf/qwen/qwen2.5-72b-instruct",
            "@cf/google/gemma-3-12b-it",
            "@cf/meta/llama-3.1-8b-instruct"
        )
    ),
    OPENAI_CUSTOM(
        id = "openai_custom",
        displayNameBn = "OpenAI ChatGPT API",
        isImageProvider = false,
        defaultModelId = "gpt-4o-mini",
        defaultBaseUrl = "https://api.openai.com/v1",
        suggestedModels = listOf(
            "gpt-4o-mini",
            "gpt-4o",
            "gpt-4.1-mini",
            "deepseek-chat",
            "mistral-large-latest"
        )
    ),
    LOCAL_QWEN(
        id = "local_qwen",
        displayNameBn = "অফলাইন মায়াবতী (Qwen3 1.7B)",
        isImageProvider = false,
        defaultModelId = "Qwen3-1.7B-Q4_K_M",
        defaultBaseUrl = "",
        suggestedModels = listOf("Qwen3-1.7B-Q4_K_M")
    ),
    GEMINI_FIREBASE_IMAGE(
        id = "gemini_firebase_image",
        displayNameBn = "Gemini Nano Banana 2.1",
        isImageProvider = true,
        defaultModelId = "gemini-nano-banana-2.1",
        defaultBaseUrl = "",
        suggestedModels = listOf("gemini-nano-banana-2.1")
    ),
    GEMINI_DIRECT_IMAGE(
        id = "gemini_direct_image",
        displayNameBn = "Gemini Direct Image",
        isImageProvider = true,
        defaultModelId = "gemini-2.0-flash-preview-image-generation",
        defaultBaseUrl = "https://generativelanguage.googleapis.com",
        suggestedModels = listOf(
            "gemini-2.0-flash-preview-image-generation",
            "imagen-3.0-generate-002"
        )
    ),
    CLOUDFLARE_FLUX(
        id = "cloudflare_flux",
        displayNameBn = "Cloudflare FLUX.1",
        isImageProvider = true,
        defaultModelId = "@cf/black-forest-labs/flux-1-schnell",
        defaultBaseUrl = "https://api.cloudflare.com/client/v4",
        suggestedModels = listOf("@cf/black-forest-labs/flux-1-schnell")
    ),
    OPENAI_IMAGE(
        id = "openai_image",
        displayNameBn = "OpenAI GPT Image",
        isImageProvider = true,
        defaultModelId = "gpt-image-1",
        defaultBaseUrl = "https://api.openai.com/v1",
        suggestedModels = listOf("gpt-image-1", "dall-e-3")
    );

    companion object {
        val textProviders: List<AiProviderId>
            get() = entries.filter { !it.isImageProvider }

        val imageProviders: List<AiProviderId>
            get() = entries.filter { it.isImageProvider }

        fun fromId(id: String?): AiProviderId? = entries.firstOrNull { it.id == id }
    }
}

enum class ProviderHealthState(val labelBn: String) {
    READY("প্রস্তুত"),
    ACTIVE("সক্রিয়"),
    DEGRADED("ধীর/সাময়িক ত্রুটি"),
    RATE_LIMITED("রেট লিমিট"),
    UNAUTHENTICATED("API Key ত্রুটি"),
    OFFLINE("অফলাইন"),
    COOLDOWN("কুলডাউনে আছে"),
    NOT_CONFIGURED("কনফিগার করা হয়নি")
}

enum class ProviderFailureReason {
    NONE,
    NO_CREDENTIALS,
    NETWORK_OFFLINE,
    TIMEOUT,
    RATE_LIMITED,
    QUOTA_ZERO,
    AUTH_ERROR,
    APP_CHECK_ERROR,
    BAD_REQUEST,
    SERVER_ERROR,
    MODEL_NOT_READY
}

data class ProviderTelemetry(
    val providerId: String,
    val health: ProviderHealthState = ProviderHealthState.READY,
    val totalRequests: Int = 0,
    val successCount: Int = 0,
    val failureCount: Int = 0,
    val rateLimitHits: Int = 0,
    val totalTokensEstimated: Long = 0L,
    val lastLatencyMs: Long = 0L,
    val lastStatusCode: Int = 0,
    val lastErrorSummary: String = "",
    val lastUsedMillis: Long = 0L,
    val cooldownUntilMillis: Long = 0L
) {
    fun isInCooldown(nowMillis: Long = System.currentTimeMillis()): Boolean =
        cooldownUntilMillis > nowMillis
}

class ProviderCallException(
    val providerId: AiProviderId,
    val reason: ProviderFailureReason,
    val httpCode: Int = 0,
    val userMessageBn: String,
    cause: Throwable? = null
) : Exception(userMessageBn, cause)

data class ProviderTestResult(
    val providerId: AiProviderId,
    val success: Boolean,
    val latencyMs: Long,
    val messageBn: String,
    val resolvedModel: String = ""
)

data class OnlineChatRequest(
    val systemPrompt: String,
    val historyPairs: List<Pair<String, String>>,
    val userMessage: String,
    val attachedImages: List<Bitmap> = emptyList(),
    val maxTokens: Int = 2048,
    val temperature: Float = 0.7f,
    val jsonMode: Boolean = false
)

interface OnlineTextProviderAdapter {
    val providerId: AiProviderId
    fun streamChat(config: ProviderKeyConfig, request: OnlineChatRequest): Flow<String>
    suspend fun completeChat(config: ProviderKeyConfig, request: OnlineChatRequest): String
    suspend fun testConnection(config: ProviderKeyConfig): ProviderTestResult
}

interface OnlineImageProviderAdapter {
    val providerId: AiProviderId
    suspend fun generateImage(
        config: ProviderKeyConfig,
        prompt: String,
        aspectRatioLabel: String,
        styleLabel: String
    ): Bitmap

    suspend fun testConnection(config: ProviderKeyConfig): ProviderTestResult
}
