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

@Entity(tableName = "translation_history")
data class TranslationHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sourceText: String,
    val translatedText: String,
    val dialectId: String,
    val detectedLanguage: String,
    val engineName: String,
    val latencyMs: Long,
    val timestampMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "glossary_terms")
data class GlossaryTermEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sourceTerm: String,
    val targetTerm: String,
    val dialectId: String,
    val category: String = "شخصي"
)

@Entity(tableName = "translation_cache")
data class TranslationCacheEntity(
    @PrimaryKey val cacheKey: String,
    val sourceText: String,
    val dialectId: String,
    val translatedText: String,
    val hitCount: Int = 1,
    val updatedAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "api_keys")
data class ApiKeyEntity(
    @PrimaryKey val providerId: String,
    val encryptedKey: String,
    val maskedKey: String,
    val customEndpoint: String = "",
    val lastTestStatus: String = "غير مختبر",
    val lastTestLatencyMs: Long? = null,
    val isValid: Boolean? = null,
    val updatedAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "diagnostic_logs")
data class DiagnosticLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val level: String,
    val tag: String,
    val message: String,
    val timestampMs: Long = System.currentTimeMillis()
)

@Dao
interface FayroozDao {
    // History
    @Query("SELECT * FROM translation_history ORDER BY timestampMs DESC LIMIT 500")
    fun observeHistory(): Flow<List<TranslationHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHistory(item: TranslationHistoryEntity)

    @Query("DELETE FROM translation_history WHERE timestampMs < :cutoffMs")
    suspend fun deleteHistoryOlderThan(cutoffMs: Long)

    @Query("DELETE FROM translation_history")
    suspend fun clearAllHistory()

    // Glossary
    @Query("SELECT * FROM glossary_terms ORDER BY id DESC")
    fun observeGlossary(): Flow<List<GlossaryTermEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertGlossaryTerm(term: GlossaryTermEntity)

    @Query("DELETE FROM glossary_terms WHERE id = :id")
    suspend fun deleteGlossaryTerm(id: Long)

    // Translation Cache
    @Query("SELECT * FROM translation_cache WHERE cacheKey = :key LIMIT 1")
    suspend fun getCached(key: String): TranslationCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putCache(entry: TranslationCacheEntity)

    @Query("SELECT COUNT(*) FROM translation_cache")
    fun observeCacheCount(): Flow<Int>

    @Query("DELETE FROM translation_cache")
    suspend fun clearCache()

    // Encrypted API Keys
    @Query("SELECT * FROM api_keys ORDER BY updatedAtMs DESC")
    fun observeApiKeys(): Flow<List<ApiKeyEntity>>

    @Query("SELECT * FROM api_keys WHERE providerId = :providerId LIMIT 1")
    suspend fun getApiKey(providerId: String): ApiKeyEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertApiKey(entry: ApiKeyEntity)

    @Query("DELETE FROM api_keys WHERE providerId = :providerId")
    suspend fun deleteApiKey(providerId: String)

    @Query("DELETE FROM api_keys")
    suspend fun clearAllApiKeys()

    // Diagnostic Logs
    @Query("SELECT * FROM diagnostic_logs ORDER BY timestampMs DESC LIMIT 150")
    fun observeLogs(): Flow<List<DiagnosticLogEntity>>

    @Insert
    suspend fun insertLog(log: DiagnosticLogEntity)

    @Query("DELETE FROM diagnostic_logs")
    suspend fun clearLogs()
}

@Database(
    entities = [
        TranslationHistoryEntity::class,
        GlossaryTermEntity::class,
        TranslationCacheEntity::class,
        ApiKeyEntity::class,
        DiagnosticLogEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class FayroozDatabase : RoomDatabase() {
    abstract fun dao(): FayroozDao

    companion object {
        @Volatile
        private var instance: FayroozDatabase? = null

        fun getInstance(context: Context): FayroozDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    FayroozDatabase::class.java,
                    "fayrooz_ai_local.db"
                ).fallbackToDestructiveMigration(true).build().also { instance = it }
            }
        }
    }
}
