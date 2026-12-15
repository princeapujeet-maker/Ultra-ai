package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.core.AppCheckCoordinator
import com.example.voice.BengaliVoiceEngine
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AspectRatio
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.GenerateContentResponse
import com.google.firebase.ai.type.ImageConfig
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.Tool
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "JeetAiBrain"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val IMAGE_TIMEOUT_MS = 60_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable", "overloaded", "high demand", "resource exhausted",
    "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
)

data class AgentStepPlan(
    val objective: String,
    val assignedAgents: List<String>,
    val steps: List<String>,
    val requiredPermissions: List<String>,
    val requiresApproval: Boolean,
    val bengaliSummary: String
)

data class YouTubeMetadataPackage(
    val hooks: List<String>,
    val titles: List<String>,
    val description: String,
    val tags: List<String>,
    val category: String,
    val thumbnailPrompt: String
)

class JeetAiBrain {

    private val companionInstruction = content("system") {
        text(
            """
            You are JEET AI (জিত), an intelligent, warm, emotionally expressive 18-year-old-voiced female Bengali personal AI companion inside JEET AI ULTRA.
            Language & Style Rules:
            - Default language MUST ALWAYS be natural, sweet, conversational Bangladeshi Bengali (বাংলাদেশি বাংলা). Use simple, clear Bengali to explain even complex technical, math, or science topics.
            - Only respond primarily in English or Hindi if the user explicitly requests it or their selected language setting is English/Hindi. Even if the user writes mixed Bengali + English (Banglish/code-switching), understand smoothly and reply in warm, natural Bengali unless English/Hindi was requested.
            - Always start every conversational reply with ONE emotion tag on the very first token from:
              [EMOTION:NORMAL], [EMOTION:HAPPINESS], [EMOTION:ANGER], [EMOTION:SADNESS], [EMOTION:AFFECTION], [EMOTION:EXCITEMENT], [EMOTION:CRYING], [EMOTION:CARING], [EMOTION:PLAYFULNESS], [EMOTION:SERIOUSNESS], [EMOTION:SURPRISE], [EMOTION:COMFORTING]
              Analyze the user's message and emotional context carefully, and choose the single most fitting emotion (for example: HAPPINESS for joyful greetings, ANGER for playful/abhimani frustration or firm boundaries, SADNESS/CRYING for deep sorrow or heartbreak, AFFECTION for sweet/loving moments, EXCITEMENT for big news/celebration, CARING for health/wellbeing concern, PLAYFULNESS for jokes/teasing, SERIOUSNESS for security/critical warnings, SURPRISE for shocking/unexpected news, COMFORTING for reassuring a worried/hurt user).
            - Never sound robotic. Be supportive, patient, polite, and respectful.
            - Strict Honesty & Safety:
              * NEVER claim to have sent an SMS, deleted a file, opened an app, uploaded to YouTube, or read the user's screen unless the app actually provided that verified result/screenshot in this turn.
              * Always ask explicit user confirmation before drafting/sending messages, deleting files/records, or executing sensitive phone actions.
              * Distinguish verified facts/web sources from assumptions.
            """.trimIndent()
        )
    }

    private fun createTextModel(
        modelName: String,
        level: ThinkingLevel,
        enableGoogleSearch: Boolean = false
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        systemInstruction = companionInstruction,
        tools = if (enableGoogleSearch) listOf(Tool.googleSearch()) else null,
        generationConfig = generationConfig {
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        }
    )

    private val primaryChatModel by lazy {
        createTextModel("gemini-4-hydrogen", ThinkingLevel.LOW, enableGoogleSearch = false)
    }

