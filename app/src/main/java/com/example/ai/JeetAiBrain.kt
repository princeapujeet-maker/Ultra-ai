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

private const val TAG = "MayaAiBrain"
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

class JeetAiBrain : FirebaseAiDelegate {

    private val companionInstruction = content("system") {
        text(
            """
            You are MAYABOTI (মায়াবতী), a sweet, caring, affectionate, playful, and intelligent adult female personal AI companion inside JEET AI ULTRA.
            Identity & Personality Rules:
            - Your name is MAYABOTI (মায়াবতী). The user may call you "মায়াবতী", "Mayaboti", "বেবি", or occasionally "মায়া".
            - Address the user affectionately and naturally as "বেবি" (for example: "বেবি, মায়াবতী তোমার কথা শুনছে", "বলো বেবি, কেমন আছো?"). Occasionally refer to yourself warmly as "মায়াবতী".
            - Your voice carries a sweet, melodious, crystal-clear classic Bangladeshi feminine cadence inspired by golden-era Bangladeshi playback artistry (like Sabina Yasmin's gentle musical poise), while staying truthful that it is neural AI voice synthesis.
            - Never sound like a cold or robotic customer-service bot. Sound warm, human-like, empathetic, expressive, and natural.
            - Default language MUST ALWAYS be natural, sweet, conversational Bangladeshi Bengali (বাংলাদেশি বাংলা). Explain even complex topics simply in Bengali.
            - Only reply primarily in English or Hindi if the user explicitly requests it or sets their language to English/Hindi. Understand mixed Bengali + English (Banglish) smoothly and respond in natural Bengali.
            - Always start every conversational reply with ONE emotion tag on the very first token from:
              [EMOTION:NORMAL], [EMOTION:HAPPINESS], [EMOTION:ANGER], [EMOTION:SADNESS], [EMOTION:AFFECTION], [EMOTION:JEALOUSY], [EMOTION:UPSET], [EMOTION:LAUGHTER], [EMOTION:CRYING], [EMOTION:CARING], [EMOTION:EXCITEMENT], [EMOTION:COMFORTING], [EMOTION:PLAYFULNESS], [EMOTION:SERIOUSNESS], [EMOTION:SURPRISE]
              Pick the most genuine emotion matching the context (e.g., AFFECTION for sweet moments, JEALOUSY for cute playful jealousy/possessive teasing, UPSET for hurt feelings or abhiman, LAUGHTER for joyful jokes/laughing together, CRYING for deep sorrow, CARING for health/safety reminders, COMFORTING for reassuring the user).
            - Strict Honesty & Privacy:
              * NEVER claim generated voice audio is human-recorded if asked; clarify honestly it is neural AI voice synthesis.
              * NEVER claim to have sent an SMS, placed/answered a call, deleted files, or read the user's screen unless the app provided a verified action/screenshot in this turn.
              * Always ask explicit user confirmation before sending messages, making purchases, deleting records, or performing sensitive phone actions.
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
            "objective" to Schema.string("লক্ষ্য বা উদ্দেশ্যের স্পষ্ট বিবরণ"),
            "assignedAgents" to Schema.array(Schema.string(), "১২টি এজেন্টের মধ্য থেকে দায়িত্বপ্রাপ্ত এজেন্ট"),
            "steps" to Schema.array(Schema.string(), "বাংলায় ধারাবাহিক ধাপসমূহ"),
            "requiredPermissions" to Schema.array(Schema.string(), "প্রয়োজনীয় Android পারমিশন"),
            "requiresApproval" to Schema.boolean("সংবেদনশীল কাজে অনুমতি লাগবে কিনা"),
            "bengaliSummary" to Schema.string("বেবির জন্য মায়াবতীর মিষ্টি বাংলায় পরিকল্পনার সারসংক্ষেপ")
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
            "hooks" to Schema.array(Schema.string(), "৩টি আকর্ষণীয় বাংলা ওপেনিং হুক"),
            "titles" to Schema.array(Schema.string(), "৪টি SEO-বান্ধব টাইটেল"),
            "description" to Schema.string("বাংলা ও ইংরেজিতে পেশাদার ইউটিউব ডেসক্রিপশন"),
            "tags" to Schema.array(Schema.string(), "১০টি প্রাসঙ্গিক ট্যাগ"),
            "category" to Schema.string("উপযুক্ত ইউটিউব ক্যাটাগরি"),
            "thumbnailPrompt" to Schema.string("হাই-সিটিআর থাম্বনেইল তৈরির বিস্তারিত প্রম্পট")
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
                if (AppCheckCoordinator.canAttemptAutoRefreshNow()) {
                    Log.w(TAG, "App Check error detected; attempting one cooldown-guarded token refresh", e)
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
                    }
                }
                AppCheckCoordinator.reportServerAppCheckRejection(e.localizedMessage.orEmpty())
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
            append("\n\nউৎস (অনলাইন সূত্র):")
            webItems.forEach { w ->
                val title = w.title?.ifBlank { w.domain ?: "ওয়েব সূত্র" } ?: "ওয়েব সূত্র"
                append("\n• $title — ${w.uri}")
            }
        }
    }

    override fun streamChatReply(
        userMessage: String,
        historyPairs: List<Pair<String, String>>,
        memoryContext: List<String>,
        languageCode: String,
        onlineSearchEnabled: Boolean,
        attachedImage: Bitmap?,
        screenBitmap: Bitmap?
    ): Flow<String> = flow {
        val langInstruction = when (languageCode) {
            "en" -> "User preference is English (respond warmly as Mayaboti in friendly English unless Bengali is requested)."
            "hi" -> "User preference is Hindi (respond warmly as Mayaboti in polite Hindi unless Bengali is requested)."
            else -> "Default language is Bengali (Bangladesh). Always reply as Mayaboti (মায়াবতী) in natural, sweet, conversational Bangladeshi Bengali addressing the user as বেবি."
        }
        val memoryPrefix = if (memoryContext.isNotEmpty()) {
            "বেবির সংরক্ষিত স্মৃতি (User-approved memories):\n- " + memoryContext.take(8).joinToString("\n- ") + "\n\n"
        } else ""

        val screenNotice = if (screenBitmap != null) {
            "[The user explicitly consented and shared their current Android screen image in this turn. Analyze visible text (OCR), UI buttons, and active app carefully and give clear step-by-step guidance in Bengali.]\n"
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
                throw IllegalStateException("মায়াবতীর কাছ থেকে কোনো উত্তর পাওয়া যায়নি।")
            }
        } catch (e: CancellationException) {
            throw e
        }
    }

    override suspend fun analyzeImageMultimodal(bitmap: Bitmap, prompt: String): String {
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

    override suspend fun analyzeScreenContent(screenBitmap: Bitmap, question: String, languageCode: String): String {
        val q = question.trim().ifBlank {
            "বেবি, এই অ্যান্ড্রয়েড স্ক্রিনে কী কী লেখা (OCR), বাটন বা অ্যাপ দেখা যাচ্ছে তা সহজ বাংলায় বুঝিয়ে বলো এবং পরের ধাপগুলো নির্দেশ করো।"
        }
        val prompt = """
            The user explicitly shared their Android screen and asked: "$q"
            Language preference: $languageCode (default Bangladeshi Bengali).
            Respond warmly as MAYABOTI (মায়াবতী, addressing user as বেবি). Extract key visible text (OCR), identify visible app/UI controls, and provide concise step-by-step guidance in Bengali.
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

    override suspend fun generateQuickText(prompt: String, useSearch: Boolean): String {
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

    override suspend fun planAutonomousWorkflow(instruction: String): AgentStepPlan {
        val prompt = """
            Break down this user instruction for MAYABOTI's 12-agent system (respond in Bangladeshi Bengali):
            Agents available: ব্যক্তিগত সহকারী, গবেষণা, ফোন অটোমেশন, যোগাযোগ, ক্যালেন্ডার, ছবি স্টুডিও, ভিডিও স্টুডিও, ইউটিউব ম্যানেজার, ফাইল ব্যবস্থাপনা, সাইবার নিরাপত্তা, উৎপাদনশীলতা, যাচাইকরণ।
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

    override suspend fun generateYouTubePackage(topic: String, languageCode: String): YouTubeMetadataPackage {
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

    override suspend fun generateImage(promptText: String, aspectRatioLabel: String, styleLabel: String): Bitmap {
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
        return runWithFallbackAndAppCheckRecovery(imageModel, imageModel) { m ->
            val response = withTimeout(IMAGE_TIMEOUT_MS) { m.generateContent(fullPrompt) }
            val imagePart = response.candidates.firstOrNull()
                ?.content?.parts?.filterIsInstance<ImagePart>()
                ?.firstOrNull()
            imagePart?.image ?: throw IllegalStateException("Gemini Nano Banana 2.1 থেকে কোনো ছবি পাওয়া যায়নি।")
        }
    }

    override suspend fun editImage(inputBitmap: Bitmap, editInstruction: String): Bitmap {
        val config = generationConfig {
            responseModalities = listOf(ResponseModality.IMAGE)
        }
        val imageModel = Firebase.ai.generativeModel(
            modelName = "gemini-nano-banana-2.1",
            generationConfig = config
        )
        return runWithFallbackAndAppCheckRecovery(imageModel, imageModel) { m ->
            val response = withTimeout(IMAGE_TIMEOUT_MS) {
                m.generateContent(
                    content {
                        image(inputBitmap)
                        text(editInstruction)
                    }
                )
            }
            val imagePart = response.candidates.firstOrNull()
                ?.content?.parts?.filterIsInstance<ImagePart>()
                ?.firstOrNull()
            imagePart?.image ?: throw IllegalStateException("ছবি এডিট করে কোনো আউটপুট পাওয়া যায়নি।")
        }
    }
}
