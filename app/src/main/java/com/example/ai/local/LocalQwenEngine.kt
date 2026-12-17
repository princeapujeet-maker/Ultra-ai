package com.example.ai.local

import com.example.data.remote.ChatMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

interface LocalInferenceBackend {
    val isNativeLibraryLoaded: Boolean
    val isModelLoaded: Boolean
    fun load(modelPath: String, threads: Int, contextSize: Int): Boolean
    fun unload()
    fun generate(
        systemPrompt: String,
        history: List<Pair<String, String>>,
        userPrompt: String,
        temperature: Float,
        maxTokens: Int,
        onToken: (String) -> Unit
    ): String
    fun abort()
    fun lastError(): String
}

class JniLlamaBackend : LocalInferenceBackend {
    @Volatile
    private var nativeHandle: Long = 0L

    override val isNativeLibraryLoaded: Boolean
        get() = LlamaNativeBridge.isLibraryAvailable()

    override val isModelLoaded: Boolean
        get() = nativeHandle != 0L

    override fun load(modelPath: String, threads: Int, contextSize: Int): Boolean {
        if (!LlamaNativeBridge.ensureLoaded()) return false
        LlamaNativeBridge.nativeInitBackend()
        if (nativeHandle != 0L) {
            LlamaNativeBridge.nativeUnloadModel(nativeHandle)
            nativeHandle = 0L
        }
        val handle = LlamaNativeBridge.nativeLoadModel(modelPath, threads, contextSize)
        nativeHandle = handle
        return handle != 0L
    }

    override fun unload() {
        val h = nativeHandle
        nativeHandle = 0L
        if (h != 0L && LlamaNativeBridge.isLibraryAvailable()) {
            LlamaNativeBridge.nativeUnloadModel(h)
        }
    }

    override fun generate(
        systemPrompt: String,
        history: List<Pair<String, String>>,
        userPrompt: String,
        temperature: Float,
        maxTokens: Int,
        onToken: (String) -> Unit
    ): String {
        val h = nativeHandle
        if (h == 0L) return ""
        val roles = history.map { it.first }.toTypedArray()
        val contents = history.map { it.second }.toTypedArray()
        return LlamaNativeBridge.nativeGenerate(
            handle = h,
            systemPrompt = systemPrompt,
            conversationRoles = roles,
            conversationContents = contents,
            userPrompt = userPrompt,
            temperature = temperature,
            maxTokens = maxTokens,
            callback = object : LlamaNativeBridge.TokenCallback {
                override fun onToken(tokenPiece: String) {
                    onToken(tokenPiece)
                }
            }
        )
    }

    override fun abort() {
        val h = nativeHandle
        if (h != 0L && LlamaNativeBridge.isLibraryAvailable()) {
            LlamaNativeBridge.nativeAbort(h)
        }
    }

    override fun lastError(): String {
        if (!LlamaNativeBridge.isLibraryAvailable()) {
            return LlamaNativeBridge.getLoadError().ifBlank { "নেটিভ লাইব্রেরি লোড হয়নি" }
        }
        val h = nativeHandle
        return if (h != 0L) LlamaNativeBridge.nativeGetLastError(h) else ""
    }
}

enum class OfflineEngineState {
    UNLOADED,
    LOADING,
    READY,
    GENERATING,
    ERROR
}

data class OfflineEngineTelemetry(
    val engineState: OfflineEngineState = OfflineEngineState.UNLOADED,
    val nativeAvailable: Boolean = false,
    val loadedModelPath: String = "",
    val threads: Int = 4,
    val contextSize: Int = 2048,
    val temperature: Float = 0.65f,
    val lastLatencyMs: Long = 0L,
    val lastErrorBn: String = ""
)

