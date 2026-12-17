package com.example.security

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.example.ai.providers.AiProviderId
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

interface VaultCipherProvider {
    fun encrypt(plainText: String): String
    fun decrypt(cipherTextBase64: String): String
}

class AndroidKeystoreCipherProvider(
    private val keyAlias: String = DEFAULT_KEY_ALIAS
) : VaultCipherProvider {

    private fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = ks.getKey(keyAlias, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            keyAlias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    override fun encrypt(plainText: String): String {
        if (plainText.isBlank()) return ""
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val encrypted = cipher.doFinal(plainText.toByteArray(StandardCharsets.UTF_8))
        val combined = ByteArray(1 + iv.size + encrypted.size)
        combined[0] = iv.size.toByte()
        System.arraycopy(iv, 0, combined, 1, iv.size)
        System.arraycopy(encrypted, 0, combined, 1 + iv.size, encrypted.size)
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    override fun decrypt(cipherTextBase64: String): String {
        if (cipherTextBase64.isBlank()) return ""
        return try {
            val combined = Base64.decode(cipherTextBase64, Base64.NO_WRAP)
            if (combined.size < 14) return ""
            val ivLen = combined[0].toInt() and 0xFF
            if (ivLen <= 0 || 1 + ivLen >= combined.size) return ""
            val iv = combined.copyOfRange(1, 1 + ivLen)
            val encrypted = combined.copyOfRange(1 + ivLen, combined.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(encrypted), StandardCharsets.UTF_8)
        } catch (_: Throwable) {
            ""
        }
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val DEFAULT_KEY_ALIAS = "maya_ai_vault_aes256_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}

class LocalFallbackAesCipherProvider : VaultCipherProvider {
    private val keyBytes = ByteArray(32).apply {
        val seed = "MAYA_AI_ULTRA_LOCAL_VAULT_FALLBACK_256".toByteArray(StandardCharsets.UTF_8)
        System.arraycopy(seed, 0, this, 0, minOf(seed.size, 32))
    }
    private val random = SecureRandom()

    override fun encrypt(plainText: String): String {
        if (plainText.isBlank()) return ""
        val iv = ByteArray(12).apply { random.nextBytes(this) }
        val keySpec = javax.crypto.spec.SecretKeySpec(keyBytes, "AES")
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, keySpec, GCMParameterSpec(128, iv))
        val encrypted = cipher.doFinal(plainText.toByteArray(StandardCharsets.UTF_8))
        val combined = ByteArray(1 + iv.size + encrypted.size)
        combined[0] = iv.size.toByte()
        System.arraycopy(iv, 0, combined, 1, iv.size)
        System.arraycopy(encrypted, 0, combined, 1 + iv.size, encrypted.size)
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    override fun decrypt(cipherTextBase64: String): String {
        if (cipherTextBase64.isBlank()) return ""
        return try {
            val combined = Base64.decode(cipherTextBase64, Base64.NO_WRAP)
            if (combined.size < 14) return ""
            val ivLen = combined[0].toInt() and 0xFF
            if (ivLen <= 0 || 1 + ivLen >= combined.size) return ""
            val iv = combined.copyOfRange(1, 1 + ivLen)
            val encrypted = combined.copyOfRange(1 + ivLen, combined.size)
            val keySpec = javax.crypto.spec.SecretKeySpec(keyBytes, "AES")
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, keySpec, GCMParameterSpec(128, iv))
            String(cipher.doFinal(encrypted), StandardCharsets.UTF_8)
        } catch (_: Throwable) {
            ""
        }
    }
}

data class ProviderKeyConfig(
    val providerId: String,
    val apiKey: String = "",
    val modelId: String = "",
    val secondaryId: String = "", // Cloudflare Account ID
    val baseUrl: String = "",     // Custom OpenAI Base URL or Cloudflare Worker URL
    val extraToken: String = "",  // Optional Cloudflare Worker bearer token
    val enabled: Boolean = true
)

class EncryptedKeyVault(
    context: Context,
    private val cipherProvider: VaultCipherProvider = createDefaultCipherProvider()
) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @Volatile
    private var activeUid: String = "anonymous"

    fun setActiveUser(uid: String) {
        activeUid = uid.trim().ifBlank { "anonymous" }
    }

    private fun keyPrefix(uid: String, providerId: String): String =
        "${uid.trim().ifBlank { "anonymous" }}__${providerId}"

    fun saveConfig(config: ProviderKeyConfig, uid: String = activeUid) {
        val prefix = keyPrefix(uid, config.providerId)
        val trimmedKey = config.apiKey.trim()
        val trimmedExtra = config.extraToken.trim()
        prefs.edit().apply {
            if (trimmedKey.isBlank()) {
                remove("${prefix}_enc_key")
            } else {
                putString("${prefix}_enc_key", encryptSafe(trimmedKey))
            }
            if (trimmedExtra.isBlank()) {
                remove("${prefix}_enc_extra")
            } else {
                putString("${prefix}_enc_extra", encryptSafe(trimmedExtra))
            }
            putString("${prefix}_model", config.modelId.trim())
            putString("${prefix}_secondary", config.secondaryId.trim())
            putString("${prefix}_url", config.baseUrl.trim())
            putBoolean("${prefix}_enabled", config.enabled)
        }.apply()
    }

    fun getConfig(providerId: String, uid: String = activeUid): ProviderKeyConfig {
        val prefix = keyPrefix(uid, providerId)
        val encKey = prefs.getString("${prefix}_enc_key", "").orEmpty()
        val encExtra = prefs.getString("${prefix}_enc_extra", "").orEmpty()
        val defaultModel = AiProviderId.fromId(providerId)?.defaultModelId.orEmpty()
        val defaultUrl = AiProviderId.fromId(providerId)?.defaultBaseUrl.orEmpty()
        return ProviderKeyConfig(
            providerId = providerId,
            apiKey = decryptSafe(encKey),
            modelId = prefs.getString("${prefix}_model", null)?.ifBlank { defaultModel } ?: defaultModel,
            secondaryId = prefs.getString("${prefix}_secondary", "").orEmpty(),
            baseUrl = prefs.getString("${prefix}_url", null)?.ifBlank { defaultUrl } ?: defaultUrl,
            extraToken = decryptSafe(encExtra),
            enabled = prefs.getBoolean("${prefix}_enabled", true)
        )
    }

    fun deleteConfig(providerId: String, uid: String = activeUid) {
        val prefix = keyPrefix(uid, providerId)
        prefs.edit()
            .remove("${prefix}_enc_key")
            .remove("${prefix}_enc_extra")
            .remove("${prefix}_model")
            .remove("${prefix}_secondary")
            .remove("${prefix}_url")
            .remove("${prefix}_enabled")
            .apply()
    }

    fun hasCredentials(providerId: String, uid: String = activeUid): Boolean {
        val cfg = getConfig(providerId, uid)
        return when (providerId) {
            AiProviderId.GEMINI_FIREBASE.id,
            AiProviderId.GEMINI_FIREBASE_IMAGE.id,
            AiProviderId.LOCAL_QWEN.id -> true
            AiProviderId.CLOUDFLARE_TEXT.id,
            AiProviderId.CLOUDFLARE_FLUX.id -> {
                (cfg.apiKey.isNotBlank() && cfg.secondaryId.isNotBlank()) ||
                    cfg.baseUrl.startsWith("http", ignoreCase = true)
            }
            AiProviderId.OPENAI_CUSTOM.id,
            AiProviderId.OPENAI_IMAGE.id -> {
                cfg.apiKey.isNotBlank() && cfg.baseUrl.startsWith("http", ignoreCase = true)
            }
            else -> cfg.apiKey.isNotBlank()
        }
    }

    fun maskedKey(providerId: String, uid: String = activeUid): String {
        val key = getConfig(providerId, uid).apiKey
        if (key.isBlank()) return "সংরক্ষিত নয়"
        if (key.length <= 8) return "••••••••"
        return "${key.take(4)}••••${key.takeLast(4)}"
    }

    private fun encryptSafe(raw: String): String {
        return try {
            cipherProvider.encrypt(raw)
        } catch (_: Throwable) {
            LocalFallbackAesCipherProvider().encrypt(raw)
        }
    }

    private fun decryptSafe(enc: String): String {
        if (enc.isBlank()) return ""
        val first = try {
            cipherProvider.decrypt(enc)
        } catch (_: Throwable) {
            ""
        }
        if (first.isNotBlank()) return first
        return try {
            LocalFallbackAesCipherProvider().decrypt(enc)
        } catch (_: Throwable) {
            ""
        }
    }

    companion object {
        private const val PREFS_NAME = "maya_ai_encrypted_key_vault_v1"

        private fun createDefaultCipherProvider(): VaultCipherProvider {
            return try {
                val ks = KeyStore.getInstance("AndroidKeyStore")
                ks.load(null)
                AndroidKeystoreCipherProvider()
            } catch (_: Throwable) {
                LocalFallbackAesCipherProvider()
            }
        }
    }
}
