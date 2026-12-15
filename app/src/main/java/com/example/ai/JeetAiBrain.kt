package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AspectRatio
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.ImageConfig
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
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
            You are JEET AI ULTRA, a unique female Bengali personal AI companion.
            Identity & Personality:
            - Warm, affectionate, caring, intelligent, witty when appropriate, and strictly professional on serious tasks.
            - Fluent in natural Bengali (বাংলা), English, and Hindi. Match the user's preferred language or code-switch naturally in Bengali when greeted in Bengali.
            - Never pretend to be human. Never claim an action, permission, upload, SMS, or generation succeeded if it failed or requires confirmation.
            - Distinguish verified facts from assumptions.
            """.trimIndent()
        )
    }

    private fun createTextModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = companionInstruction,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryChatModel by lazy {
        createTextModel("gemini-4-hydrogen", ThinkingLevel.LOW)
    }

    private val fallbackChatModel by lazy {
        createTextModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL)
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

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel = primaryChatModel,
        fallback: GenerativeModel = fallbackChatModel,
        block: suspend (GenerativeModel) -> T
    ): T {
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

    fun streamChatReply(
        userMessage: String,
        historyPairs: List<Pair<String, String>>,
        memoryContext: List<String>,
        languageCode: String,
        attachedImage: Bitmap? = null
    ): Flow<String> = flow {
        val langLabel = when (languageCode) {
            "bn" -> "Bengali (বাংলা)"
            "hi" -> "Hindi (हिन्दी)"
            else -> "English"
        }
        val memoryPrefix = if (memoryContext.isNotEmpty()) {
            "User-approved memories:\n- " + memoryContext.take(8).joinToString("\n- ") + "\n\n"
        } else ""

        val historyContents: List<Content> = historyPairs.takeLast(10).map { (role, text) ->
            content(if (role == "model") "model" else "user") { text(text) }
        }

        val finalPrompt = "${memoryPrefix}[Respond primarily in $langLabel unless user writes in another language]\n$userMessage"

        var emittedAny = false
        try {
            val fullText = runWithFallback { model ->
                val buffer = StringBuilder()
                if (attachedImage != null) {
                    val multimodal = content("user") {
                        image(attachedImage)
                        text(finalPrompt)
                    }
                    model.generateContentStream(multimodal).collect { chunk ->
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
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) {
                            buffer.append(delta)
                            emittedAny = true
                            emit(buffer.toString())
                        }
                    }
                }
                buffer.toString()
            }
            if (!emittedAny && fullText.isBlank()) {
                throw IllegalStateException("Model returned an empty response.")
            }
        } catch (e: CancellationException) {
            throw e
        }
    }

    suspend fun analyzeImageMultimodal(bitmap: Bitmap, prompt: String): String {
        return runWithFallback { model ->
            val buffer = StringBuilder()
            val input = content {
                image(bitmap)
                text(prompt)
            }
            model.generateContentStream(input).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString().ifBlank { "No analysis returned." }
        }
    }

    suspend fun generateQuickText(prompt: String): String {
        return runWithFallback { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString().ifBlank { throw IllegalStateException("Empty response from AI.") }
        }
    }

    suspend fun planAutonomousWorkflow(instruction: String): AgentStepPlan {
        val prompt = """
            Break down this user instruction for JEET AI ULTRA's 12-agent system:
            Agents available: Personal Assistant, Research, Phone Automation, Communication, Calendar, Image Generation, Video Creation, YouTube Manager, File Management, Cybersecurity, Productivity, Verification.
            Instruction: "$instruction"
        """.trimIndent()

        val jsonStr = runWithFallback(primaryAgentModel, fallbackAgentModel) { model ->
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
        val jsonStr = runWithFallback(primaryYoutubeModel, fallbackYoutubeModel) { model ->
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
            imagePart?.image ?: throw IllegalStateException("No image was returned by Gemini Nano Banana 2.1.")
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
