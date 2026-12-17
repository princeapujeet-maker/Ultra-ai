package com.example.ai.local

import android.app.ActivityManager
import android.content.Context
import android.net.Uri
import android.os.StatFs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

enum class LocalModelDownloadState {
    NOT_DOWNLOADED,
    DOWNLOADING,
    PAUSED,
    VERIFYING,
    READY,
    ERROR
}

data class LocalModelFileStatus(
    val modelId: String = DEFAULT_MODEL_ID,
    val displayName: String = DEFAULT_MODEL_NAME,
    val fileName: String = DEFAULT_MODEL_FILENAME,
    val downloadUrl: String = DEFAULT_MODEL_URL,
    val expectedMinBytes: Long = MIN_VALID_GGUF_BYTES,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = DEFAULT_ESTIMATED_SIZE_BYTES,
    val state: LocalModelDownloadState = LocalModelDownloadState.NOT_DOWNLOADED,
    val sha256Hex: String = "",
    val modelPath: String = "",
    val errorMessageBn: String = "",
    val availableStorageMb: Long = 0L,
    val totalRamMb: Long = 0L,
    val availableRamMb: Long = 0L,
    val cpuCores: Int = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
) {
    val progressFraction: Float
        get() = if (totalBytes > 0L) {
            (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
        } else 0f

    val isReady: Boolean
        get() = state == LocalModelDownloadState.READY && modelPath.isNotBlank()

    companion object {
        const val DEFAULT_MODEL_ID = "qwen3-1.7b-q4_k_m"
        const val DEFAULT_MODEL_NAME = "Qwen3 1.7B (Q4_K_M)"
        const val DEFAULT_MODEL_FILENAME = "Qwen3-1.7B-Q4_K_M.gguf"
        const val DEFAULT_MODEL_URL =
            "https://huggingface.co/unsloth/Qwen3-1.7B-GGUF/resolve/main/Qwen3-1.7B-Q4_K_M.gguf?download=true"
        const val MIN_VALID_GGUF_BYTES = 100L * 1024L * 1024L // 100 MB sanity floor for real LLM GGUF
        const val DEFAULT_ESTIMATED_SIZE_BYTES = 1_190_000_000L // ~1.11 GB
    }
}

class LocalModelManager(
    private val context: Context,
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()
) {
    private val modelsDir: File by lazy {
        File(context.filesDir, "maya_models").apply { mkdirs() }
    }

    private val cancelRequested = AtomicBoolean(false)

    private val _status = MutableStateFlow(readInitialStatus())
    val status: StateFlow<LocalModelFileStatus> = _status.asStateFlow()

    fun getTargetModelFile(): File = File(modelsDir, LocalModelFileStatus.DEFAULT_MODEL_FILENAME)

    private fun getTempPartFile(): File = File(modelsDir, "${LocalModelFileStatus.DEFAULT_MODEL_FILENAME}.part")

    fun refreshStatus(): LocalModelFileStatus {
        val current = readInitialStatus()
        _status.value = current
        return current
    }

    private fun readInitialStatus(): LocalModelFileStatus {
        val target = getTargetModelFile()
        val part = getTempPartFile()
        val telemetry = readDeviceTelemetry()

        return if (target.exists() && isValidGgufMagic(target) && target.length() >= LocalModelFileStatus.MIN_VALID_GGUF_BYTES) {
            LocalModelFileStatus(
                downloadedBytes = target.length(),
                totalBytes = target.length(),
                state = LocalModelDownloadState.READY,
                modelPath = target.absolutePath,
                availableStorageMb = telemetry.availableStorageMb,
                totalRamMb = telemetry.totalRamMb,
                availableRamMb = telemetry.availableRamMb,
                cpuCores = telemetry.cpuCores
            )
        } else if (part.exists() && part.length() > 0L) {
            LocalModelFileStatus(
                downloadedBytes = part.length(),
                totalBytes = LocalModelFileStatus.DEFAULT_ESTIMATED_SIZE_BYTES,
                state = LocalModelDownloadState.PAUSED,
                availableStorageMb = telemetry.availableStorageMb,
                totalRamMb = telemetry.totalRamMb,
                availableRamMb = telemetry.availableRamMb,
                cpuCores = telemetry.cpuCores
            )
        } else {
            LocalModelFileStatus(
                downloadedBytes = 0L,
                totalBytes = LocalModelFileStatus.DEFAULT_ESTIMATED_SIZE_BYTES,
                state = LocalModelDownloadState.NOT_DOWNLOADED,
                availableStorageMb = telemetry.availableStorageMb,
                totalRamMb = telemetry.totalRamMb,
                availableRamMb = telemetry.availableRamMb,
                cpuCores = telemetry.cpuCores
            )
        }
    }

    suspend fun downloadModel(customUrl: String = LocalModelFileStatus.DEFAULT_MODEL_URL): Result<File> =
        withContext(Dispatchers.IO) {
            cancelRequested.set(false)
            val target = getTargetModelFile()
            val part = getTempPartFile()
            val telemetry = readDeviceTelemetry()

            if (target.exists() && isValidGgufMagic(target) && target.length() >= LocalModelFileStatus.MIN_VALID_GGUF_BYTES) {
                val ready = _status.value.copy(
                    state = LocalModelDownloadState.READY,
                    downloadedBytes = target.length(),
                    totalBytes = target.length(),
                    modelPath = target.absolutePath,
                    errorMessageBn = "",
                    availableStorageMb = telemetry.availableStorageMb,
                    totalRamMb = telemetry.totalRamMb,
                    availableRamMb = telemetry.availableRamMb
                )
                _status.value = ready
                return@withContext Result.success(target)
            }

            if (telemetry.availableStorageMb in 1..1400 && !part.exists()) {
                val msg = "বেবি, ফোনে পর্যাপ্ত খালি স্টোরেজ নেই (প্রায় ১.৪ GB দরকার, আছে ${telemetry.availableStorageMb} MB)।"
                _status.value = _status.value.copy(
                    state = LocalModelDownloadState.ERROR,
                    errorMessageBn = msg,
                    availableStorageMb = telemetry.availableStorageMb
                )
                return@withContext Result.failure(IllegalStateException(msg))
            }

            val existingPartBytes = if (part.exists()) part.length() else 0L
            val requestBuilder = Request.Builder()
                .url(customUrl.ifBlank { LocalModelFileStatus.DEFAULT_MODEL_URL })
                .header("User-Agent", "MayaAI-Android/1.0")
            if (existingPartBytes > 0L) {
                requestBuilder.header("Range", "bytes=$existingPartBytes-")
            }

            _status.value = _status.value.copy(
                downloadUrl = customUrl,
                state = LocalModelDownloadState.DOWNLOADING,
                downloadedBytes = existingPartBytes,
                errorMessageBn = "",
                availableStorageMb = telemetry.availableStorageMb,
                totalRamMb = telemetry.totalRamMb,
                availableRamMb = telemetry.availableRamMb
            )

            try {
                httpClient.newCall(requestBuilder.build()).execute().use { response ->
                    if (!response.isSuccessful && response.code != 206) {
                        val msg = "মডেল ডাউনলোড ব্যর্থ হয়েছে (HTTP ${response.code})। ইন্টারনেট যাচাই করে আবার চেষ্টা করো বেবি।"
                        _status.value = _status.value.copy(
                            state = LocalModelDownloadState.ERROR,
                            errorMessageBn = msg
                        )
                        return@withContext Result.failure(IllegalStateException(msg))
                    }

                    val body = response.body ?: throw IllegalStateException("সার্ভার থেকে কোনো ডাটা পাওয়া যায়নি")
                    val appendMode = response.code == 206 && existingPartBytes > 0L
                    val startOffset = if (appendMode) existingPartBytes else 0L
                    val contentLength = body.contentLength()
                    val expectedTotal = if (contentLength > 0L) startOffset + contentLength else LocalModelFileStatus.DEFAULT_ESTIMATED_SIZE_BYTES

                    _status.value = _status.value.copy(
                        totalBytes = expectedTotal,
                        downloadedBytes = startOffset
                    )

                    val buffer = ByteArray(64 * 1024)
                    var written = startOffset
                    var lastEmitTime = 0L

                    FileOutputStream(part, appendMode).use { fos ->
                        body.byteStream().use { input ->
                            while (true) {
                                if (cancelRequested.get()) {
                                    fos.flush()
                                    _status.value = _status.value.copy(
                                        state = LocalModelDownloadState.PAUSED,
                                        downloadedBytes = written,
                                        totalBytes = expectedTotal,
                                        errorMessageBn = "ডাউনলোড পজ করা হয়েছে। চাইলে আবার চালু করতে পারবে।"
                                    )
                                    return@withContext Result.failure(IllegalStateException("Cancelled by user"))
                                }
                                val read = input.read(buffer)
                                if (read == -1) break
                                fos.write(buffer, 0, read)
                                written += read

                                val now = System.currentTimeMillis()
                                if (now - lastEmitTime >= 250L) {
                                    lastEmitTime = now
                                    _status.value = _status.value.copy(
                                        state = LocalModelDownloadState.DOWNLOADING,
                                        downloadedBytes = written,
                                        totalBytes = expectedTotal
                                    )
                                }
                            }
                        }
                        fos.flush()
                    }

                    _status.value = _status.value.copy(
                        state = LocalModelDownloadState.VERIFYING,
                        downloadedBytes = written,
                        totalBytes = written
                    )

                    if (!isValidGgufMagic(part) || part.length() < LocalModelFileStatus.MIN_VALID_GGUF_BYTES) {
                        part.delete()
                        val msg = "ডাউনলোড হওয়া ফাইলটি সঠিক GGUF মডেল নয় বা অসম্পূর্ণ। আবার চেষ্টা করো বেবি।"
                        _status.value = _status.value.copy(
                            state = LocalModelDownloadState.ERROR,
                            downloadedBytes = 0L,
                            errorMessageBn = msg
                        )
                        return@withContext Result.failure(IllegalStateException(msg))
                    }

                    if (target.exists()) target.delete()
                    if (!part.renameTo(target)) {
                        part.copyTo(target, overwrite = true)
                        part.delete()
                    }

                    val digestHex = computeSha256(target)
                    val refreshedTelemetry = readDeviceTelemetry()
                    _status.value = _status.value.copy(
                        state = LocalModelDownloadState.READY,
                        downloadedBytes = target.length(),
                        totalBytes = target.length(),
                        sha256Hex = digestHex,
                        modelPath = target.absolutePath,
                        errorMessageBn = "",
                        availableStorageMb = refreshedTelemetry.availableStorageMb,
                        totalRamMb = refreshedTelemetry.totalRamMb,
                        availableRamMb = refreshedTelemetry.availableRamMb
                    )
                    Result.success(target)
                }
            } catch (t: Throwable) {
                val isPausedState = part.exists() && part.length() > 0L
                val msg = if (isPausedState) {
                    "নেটওয়ার্ক বিচ্ছিন্ন হওয়ায় ডাউনলোড পজ হয়েছে (${part.length() / (1024 * 1024)} MB সংরক্ষিত)।"
                } else {
                    "মডেল ডাউনলোড ত্রুটি: ${t.message ?: "অজানা সমস্যা"}"
                }
                _status.value = _status.value.copy(
                    state = if (isPausedState) LocalModelDownloadState.PAUSED else LocalModelDownloadState.ERROR,
                    downloadedBytes = part.length(),
                    errorMessageBn = msg
                )
                Result.failure(t)
            }
        }

    fun pauseOrCancelDownload() {
        cancelRequested.set(true)
    }

    suspend fun importModelFromUri(uri: Uri): Result<File> = withContext(Dispatchers.IO) {
        val target = getTargetModelFile()
        val part = getTempPartFile()
        _status.value = _status.value.copy(
            state = LocalModelDownloadState.VERIFYING,
            errorMessageBn = ""
        )
        return@withContext try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(part, false).use { fos ->
                    input.copyTo(fos, 64 * 1024)
                    fos.flush()
                }
            } ?: return@withContext Result.failure(IllegalStateException("ফাইলটি খোলা যায়নি"))

            if (!isValidGgufMagic(part) || part.length() < LocalModelFileStatus.MIN_VALID_GGUF_BYTES) {
                part.delete()
                val msg = "নির্বাচিত ফাইলটি বৈধ Qwen3 GGUF মডেল নয় (ন্যূনতম ১০০ MB GGUF ফাইল প্রয়োজন)।"
                _status.value = _status.value.copy(
                    state = LocalModelDownloadState.ERROR,
                    errorMessageBn = msg
                )
                return@withContext Result.failure(IllegalArgumentException(msg))
            }

            if (target.exists()) target.delete()
            if (!part.renameTo(target)) {
                part.copyTo(target, overwrite = true)
                part.delete()
            }
            val sha = computeSha256(target)
            val telemetry = readDeviceTelemetry()
            _status.value = _status.value.copy(
                state = LocalModelDownloadState.READY,
                downloadedBytes = target.length(),
                totalBytes = target.length(),
                sha256Hex = sha,
                modelPath = target.absolutePath,
                errorMessageBn = "",
                availableStorageMb = telemetry.availableStorageMb,
                totalRamMb = telemetry.totalRamMb,
                availableRamMb = telemetry.availableRamMb
            )
            Result.success(target)
        } catch (t: Throwable) {
            part.delete()
            val msg = "মডেল ইমপোর্ট করতে সমস্যা হয়েছে: ${t.message ?: "অজানা ত্রুটি"}"
            _status.value = _status.value.copy(
                state = LocalModelDownloadState.ERROR,
                errorMessageBn = msg
            )
            Result.failure(t)
        }
    }

    suspend fun deleteModel(): Boolean = withContext(Dispatchers.IO) {
        cancelRequested.set(true)
        val target = getTargetModelFile()
        val part = getTempPartFile()
        val deletedTarget = !target.exists() || target.delete()
        if (part.exists()) part.delete()
        val telemetry = readDeviceTelemetry()
        _status.value = LocalModelFileStatus(
            downloadedBytes = 0L,
            totalBytes = LocalModelFileStatus.DEFAULT_ESTIMATED_SIZE_BYTES,
            state = LocalModelDownloadState.NOT_DOWNLOADED,
            availableStorageMb = telemetry.availableStorageMb,
            totalRamMb = telemetry.totalRamMb,
            availableRamMb = telemetry.availableRamMb,
            cpuCores = telemetry.cpuCores
        )
        deletedTarget
    }

    data class DeviceTelemetry(
        val availableStorageMb: Long,
        val totalRamMb: Long,
        val availableRamMb: Long,
        val cpuCores: Int
    )

    fun readDeviceTelemetry(): DeviceTelemetry {
        val statFs = StatFs(modelsDir.absolutePath)
        val availStorageMb = statFs.availableBytes / (1024L * 1024L)
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        activityManager?.getMemoryInfo(memInfo)
        val totalRamMb = memInfo.totalMem / (1024L * 1024L)
        val availRamMb = memInfo.availMem / (1024L * 1024L)
        val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
        return DeviceTelemetry(
            availableStorageMb = availStorageMb,
            totalRamMb = totalRamMb,
            availableRamMb = availRamMb,
            cpuCores = cores
        )
    }

    companion object {
        fun isValidGgufMagic(file: File): Boolean {
            if (!file.exists() || file.length() < 4L) return false
            return try {
                RandomAccessFile(file, "r").use { raf ->
                    val magic = ByteArray(4)
                    val read = raf.read(magic)
                    read == 4 &&
                        magic[0] == 'G'.code.toByte() &&
                        magic[1] == 'G'.code.toByte() &&
                        magic[2] == 'U'.code.toByte() &&
                        magic[3] == 'F'.code.toByte()
                }
            } catch (_: Throwable) {
                false
            }
        }

        fun computeSha256(file: File): String {
            return try {
                val md = MessageDigest.getInstance("SHA-256")
                val buf = ByteArray(64 * 1024)
                FileInputStream(file).use { fis ->
                    while (true) {
                        val n = fis.read(buf)
                        if (n <= 0) break
                        md.update(buf, 0, n)
                    }
                }
                md.digest().joinToString("") { "%02x".format(it) }
            } catch (_: Throwable) {
                ""
            }
        }
    }
}
