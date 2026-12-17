package com.example.ai

import android.graphics.Bitmap
import com.example.ai.local.LocalQwenEngine
import com.example.ai.providers.AiProviderId
import com.example.ai.providers.CloudflareImageAdapter
import com.example.ai.providers.CloudflareTextAdapter
import com.example.ai.providers.GeminiDirectImageAdapter
import com.example.ai.providers.GeminiDirectTextAdapter
import com.example.ai.providers.GroqTextAdapter
import com.example.ai.providers.OnlineChatRequest
import com.example.ai.providers.OnlineImageProviderAdapter
import com.example.ai.providers.OnlineTextProviderAdapter
import com.example.ai.providers.OpenAiCompatibleTextAdapter
import com.example.ai.providers.OpenAiImageAdapter
import com.example.ai.providers.ProviderCallException
import com.example.ai.providers.ProviderFailureReason
import com.example.ai.providers.ProviderHealthTracker
import com.example.ai.providers.ProviderTestResult
import com.example.data.local.LocalAppSettings
import com.example.data.remote.ChatMessage
import com.example.security.EncryptedKeyVault
import com.example.security.ProviderKeyConfig
import com.example.voice.BengaliVoiceEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import org.json.JSONObject

interface FirebaseAiDelegate {
    fun streamChatReply(
        userMessage: String,
        historyPairs: List<Pair<String, String>>,
        memoryContext: List<String>,
        languageCode: String,
        onlineSearchEnabled: Boolean = true,
        attachedImage: Bitmap? = null,
        screenBitmap: Bitmap? = null
    ): Flow<String>

    suspend fun generateQuickText(prompt: String, useSearch: Boolean = false): String
    suspend fun analyzeImageMultimodal(bitmap: Bitmap, prompt: String): String
    suspend fun analyzeScreenContent(screenBitmap: Bitmap, question: String, languageCode: String): String
    suspend fun planAutonomousWorkflow(instruction: String): AgentStepPlan
    suspend fun generateYouTubePackage(topic: String, languageCode: String): YouTubeMetadataPackage
    suspend fun generateImage(promptText: String, aspectRatioLabel: String, styleLabel: String): Bitmap
    suspend fun editImage(inputBitmap: Bitmap, editInstruction: String): Bitmap
}

data class RoutedTextResult(
    val text: String,
    val providerId: AiProviderId
)

data class RoutedImageResult(
    val bitmap: Bitmap,
    val providerId: AiProviderId
)

