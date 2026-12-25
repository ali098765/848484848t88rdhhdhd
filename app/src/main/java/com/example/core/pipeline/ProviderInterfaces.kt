package com.example.core.pipeline

import com.example.core.model.GlossaryTermItem
import com.example.core.model.LanguageSettings
import com.example.core.model.ProviderDescriptor
import kotlinx.coroutines.flow.Flow

/**
 * Unified plug-in contracts allowing future ASR, Translation, and Dubbing providers
 * to be added without refactoring the core app architecture.
 */
interface SpeechRecognitionProvider {
    val descriptor: ProviderDescriptor
    suspend fun transcribeChunk(pcm16: ShortArray, sampleRateHz: Int, languageHint: String?): AsrResult
}

data class AsrResult(
    val text: String,
    val isPartial: Boolean,
    val detectedLanguage: String,
    val speakerLabel: String? = null,
    val latencyMs: Long = 0L
)

interface TranslationProvider {
    val descriptor: ProviderDescriptor
    fun streamTranslate(
        sourceText: String,
        languageSettings: LanguageSettings,
        glossary: List<GlossaryTermItem>,
        recentContext: List<String>
    ): Flow<String>
}

interface DubbingTtsProvider {
    val descriptor: ProviderDescriptor
    suspend fun speak(arabicText: String, speakerLabel: String?)
    fun stop()
}