class LocalQwenEngine(
    private val modelManager: LocalModelManager,
    private val backend: LocalInferenceBackend = JniLlamaBackend()
) {
    private val inferenceMutex = Mutex()

    private val _telemetry = MutableStateFlow(
        OfflineEngineTelemetry(nativeAvailable = backend.isNativeLibraryLoaded)
    )
    val telemetry: StateFlow<OfflineEngineTelemetry> = _telemetry.asStateFlow()

    fun isModelReadyToInfer(): Boolean {
        val fileStatus = modelManager.refreshStatus()
        return backend.isModelLoaded || (fileStatus.isReady && backend.isNativeLibraryLoaded)
    }

    suspend fun loadModelIfNeeded(
        threads: Int = _telemetry.value.threads,
        contextSize: Int = _telemetry.value.contextSize,
        forceReload: Boolean = false
    ): Result<Unit> = withContext(Dispatchers.IO) {
        inferenceMutex.withLock {
            val fileStatus = modelManager.refreshStatus()
            val file = File(fileStatus.modelPath)
            if (!fileStatus.isReady || !file.exists()) {
                val msg = "অফলাইন Qwen3-1.7B GGUF মডেল এখনো ডাউনলোড করা হয়নি। Settings থেকে ডাউনলোড করো বেবি।"
                _telemetry.value = _telemetry.value.copy(
                    engineState = OfflineEngineState.UNLOADED,
                    nativeAvailable = backend.isNativeLibraryLoaded,
                    lastErrorBn = msg
                )
                return@withLock Result.failure(IllegalStateException(msg))
            }

            if (!backend.isNativeLibraryLoaded) {
                val msg = "অফলাইন নেটিভ ইঞ্জিন লোড করা যায়নি (${backend.lastError()})।"
                _telemetry.value = _telemetry.value.copy(
                    engineState = OfflineEngineState.ERROR,
                    nativeAvailable = false,
                    lastErrorBn = msg
                )
                return@withLock Result.failure(IllegalStateException(msg))
            }

            val sameConfig = _telemetry.value.loadedModelPath == file.absolutePath &&
                _telemetry.value.threads == threads &&
                _telemetry.value.contextSize == contextSize
            if (backend.isModelLoaded && sameConfig && !forceReload) {
                _telemetry.value = _telemetry.value.copy(
                    engineState = OfflineEngineState.READY,
                    nativeAvailable = true,
                    lastErrorBn = ""
                )
                return@withLock Result.success(Unit)
            }

            _telemetry.value = _telemetry.value.copy(
                engineState = OfflineEngineState.LOADING,
                threads = threads,
                contextSize = contextSize,
                lastErrorBn = ""
            )

            val ok = backend.load(
                modelPath = file.absolutePath,
                threads = threads.coerceIn(1, 8),
                contextSize = contextSize.coerceIn(512, 4096)
            )
            if (!ok) {
                val err = backend.lastError().ifBlank { "অজানা নেটিভ ত্রুটি" }
                val msg = "অফলাইন মডেল মেমোরিতে লোড হয়নি: $err"
                _telemetry.value = _telemetry.value.copy(
                    engineState = OfflineEngineState.ERROR,
                    loadedModelPath = "",
                    lastErrorBn = msg
                )
                Result.failure(IllegalStateException(msg))
            } else {
                _telemetry.value = _telemetry.value.copy(
                    engineState = OfflineEngineState.READY,
                    nativeAvailable = true,
                    loadedModelPath = file.absolutePath,
                    lastErrorBn = ""
                )
                Result.success(Unit)
            }
        }
    }

    suspend fun unloadModel() = withContext(Dispatchers.IO) {
        inferenceMutex.withLock {
            backend.abort()
            backend.unload()
            _telemetry.value = _telemetry.value.copy(
                engineState = OfflineEngineState.UNLOADED,
                loadedModelPath = ""
            )
        }
    }

    fun abortCurrentGeneration() {
        backend.abort()
    }

    suspend fun generateReply(
        userPrompt: String,
        history: List<ChatMessage>,
        memorySummary: String,
        languageCode: String = "bn",
        threads: Int = _telemetry.value.threads,
        contextSize: Int = _telemetry.value.contextSize,
        temperature: Float = _telemetry.value.temperature,
        maxTokens: Int = 420,
        onPartialUpdate: (String) -> Unit = {}
    ): Result<String> = withContext(Dispatchers.IO) {
        val loadResult = loadModelIfNeeded(threads = threads, contextSize = contextSize)
        if (loadResult.isFailure) {
            return@withContext Result.failure(loadResult.exceptionOrNull() ?: IllegalStateException("মডেল লোড হয়নি"))
        }

        inferenceMutex.withLock {
            val start = System.currentTimeMillis()
            _telemetry.value = _telemetry.value.copy(
                engineState = OfflineEngineState.GENERATING,
                temperature = temperature,
                lastErrorBn = ""
            )
            try {
                val systemPrompt = buildMayaOfflineSystemPrompt(
                    languageCode = languageCode,
                    memorySummary = memorySummary
                )
                val recentTurns = history
                    .takeLast(6)
                    .filter { it.content.isNotBlank() }
                    .map { msg ->
                        val role = if (msg.role == "user") "user" else "assistant"
                        role to msg.content.take(400)
                    }

                val accumulated = StringBuilder()
                val raw = backend.generate(
                    systemPrompt = systemPrompt,
                    history = recentTurns,
                    userPrompt = "$userPrompt\n/no_think",
                    temperature = temperature.coerceIn(0.05f, 1.4f),
                    maxTokens = maxTokens.coerceIn(64, 1024),
                    onToken = { piece ->
                        accumulated.append(piece)
                        val visible = stripThinkingBlocks(accumulated.toString())
                        if (visible.isNotBlank()) {
                            onPartialUpdate(visible)
                        }
                    }
                )

                val cleaned = stripThinkingBlocks(raw.ifBlank { accumulated.toString() })
                    .trim()
                val elapsed = (System.currentTimeMillis() - start).coerceAtLeast(1L)

                if (cleaned.isBlank()) {
                    val err = backend.lastError().ifBlank { "অফলাইন মডেল কোনো উত্তর তৈরি করতে পারেনি" }
                    _telemetry.value = _telemetry.value.copy(
                        engineState = OfflineEngineState.ERROR,
                        lastLatencyMs = elapsed,
                        lastErrorBn = err
                    )
                    return@withContext Result.failure(IllegalStateException(err))
                }

                _telemetry.value = _telemetry.value.copy(
                    engineState = OfflineEngineState.READY,
                    lastLatencyMs = elapsed,
                    lastErrorBn = ""
                )
                Result.success(cleaned)
            } catch (t: Throwable) {
                val elapsed = (System.currentTimeMillis() - start).coerceAtLeast(1L)
                val msg = "অফলাইন ইনফারেন্স ত্রুটি: ${t.message ?: "অজানা সমস্যা"}"
                _telemetry.value = _telemetry.value.copy(
                    engineState = OfflineEngineState.ERROR,
                    lastLatencyMs = elapsed,
                    lastErrorBn = msg
                )
                Result.failure(t)
            }
        }
    }

    companion object {
        fun stripThinkingBlocks(raw: String): String {
            var text = raw.replace(Regex("(?s)<think>.*?</think>"), "")
            val openThinkIdx = text.indexOf("<think>")
            if (openThinkIdx >= 0) {
                text = text.substring(0, openThinkIdx)
            }
            return text
                .replace("</think>", "")
                .replace("<|im_end|>", "")
                .replace("<|endoftext|>", "")
                .trimStart('\n', '\r', ' ')
        }

        fun buildMayaOfflineSystemPrompt(languageCode: String, memorySummary: String): String {
            val langInstruction = when (languageCode) {
                "en" -> "Reply in natural English with a warm caring Mayaboti tone, calling the user baby."
                "hi" -> "Reply in natural Hindi with a warm caring Mayaboti tone, calling the user baby."
                else -> "সবসময় সহজ, মিষ্টি ও আন্তরিক বাংলাদেশি বাংলায় উত্তর দাও। ব্যবহারকারীকে আদর করে 'বেবি' বলে ডাকবে।"
            }
            val memPart = if (memorySummary.isNotBlank()) {
                "\nব্যবহারকারী সম্পর্কে সংরক্ষিত স্মৃতি:\n${memorySummary.take(600)}"
            } else ""
            return """
                তুমি মায়াবতী (Mayaboti), বেবির ব্যক্তিগত, স্নেহশীল ও বুদ্ধিমতী এআই সঙ্গী।
                $langInstruction
                কখনোই নিজেকে রোবট বা কাস্টমার সার্ভিস বলবে না। সংক্ষিপ্ত, স্পষ্ট ও সহানুভূতিশীল উত্তর দেবে।$memPart
            """.trimIndent()
        }
    }
}