class MayaAiRouter(
    private val firebaseDelegate: FirebaseAiDelegate,
    private val keyVault: EncryptedKeyVault,
    private val healthTracker: ProviderHealthTracker,
    private val localQwenEngine: LocalQwenEngine,
    private val isOnlineCheck: () -> Boolean,
    private val settingsProvider: () -> LocalAppSettings,
    private val textAdapters: Map<AiProviderId, OnlineTextProviderAdapter> = mapOf(
        AiProviderId.GEMINI_DIRECT to GeminiDirectTextAdapter(),
        AiProviderId.GROQ to GroqTextAdapter(),
        AiProviderId.CLOUDFLARE_TEXT to CloudflareTextAdapter(),
        AiProviderId.OPENAI_CUSTOM to OpenAiCompatibleTextAdapter()
    ),
    private val imageAdapters: Map<AiProviderId, OnlineImageProviderAdapter> = mapOf(
        AiProviderId.GEMINI_DIRECT_IMAGE to GeminiDirectImageAdapter(),
        AiProviderId.CLOUDFLARE_FLUX to CloudflareImageAdapter(),
        AiProviderId.OPENAI_IMAGE to OpenAiImageAdapter()
    )
) {
    private val _activeTextProvider = MutableStateFlow(AiProviderId.GEMINI_FIREBASE)
    val activeTextProvider: StateFlow<AiProviderId> = _activeTextProvider.asStateFlow()

    private val _activeImageProvider = MutableStateFlow(AiProviderId.GEMINI_FIREBASE_IMAGE)
    val activeImageProvider: StateFlow<AiProviderId> = _activeImageProvider.asStateFlow()

    private val _lastRoutingBannerBn = MutableStateFlow("")
    val lastRoutingBannerBn: StateFlow<String> = _lastRoutingBannerBn.asStateFlow()

    fun refreshConfigurationHealth() {
        AiProviderId.entries.forEach { provider ->
            if (provider == AiProviderId.LOCAL_QWEN) {
                healthTracker.markConfiguredState(provider, localQwenEngine.isModelReadyToInfer())
            } else {
                healthTracker.markConfiguredState(provider, keyVault.hasCredentials(provider.id))
            }
        }
    }

    fun resolveTextOrder(settings: LocalAppSettings): List<AiProviderId> {
        if (settings.hybridMode == "OFFLINE_ONLY") {
            return listOf(AiProviderId.LOCAL_QWEN)
        }

        val online = isOnlineCheck()
        val preferred = AiProviderId.fromId(settings.preferredTextProvider)
            ?.takeIf { !it.isImageProvider }

        val defaultOnlineChain = listOf(
            AiProviderId.GEMINI_FIREBASE,
            AiProviderId.GEMINI_DIRECT,
            AiProviderId.GROQ,
            AiProviderId.CLOUDFLARE_TEXT,
            AiProviderId.OPENAI_CUSTOM
        )

        if (!online) {
            return if (settings.hybridMode == "AUTO") {
                listOf(AiProviderId.LOCAL_QWEN)
            } else {
                emptyList()
            }
        }

        val orderedOnline = if (preferred != null && preferred != AiProviderId.LOCAL_QWEN) {
            if (settings.autoProviderSwitching) {
                listOf(preferred) + defaultOnlineChain.filter { it != preferred }
            } else {
                listOf(preferred)
            }
        } else {
            defaultOnlineChain
        }

        val eligibleOnline = orderedOnline.filter { id ->
            val cfg = keyVault.getConfig(id.id)
            val isPreferredExplicit = (id == preferred)
            (id == AiProviderId.GEMINI_FIREBASE || keyVault.hasCredentials(id.id)) &&
                cfg.enabled &&
                (healthTracker.canAttempt(id) || isPreferredExplicit)
        }.ifEmpty {
            // If every online provider is temporarily cooling down, still try Firebase or configured providers
            orderedOnline.filter { id ->
                id == AiProviderId.GEMINI_FIREBASE || keyVault.hasCredentials(id.id)
            }
        }

        return when {
            preferred == AiProviderId.LOCAL_QWEN && settings.autoProviderSwitching ->
                listOf(AiProviderId.LOCAL_QWEN) + eligibleOnline
            preferred == AiProviderId.LOCAL_QWEN ->
                listOf(AiProviderId.LOCAL_QWEN)
            settings.hybridMode == "AUTO" ->
                eligibleOnline + AiProviderId.LOCAL_QWEN
            else -> eligibleOnline
        }
    }

    fun resolveImageOrder(settings: LocalAppSettings): List<AiProviderId> {
        if (!isOnlineCheck() || settings.hybridMode == "OFFLINE_ONLY") {
            return emptyList()
        }
        val preferred = AiProviderId.fromId(settings.preferredImageProvider)
            ?.takeIf { it.isImageProvider }
        val defaultChain = listOf(
            AiProviderId.GEMINI_FIREBASE_IMAGE,
            AiProviderId.GEMINI_DIRECT_IMAGE,
            AiProviderId.CLOUDFLARE_FLUX,
            AiProviderId.OPENAI_IMAGE
        )
        val ordered = if (preferred != null) {
            if (settings.autoProviderSwitching) {
                listOf(preferred) + defaultChain.filter { it != preferred }
            } else {
                listOf(preferred)
            }
        } else {
            defaultChain
        }
        return ordered.filter { id ->
            val cfg = keyVault.getConfig(id.id)
            val explicit = (id == preferred)
            (id == AiProviderId.GEMINI_FIREBASE_IMAGE || keyVault.hasCredentials(id.id)) &&
                (cfg.enabled || explicit) &&
                (healthTracker.canAttempt(id) || explicit)
        }.ifEmpty {
            ordered.filter { id -> id == AiProviderId.GEMINI_FIREBASE_IMAGE || keyVault.hasCredentials(id.id) }
        }
    }

    fun streamChat(
        userMessage: String,
        historyMessages: List<ChatMessage>,
        memoryContext: List<String>,
        languageCode: String,
        onlineSearchEnabled: Boolean,
        attachedImage: Bitmap? = null,
        screenBitmap: Bitmap? = null,
        onProviderUsed: (AiProviderId) -> Unit = {}
    ): Flow<String> = flow {
        val settings = settingsProvider()
        val candidates = resolveTextOrder(settings)
        if (candidates.isEmpty()) {
            throw IllegalStateException("বেবি, ইন্টারনেট সংযোগ নেই এবং Offline-Only বন্ধ রয়েছে। Settings থেকে অফলাইন Qwen3 মডেল চালু করো।")
        }

        val historyPairs = historyMessages.takeLast(12).map {
            (if (it.role == "model") "model" else "user") to it.content
        }
        val images = listOfNotNull(attachedImage, screenBitmap)
        val errors = mutableListOf<String>()

        for ((index, providerId) in candidates.withIndex()) {
            val start = System.currentTimeMillis()
            try {
                _activeTextProvider.value = providerId
                onProviderUsed(providerId)

                if (index > 0) {
                    _lastRoutingBannerBn.value =
                        "স্বয়ংক্রিয়ভাবে ${providerId.displayNameBn}-এ সুইচ করা হয়েছে।"
                } else {
                    _lastRoutingBannerBn.value = ""
                }

                var finalEmitted = ""
                when (providerId) {
                    AiProviderId.GEMINI_FIREBASE -> {
                        firebaseDelegate.streamChatReply(
                            userMessage = userMessage,
                            historyPairs = historyPairs,
                            memoryContext = memoryContext,
                            languageCode = languageCode,
                            onlineSearchEnabled = onlineSearchEnabled,
                            attachedImage = attachedImage,
                            screenBitmap = screenBitmap
                        ).collect { cumulative ->
                            finalEmitted = cumulative
                            emit(cumulative)
                        }
                    }

                    AiProviderId.LOCAL_QWEN -> {
                        if (attachedImage != null || screenBitmap != null) {
                            // Local Qwen3 text model cannot inspect pixels directly; if text query is empty fail cleanly
                            val visionNote = "[অফলাইন মোডে ছবি বিশ্লেষণ সীমিত — টেক্সট প্রশ্নের উত্তর দেওয়া হচ্ছে]\n"
                            streamLocalQwen(
                                userMessage = "$visionNote$userMessage",
                                historyMessages = historyMessages,
                                memoryContext = memoryContext,
                                languageCode = languageCode,
                                settings = settings
                            ).collect { cumulative ->
                                finalEmitted = cumulative
                                emit(cumulative)
                            }
                        } else {
                            streamLocalQwen(
                                userMessage = userMessage,
                                historyMessages = historyMessages,
                                memoryContext = memoryContext,
                                languageCode = languageCode,
                                settings = settings
                            ).collect { cumulative ->
                                finalEmitted = cumulative
                                emit(cumulative)
                            }
                        }
                    }

                    else -> {
                        val adapter = textAdapters[providerId]
                            ?: throw ProviderCallException(
                                providerId,
                                ProviderFailureReason.BAD_REQUEST,
                                0,
                                "অ্যাডাপ্টার পাওয়া যায়নি"
                            )
                        val cfg = keyVault.getConfig(providerId.id)
                        val request = buildOnlineRequest(
                            systemPrompt = buildMayaSystemPrompt(languageCode, memoryContext),
                            historyPairs = historyPairs,
                            userMessage = userMessage,
                            images = images
                        )
                        adapter.streamChat(cfg, request).collect { cumulative ->
                            finalEmitted = cumulative
                            emit(cumulative)
                        }
                    }
                }

                if (finalEmitted.isNotBlank()) {
                    val latency = (System.currentTimeMillis() - start).coerceAtLeast(1L)
                    healthTracker.recordSuccess(
                        providerId = providerId,
                        latencyMs = latency,
                        estimatedTokens = ProviderHealthTracker.estimateTokens(userMessage + finalEmitted)
                    )
                    return@flow
                } else {
                    throw ProviderCallException(
                        providerId,
                        ProviderFailureReason.SERVER_ERROR,
                        0,
                        "${providerId.displayNameBn} থেকে খালি উত্তর এসেছে।"
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                val latency = (System.currentTimeMillis() - start).coerceAtLeast(1L)
                val classified = classifyThrowable(providerId, t)
                healthTracker.recordFailure(
                    providerId = providerId,
                    reason = classified.reason,
                    httpCode = classified.httpCode,
                    errorMessageBn = classified.userMessageBn,
                    latencyMs = latency
                )
                errors += "${providerId.displayNameBn}: ${classified.userMessageBn}"
            }
        }

        val summary = if (errors.isNotEmpty()) {
            "বেবি, এই মুহূর্তে কোনো AI প্রোভাইডার সাড়া দেয়নি:\n• " + errors.joinToString("\n• ")
        } else {
            "কোনো AI প্রোভাইডার পাওয়া যায়নি।"
        }
        throw IllegalStateException(summary)
    }

    private fun streamLocalQwen(
        userMessage: String,
        historyMessages: List<ChatMessage>,
        memoryContext: List<String>,
        languageCode: String,
        settings: LocalAppSettings
    ): Flow<String> = channelFlow {
        if (!localQwenEngine.isModelReadyToInfer()) {
            throw ProviderCallException(
                AiProviderId.LOCAL_QWEN,
                ProviderFailureReason.MODEL_NOT_READY,
                0,
                "অফলাইন Qwen3-1.7B মডেল এখনো ডাউনলোড করা হয়নি। Settings → Offline AI থেকে মডেল ডাউনলোড করো বেবি।"
            )
        }
        val memSummary = memoryContext.take(6).joinToString("\n")
        val res = localQwenEngine.generateReply(
            userPrompt = userMessage,
            history = historyMessages,
            memorySummary = memSummary,
            languageCode = languageCode,
            threads = settings.localThreads,
            contextSize = settings.localContextSize,
            temperature = settings.localTemperature,
            onPartialUpdate = { partial ->
                trySend(partial)
            }
        )
        res.onSuccess { finalStr ->
            trySend(finalStr)
            close()
        }.onFailure { err ->
            close(
                ProviderCallException(
                    AiProviderId.LOCAL_QWEN,
                    ProviderFailureReason.MODEL_NOT_READY,
                    0,
                    err.message ?: "অফলাইন মডেল উত্তর দিতে পারেনি।",
                    err
                )
            )
        }
        awaitClose {}
    }

    suspend fun completeQuickText(
        prompt: String,
        useSearch: Boolean = false,
        languageCode: String = "bn",
        memoryContext: List<String> = emptyList()
    ): RoutedTextResult {
        val settings = settingsProvider()
        val candidates = resolveTextOrder(settings)
        if (candidates.isEmpty()) {
            throw IllegalStateException("ইন্টারনেট নেই এবং অফলাইন মডেল প্রস্তুত নয়।")
        }
        val errors = mutableListOf<String>()

        for (providerId in candidates) {
            val start = System.currentTimeMillis()
            try {
                _activeTextProvider.value = providerId
                val reply = when (providerId) {
                    AiProviderId.GEMINI_FIREBASE ->
                        firebaseDelegate.generateQuickText(prompt, useSearch)
                    AiProviderId.LOCAL_QWEN -> {
                        if (!localQwenEngine.isModelReadyToInfer()) {
                            throw ProviderCallException(
                                providerId,
                                ProviderFailureReason.MODEL_NOT_READY,
                                0,
                                "অফলাইন Qwen3 মডেল প্রস্তুত নয়।"
                            )
                        }
                        localQwenEngine.generateReply(
                            userPrompt = prompt,
                            history = emptyList(),
                            memorySummary = memoryContext.take(4).joinToString("\n"),
                            languageCode = languageCode,
                            threads = settings.localThreads,
                            contextSize = settings.localContextSize,
                            temperature = settings.localTemperature
                        ).getOrThrow()
                    }
                    else -> {
                        val adapter = textAdapters[providerId]
                            ?: throw ProviderCallException(providerId, ProviderFailureReason.BAD_REQUEST, 0, "অ্যাডাপ্টার নেই")
                        val raw = adapter.completeChat(
                            keyVault.getConfig(providerId.id),
                            buildOnlineRequest(
                                systemPrompt = buildMayaSystemPrompt(languageCode, memoryContext),
                                historyPairs = emptyList(),
                                userMessage = prompt
                            )
                        )
                        BengaliVoiceEngine.parseEmotionAndCleanText(raw).cleanText.ifBlank { raw }
                    }
                }
                val latency = (System.currentTimeMillis() - start).coerceAtLeast(1L)
                healthTracker.recordSuccess(
                    providerId,
                    latency,
                    ProviderHealthTracker.estimateTokens(prompt + reply)
                )
                return RoutedTextResult(reply, providerId)
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                val classified = classifyThrowable(providerId, t)
                healthTracker.recordFailure(
                    providerId,
                    classified.reason,
                    classified.httpCode,
                    classified.userMessageBn,
                    (System.currentTimeMillis() - start).coerceAtLeast(1L)
                )
                errors += "${providerId.displayNameBn}: ${classified.userMessageBn}"
            }
        }
        throw IllegalStateException("AI উত্তর পাওয়া যায়নি:\n• ${errors.joinToString("\n• ")}")
    }

    suspend fun analyzeMultimodal(bitmap: Bitmap, prompt: String, languageCode: String = "bn"): RoutedTextResult {
        val settings = settingsProvider()
        val candidates = resolveTextOrder(settings).filter { it != AiProviderId.LOCAL_QWEN }
        val errors = mutableListOf<String>()

        for (providerId in candidates) {
            val start = System.currentTimeMillis()
            try {
                _activeTextProvider.value = providerId
                val reply = when (providerId) {
                    AiProviderId.GEMINI_FIREBASE -> firebaseDelegate.analyzeImageMultimodal(bitmap, prompt)
                    else -> {
                        val adapter = textAdapters[providerId] ?: continue
                        val raw = adapter.completeChat(
                            keyVault.getConfig(providerId.id),
                            buildOnlineRequest(
                                systemPrompt = buildMayaSystemPrompt(languageCode, emptyList()),
                                historyPairs = emptyList(),
                                userMessage = prompt,
                                images = listOf(bitmap)
                            )
                        )
                        BengaliVoiceEngine.parseEmotionAndCleanText(raw).cleanText.ifBlank { raw }
                    }
                }
                val latency = (System.currentTimeMillis() - start).coerceAtLeast(1L)
                healthTracker.recordSuccess(providerId, latency, ProviderHealthTracker.estimateTokens(prompt + reply))
                return RoutedTextResult(reply, providerId)
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                val classified = classifyThrowable(providerId, t)
                healthTracker.recordFailure(
                    providerId,
                    classified.reason,
                    classified.httpCode,
                    classified.userMessageBn,
                    (System.currentTimeMillis() - start).coerceAtLeast(1L)
                )
                errors += "${providerId.displayNameBn}: ${classified.userMessageBn}"
            }
        }
        throw IllegalStateException("ছবি বিশ্লেষণ ব্যর্থ হয়েছে:\n• ${errors.joinToString("\n• ")}")
    }

    suspend fun analyzeScreen(screenBitmap: Bitmap, question: String, languageCode: String): RoutedTextResult {
        val q = question.trim().ifBlank {
            "বেবি, এই অ্যান্ড্রয়েড স্ক্রিনে কী কী লেখা (OCR), বাটন বা অ্যাপ দেখা যাচ্ছে তা সহজ বাংলায় বুঝিয়ে বলো এবং পরের ধাপগুলো নির্দেশ করো।"
        }
        val settings = settingsProvider()
        val candidates = resolveTextOrder(settings).filter { it != AiProviderId.LOCAL_QWEN }
        val errors = mutableListOf<String>()
        for (providerId in candidates) {
            val start = System.currentTimeMillis()
            try {
                _activeTextProvider.value = providerId
                val reply = when (providerId) {
                    AiProviderId.GEMINI_FIREBASE -> firebaseDelegate.analyzeScreenContent(screenBitmap, q, languageCode)
                    else -> {
                        val adapter = textAdapters[providerId] ?: continue
                        adapter.completeChat(
                            keyVault.getConfig(providerId.id),
                            buildOnlineRequest(
                                systemPrompt = buildMayaSystemPrompt(languageCode, emptyList()),
                                historyPairs = emptyList(),
                                userMessage = "Analyze this Android screen screenshot (OCR + UI buttons) and answer in Bangladeshi Bengali for বেবি: $q",
                                images = listOf(screenBitmap)
                            )
                        )
                    }
                }
                val latency = (System.currentTimeMillis() - start).coerceAtLeast(1L)
                healthTracker.recordSuccess(providerId, latency, ProviderHealthTracker.estimateTokens(q + reply))
                return RoutedTextResult(reply, providerId)
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                val classified = classifyThrowable(providerId, t)
                healthTracker.recordFailure(
                    providerId,
                    classified.reason,
                    classified.httpCode,
                    classified.userMessageBn,
                    (System.currentTimeMillis() - start).coerceAtLeast(1L)
                )
                errors += "${providerId.displayNameBn}: ${classified.userMessageBn}"
            }
        }
        throw IllegalStateException("স্ক্রিন বিশ্লেষণ করা যায়নি:\n• ${errors.joinToString("\n• ")}")
    }

    suspend fun planAutonomousWorkflow(instruction: String): AgentStepPlan {
        val settings = settingsProvider()
        val candidates = resolveTextOrder(settings)
        val errors = mutableListOf<String>()

        for (providerId in candidates) {
            val start = System.currentTimeMillis()
            try {
                _activeTextProvider.value = providerId
                val plan = when (providerId) {
                    AiProviderId.GEMINI_FIREBASE -> firebaseDelegate.planAutonomousWorkflow(instruction)
                    AiProviderId.LOCAL_QWEN -> {
                        if (!localQwenEngine.isModelReadyToInfer()) {
                            throw ProviderCallException(providerId, ProviderFailureReason.MODEL_NOT_READY, 0, "অফলাইন মডেল প্রস্তুত নয়")
                        }
                        val reply = localQwenEngine.generateReply(
                            userPrompt = "এই কাজটি কীভাবে ধাপে ধাপে করবে বাংলায় বলো: $instruction",
                            history = emptyList(),
                            memorySummary = "",
                            languageCode = "bn",
                            threads = settings.localThreads,
                            contextSize = settings.localContextSize,
                            temperature = settings.localTemperature
                        ).getOrThrow()
                        AgentStepPlan(
                            objective = instruction,
                            assignedAgents = listOf("অফলাইন Qwen3 এজেন্ট", "ব্যক্তিগত সহকারী"),
                            steps = reply.lines().map { it.trim() }.filter { it.isNotBlank() }.take(6)
                                .ifEmpty { listOf(reply) },
                            requiredPermissions = emptyList(),
                            requiresApproval = false,
                            bengaliSummary = reply
                        )
                    }
                    else -> {
                        val adapter = textAdapters[providerId] ?: continue
                        val prompt = """
                            Return ONLY valid JSON with keys:
                            {"objective": "...", "assignedAgents": ["..."], "steps": ["..."], "requiredPermissions": ["..."], "requiresApproval": true, "bengaliSummary": "..."}
                            Task in Bangladeshi Bengali (Mayaboti addressing বেবি): "$instruction"
                        """.trimIndent()
                        val raw = adapter.completeChat(
                            keyVault.getConfig(providerId.id),
                            buildOnlineRequest(
                                systemPrompt = "Respond ONLY in valid JSON object without markdown fences.",
                                historyPairs = emptyList(),
                                userMessage = prompt,
                                jsonMode = true
                            )
                        )
                        parseAgentPlanJson(raw, instruction)
                    }
                }
                healthTracker.recordSuccess(
                    providerId,
                    (System.currentTimeMillis() - start).coerceAtLeast(1L),
                    ProviderHealthTracker.estimateTokens(instruction + plan.bengaliSummary)
                )
                return plan
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                val classified = classifyThrowable(providerId, t)
                healthTracker.recordFailure(
                    providerId,
                    classified.reason,
                    classified.httpCode,
                    classified.userMessageBn,
                    (System.currentTimeMillis() - start).coerceAtLeast(1L)
                )
                errors += classified.userMessageBn
            }
        }
        throw IllegalStateException("এজেন্ট পরিকল্পনা তৈরি করা যায়নি:\n• ${errors.joinToString("\n• ")}")
    }

    suspend fun generateYouTubePackage(topic: String, languageCode: String): YouTubeMetadataPackage {
        val settings = settingsProvider()
        val candidates = resolveTextOrder(settings)
        val errors = mutableListOf<String>()

        for (providerId in candidates) {
            val start = System.currentTimeMillis()
            try {
                _activeTextProvider.value = providerId
                val pkg = when (providerId) {
                    AiProviderId.GEMINI_FIREBASE -> firebaseDelegate.generateYouTubePackage(topic, languageCode)
                    AiProviderId.LOCAL_QWEN -> {
                        if (!localQwenEngine.isModelReadyToInfer()) {
                            throw ProviderCallException(providerId, ProviderFailureReason.MODEL_NOT_READY, 0, "অফলাইন মডেল প্রস্তুত নয়")
                        }
                        val raw = localQwenEngine.generateReply(
                            userPrompt = "YouTube ভিডিও টপিক '$topic'-এর জন্য ৩টি বাংলা হুক, ৩টি টাইটেল, বিবরণ এবং থাম্বনেইল প্রম্পট লিখে দাও।",
                            history = emptyList(),
                            memorySummary = "",
                            languageCode = languageCode,
                            threads = settings.localThreads,
                            contextSize = settings.localContextSize,
                            temperature = settings.localTemperature
                        ).getOrThrow()
                        YouTubeMetadataPackage(
                            hooks = listOf(raw.lines().firstOrNull().orEmpty().ifBlank { "$topic নিয়ে অসাধারণ ভিডিও!" }),
                            titles = listOf("$topic — সম্পূর্ণ গাইড", "$topic: যা জানা জরুরি"),
                            description = raw,
                            tags = listOf(topic, "Bangla", "MayabotiAI"),
                            category = "Education",
                            thumbnailPrompt = "High contrast vibrant YouTube thumbnail for $topic, bold text space, cinematic lighting"
                        )
                    }
                    else -> {
                        val adapter = textAdapters[providerId] ?: continue
                        val prompt = """
                            Return ONLY valid JSON:
                            {"hooks":["..."],"titles":["..."],"description":"...","tags":["..."],"category":"...","thumbnailPrompt":"..."}
                            Topic: "$topic". Language: $languageCode.
                        """.trimIndent()
                        val raw = adapter.completeChat(
                            keyVault.getConfig(providerId.id),
                            buildOnlineRequest(
                                systemPrompt = "Respond ONLY in valid JSON object without markdown fences.",
                                historyPairs = emptyList(),
                                userMessage = prompt,
                                jsonMode = true
                            )
                        )
                        parseYoutubeJson(raw, topic)
                    }
                }
                healthTracker.recordSuccess(
                    providerId,
                    (System.currentTimeMillis() - start).coerceAtLeast(1L),
                    ProviderHealthTracker.estimateTokens(topic + pkg.description)
                )
                return pkg
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                val classified = classifyThrowable(providerId, t)
                healthTracker.recordFailure(
                    providerId,
                    classified.reason,
                    classified.httpCode,
                    classified.userMessageBn,
                    (System.currentTimeMillis() - start).coerceAtLeast(1L)
                )
                errors += classified.userMessageBn
            }
        }
        throw IllegalStateException("ইউটিউব প্যাকেজ তৈরি করা যায়নি:\n• ${errors.joinToString("\n• ")}")
    }

    suspend fun generateImage(
        promptText: String,
        aspectRatioLabel: String,
        styleLabel: String
    ): RoutedImageResult {
        val settings = settingsProvider()
        val candidates = resolveImageOrder(settings)
        if (candidates.isEmpty()) {
            throw IllegalStateException("ছবি তৈরির জন্য ইন্টারনেট সংযোগ এবং অন্তত একটি অনলাইন ইমেজ প্রোভাইডার প্রয়োজন।")
        }
        val errors = mutableListOf<String>()

        for ((index, providerId) in candidates.withIndex()) {
            val start = System.currentTimeMillis()
            try {
                _activeImageProvider.value = providerId
                if (index > 0) {
                    _lastRoutingBannerBn.value =
                        "ইমেজ প্রোভাইডার স্বয়ংক্রিয়ভাবে ${providerId.displayNameBn}-এ সুইচ হয়েছে।"
                }
                val bmp = when (providerId) {
                    AiProviderId.GEMINI_FIREBASE_IMAGE ->
                        firebaseDelegate.generateImage(promptText, aspectRatioLabel, styleLabel)
                    else -> {
                        val adapter = imageAdapters[providerId]
                            ?: throw ProviderCallException(providerId, ProviderFailureReason.BAD_REQUEST, 0, "ইমেজ অ্যাডাপ্টার নেই")
                        adapter.generateImage(keyVault.getConfig(providerId.id), promptText, aspectRatioLabel, styleLabel)
                    }
                }
                val latency = (System.currentTimeMillis() - start).coerceAtLeast(1L)
                healthTracker.recordSuccess(providerId, latency, 500L)
                return RoutedImageResult(bmp, providerId)
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                val classified = classifyThrowable(providerId, t)
                healthTracker.recordFailure(
                    providerId,
                    classified.reason,
                    classified.httpCode,
                    classified.userMessageBn,
                    (System.currentTimeMillis() - start).coerceAtLeast(1L)
                )
                errors += "${providerId.displayNameBn}: ${classified.userMessageBn}"
            }
        }
        throw IllegalStateException("ছবি তৈরি করা যায়নি:\n• ${errors.joinToString("\n• ")}")
    }

    suspend fun editImage(inputBitmap: Bitmap, editInstruction: String): RoutedImageResult {
        val start = System.currentTimeMillis()
        return try {
            _activeImageProvider.value = AiProviderId.GEMINI_FIREBASE_IMAGE
            val bmp = firebaseDelegate.editImage(inputBitmap, editInstruction)
            healthTracker.recordSuccess(
                AiProviderId.GEMINI_FIREBASE_IMAGE,
                (System.currentTimeMillis() - start).coerceAtLeast(1L),
                500L
            )
            RoutedImageResult(bmp, AiProviderId.GEMINI_FIREBASE_IMAGE)
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            val classified = classifyThrowable(AiProviderId.GEMINI_FIREBASE_IMAGE, t)
            healthTracker.recordFailure(
                AiProviderId.GEMINI_FIREBASE_IMAGE,
                classified.reason,
                classified.httpCode,
                classified.userMessageBn,
                (System.currentTimeMillis() - start).coerceAtLeast(1L)
            )
            throw IllegalStateException("ইমেজ এডিট ব্যর্থ হয়েছে: ${classified.userMessageBn}", t)
        }
    }

    suspend fun testProviderConnection(providerId: AiProviderId): ProviderTestResult {
        if (providerId == AiProviderId.LOCAL_QWEN) {
            val ready = localQwenEngine.isModelReadyToInfer()
            return ProviderTestResult(
                providerId = providerId,
                success = ready,
                latencyMs = 1L,
                messageBn = if (ready) {
                    "অফলাইন Qwen3-1.7B GGUF মডেল ও নেটিভ ইঞ্জিন প্রস্তুত।"
                } else {
                    "অফলাইন মডেল ফাইল পাওয়া যায়নি। Settings থেকে ডাউনলোড করুন।"
                },
                resolvedModel = AiProviderId.LOCAL_QWEN.defaultModelId
            )
        }

        if (providerId == AiProviderId.GEMINI_FIREBASE || providerId == AiProviderId.GEMINI_FIREBASE_IMAGE) {
            val start = System.currentTimeMillis()
            return try {
                val res = if (providerId == AiProviderId.GEMINI_FIREBASE) {
                    firebaseDelegate.generateQuickText("Reply only OK", useSearch = false)
                } else {
                    // Validate text capability via Firebase AI as non-wasteful check
                    firebaseDelegate.generateQuickText("Reply OK", useSearch = false)
                }
                val lat = (System.currentTimeMillis() - start).coerceAtLeast(1L)
                healthTracker.recordSuccess(providerId, lat, 10L)
                ProviderTestResult(
                    providerId,
                    res.isNotBlank(),
                    lat,
                    "${providerId.displayNameBn} সংযুক্ত ও সক্রিয় (${lat} ms)।",
                    providerId.defaultModelId
                )
            } catch (t: Throwable) {
                val classified = classifyThrowable(providerId, t)
                val lat = (System.currentTimeMillis() - start).coerceAtLeast(1L)
                healthTracker.recordFailure(providerId, classified.reason, classified.httpCode, classified.userMessageBn, lat)
                ProviderTestResult(providerId, false, lat, classified.userMessageBn)
            }
        }

        val cfg: ProviderKeyConfig = keyVault.getConfig(providerId.id)
        val result = if (providerId.isImageProvider) {
            imageAdapters[providerId]?.testConnection(cfg)
                ?: ProviderTestResult(providerId, false, 0L, "ইমেজ অ্যাডাপ্টার পাওয়া যায়নি")
        } else {
            textAdapters[providerId]?.testConnection(cfg)
                ?: ProviderTestResult(providerId, false, 0L, "টেক্সট অ্যাডাপ্টার পাওয়া যায়নি")
        }

        if (result.success) {
            healthTracker.recordSuccess(providerId, result.latencyMs, 5L)
        } else {
            healthTracker.recordFailure(providerId, ProviderFailureReason.AUTH_ERROR, 0, result.messageBn, result.latencyMs)
        }
        return result
    }

    private fun buildOnlineRequest(
        systemPrompt: String,
        historyPairs: List<Pair<String, String>>,
        userMessage: String,
        images: List<Bitmap> = emptyList(),
        jsonMode: Boolean = false
    ): OnlineChatRequest = OnlineChatRequest(
        systemPrompt = systemPrompt,
        historyPairs = historyPairs,
        userMessage = userMessage,
        attachedImages = images,
        maxTokens = 2048,
        temperature = 0.7f,
        jsonMode = jsonMode
    )

    private fun buildMayaSystemPrompt(languageCode: String, memoryContext: List<String>): String {
        val langRule = when (languageCode) {
            "en" -> "Respond warmly as MAYABOTI (মায়াবতী) in natural English addressing the user as baby."
            "hi" -> "Respond warmly as MAYABOTI (মায়াবতী) in natural Hindi addressing the user as baby."
            else -> "সবসময় সহজ, প্রাণবন্ত, সুরেলা ও মিষ্টি বাংলাদেশি বাংলায় কথা বলবে এবং ব্যবহারকারীকে আদর করে 'বেবি' বলে ডাকবে।"
        }
        val memoryPart = if (memoryContext.isNotEmpty()) {
            "\nবেবির সংরক্ষিত স্মৃতি:\n- " + memoryContext.take(6).joinToString("\n- ")
        } else ""
        return """
            তুমি মায়াবতী (MAYABOTI), বেবির ব্যক্তিগত, স্নেহশীল, মধুরভাষী ও বুদ্ধিমতী এআই সঙ্গী।
            $langRule
            প্রতিটি কথোপকথনমূলক উত্তরের শুরুতে প্রাসঙ্গিক একটি ইমোশন ট্যাগ দাও: [EMOTION:NORMAL], [EMOTION:HAPPINESS], [EMOTION:ANGER], [EMOTION:SADNESS], [EMOTION:AFFECTION], [EMOTION:JEALOUSY], [EMOTION:UPSET], [EMOTION:LAUGHTER], [EMOTION:CRYING], [EMOTION:CARING], [EMOTION:EXCITEMENT], [EMOTION:COMFORTING], [EMOTION:PLAYFULNESS], [EMOTION:SERIOUSNESS], [EMOTION:SURPRISE]।
            কখনোই নিজেকে রোবট বা কাস্টমার-সার্ভিস বট বলবে না।$memoryPart
        """.trimIndent()
    }

    private fun parseAgentPlanJson(raw: String, fallbackObjective: String): AgentStepPlan {
        val clean = stripJsonFences(raw)
        val json = JSONObject(clean)
        val agents = json.optJSONArray("assignedAgents")
        val steps = json.optJSONArray("steps")
        val perms = json.optJSONArray("requiredPermissions")
        return AgentStepPlan(
            objective = json.optString("objective", fallbackObjective),
            assignedAgents = (0 until (agents?.length() ?: 0)).mapNotNull { agents?.optString(it) },
            steps = (0 until (steps?.length() ?: 0)).mapNotNull { steps?.optString(it) },
            requiredPermissions = (0 until (perms?.length() ?: 0)).mapNotNull { perms?.optString(it) },
            requiresApproval = json.optBoolean("requiresApproval", true),
            bengaliSummary = json.optString("bengaliSummary", fallbackObjective)
        )
    }

    private fun parseYoutubeJson(raw: String, fallbackTopic: String): YouTubeMetadataPackage {
        val clean = stripJsonFences(raw)
        val json = JSONObject(clean)
        val hooks = json.optJSONArray("hooks")
        val titles = json.optJSONArray("titles")
        val tags = json.optJSONArray("tags")
        return YouTubeMetadataPackage(
            hooks = (0 until (hooks?.length() ?: 0)).mapNotNull { hooks?.optString(it) },
            titles = (0 until (titles?.length() ?: 0)).mapNotNull { titles?.optString(it) },
            description = json.optString("description", fallbackTopic),
            tags = (0 until (tags?.length() ?: 0)).mapNotNull { tags?.optString(it) },
            category = json.optString("category", "People & Blogs"),
            thumbnailPrompt = json.optString("thumbnailPrompt", "Cinematic YouTube thumbnail for $fallbackTopic")
        )
    }

    private fun stripJsonFences(raw: String): String {
        val trimmed = raw.trim()
        val unwrapped = trimmed
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val startIdx = unwrapped.indexOf('{')
        val endIdx = unwrapped.lastIndexOf('}')
        return if (startIdx in 0 until endIdx) unwrapped.substring(startIdx, endIdx + 1) else unwrapped
    }

    private fun classifyThrowable(providerId: AiProviderId, t: Throwable): ProviderCallException {
        if (t is ProviderCallException) return t
        val msg = t.message.orEmpty()
        val lower = msg.lowercase()
        val reason = when {
            t is TimeoutCancellationException || "timeout" in lower || "deadline" in lower ->
                ProviderFailureReason.TIMEOUT
            "app check" in lower || "appcheck" in lower || "too many attempts" in lower ->
                ProviderFailureReason.APP_CHECK_ERROR
            "limit: 0" in lower || "free_tier" in lower || "resource_exhausted" in lower ->
                ProviderFailureReason.QUOTA_ZERO
            "429" in lower || "quota" in lower || "rate limit" in lower ->
                ProviderFailureReason.RATE_LIMITED
            "401" in lower || "403" in lower || "api key" in lower ->
                ProviderFailureReason.AUTH_ERROR
            "unknownhost" in lower || "network" in lower || "unable to resolve" in lower ->
                ProviderFailureReason.NETWORK_OFFLINE
            else -> ProviderFailureReason.SERVER_ERROR
        }
        val code = when (reason) {
            ProviderFailureReason.APP_CHECK_ERROR -> 403
            ProviderFailureReason.QUOTA_ZERO, ProviderFailureReason.RATE_LIMITED -> 429
            ProviderFailureReason.AUTH_ERROR -> 401
            ProviderFailureReason.TIMEOUT -> 408
            else -> 500
        }
        val bnMsg = when (reason) {
            ProviderFailureReason.APP_CHECK_ERROR ->
                "Firebase App Check টোকেন যাচাই ব্যর্থ (403) — বিকল্প API বা অফলাইন মডেলে নেওয়া হচ্ছে।"
            ProviderFailureReason.QUOTA_ZERO ->
                "${providerId.displayNameBn} ফ্রি কোটা শেষ (limit=0)।"
            ProviderFailureReason.RATE_LIMITED ->
                "${providerId.displayNameBn} রেট-লিমিটে পৌঁছেছে (429)।"
            ProviderFailureReason.AUTH_ERROR ->
                "${providerId.displayNameBn} API Key ত্রুটি।"
            ProviderFailureReason.TIMEOUT ->
                "${providerId.displayNameBn} সংযোগ টাইমআউট হয়েছে।"
            ProviderFailureReason.NETWORK_OFFLINE ->
                "${providerId.displayNameBn} নেটওয়ার্ক পাওয়া যায়নি।"
            else ->
                msg.ifBlank { "${providerId.displayNameBn} থেকে উত্তর পাওয়া যায়নি।" }
        }
        return ProviderCallException(providerId, reason, code, bnMsg, t)
    }
}
