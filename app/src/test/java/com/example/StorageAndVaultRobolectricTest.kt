package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.ai.local.LocalModelManager
import com.example.ai.local.LocalQwenEngine
import com.example.ai.providers.AiProviderId
import com.example.data.local.AppDatabase
import com.example.data.local.LocalChatEntity
import com.example.data.local.LocalMemoryEntity
import com.example.data.local.ProviderUsageEntity
import com.example.data.remote.ChatMessage
import com.example.data.remote.MemoryItem
import com.example.security.EncryptedKeyVault
import com.example.security.LocalFallbackAesCipherProvider
import com.example.security.ProviderKeyConfig
import com.example.viewmodel.JeetMainViewModel
import com.google.firebase.Timestamp
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.Date

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StorageAndVaultRobolectricTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test(timeout = 15_000L)
    fun `encrypted key vault isolates credentials per firebase uid and masks secrets`() {
        val vault = EncryptedKeyVault(context, LocalFallbackAesCipherProvider())
        vault.deleteConfig(AiProviderId.GROQ.id, "uid_alpha")
        vault.deleteConfig(AiProviderId.GROQ.id, "uid_beta")

        vault.saveConfig(
            ProviderKeyConfig(
                providerId = AiProviderId.GROQ.id,
                apiKey = "gsk_alpha_secret_9876",
                modelId = "llama-3.3-70b-versatile"
            ),
            uid = "uid_alpha"
        )
        vault.saveConfig(
            ProviderKeyConfig(
                providerId = AiProviderId.CLOUDFLARE_TEXT.id,
                baseUrl = "https://maya-proxy.example.workers.dev"
            ),
            uid = "uid_alpha"
        )

        assertTrue(vault.hasCredentials(AiProviderId.GROQ.id, "uid_alpha"))
        assertFalse(vault.hasCredentials(AiProviderId.GROQ.id, "uid_beta"))
        assertEquals("gsk_alpha_secret_9876", vault.getConfig(AiProviderId.GROQ.id, "uid_alpha").apiKey)
        assertEquals("", vault.getConfig(AiProviderId.GROQ.id, "uid_beta").apiKey)
        assertEquals("gsk_••••9876", vault.maskedKey(AiProviderId.GROQ.id, "uid_alpha"))
        assertTrue(vault.hasCredentials(AiProviderId.CLOUDFLARE_TEXT.id, "uid_alpha"))

        vault.deleteConfig(AiProviderId.GROQ.id, "uid_alpha")
        assertFalse(vault.hasCredentials(AiProviderId.GROQ.id, "uid_alpha"))
    }

    @Test(timeout = 15_000L)
    fun `room v2 local chat memory and provider usage daos persist and deduplicate cleanly`() = runBlocking {
        val chatId = db.localChatDao().insert(
            LocalChatEntity(
                userId = "u1",
                role = "user",
                content = "মায়া কেমন আছো?",
                providerId = "user",
                syncedToCloud = false,
                createdAtMillis = 1000L
            )
        )
        db.localChatDao().insert(
            LocalChatEntity(
                userId = "u1",
                role = "model",
                content = "ভালো আছি বেবি!",
                providerId = "local_qwen",
                syncedToCloud = false,
                createdAtMillis = 2000L
            )
        )
        db.localChatDao().markSynced(chatId)
        val localChats = db.localChatDao().listForUser("u1")
        assertEquals(2, localChats.size)
        assertTrue(localChats.first().syncedToCloud)

        val mergedChats = JeetMainViewModel.mergeChats(
            cloudList = listOf(
                ChatMessage(
                    id = "cloud_1",
                    userId = "u1",
                    role = "user",
                    content = "মায়া কেমন আছো?",
                    createdAt = Timestamp(Date(1000L))
                )
            ),
            localList = localChats,
            uid = "u1"
        )
        assertEquals(2, mergedChats.size)
        assertEquals("ভালো আছি বেবি!", mergedChats.last().content)

        val memId = db.localMemoryDao().insert(
            LocalMemoryEntity(
                userId = "u1",
                title = "পছন্দের খাবার",
                content = "কাচ্চি বিরিয়ানি",
                category = "preference",
                pinned = true,
                syncedToCloud = false
            )
        )
        val mergedMem = JeetMainViewModel.mergeMemories(
            cloudList = listOf(
                MemoryItem(id = "cm1", userId = "u1", title = "শহর", content = "ঢাকা", category = "note")
            ),
            localList = db.localMemoryDao().listForUser("u1"),
            uid = "u1"
        )
        assertEquals(2, mergedMem.size)
        db.localMemoryDao().deleteById(memId)
        assertTrue(db.localMemoryDao().listForUser("u1").isEmpty())

        db.providerUsageDao().upsert(
            ProviderUsageEntity(
                providerId = AiProviderId.GROQ.id,
                totalRequests = 5,
                successCount = 4,
                failureCount = 1,
                totalTokensEstimated = 1234L
            )
        )
        val loadedUsage = db.providerUsageDao().getById(AiProviderId.GROQ.id)
        assertEquals(1234L, loadedUsage?.totalTokensEstimated)
    }

    @Test(timeout = 15_000L)
    fun `gguf header validator and think block stripper handle valid and malformed inputs`() {
        val tempDir = File(context.cacheDir, "gguf_test").apply { mkdirs() }
        val valid = File(tempDir, "good.gguf").apply {
            writeBytes(byteArrayOf('G'.code.toByte(), 'G'.code.toByte(), 'U'.code.toByte(), 'F'.code.toByte(), 3, 0, 0, 0))
        }
        val invalid = File(tempDir, "bad.bin").apply {
            writeText("<html>Not a GGUF model</html>")
        }

        assertTrue(LocalModelManager.isValidGgufMagic(valid))
        assertFalse(LocalModelManager.isValidGgufMagic(invalid))

        assertEquals(
            "বেবি, উত্তরটা খুব সহজ!",
            LocalQwenEngine.stripThinkingBlocks("<think>step 1\nstep 2</think>\nবেবি, উত্তরটা খুব সহজ!<|im_end|>")
        )
        assertEquals(
            "হ্যালো বেবি",
            LocalQwenEngine.stripThinkingBlocks("হ্যালো বেবি<think>half-written thought")
        )

        tempDir.deleteRecursively()
    }
}
