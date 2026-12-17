package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "generated_assets")
data class GeneratedAssetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val prompt: String,
    val style: String,
    val aspectRatio: String,
    val filePath: String,
    val assetType: String, // "image", "thumbnail", "edited"
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "voice_commands")
data class CustomVoiceCommandEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val triggerPhrase: String,
    val actionType: String, // "open_app", "navigate", "ai_prompt", "web_search"
    val actionPayload: String,
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "smart_clipboard")
data class SmartClipboardEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val text: String,
    val tag: String,
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "local_chats")
data class LocalChatEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userId: String,
    val role: String, // "user", "model"
    val content: String,
    val agentTag: String = "companion",
    val language: String = "bn",
    val providerId: String = "",
    val syncedToCloud: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "local_memories")
data class LocalMemoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userId: String,
    val title: String,
    val content: String,
    val category: String = "note",
    val pinned: Boolean = false,
    val syncedToCloud: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "provider_usage")
data class ProviderUsageEntity(
    @PrimaryKey val providerId: String,
    val totalRequests: Int = 0,
    val successCount: Int = 0,
    val failureCount: Int = 0,
    val rateLimitHits: Int = 0,
    val totalTokensEstimated: Long = 0L,
    val lastLatencyMs: Long = 0L,
    val lastStatusCode: Int = 0,
    val lastErrorSummary: String = "",
    val lastUsedMillis: Long = 0L
)

@Dao
interface GeneratedAssetDao {
    @Query("SELECT * FROM generated_assets ORDER BY createdAtMillis DESC")
    fun observeAll(): Flow<List<GeneratedAssetEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: GeneratedAssetEntity): Long

    @Query("DELETE FROM generated_assets WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface CustomVoiceCommandDao {
    @Query("SELECT * FROM voice_commands ORDER BY createdAtMillis DESC")
    fun observeAll(): Flow<List<CustomVoiceCommandEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: CustomVoiceCommandEntity): Long

    @Query("DELETE FROM voice_commands WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface SmartClipboardDao {
    @Query("SELECT * FROM smart_clipboard ORDER BY createdAtMillis DESC LIMIT 50")
    fun observeAll(): Flow<List<SmartClipboardEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: SmartClipboardEntity): Long

    @Query("DELETE FROM smart_clipboard WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface LocalChatDao {
    @Query("SELECT * FROM local_chats WHERE userId = :userId ORDER BY createdAtMillis ASC")
    fun observeForUser(userId: String): Flow<List<LocalChatEntity>>

    @Query("SELECT * FROM local_chats WHERE userId = :userId ORDER BY createdAtMillis ASC")
    suspend fun listForUser(userId: String): List<LocalChatEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: LocalChatEntity): Long

    @Query("UPDATE local_chats SET syncedToCloud = 1 WHERE id = :id")
    suspend fun markSynced(id: Long)

    @Query("DELETE FROM local_chats WHERE userId = :userId")
    suspend fun clearForUser(userId: String)
}

@Dao
interface LocalMemoryDao {
    @Query("SELECT * FROM local_memories WHERE userId = :userId ORDER BY pinned DESC, createdAtMillis DESC")
    fun observeForUser(userId: String): Flow<List<LocalMemoryEntity>>

    @Query("SELECT * FROM local_memories WHERE userId = :userId ORDER BY pinned DESC, createdAtMillis DESC")
    suspend fun listForUser(userId: String): List<LocalMemoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: LocalMemoryEntity): Long

    @Query("UPDATE local_memories SET pinned = :pinned WHERE id = :id")
    suspend fun setPinned(id: Long, pinned: Boolean)

    @Query("UPDATE local_memories SET syncedToCloud = 1 WHERE id = :id")
    suspend fun markSynced(id: Long)

    @Query("DELETE FROM local_memories WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface ProviderUsageDao {
    @Query("SELECT * FROM provider_usage")
    fun observeAll(): Flow<List<ProviderUsageEntity>>

    @Query("SELECT * FROM provider_usage")
    suspend fun getAll(): List<ProviderUsageEntity>

    @Query("SELECT * FROM provider_usage WHERE providerId = :providerId LIMIT 1")
    suspend fun getById(providerId: String): ProviderUsageEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: ProviderUsageEntity)

    @Query("DELETE FROM provider_usage")
    suspend fun clearAll()
}

@Database(
    entities = [
        GeneratedAssetEntity::class,
        CustomVoiceCommandEntity::class,
        SmartClipboardEntity::class,
        LocalChatEntity::class,
        LocalMemoryEntity::class,
        ProviderUsageEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun generatedAssetDao(): GeneratedAssetDao
    abstract fun customVoiceCommandDao(): CustomVoiceCommandDao
    abstract fun smartClipboardDao(): SmartClipboardDao
    abstract fun localChatDao(): LocalChatDao
    abstract fun localMemoryDao(): LocalMemoryDao
    abstract fun providerUsageDao(): ProviderUsageDao

    companion object {
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `local_chats` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `userId` TEXT NOT NULL,
                        `role` TEXT NOT NULL,
                        `content` TEXT NOT NULL,
                        `agentTag` TEXT NOT NULL,
                        `language` TEXT NOT NULL,
                        `providerId` TEXT NOT NULL,
                        `syncedToCloud` INTEGER NOT NULL,
                        `createdAtMillis` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `local_memories` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `userId` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `content` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `pinned` INTEGER NOT NULL,
                        `syncedToCloud` INTEGER NOT NULL,
                        `createdAtMillis` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `provider_usage` (
                        `providerId` TEXT NOT NULL,
                        `totalRequests` INTEGER NOT NULL,
                        `successCount` INTEGER NOT NULL,
                        `failureCount` INTEGER NOT NULL,
                        `rateLimitHits` INTEGER NOT NULL,
                        `totalTokensEstimated` INTEGER NOT NULL,
                        `lastLatencyMs` INTEGER NOT NULL,
                        `lastStatusCode` INTEGER NOT NULL,
                        `lastErrorSummary` TEXT NOT NULL,
                        `lastUsedMillis` INTEGER NOT NULL,
                        PRIMARY KEY(`providerId`)
                    )
                    """.trimIndent()
                )
            }
        }

        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "jeet_ai_ultra_local.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
