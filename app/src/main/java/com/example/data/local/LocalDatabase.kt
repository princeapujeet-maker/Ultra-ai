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

@Database(
    entities = [
        GeneratedAssetEntity::class,
        CustomVoiceCommandEntity::class,
        SmartClipboardEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun generatedAssetDao(): GeneratedAssetDao
    abstract fun customVoiceCommandDao(): CustomVoiceCommandDao
    abstract fun smartClipboardDao(): SmartClipboardDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "jeet_ai_ultra_local.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
