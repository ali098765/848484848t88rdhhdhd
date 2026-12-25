package com.example.ui.viewmodel

import android.app.Application
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.model.ApiKeyEntry
import com.example.core.model.AudioDspSettings
import com.example.core.model.ChunkQueueSettings
import com.example.core.model.DialectCatalog
import com.example.core.model.DiagnosticLogItem
import com.example.core.model.DubbingSettings
import com.example.core.model.EngineComparisonResult
import com.example.core.model.EngineSelectionSettings
import com.example.core.model.GlossaryTermItem
import com.example.core.model.HistoryItem
import com.example.core.model.LanguageSettings
import com.example.core.model.OperatingPreset
import com.example.core.model.OverlaySettings
import com.example.core.model.PrivacySettings
import com.example.core.model.TranscriptSegment
import com.example.core.pipeline.AndroidDubbingEngine
import com.example.core.pipeline.EngineDecision
import com.example.core.pipeline.EngineManager
import com.example.core.pipeline.GeminiAiEngine
import com.example.core.pipeline.KeyTestResult
import com.example.core.pipeline.PerformanceTracker
import com.example.core.pipeline.SubtitleFormatter
import com.example.core.pipeline.TtsVoiceInfo
import com.example.data.local.AppPreferencesState
import com.example.data.repository.FayroozRepository
import com.example.service.FayroozCaptureService
import com.example.service.SessionRuntimeBus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong

private const val TAG = "FayroozViewModel"

sealed interface SandboxTranslationState {
    data object Idle : SandboxTranslationState
    data object Loading : SandboxTranslationState
    data class Streaming(val partialArabic: String) : SandboxTranslationState
    data class Success(val arabicText: String, val latencyMs: Long, val fromCache: Boolean) : SandboxTranslationState
    data class Error(val message: String) : SandboxTranslationState
}

class FayroozViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = FayroozRepository(application.applicationContext)
    private val geminiEngine by lazy { GeminiAiEngine() }
    private val engineManager = EngineManager()
    private val performanceTracker = PerformanceTracker()
    private val previewDubbing = AndroidDubbingEngine(application.applicationContext)
    private val localSeq = AtomicLong(1000L)

    val preferences: StateFlow<AppPreferencesState> = repository.settingsStore.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppPreferencesState())

    val history: StateFlow<List<HistoryItem>> = repository.history
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val glossary: StateFlow<List<GlossaryTermItem>> = repository.glossary
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val apiKeys: StateFlow<List<ApiKeyEntry>> = repository.apiKeys
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val cacheCount: StateFlow<Int> = repository.cacheCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val logs: StateFlow<List<DiagnosticLogItem>> = repository.logs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val sessionStatus = SessionRuntimeBus.status
    val sessionMessage = SessionRuntimeBus.statusMessage
    val twoLineDisplay = SessionRuntimeBus.twoLineDisplay
    val telemetry = SessionRuntimeBus.telemetry
    val overlayVisible = SessionRuntimeBus.overlayVisible

    val availableVoices: StateFlow<List<TtsVoiceInfo>> = previewDubbing.availableVoices
    val installedTtsEngines: StateFlow<List<Pair<String, String>>> = previewDubbing.installedEngines
    val ttsStatusText: StateFlow<String> = previewDubbing.statusText

    private val _sandboxState = MutableStateFlow<SandboxTranslationState>(SandboxTranslationState.Idle)
    val sandboxState: StateFlow<SandboxTranslationState> = _sandboxState.asStateFlow()

    private val _comparisonResults = MutableStateFlow<List<EngineComparisonResult>>(emptyList())
    val comparisonResults: StateFlow<List<EngineComparisonResult>> = _comparisonResults.asStateFlow()

    private val _comparing = MutableStateFlow(false)
    val comparing: StateFlow<Boolean> = _comparing.asStateFlow()

    private val _keyTestMessage = MutableStateFlow<String?>(null)
    val keyTestMessage: StateFlow<String?> = _keyTestMessage.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    init {
        viewModelScope.launch {
            preferences.collect { p ->
                previewDubbing.updateSettings(p.dubbing)
            }
        }
        viewModelScope.launch {
            // Update initial telemetry snapshot with real RAM/battery metrics
            SessionRuntimeBus.updateTelemetry(performanceTracker.snapshot(getApplication()))
        }
    }

    fun currentEngineDecision(): EngineDecision {
        val p = preferences.value
        val keyed = apiKeys.value.filter { it.isValid != false }.map { it.providerId }.toSet()
        return engineManager.selectEngines(
            settings = p.engines,
            dialectId = p.language.selectedDialectId,
            networkRttMs = 150L,
            isOnline = true,
            isLowEndDevice = false,
            preferFreeOnly = false,
            availableApiKeyProviders = keyed
        )
    }

    fun clearBanner() {
        _statusBanner.value = null
        _keyTestMessage.value = null
    }

    // --- Preferences Updates ---
    fun applyPreset(preset: OperatingPreset) = viewModelScope.launch {
        repository.settingsStore.applyPreset(preset)
        repository.logEvent("INFO", "Preset", "تطبيق وضع التشغيل: ${preset.titleAr}")
        _statusBanner.value = "تم تفعيل وضع «${preset.titleAr}»"
    }

    fun updateDsp(dsp: AudioDspSettings) = viewModelScope.launch {
        repository.settingsStore.updateDsp(dsp)
    }

    fun updateChunkQueue(cq: ChunkQueueSettings) = viewModelScope.launch {
        repository.settingsStore.updateChunkQueue(cq)
    }

    fun updateDubbing(dubbing: DubbingSettings) = viewModelScope.launch {
        repository.settingsStore.updateDubbing(dubbing)
        previewDubbing.updateSettings(dubbing)
    }

    fun toggleMuteDubbing() = viewModelScope.launch {
        val current = preferences.value.dubbing
        val next = current.copy(muted = !current.muted)
        repository.settingsStore.updateDubbing(next)
        previewDubbing.updateSettings(next)
        _statusBanner.value = if (next.muted) "تم كتم الدبلجة (الترجمة مستمرة)" else "تم تشغيل صوت الدبلجة"
    }

    fun updateOverlay(overlay: OverlaySettings) = viewModelScope.launch {
        repository.settingsStore.updateOverlay(overlay)
        SessionRuntimeBus.emitOverlaySettingsChanged(overlay)
    }

    fun resetOverlayBounds() = viewModelScope.launch {
        val reset = preferences.value.overlay.copy(xPx = 40, yPx = 180, widthDp = 320, heightDp = 86)
        repository.settingsStore.updateOverlay(reset)
        _statusBanner.value = "تمت استعادة الموقع والحجم الافتراضي للنافذة العائمة"
    }

    fun updateLanguage(lang: LanguageSettings) = viewModelScope.launch {
        repository.settingsStore.updateLanguage(lang)
    }

    fun updateEngines(eng: EngineSelectionSettings) = viewModelScope.launch {
        repository.settingsStore.updateEngines(eng)
    }

    fun updatePrivacy(priv: PrivacySettings) = viewModelScope.launch {
        repository.settingsStore.updatePrivacy(priv)
        repository.purgeExpiredHistory(priv.retentionDays)
    }

    // --- Glossary ---
    fun addGlossaryTerm(source: String, target: String, dialectId: String, category: String) {
        if (source.isBlank() || target.isBlank()) return
        viewModelScope.launch {
            repository.addGlossaryTerm(source, target, dialectId, category)
            _statusBanner.value = "تم حفظ المصطلح في القاموس"
        }
    }

    fun deleteGlossaryTerm(id: Long) = viewModelScope.launch {
        repository.deleteGlossaryTerm(id)
    }

    // --- Encrypted BYOK API Keys ---
    fun saveApiKey(providerId: String, plainKey: String, customEndpoint: String) = viewModelScope.launch {
        repository.saveApiKey(providerId, plainKey, customEndpoint)
        _keyTestMessage.value = "تم تشفير وحفظ المفتاح محلياً باستخدام Android Keystore."
    }

    fun deleteApiKey(providerId: String) = viewModelScope.launch {
        repository.deleteApiKey(providerId)
        _keyTestMessage.value = "تم حذف المفتاح من الجهاز."
    }

    fun testApiKey(providerId: String) = viewModelScope.launch {
        _keyTestMessage.value = "جارٍ اختبار الاتصال الفعلي بالخادم..."
        val result: KeyTestResult = repository.testStoredApiKey(providerId)
        _keyTestMessage.value = "${result.statusLabelAr}: ${result.detailAr}"
    }

    // --- History / Cache / Privacy ---
    fun clearHistory() = viewModelScope.launch {
        repository.clearAllHistory()
        _statusBanner.value = "تم حذف سجل الترجمة"
    }

    fun clearCache() = viewModelScope.launch {
        repository.clearCache()
        _statusBanner.value = "تم تنظيف كاش الترجمات"
    }

    fun clearLogs() = viewModelScope.launch {
        repository.clearLogs()
    }

    fun wipeAllData() = viewModelScope.launch {
        repository.wipeAllUserData()
        SessionRuntimeBus.clearSegments()
        _statusBanner.value = "تم مسح جميع البيانات والمفاتيح والإعدادات بنجاح"
    }

    fun buildExportText(): String {
        return history.value.joinToString("\n\n") { item ->
            val dialectName = DialectCatalog.findById(item.dialectId).nameAr
            "[${item.detectedLanguage} -> $dialectName | ${item.latencyMs}ms]\nالأصل: ${item.sourceText}\nالترجمة: ${item.translatedText}"
        }
    }

    // --- TTS Preview / Engine Switch ---
    fun switchLocalTtsEngine(packageName: String) {
        previewDubbing.initialize(packageName)
    }

    fun testDubbingVoice() {
        val sample = twoLineDisplay.value.let { (l1, l2) ->
            val t = "$l1 $l2".trim()
            t.ifBlank { "مرحباً، هذا اختبار مباشر لصوت الدبلجة العربية في تطبيق فيروز." }
        }
        previewDubbing.speakTestSample(sample)
    }

    // --- Real Gemini Streaming Translation Test (Works inside Emulator & Device!) ---
    fun runLiveTranslationTest(inputText: String) {
        val clean = inputText.trim()
        if (clean.isEmpty()) return
        val prefs = preferences.value
        val dialectId = prefs.language.selectedDialectId
        val start = System.currentTimeMillis()

        viewModelScope.launch {
            _sandboxState.value = SandboxTranslationState.Loading
            try {
                if (prefs.privacy.enableTranslationCache) {
                    val cached = repository.lookupCachedTranslation(clean, dialectId)
                    if (cached != null) {
                        val ms = (System.currentTimeMillis() - start).coerceAtLeast(1L)
                        pushResultToOverlayAndDubbing(clean, cached, ms, "Cache")
                        _sandboxState.value = SandboxTranslationState.Success(cached, ms, fromCache = true)
                        return@launch
                    }
                }

                val preferFast = prefs.engines.primaryTranslationId == "gemini_flash_lite"
                var finalArabic = ""
                geminiEngine.streamTranslateText(
                    sourceText = clean,
                    languageSettings = prefs.language,
                    glossary = glossary.value,
                    recentContext = SessionRuntimeBus.segments.value.takeLast(4).map { it.translatedText },
                    preferFastModel = preferFast
                ).collect { partial ->
                    finalArabic = partial
                    _sandboxState.value = SandboxTranslationState.Streaming(partial)
                    val maxChars = SubtitleFormatter.estimateMaxCharsPerLine(prefs.overlay.widthDp, prefs.overlay.fontSizeSp)
                    val lines = SubtitleFormatter.formatTwoLines(partial, maxChars)
                    SessionRuntimeBus.setTwoLines(lines)
                }

                val elapsed = (System.currentTimeMillis() - start).coerceAtLeast(1L)
                if (finalArabic.isBlank()) {
                    _sandboxState.value = SandboxTranslationState.Error("أعاد المحرك استجابة فارغة.")
                    performanceTracker.recordTranslation(elapsed, 0, 0L, false)
                    return@launch
                }

                val modelLabel = if (preferFast) "gemini-3.5-flash-lite" else "gemini-4-hydrogen"
                pushResultToOverlayAndDubbing(clean, finalArabic.trim(), elapsed, modelLabel)
                _sandboxState.value = SandboxTranslationState.Success(finalArabic.trim(), elapsed, fromCache = false)

                if (prefs.privacy.enableTranslationCache) {
                    repository.storeCachedTranslation(clean, dialectId, finalArabic.trim())
                }
                if (prefs.privacy.saveHistory) {
                    repository.saveHistory(clean, finalArabic.trim(), dialectId, "تلقائي", modelLabel, elapsed)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Sandbox translation failed", e)
                val msg = e.localizedMessage ?: "فشلت الترجمة. تحقق من الاتصال وإعداد Firebase AI Logic."
                _sandboxState.value = SandboxTranslationState.Error(msg)
                repository.logEvent("ERROR", "Translation", msg)
                performanceTracker.recordTranslation(0L, 0, 0L, false)
            } finally {
                SessionRuntimeBus.updateTelemetry(performanceTracker.snapshot(getApplication()))
            }
        }
    }

    private fun pushResultToOverlayAndDubbing(source: String, arabic: String, ms: Long, engineLabel: String) {
        val prefs = preferences.value
        val seg = TranscriptSegment(
            id = UUID.randomUUID().toString(),
            sequenceId = localSeq.incrementAndGet(),
            sourceText = source,
            translatedText = arabic,
            detectedLanguage = "تلقائي",
            latencyMs = ms
        )
        val maxChars = SubtitleFormatter.estimateMaxCharsPerLine(prefs.overlay.widthDp, prefs.overlay.fontSizeSp)
        val lines = SubtitleFormatter.formatFromSegments(
            segments = SessionRuntimeBus.segments.value + seg,
            maxCharsPerLine = maxChars,
            includeEventTags = prefs.language.showNonSpeechTagsInSubtitle
        )
        SessionRuntimeBus.pushSegment(seg, lines)
        performanceTracker.setActiveEngineLabel(engineLabel)
        performanceTracker.recordTranslation(ms, arabic.split(" ").size, arabic.toByteArray().size.toLong(), true)
        previewDubbing.enqueueTranslated(
            segmentId = seg.id,
            sequenceId = seg.sequenceId,
            translatedArabicText = arabic,
            isPartial = false
        )
    }

    // --- Real Side-by-Side Engine Comparison (Hydrogen vs Flash-Lite) ---
    fun runEngineComparison(sampleText: String) {
        val clean = sampleText.trim().ifBlank { "I didn't mean to freak you out, let's grab coffee and talk it over." }
        viewModelScope.launch {
            _comparing.value = true
            _comparisonResults.value = emptyList()
            val prefs = preferences.value
            val results = mutableListOf<EngineComparisonResult>()
            val targets = listOf(
                "gemini_hydrogen" to "Gemini Hydrogen (LOW)",
                "gemini_flash_lite" to "Gemini Flash-Lite (MINIMAL)"
            )
            for ((id, label) in targets) {
                try {
                    val (out, ms) = geminiEngine.translateWithSpecificModel(
                        modelId = id,
                        sourceText = clean,
                        languageSettings = prefs.language,
                        glossary = glossary.value,
                        recentContext = emptyList()
                    )
                    results += EngineComparisonResult(id, label, out, ms)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    results += EngineComparisonResult(id, label, "", 0L, e.localizedMessage ?: "خطأ في الاتصال")
                }
                _comparisonResults.value = results.toList()
            }
            _comparing.value = false
        }
    }

    // --- Capture Service Controls ---
    fun startCaptureService(resultCode: Int, resultData: Intent) {
        val ctx = getApplication<Application>()
        val intent = Intent(ctx, FayroozCaptureService::class.java).apply {
            action = FayroozCaptureService.ACTION_START
            putExtra(FayroozCaptureService.EXTRA_RESULT_CODE, resultCode)
            putExtra(FayroozCaptureService.EXTRA_RESULT_DATA, resultData)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            ctx.startForegroundService(intent)
        } else {
            ctx.startService(intent)
        }
    }

    fun showOverlayOnlyService() {
        val ctx = getApplication<Application>()
        val intent = Intent(ctx, FayroozCaptureService::class.java).apply {
            action = FayroozCaptureService.ACTION_SHOW_OVERLAY_ONLY
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            ctx.startForegroundService(intent)
        } else {
            ctx.startService(intent)
        }
    }

    fun stopCaptureService() {
        val ctx = getApplication<Application>()
        val intent = Intent(ctx, FayroozCaptureService::class.java).apply {
            action = FayroozCaptureService.ACTION_STOP
        }
        ctx.startService(intent)
    }

    override fun onCleared() {
        previewDubbing.shutdown()
        super.onCleared()
    }
}
