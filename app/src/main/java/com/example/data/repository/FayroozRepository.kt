package com.example.data.repository

import android.content.Context
import com.example.core.model.ApiKeyEntry
import com.example.core.model.DiagnosticLogItem
import com.example.core.model.GlossaryTermItem
import com.example.core.model.HistoryItem
import com.example.core.model.ProviderCatalog
import com.example.core.pipeline.GeminiAiEngine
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
    private val cipher: KeyCipher = AndroidKeystoreCipher()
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

    val geminiKeyEntry: Flow<ApiKeyEntry?> = dao.observeApiKeys().map { list ->
        list.firstOrNull { it.providerId == ProviderCatalog.GEMINI_KEY_ID }?.let {
            ApiKeyEntry(
                providerId = it.providerId,
                maskedKey = it.maskedKey,
                customEndpoint = "",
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

    suspend fun getDecryptedGeminiKey(): String {
        val stored = dao.getApiKey(ProviderCatalog.GEMINI_KEY_ID) ?: return ""
        if (stored.encryptedKey.isBlank()) return ""
        return runCatching { cipher.decrypt(stored.encryptedKey) }.getOrDefault("")
    }

    suspend fun saveAndTestGeminiKey(plainKey: String, geminiEngine: GeminiAiEngine): KeyTestResult {
        val trimmed = plainKey.trim()
        if (trimmed.isEmpty()) {
            return KeyTestResult(
                ok = false,
                statusLabelAr = "المفتاح فارغ",
                latencyMs = 0L,
                detailAr = "يرجى إدخال أو لصق مفتاح Gemini API أولاً."
            )
        }
        val encrypted = runCatching { cipher.encrypt(trimmed) }.getOrElse {
            return KeyTestResult(
                ok = false,
                statusLabelAr = "فشل التشفير المحلي",
                latencyMs = 0L,
                detailAr = it.localizedMessage ?: "تعذر حفظ المفتاح داخل Android Keystore."
            )
        }
        val masked = cipher.maskKey(trimmed)
        val result = geminiEngine.testApiKey(trimmed)

        dao.upsertApiKey(
            ApiKeyEntity(
                providerId = ProviderCatalog.GEMINI_KEY_ID,
                encryptedKey = encrypted,
                maskedKey = masked,
                customEndpoint = "",
                lastTestStatus = result.statusLabelAr,
                lastTestLatencyMs = result.latencyMs,
                isValid = result.ok,
                updatedAtMs = System.currentTimeMillis()
            )
        )
        logEvent(
            level = if (result.ok) "INFO" else "ERROR",
            tag = "GeminiKeyTest",
            message = "${result.statusLabelAr} (${result.latencyMs}ms) - ${result.detailAr}"
        )
        return result
    }

    suspend fun testSavedGeminiKey(geminiEngine: GeminiAiEngine): KeyTestResult {
        val stored = dao.getApiKey(ProviderCatalog.GEMINI_KEY_ID)
            ?: return KeyTestResult(false, "لا يوجد مفتاح محفوظ", 0L, "أدخل مفتاح Gemini API أولاً.")
        val decrypted = runCatching { cipher.decrypt(stored.encryptedKey) }.getOrDefault("")
        val result = geminiEngine.testApiKey(decrypted)
        dao.upsertApiKey(
            stored.copy(
                lastTestStatus = result.statusLabelAr,
                lastTestLatencyMs = result.latencyMs,
                isValid = result.ok,
                updatedAtMs = System.currentTimeMillis()
            )
        )
        return result
    }

    suspend fun deleteGeminiKey() = dao.deleteApiKey(ProviderCatalog.GEMINI_KEY_ID)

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
