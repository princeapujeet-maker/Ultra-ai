package com.example.ai.providers

import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class OpenAiCompatibleTextAdapter(
    defaultBaseUrl: String = AiProviderId.OPENAI_CUSTOM.defaultBaseUrl,
    httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()
) : OpenAiStyleChatClient(AiProviderId.OPENAI_CUSTOM, defaultBaseUrl, httpClient) {
    override fun allowsVisionForModel(model: String): Boolean {
        val lower = model.lowercase()
        return "gpt-4" in lower || "o1" in lower || "o3" in lower || "vision" in lower || "gemini" in lower
    }
}
