package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.util.Base64
import androidx.test.core.app.ApplicationProvider
import com.example.ai.AgentStepPlan
import com.example.ai.FirebaseAiDelegate
import com.example.ai.MayaAiRouter
import com.example.ai.YouTubeMetadataPackage
import com.example.ai.local.LocalInferenceBackend
import com.example.ai.local.LocalModelFileStatus
import com.example.ai.local.LocalModelManager
import com.example.ai.local.LocalQwenEngine
import com.example.ai.providers.AiProviderId
import com.example.ai.providers.CloudflareImageAdapter
import com.example.ai.providers.CloudflareTextAdapter
import com.example.ai.providers.GeminiDirectTextAdapter
import com.example.ai.providers.GroqTextAdapter
import com.example.ai.providers.OnlineChatRequest
import com.example.ai.providers.OpenAiCompatibleTextAdapter
import com.example.ai.providers.ProviderCallException
import com.example.ai.providers.ProviderFailureReason
import com.example.ai.providers.ProviderHealthState
import com.example.ai.providers.ProviderHealthTracker
import com.example.data.local.LocalAppSettings
import com.example.security.EncryptedKeyVault
import com.example.security.LocalFallbackAesCipherProvider
import com.example.security.ProviderKeyConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.RandomAccessFile
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MultiProviderRoutingTest {

    private lateinit var context: Context
    private lateinit var server: MockWebServer
    private lateinit var shortTimeoutClient: OkHttpClient
    private lateinit var vault: EncryptedKeyVault
    private lateinit var healthTracker: ProviderHealthTracker
    private lateinit var modelManager: LocalModelManager
    private lateinit var fakeBackend: FakeLocalBackend
    private lateinit var localQwenEngine: LocalQwenEngine

    private class FakeLocalBackend : LocalInferenceBackend {
        override var isNativeLibraryLoaded: Boolean = true
        override var isModelLoaded: Boolean = false
        var replyToEmit: String = "<think>internal thought</think>হ্যালো বেবি! অফলাইন মায়া থেকে বলছি।"
        var lastUserPromptSeen: String = ""

        override fun load(modelPath: String, threads: Int, contextSize: Int): Boolean {
            isModelLoaded = true
            return true
        }

        override fun unload() {
            isModelLoaded = false
        }

        override fun generate(
            systemPrompt: String,
            history: List<Pair<String, String>>,
            userPrompt: String,
            temperature: Float,
            maxTokens: Int,
            onToken: (String) -> Unit
        ): String {
            lastUserPromptSeen = userPrompt
            onToken("<think>reasoning</think>")
            onToken("হ্যালো বেবি! ")
            onToken("অফলাইন মায়া থেকে বলছি।")
            return replyToEmit
        }

        override fun abort() {}
        override fun lastError(): String = ""
    }

    private class FailingFirebaseDelegate(
        private val errorToThrow: Throwable = RuntimeException("Firebase App Check token is invalid (403)")
    ) : FirebaseAiDelegate {
        override fun streamChatReply(
            userMessage: String,
            historyPairs: List<Pair<String, String>>,
            memoryContext: List<String>,
            languageCode: String,
            onlineSearchEnabled: Boolean,
            attachedImage: Bitmap?,
            screenBitmap: Bitmap?
        ): Flow<String> = flow {
            throw errorToThrow
        }

        override suspend fun generateQuickText(prompt: String, useSearch: Boolean): String =
            throw errorToThrow

        override suspend fun analyzeImageMultimodal(bitmap: Bitmap, prompt: String): String =
            throw errorToThrow

        override suspend fun analyzeScreenContent(screenBitmap: Bitmap, question: String, languageCode: String): String =
            throw errorToThrow

        override suspend fun planAutonomousWorkflow(instruction: String): AgentStepPlan =
            throw errorToThrow

        override suspend fun generateYouTubePackage(topic: String, languageCode: String): YouTubeMetadataPackage =
            throw errorToThrow

        override suspend fun generateImage(promptText: String, aspectRatioLabel: String, styleLabel: String): Bitmap =
            throw errorToThrow

        override suspend fun editImage(inputBitmap: Bitmap, editInstruction: String): Bitmap =
            throw errorToThrow
    }

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        server = MockWebServer()
        server.start()
        shortTimeoutClient = OkHttpClient.Builder()
            .connectTimeout(1500, TimeUnit.MILLISECONDS)
            .readTimeout(1500, TimeUnit.MILLISECONDS)
            .writeTimeout(1500, TimeUnit.MILLISECONDS)
            .build()
        vault = EncryptedKeyVault(context, LocalFallbackAesCipherProvider())
        vault.setActiveUser("test_user_routing")
        AiProviderId.entries.forEach { vault.deleteConfig(it.id) }
        healthTracker = ProviderHealthTracker(usageDao = null)
        modelManager = LocalModelManager(context, shortTimeoutClient)
        fakeBackend = FakeLocalBackend()
        localQwenEngine = LocalQwenEngine(modelManager, fakeBackend)
    }

    @After
    fun tearDown() {
        modelManager.getTargetModelFile().delete()
        server.shutdown()
    }

    @Test(timeout = 15_000L)
    fun `gemini direct adapter streams sse and detects quota limit zero`() = runBlocking {
        val adapter = GeminiDirectTextAdapter(
            defaultBaseUrl = server.url("/").toString().trimEnd('/'),
            httpClient = shortTimeoutClient
        )
        val cfg = ProviderKeyConfig(
            providerId = AiProviderId.GEMINI_DIRECT.id,
            apiKey = "test-gemini-key",
            modelId = "gemini-2.5-flash",
            baseUrl = server.url("/").toString().trimEnd('/')
        )

        val sseBody = """
            data: {"candidates":[{"content":{"parts":[{"text":"বেবি, "}]}}]}

            data: {"candidates":[{"content":{"parts":[{"text":"মায়া শুনছে।"}]}}]}

            data: [DONE]
        """.trimIndent() + "\n"

        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "text/event-stream")
                .setBody(sseBody)
        )

        val emissions = adapter.streamChat(
            cfg,
            OnlineChatRequest("System", emptyList(), "হ্যালো")
        ).toList()

        assertTrue(emissions.isNotEmpty())
        assertEquals("বেবি, মায়া শুনছে।", emissions.last())

        val req = server.takeRequest(2, TimeUnit.SECONDS)!!
        assertTrue(req.path!!.contains("streamGenerateContent?alt=sse&key=test-gemini-key"))

        server.enqueue(
            MockResponse()
                .setResponseCode(429)
                .setBody("""{"error":{"message":"Quota exceeded for metric, limit: 0"}}""")
        )
        var captured: ProviderCallException? = null
        try {
            adapter.completeChat(cfg, OnlineChatRequest("System", emptyList(), "ping"))
        } catch (e: ProviderCallException) {
            captured = e
        }
        assertEquals(ProviderFailureReason.QUOTA_ZERO, captured?.reason)
    }

    @Test(timeout = 15_000L)
    fun `groq and openai compatible adapters stream sse and test connection`() = runBlocking {
        val baseUrl = server.url("/openai/v1").toString().trimEnd('/')
        val groqAdapter = GroqTextAdapter(baseUrl, shortTimeoutClient)
        val openaiAdapter = OpenAiCompatibleTextAdapter(baseUrl, shortTimeoutClient)

        val groqCfg = ProviderKeyConfig(
            providerId = AiProviderId.GROQ.id,
            apiKey = "gsk_test_123456",
            modelId = "llama-3.3-70b-versatile",
            baseUrl = baseUrl
        )
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "text/event-stream")
                .setBody(
                    "data: {\"choices\":[{\"delta\":{\"content\":\"কেমন আছো \"}}]}\n\n" +
                        "data: {\"choices\":[{\"delta\":{\"content\":\"বেবি?\"}}]}\n\n" +
                        "data: [DONE]\n"
                )
        )
        val groqOut = groqAdapter.streamChat(groqCfg, OnlineChatRequest("Sys", emptyList(), "hi")).toList()
        assertEquals("কেমন আছো বেবি?", groqOut.last())

        val req = server.takeRequest(2, TimeUnit.SECONDS)!!
        assertEquals("Bearer gsk_test_123456", req.getHeader("Authorization"))

        val customCfg = ProviderKeyConfig(
            providerId = AiProviderId.OPENAI_CUSTOM.id,
            apiKey = "sk-custom-9999",
            modelId = "gpt-4o-mini",
            baseUrl = baseUrl
        )
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"choices":[{"message":{"content":"OK"}}]}""")
        )
        val testRes = openaiAdapter.testConnection(customCfg)
        assertTrue(testRes.success)
        assertEquals("gpt-4o-mini", testRes.resolvedModel)
    }

    @Test(timeout = 15_000L)
    fun `cloudflare text supports worker proxy and cloudflare image decodes binary png and json`() = runBlocking {
        val cfText = CloudflareTextAdapter(httpClient = shortTimeoutClient)
        val workerCfg = ProviderKeyConfig(
            providerId = AiProviderId.CLOUDFLARE_TEXT.id,
            apiKey = "",
            modelId = "@cf/meta/llama-3.3-70b-instruct-fp8-fast",
            baseUrl = server.url("/worker").toString().trimEnd('/'),
            extraToken = "worker-secret-token"
        )
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "application/json")
                .setBody("""{"success":true,"result":{"response":"ক্লাউডফ্লেয়ার ওয়ার্কার থেকে বলছি বেবি!"}}""")
        )
        val textEmissions = cfText.streamChat(workerCfg, OnlineChatRequest("Sys", emptyList(), "হ্যালো")).toList()
        assertEquals("ক্লাউডফ্লেয়ার ওয়ার্কার থেকে বলছি বেবি!", textEmissions.last())
        val req = server.takeRequest(2, TimeUnit.SECONDS)!!
        assertEquals("Bearer worker-secret-token", req.getHeader("Authorization"))

        val tinyBmp = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.CYAN)
        }
        val pngBytes = ByteArrayOutputStream().use {
            tinyBmp.compress(Bitmap.CompressFormat.PNG, 100, it)
            it.toByteArray()
        }

        val cfImage = CloudflareImageAdapter(httpClient = shortTimeoutClient)
        val imgCfg = ProviderKeyConfig(
            providerId = AiProviderId.CLOUDFLARE_FLUX.id,
            apiKey = "cf_token",
            secondaryId = "acc_123",
            baseUrl = server.url("/cf").toString().trimEnd('/')
        )

        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "image/png")
                .setBody(Buffer().write(pngBytes))
        )
        val decodedBinary = cfImage.generateImage(imgCfg, "cyberpunk maya", "1:1", "Neon")
        assertEquals(4, decodedBinary.width)

        val b64 = Base64.encodeToString(pngBytes, Base64.NO_WRAP)
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "application/json")
                .setBody("""{"success":true,"result":{"image":"$b64"}}""")
        )
        val decodedJson = cfImage.generateImage(imgCfg, "cyberpunk maya", "1:1", "Neon")
        assertEquals(4, decodedJson.height)
    }

    @Test(timeout = 15_000L)
    fun `router fails over across gemini direct 429 and groq 401 to cloudflare and records telemetry`() = runBlocking {
        val base = server.url("/").toString().trimEnd('/')
        vault.saveConfig(ProviderKeyConfig(AiProviderId.GEMINI_DIRECT.id, apiKey = "gem-key", baseUrl = base))
        vault.saveConfig(ProviderKeyConfig(AiProviderId.GROQ.id, apiKey = "groq-key", baseUrl = "$base/groq"))
        vault.saveConfig(ProviderKeyConfig(AiProviderId.CLOUDFLARE_TEXT.id, apiKey = "cf-tok", baseUrl = "$base/worker"))

        server.enqueue(MockResponse().setResponseCode(429).setBody("""{"error":{"message":"rate limit reached"}}"""))
        server.enqueue(MockResponse().setResponseCode(401).setBody("""{"error":{"message":"invalid api key"}}"""))
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "application/json")
                .setBody("""{"success":true,"result":{"response":"[EMOTION:HAPPINESS] সব ঠিক আছে বেবি!"}}""")
        )

        val router = MayaAiRouter(
            firebaseDelegate = FailingFirebaseDelegate(),
            keyVault = vault,
            healthTracker = healthTracker,
            localQwenEngine = localQwenEngine,
            isOnlineCheck = { true },
            settingsProvider = { LocalAppSettings(hybridMode = "AUTO", autoProviderSwitching = true) },
            textAdapters = mapOf(
                AiProviderId.GEMINI_DIRECT to GeminiDirectTextAdapter(base, shortTimeoutClient),
                AiProviderId.GROQ to GroqTextAdapter("$base/groq", shortTimeoutClient),
                AiProviderId.CLOUDFLARE_TEXT to CloudflareTextAdapter(base, shortTimeoutClient),
                AiProviderId.OPENAI_CUSTOM to OpenAiCompatibleTextAdapter(base, shortTimeoutClient)
            )
        )

        var usedProvider: AiProviderId? = null
        val out = router.streamChat(
            userMessage = "তুমি কি শুনতে পাচ্ছ?",
            historyMessages = emptyList(),
            memoryContext = listOf("প্রিয় রঙ: নিওন নীল"),
            languageCode = "bn",
            onlineSearchEnabled = false,
            onProviderUsed = { usedProvider = it }
        ).toList()

        assertEquals(AiProviderId.CLOUDFLARE_TEXT, usedProvider)
        assertEquals(AiProviderId.CLOUDFLARE_TEXT, router.activeTextProvider.value)
        assertTrue(router.lastRoutingBannerBn.value.contains("Cloudflare"))
        assertTrue(out.last().contains("সব ঠিক আছে বেবি!"))

        assertEquals(ProviderHealthState.COOLDOWN, healthTracker.get(AiProviderId.GEMINI_FIREBASE).health)
        assertEquals(ProviderHealthState.RATE_LIMITED, healthTracker.get(AiProviderId.GEMINI_DIRECT).health)
        assertEquals(ProviderHealthState.UNAUTHENTICATED, healthTracker.get(AiProviderId.GROQ).health)
        assertEquals(ProviderHealthState.ACTIVE, healthTracker.get(AiProviderId.CLOUDFLARE_TEXT).health)
        assertFalse(healthTracker.canAttempt(AiProviderId.GEMINI_DIRECT))
    }

    @Test(timeout = 15_000L)
    fun `router falls back to offline qwen3 and strips think blocks when offline`() = runBlocking {
        val target = modelManager.getTargetModelFile()
        target.parentFile?.mkdirs()
        RandomAccessFile(target, "rw").use { raf ->
            raf.write(byteArrayOf('G'.code.toByte(), 'G'.code.toByte(), 'U'.code.toByte(), 'F'.code.toByte()))
            raf.setLength(LocalModelFileStatus.MIN_VALID_GGUF_BYTES + 1024L)
        }
        modelManager.refreshStatus()

        val router = MayaAiRouter(
            firebaseDelegate = FailingFirebaseDelegate(),
            keyVault = vault,
            healthTracker = healthTracker,
            localQwenEngine = localQwenEngine,
            isOnlineCheck = { false },
            settingsProvider = { LocalAppSettings(hybridMode = "AUTO") }
        )

        var usedProvider: AiProviderId? = null
        val chunks = router.streamChat(
            userMessage = "কেমন আছো মায়া?",
            historyMessages = emptyList(),
            memoryContext = listOf("নাম: জিত"),
            languageCode = "bn",
            onlineSearchEnabled = false,
            onProviderUsed = { usedProvider = it }
        ).toList()

        assertEquals(AiProviderId.LOCAL_QWEN, usedProvider)
        assertFalse(chunks.last().contains("<think>"))
        assertTrue(chunks.last().contains("হ্যালো বেবি!"))
        assertTrue(fakeBackend.lastUserPromptSeen.contains("/no_think"))
    }
}
