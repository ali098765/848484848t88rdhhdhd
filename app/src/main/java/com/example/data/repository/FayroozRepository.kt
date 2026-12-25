package com.example.data.repository

import android.content.Context
import com.example.core.model.ApiKeyEntry
import com.example.core.model.DiagnosticLogItem
import com.example.core.model.GlossaryTermItem
import com.example.core.model.HistoryItem
import com.example.core.pipeline.ExternalProviderClient
import com.example.core.pipeline.KeyTestResult
import com.example.core.security.AndroidKeystoreCipher
import com.example.core.security.KeyCipher
import com.example.data.local.ApiKeyEntity
import com.example.data.local.DiagnosticLogEntity
import com.example.data.local.FayroozDatabase
import com.example.data.local.GlossaryTermEntity
import com.example.data.local.SettingsStore
import com.example.data.local.TranslationCacheEntity
import com.example.data.local.TranslationHistoryEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class FayroozRepository(
    context: Context,
    private val cipher: KeyCipher = AndroidKeystoreCipher(),
    val externalClient: ExternalProviderClient = ExternalProviderClient()
) {
    private val db = FayroozDatabase.getInstance(context)
    private val dao = db.dao()
    val settingsStore = SettingsStore(context)

    val history: Flow<List<HistoryItem>> = dao.observeHistory().map { list ->
        list.map {
            HistoryItem(
                id = it.id,
                sourceText = it.sourceText,
                translatedText = it.translatedText,
                dialectId = it.dialectId,
                detectedLanguage = it.detectedLanguage,
                engineName = it.engineName,
                latencyMs = it.latencyMs,
                timestampMs = it.timestampMs
            )
        }
    }

    val glossary: Flow<List<GlossaryTermItem>> = dao.observeGlossary().map { list ->
        list.map {
            GlossaryTermItem(
                id = it.id,
                sourceTerm = it.sourceTerm,
                targetTerm = it.targetTerm,
                dialectId = it.dialectId,
                category = it.category
            )
        }
    }

    val apiKeys: Flow<List<ApiKeyEntry>> = dao.observeApiKeys().map { list ->
        list.map {
            ApiKeyEntry(
                providerId = it.providerId,
                maskedKey = it.maskedKey,
                customEndpoint = it.customEndpoint,
                lastTestStatus = it.lastTestStatus,
                lastTestLatencyMs = it.lastTestLatencyMs,
                isValid = it.isValid,
                updatedAtMs = it.updatedAtMs
            )
        }
    }

    val cacheCount: Flow<Int> = dao.observeCacheCount()

    val logs: Flow<List<DiagnosticLogItem>> = dao.observeLogs().map { list ->
        list.map {
            DiagnosticLogItem(
                id = it.id,
                level = it.level,
                tag = it.tag,
                message = it.message,
                timestampMs = it.timestampMs
            )
        }
    }

    suspend fun saveHistory(
        source: String,
        translated: String,
        dialectId: String,
        detectedLanguage: String,
        engineName: String,
        latencyMs: Long
    ) {
        dao.insertHistory(
            TranslationHistoryEntity(
                sourceText = source,
                translatedText = translated,
                dialectId = dialectId,
                detectedLanguage = detectedLanguage,
                engineName = engineName,
                latencyMs = latencyMs
            )
        )
    }

    suspend fun purgeExpiredHistory(retentionDays: Int) {
        val cutoff = System.currentTimeMillis() - (retentionDays.coerceAtLeast(1) * 86_400_000L)
        dao.deleteHistoryOlderThan(cutoff)
    }

    suspend fun clearAllHistory() = dao.clearAllHistory()

    suspend fun addGlossaryTerm(source: String, target: String, dialectId: String, category: String) {
        dao.upsertGlossaryTerm(
            GlossaryTermEntity(
                sourceTerm = source.trim(),
                targetTerm = target.trim(),
                dialectId = dialectId,
                category = category
            )
        )
    }

    suspend fun deleteGlossaryTerm(id: Long) = dao.deleteGlossaryTerm(id)

    suspend fun lookupCachedTranslation(sourceText: String, dialectId: String): String? {
        val key = "${dialectId}::${sourceText.trim().lowercase()}"
        val entry = dao.getCached(key) ?: return null
        dao.putCache(entry.copy(hitCount = entry.hitCount + 1, updatedAtMs = System.currentTimeMillis()))
        return entry.translatedText
    }

    suspend fun storeCachedTranslation(sourceText: String, dialectId: String, translated: String) {
        val key = "${dialectId}::${sourceText.trim().lowercase()}"
        dao.putCache(
            TranslationCacheEntity(
                cacheKey = key,
                sourceText = sourceText.trim(),
                dialectId = dialectId,
                translatedText = translated.trim()
            )
        )
    }

    suspend fun clearCache() = dao.clearCache()

    suspend fun saveApiKey(providerId: String, plainKey: String, customEndpoint: String) {
        val encrypted = if (plainKey.isNotBlank()) runCatching { cipher.encrypt(plainKey.trim()) }.getOrDefault("") else ""
        val masked = if (plainKey.isNotBlank()) cipher.maskKey(plainKey.trim()) else if (customEndpoint.isNotBlank()) "خادم خاص" else ""
        dao.upsertApiKey(
            ApiKeyEntity(
                providerId = providerId,
                encryptedKey = encrypted,
                maskedKey = masked,
                customEndpoint = customEndpoint.trim(),
                lastTestStatus = "غير مختبر",
                isValid = null
            )
        )
    }

    suspend fun deleteApiKey(providerId: String) = dao.deleteApiKey(providerId)

    suspend fun testStoredApiKey(providerId: String): KeyTestResult {
        val stored = dao.getApiKey(providerId)
            ?: return KeyTestResult(false, "لا يوجد مفتاح محفوظ", 0L, "أضف المفتاح أو عنوان الخادم أولاً.")
        val decrypted = if (stored.encryptedKey.isNotBlank()) {
            runCatching { cipher.decrypt(stored.encryptedKey) }.getOrDefault("")
        } else ""
        val result = externalClient.testApiKey(providerId, decrypted, stored.customEndpoint)
        dao.upsertApiKey(
            stored.copy(
                lastTestStatus = result.statusLabelAr,
                lastTestLatencyMs = result.latencyMs,
                isValid = result.ok,
                updatedAtMs = System.currentTimeMillis()
            )
        )
        logEvent(
            level = if (result.ok) "INFO" else "ERROR",
            tag = "KeyTest:$providerId",
            message = "${result.statusLabelAr} (${result.latencyMs}ms) - ${result.detailAr}"
        )
        return result
    }

    suspend fun logEvent(level: String, tag: String, message: String) {
        dao.insertLog(DiagnosticLogEntity(level = level, tag = tag, message = message))
    }

    suspend fun clearLogs() = dao.clearLogs()

    suspend fun wipeAllUserData() {
        dao.clearAllHistory()
        dao.clearCache()
        dao.clearAllApiKeys()
        dao.clearLogs()
        settingsStore.resetAll()
    }
}
