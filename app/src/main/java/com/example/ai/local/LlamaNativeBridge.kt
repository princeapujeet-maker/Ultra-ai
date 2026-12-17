package com.example.ai.local

import androidx.annotation.Keep

@Keep
object LlamaNativeBridge {
    @Volatile
    private var libraryLoaded = false

    @Volatile
    private var loadErrorMessage: String = ""

    @Synchronized
    fun ensureLoaded(): Boolean {
        if (libraryLoaded) return true
        return try {
            System.loadLibrary("maya_llama")
            libraryLoaded = true
            loadErrorMessage = ""
            true
        } catch (t: UnsatisfiedLinkError) {
            loadErrorMessage = t.message ?: "Native libmaya_llama.so load error"
            false
        } catch (t: Throwable) {
            loadErrorMessage = t.message ?: "Native bridge init error"
            false
        }
    }

    fun isLibraryAvailable(): Boolean = ensureLoaded()

    fun getLoadError(): String = loadErrorMessage

    @JvmStatic
    external fun nativeInitBackend()

    @JvmStatic
    external fun nativeLoadModel(
        modelPath: String,
        nThreads: Int,
        nCtx: Int
    ): Long

    @JvmStatic
    external fun nativeUnloadModel(handle: Long)

    @JvmStatic
    external fun nativeGenerate(
        handle: Long,
        systemPrompt: String,
        conversationRoles: Array<String>,
        conversationContents: Array<String>,
        userPrompt: String,
        temperature: Float,
        maxTokens: Int,
        callback: TokenCallback?
    ): String

    @JvmStatic
    external fun nativeAbort(handle: Long)

    @JvmStatic
    external fun nativeGetLastError(handle: Long): String

    @JvmStatic
    external fun nativeGetSystemInfo(): String

    @Keep
    interface TokenCallback {
        fun onToken(tokenPiece: String)
    }
}
