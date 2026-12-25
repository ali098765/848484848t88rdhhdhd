package com.example.core.pipeline

import com.example.core.model.EngineRole
import com.example.core.model.EngineSelectionSettings
import com.example.core.model.PricingTier
import com.example.core.model.ProviderCatalog
import com.example.core.model.ProviderDescriptor

data class EngineDecision(
    val asrProvider: ProviderDescriptor,
    val translationProvider: ProviderDescriptor,
    val dubbingProvider: ProviderDescriptor,
    val reasonAr: String
)

/**
 * Central Smart Engine Manager selecting the optimal ASR, Translation, and Dubbing engines
 * based on language, dialect, network RTT, device tier, free quota, cost, latency, and accuracy.
 * Respects manual overrides when smartAutoSelect is disabled.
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
            val asr = ProviderCatalog.findById(settings.primaryAsrId)
                ?: ProviderCatalog.findById(settings.fallbackAsrId)
                ?: ProviderCatalog.byRole(EngineRole.ASR).first()
            val mt = ProviderCatalog.findById(settings.primaryTranslationId)
                ?: ProviderCatalog.findById(settings.fallbackTranslationId)
                ?: ProviderCatalog.byRole(EngineRole.TRANSLATION).first()
            val tts = ProviderCatalog.findById(settings.primaryDubbingId)
                ?: ProviderCatalog.findById(settings.fallbackDubbingId)
                ?: ProviderCatalog.byRole(EngineRole.DUBBING).first()
            return EngineDecision(asr, mt, tts, "اختيار يدوي من المستخدم (التبديل التلقائي معطل)")
        }

        val needsDialect = !dialectId.startsWith("msa_")

        val asr = chooseBest(
            role = EngineRole.ASR,
            needsDialect = needsDialect,
            networkRttMs = networkRttMs,
            isOnline = isOnline,
            isLowEndDevice = isLowEndDevice,
            preferFreeOnly = preferFreeOnly,
            availableApiKeyProviders = availableApiKeyProviders,
            fallbackId = settings.fallbackAsrId
        )
        val mt = chooseBest(
            role = EngineRole.TRANSLATION,
            needsDialect = needsDialect,
            networkRttMs = networkRttMs,
            isOnline = isOnline,
            isLowEndDevice = isLowEndDevice,
            preferFreeOnly = preferFreeOnly,
            availableApiKeyProviders = availableApiKeyProviders,
            fallbackId = settings.fallbackTranslationId
        )
        val tts = chooseBest(
            role = EngineRole.DUBBING,
            needsDialect = needsDialect,
            networkRttMs = networkRttMs,
            isOnline = isOnline,
            isLowEndDevice = isLowEndDevice,
            preferFreeOnly = preferFreeOnly,
            availableApiKeyProviders = availableApiKeyProviders,
            fallbackId = settings.fallbackDubbingId
        )

        val reason = when {
            !isOnline -> "انقطاع الإنترنت — التحويل التلقائي للمحركات المحلية المتاحة"
            networkRttMs > 700L -> "شبكة بطيئة (${networkRttMs}ms) — تفضيل أقل تأخير"
            needsDialect -> "تحسين دقة اللهجة العربية مع توازن الكمون والتكلفة"
            else -> "اختيار تلقائي ذكي حسب السرعة والدقة والحصة المجانية"
        }
        return EngineDecision(asr, mt, tts, reason)
    }

    private fun chooseBest(
        role: EngineRole,
        needsDialect: Boolean,
        networkRttMs: Long,
        isOnline: Boolean,
        isLowEndDevice: Boolean,
        preferFreeOnly: Boolean,
        availableApiKeyProviders: Set<String>,
        fallbackId: String
    ): ProviderDescriptor {
        val candidates = ProviderCatalog.byRole(role)
            .filter { p ->
                val hasKey = !p.requiresApiKey || p.id in availableApiKeyProviders
                val onlineOk = isOnline || p.location == com.example.core.model.ProcessingLocation.ON_DEVICE
                val freeOk = !preferFreeOnly || p.pricingTier != PricingTier.PAID_REQUIRED
                hasKey && onlineOk && freeOk
            }

        if (candidates.isEmpty()) {
            return ProviderCatalog.findById(fallbackId) ?: ProviderCatalog.byRole(role).first()
        }

        return candidates.maxByOrNull { p ->
            var score = 0
            score += if (networkRttMs > 600L) (p.latencyScore * 1.4).toInt() else p.latencyScore
            score += p.accuracyScore
            if (p.supportsStreaming) score += 18
            if (needsDialect && p.supportsArabicDialects) score += 35
            if (isLowEndDevice && p.lowEndDeviceFriendly) score += 15
            when (p.pricingTier) {
                PricingTier.FREE_LOCAL -> score += 20
                PricingTier.FREE_TIER_LIMITED -> score += 15
                PricingTier.FREE_CREDIT -> score += 10
                PricingTier.PAID_REQUIRED -> score -= 12
            }
            score
        } ?: candidates.first()
    }
}