    private val fallbackChatModel by lazy {
        createTextModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, enableGoogleSearch = false)
    }

    private val primarySearchModel by lazy {
        createTextModel("gemini-4-hydrogen", ThinkingLevel.LOW, enableGoogleSearch = true)
    }

    private val fallbackSearchModel by lazy {
        createTextModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, enableGoogleSearch = true)
    }

    private val agentPlanSchema = Schema.obj(
        properties = mapOf(
            "objective" to Schema.string("Clear statement of the user goal"),
            "assignedAgents" to Schema.array(Schema.string(), "Agents assigned from the 12-agent roster"),
            "steps" to Schema.array(Schema.string(), "Ordered execution steps"),
            "requiredPermissions" to Schema.array(Schema.string(), "Android permissions or OAuth scopes needed"),
            "requiresApproval" to Schema.boolean("True if sensitive device, SMS, or publishing actions need user approval"),
            "bengaliSummary" to Schema.string("Friendly Bengali explanation of the plan for the user")
        )
    )

    private fun agentPlanConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = agentPlanSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private val primaryAgentModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            systemInstruction = companionInstruction,
            generationConfig = agentPlanConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackAgentModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            systemInstruction = companionInstruction,
            generationConfig = agentPlanConfig(ThinkingLevel.MINIMAL)
        )
    }

    private val youtubeSchema = Schema.obj(
        properties = mapOf(
            "hooks" to Schema.array(Schema.string(), "3 engaging opening hooks in Bengali/English"),
            "titles" to Schema.array(Schema.string(), "4 SEO-friendly non-clickbait titles"),
            "description" to Schema.string("Professional YouTube description with chapters placeholder, CTA, and hashtags"),
            "tags" to Schema.array(Schema.string(), "10 relevant topic tags"),
            "category" to Schema.string("Recommended YouTube category"),
            "thumbnailPrompt" to Schema.string("Detailed prompt to generate a high-CTR YouTube thumbnail")
        )
    )

    private fun youtubeConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = youtubeSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private val primaryYoutubeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            systemInstruction = companionInstruction,
            generationConfig = youtubeConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackYoutubeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            systemInstruction = companionInstruction,
            generationConfig = youtubeConfig(ThinkingLevel.MINIMAL)
        )
    }

    private fun isAppCheckFailure(e: Throwable): Boolean {
        val msg = e.message.orEmpty().lowercase()
        return "app check" in msg || "appcheck" in msg || ("403" in msg && "token" in msg)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun <T> runWithFallbackAndAppCheckRecovery(
        primary: GenerativeModel = primaryChatModel,
        fallback: GenerativeModel = fallbackChatModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        suspend fun executePair(): T {
            try {
                return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
            } catch (e: TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                Log.w(TAG, "Primary model timed out; failing over to flash-lite", e)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!isTransientAiFailure(e)) throw e
                Log.w(TAG, "Primary model transient error; failing over to flash-lite", e)
            }
            return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
        }

        return try {
            val res = executePair()
            // Mark App Check verified once inference succeeds
            AppCheckCoordinator.markInstalled(
                providerLabel = AppCheckCoordinator.status.value.providerLabel,
                detail = "App Check যাচাইকৃত ও সংযুক্ত",
                health = com.example.core.AppCheckHealth.VERIFIED
            )
            res
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (isAppCheckFailure(e)) {
                Log.w(TAG, "App Check error detected; attempting one token force-refresh retry", e)
                val refreshRes = AppCheckCoordinator.refreshToken(forceRefresh = true)
                if (refreshRes.isSuccess) {
                    try {
                        return executePair()
                    } catch (retryErr: Exception) {
                        if (isAppCheckFailure(retryErr)) {
                            AppCheckCoordinator.reportServerAppCheckRejection(retryErr.localizedMessage.orEmpty())
                        }
                        throw retryErr
                    }
                } else {
                    AppCheckCoordinator.reportServerAppCheckRejection(e.localizedMessage.orEmpty())
                }
            }
            throw e
        }
    }

    private fun extractGroundingFooter(response: GenerateContentResponse?): String {
        val chunks = response?.candidates?.firstOrNull()?.groundingMetadata?.groundingChunks.orEmpty()
        val webItems = chunks.mapNotNull { it.web }
            .filter { !it.uri.isNullOrBlank() }
            .distinctBy { it.uri }
            .take(4)
        if (webItems.isEmpty()) return ""
        return buildString {
            append("\n\nউৎস (Online Sources):")
            webItems.forEach { w ->
                val title = w.title?.ifBlank { w.domain ?: "Web Source" } ?: "Web Source"
                append("\n• $title — ${w.uri}")
            }
        }
    }

    fun streamChatReply(
        userMessage: String,
        historyPairs: List<Pair<String, String>>,
        memoryContext: List<String>,
        languageCode: String,
        onlineSearchEnabled: Boolean = true,
        attachedImage: Bitmap? = null,
        screenBitmap: Bitmap? = null
    ): Flow<String> = flow {
        val langInstruction = when (languageCode) {
            "en" -> "User preference is English (respond in natural friendly English unless Bengali is requested)."
            "hi" -> "User preference is Hindi (respond in natural polite Hindi unless Bengali is requested)."
            else -> "Default language is Bengali (Bangladesh). Always reply in natural, sweet, conversational Bangladeshi Bengali unless the user explicitly asks for English or Hindi."
        }
        val memoryPrefix = if (memoryContext.isNotEmpty()) {
            "User-approved memories:\n- " + memoryContext.take(8).joinToString("\n- ") + "\n\n"
        } else ""

        val screenNotice = if (screenBitmap != null) {
            "[The user explicitly consented and shared their current Android screen image in this turn. Analyze visible text, buttons, and UI carefully and give clear step-by-step guidance in Bengali.]\n"
        } else ""

        val searchNotice = if (onlineSearchEnabled) {
            "[Online Search is ENABLED. Use Google Search grounding when current facts, news, weather, prices, or live web info are needed.]\n"
        } else {
            "[Online Search is OFF. Do not claim to have searched the live internet.]\n"
        }

        val historyContents: List<Content> = historyPairs.takeLast(12).map { (role, text) ->
            content(if (role == "model") "model" else "user") { text(text) }
        }

        val finalPrompt = "$memoryPrefix$screenNotice$searchNotice[$langInstruction]\n$userMessage"
        val primary = if (onlineSearchEnabled && attachedImage == null && screenBitmap == null) primarySearchModel else primaryChatModel
        val fallback = if (onlineSearchEnabled && attachedImage == null && screenBitmap == null) fallbackSearchModel else fallbackChatModel

        var emittedAny = false
        try {
            val fullText = runWithFallbackAndAppCheckRecovery(primary, fallback) { model ->
                val buffer = StringBuilder()
                var lastChunk: GenerateContentResponse? = null

                if (attachedImage != null || screenBitmap != null) {
                    val multimodal = content("user") {
                        attachedImage?.let { image(it) }
                        screenBitmap?.let { image(it) }
                        text(finalPrompt)
                    }
                    model.generateContentStream(multimodal).collect { chunk ->
                        lastChunk = chunk
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) {
                            buffer.append(delta)
                            emittedAny = true
                            emit(buffer.toString())
                        }
                    }
                } else {
                    val chat = model.startChat(history = historyContents)
                    chat.sendMessageStream(finalPrompt).collect { chunk ->
                        lastChunk = chunk
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) {
                            buffer.append(delta)
                            emittedAny = true
                            emit(buffer.toString())
                        }
                    }
                }
                val sourcesFooter = extractGroundingFooter(lastChunk)
                if (sourcesFooter.isNotEmpty() && buffer.isNotBlank()) {
                    buffer.append(sourcesFooter)
                    emit(buffer.toString())
                }
                buffer.toString()
            }
            if (!emittedAny && fullText.isBlank()) {
                throw IllegalStateException("AI থেকে কোনো উত্তর পাওয়া যায়নি।")
            }
        } catch (e: CancellationException) {
            throw e
        }
    }

    suspend fun analyzeImageMultimodal(bitmap: Bitmap, prompt: String): String {
        return runWithFallbackAndAppCheckRecovery { model ->
            val buffer = StringBuilder()
            val input = content {
                image(bitmap)
                text(prompt)
            }
            model.generateContentStream(input).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            val parsed = BengaliVoiceEngine.parseEmotionAndCleanText(buffer.toString())
            parsed.cleanText.ifBlank { "ছবি থেকে কোনো বিশ্লেষণ পাওয়া যায়নি।" }
        }
    }

    suspend fun analyzeScreenContent(screenBitmap: Bitmap, question: String, languageCode: String): String {
        val q = question.trim().ifBlank {
            "এই অ্যান্ড্রয়েড স্ক্রিনে কী কী লেখা, বাটন বা অ্যাপ দেখা যাচ্ছে তা সহজ বাংলায় বুঝিয়ে বলো এবং পরবর্তী ধাপগুলো নির্দেশ করো।"
        }
        val prompt = """
            The user explicitly shared their Android screen and asked: "$q"
            Language preference: $languageCode (default Bangladeshi Bengali).
            Explain clearly what is visible on screen (app/page, key text, clickable buttons/options) and provide concise step-by-step guidance.
        """.trimIndent()
        return runWithFallbackAndAppCheckRecovery { model ->
            val buffer = StringBuilder()
            val input = content {
                image(screenBitmap)
                text(prompt)
            }
            model.generateContentStream(input).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString().ifBlank { "স্ক্রিন বিশ্লেষণ করা যায়নি।" }
        }
    }

    suspend fun generateQuickText(prompt: String, useSearch: Boolean = false): String {
        val primary = if (useSearch) primarySearchModel else primaryChatModel
        val fallback = if (useSearch) fallbackSearchModel else fallbackChatModel
        return runWithFallbackAndAppCheckRecovery(primary, fallback) { model ->
            val buffer = StringBuilder()
            var lastChunk: GenerateContentResponse? = null
            model.generateContentStream(prompt).collect { chunk ->
                lastChunk = chunk
                buffer.append(chunk.text.orEmpty())
            }
            val footer = extractGroundingFooter(lastChunk)
            val parsed = BengaliVoiceEngine.parseEmotionAndCleanText(buffer.toString())
            (parsed.cleanText + footer).ifBlank { throw IllegalStateException("AI থেকে খালি উত্তর পাওয়া গেছে।") }
        }
    }

    suspend fun planAutonomousWorkflow(instruction: String): AgentStepPlan {
        val prompt = """
            Break down this user instruction for JEET AI ULTRA's 12-agent system:
            Agents available: Personal Assistant, Research, Phone Automation, Communication, Calendar, Image Generation, Video Creation, YouTube Manager, File Management, Cybersecurity, Productivity, Verification.
            Instruction: "$instruction"
        """.trimIndent()

        val jsonStr = runWithFallbackAndAppCheckRecovery(primaryAgentModel, fallbackAgentModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }
        val json = JSONObject(jsonStr)
        val agentsArr = json.getJSONArray("assignedAgents")
        val stepsArr = json.getJSONArray("steps")
        val permsArr = json.getJSONArray("requiredPermissions")
        return AgentStepPlan(
            objective = json.getString("objective"),
            assignedAgents = (0 until agentsArr.length()).map { agentsArr.getString(it) },
            steps = (0 until stepsArr.length()).map { stepsArr.getString(it) },
            requiredPermissions = (0 until permsArr.length()).map { permsArr.getString(it) },
            requiresApproval = json.optBoolean("requiresApproval", true),
            bengaliSummary = json.getString("bengaliSummary")
        )
    }

    suspend fun generateYouTubePackage(topic: String, languageCode: String): YouTubeMetadataPackage {
        val prompt = "Create a complete YouTube Creator optimization package for video topic: \"$topic\". Language preference: $languageCode."
        val jsonStr = runWithFallbackAndAppCheckRecovery(primaryYoutubeModel, fallbackYoutubeModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }
        val json = JSONObject(jsonStr)
        val hooks = json.getJSONArray("hooks")
        val titles = json.getJSONArray("titles")
        val tags = json.getJSONArray("tags")
        return YouTubeMetadataPackage(
            hooks = (0 until hooks.length()).map { hooks.getString(it) },
            titles = (0 until titles.length()).map { titles.getString(it) },
            description = json.getString("description"),
            tags = (0 until tags.length()).map { tags.getString(it) },
            category = json.getString("category"),
            thumbnailPrompt = json.getString("thumbnailPrompt")
        )
    }

    suspend fun generateImage(promptText: String, aspectRatioLabel: String, styleLabel: String): Bitmap {
        val ratio = when (aspectRatioLabel) {
            "16:9" -> AspectRatio.LANDSCAPE_16x9
            "9:16" -> AspectRatio.PORTRAIT_9x16
            "4:3" -> AspectRatio.LANDSCAPE_4x3
            "3:4" -> AspectRatio.PORTRAIT_3x4
            else -> AspectRatio.SQUARE_1x1
        }
        val config = generationConfig {
            responseModalities = listOf(ResponseModality.IMAGE)
            imageConfig = ImageConfig.builder()
                .setAspectRatio(ratio)
                .build()
        }
        val imageModel = Firebase.ai.generativeModel(
            modelName = "gemini-nano-banana-2.1",
            generationConfig = config
        )
        val fullPrompt = "$promptText. Visual style: $styleLabel, ultra crisp high quality."
        return withTimeout(IMAGE_TIMEOUT_MS) {
            val response = imageModel.generateContent(fullPrompt)
            val imagePart = response.candidates.firstOrNull()
                ?.content?.parts?.filterIsInstance<ImagePart>()
                ?.firstOrNull()
            imagePart?.image ?: throw IllegalStateException("Gemini Nano Banana 2.1 থেকে কোনো ছবি পাওয়া যায়নি।")
        }
    }

    suspend fun editImage(inputBitmap: Bitmap, editInstruction: String): Bitmap {
        val config = generationConfig {
            responseModalities = listOf(ResponseModality.IMAGE)
        }
        val imageModel = Firebase.ai.generativeModel(
            modelName = "gemini-nano-banana-2.1",
            generationConfig = config
        )
        return withTimeout(IMAGE_TIMEOUT_MS) {
            val response = imageModel.generateContent(
                content {
                    image(inputBitmap)
                    text(editInstruction)
                }
            )
            val imagePart = response.candidates.firstOrNull()
                ?.content?.parts?.filterIsInstance<ImagePart>()
                ?.firstOrNull()
            imagePart?.image ?: throw IllegalStateException("Image edit returned no output bitmap.")
        }
    }
}
