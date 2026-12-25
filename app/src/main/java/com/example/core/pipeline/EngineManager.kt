package com.example.core.pipeline

import com.example.core.model.EngineRole
import com.example.core.model.EngineSelectionSettings
import com.example.core.model.ProviderCatalog
import com.example.core.model.ProviderDescriptor

data class EngineDecision(
    val asrProvider: ProviderDescriptor,
    val translationProvider: ProviderDescriptor,
    val dubbingProvider: ProviderDescriptor,
    val reasonAr: String
)

/**
 * Smart selector defaulting to Gemini 4 Hydrogen (`gemini-4-hydrogen`) with Gemini Helium
 * (`gemini-helium`) fast failover for ASR & Translation, and supporting any custom / API-fetched
 * model ID chosen manually by the user.
 */
class EngineManager {

    fun selectEngines(
        settings: EngineSelectionSettings,
        dialectId: String,
        networkRttMs: Long,
        isOnline: Boolean,
        isLowEndDevice: Boolean,
        preferFreeOnly: Boolean,
        availableApiKeyProviders: Set<String>
    ): EngineDecision {
        if (!settings.smartAutoSelect) {
            val asr = ProviderCatalog.findOrCustom(
                settings.primaryAsrId.ifBlank { settings.fallbackAsrId.ifBlank { ProviderCatalog.DEFAULT_ASR_MODEL } },
                EngineRole.ASR
            )
            val mt = ProviderCatalog.findOrCustom(
                settings.primaryTranslationId.ifBlank { settings.fallbackTranslationId.ifBlank { ProviderCatalog.DEFAULT_TRANSLATION_MODEL } },
                EngineRole.TRANSLATION
            )
            val tts = ProviderCatalog.findOrCustom(
                settings.primaryDubbingId.ifBlank { settings.fallbackDubbingId.ifBlank { ProviderCatalog.DEFAULT_TTS_MODEL } },
                EngineRole.DUBBING
            )
            return EngineDecision(asr, mt, tts, "اختيار يدوي مخصّص لنماذج Gemini")
        }

        val needsDialect = !dialectId.startsWith("msa_")
        val hasGeminiKey = ProviderCatalog.GEMINI_KEY_ID in availableApiKeyProviders

        val asrId = when {
            networkRttMs > 600L || preferFreeOnly -> "gemini-helium"
            else -> "gemini-4-hydrogen"
        }
        val mtId = when {
            networkRttMs > 600L -> "gemini-helium"
            else -> "gemini-4-hydrogen"
        }
        val ttsId = if (networkRttMs > 600L || preferFreeOnly) {
            "gemini-3.8-flash-lite-tts"
        } else {
            "gemini-3.8-flash-tts"
        }

        val asr = ProviderCatalog.findOrCustom(asrId, EngineRole.ASR)
        val mt = ProviderCatalog.findOrCustom(mtId, EngineRole.TRANSLATION)
        val tts = ProviderCatalog.findOrCustom(ttsId, EngineRole.DUBBING)

        val reason = when {
            !isOnline -> "لا يوجد اتصال بالإنترنت — يتطلب Gemini API اتصالاً نشطاً"
            !hasGeminiKey -> "أضف مفتاح Gemini API الشخصي لتشغيل Gemini 4 Hydrogen"
            networkRttMs > 600L -> "شبكة بطيئة (${networkRttMs}ms) — التحويل التلقائي إلى Gemini Helium السريع"
            needsDialect -> "تفعيل Gemini 4 Hydrogen الافتراضي لأعلى دقة وسرعة في اللهجات العربية"
            else -> "تفعيل Gemini 4 Hydrogen الافتراضي للتعرف والترجمة الفورية"
        }
        return EngineDecision(asr, mt, tts, reason)
    }
}
