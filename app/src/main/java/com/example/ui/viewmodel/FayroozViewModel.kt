package com.example.ui.viewmodel

import android.app.Application
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.model.ApiKeyEntry
import com.example.core.model.AudioDspSettings
import com.example.core.model.AvailableGeminiModel
import com.example.core.model.ChunkQueueSettings
import com.example.core.model.DialectCatalog
import com.example.core.model.DiagnosticLogItem
import com.example.core.model.DubbingSettings
import com.example.core.model.EngineComparisonResult
import com.example.core.model.EngineRole
import com.example.core.model.EngineSelectionSettings
import com.example.core.model.GlossaryTermItem
import com.example.core.model.HistoryItem
import com.example.core.model.LanguageSettings
import com.example.core.model.OperatingPreset
import com.example.core.model.OverlaySettings
import com.example.core.model.PrivacySettings
import com.example.core.model.ProviderCatalog
import com.example.core.model.TranscriptSegment
import com.example.core.pipeline.EngineDecision
import com.example.core.pipeline.EngineManager
import com.example.core.pipeline.GeminiAiEngine
import com.example.core.pipeline.GeminiDubbingEngine
import com.example.core.pipeline.KeyTestResult
import com.example.core.pipeline.PerformanceTracker
import com.example.core.pipeline.SubtitleFormatter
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
    private val previewDubbing by lazy {
        GeminiDubbingEngine(geminiEngine) { repository.getDecryptedGeminiKey() }
    }
    private val localSeq = AtomicLong(1000L)

    val preferences: StateFlow<AppPreferencesState> = repository.settingsStore.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppPreferencesState())

    val history: StateFlow<List<HistoryItem>> = repository.history
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val glossary: StateFlow<List<GlossaryTermItem>> = repository.glossary
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val geminiKeyEntry: StateFlow<ApiKeyEntry?> = repository.geminiKeyEntry
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val cacheCount: StateFlow<Int> = repository.cacheCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val logs: StateFlow<List<DiagnosticLogItem>> = repository.logs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val sessionStatus = SessionRuntimeBus.status
    val sessionMessage = SessionRuntimeBus.statusMessage
    val twoLineDisplay = SessionRuntimeBus.twoLineDisplay
    val telemetry = SessionRuntimeBus.telemetry
    val overlayVisible = SessionRuntimeBus.overlayVisible

    val ttsStatusText: StateFlow<String> = previewDubbing.statusText

    private val _sandboxState = MutableStateFlow<SandboxTranslationState>(SandboxTranslationState.Idle)
    val sandboxState: StateFlow<SandboxTranslationState> = _sandboxState.asStateFlow()

    private val _comparisonResults = MutableStateFlow<List<EngineComparisonResult>>(emptyList())
    val comparisonResults: StateFlow<List<EngineComparisonResult>> = _comparisonResults.asStateFlow()

    private val _comparing = MutableStateFlow(false)
    val comparing: StateFlow<Boolean> = _comparing.asStateFlow()

    private val _keyTesting = MutableStateFlow(false)
    val keyTesting: StateFlow<Boolean> = _keyTesting.asStateFlow()

    private val _keyTestMessage = MutableStateFlow<String?>(null)
    val keyTestMessage: StateFlow<String?> = _keyTestMessage.asStateFlow()

    private val _keyTestOk = MutableStateFlow<Boolean?>(null)
    val keyTestOk: StateFlow<Boolean?> = _keyTestOk.asStateFlow()

    private val _availableModels = MutableStateFlow<List<AvailableGeminiModel>>(emptyList())
    val availableModels: StateFlow<List<AvailableGeminiModel>> = _availableModels.asStateFlow()

    private val _fetchingModels = MutableStateFlow(false)
    val fetchingModels: StateFlow<Boolean> = _fetchingModels.asStateFlow()

    private val _modelsFetchMessage = MutableStateFlow<String?>(null)
    val modelsFetchMessage: StateFlow<String?> = _modelsFetchMessage.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    init {
        viewModelScope.launch {
            preferences.collect { p ->
                previewDubbing.updateSettings(p.dubbing, p.engines.fallbackDubbingId)
            }
        }
        viewModelScope.launch {
            SessionRuntimeBus.updateTelemetry(performanceTracker.snapshot(getApplication()))
        }
    }

    fun currentEngineDecision(): EngineDecision {
        val p = preferences.value
        val keyed = if (geminiKeyEntry.value != null) setOf(ProviderCatalog.GEMINI_KEY_ID) else emptySet()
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
        previewDubbing.updateSettings(dubbing, preferences.value.engines.fallbackDubbingId)
    }

    fun toggleMuteDubbing() = viewModelScope.launch {
        val current = preferences.value.dubbing
        val next = current.copy(muted = !current.muted)
        repository.settingsStore.updateDubbing(next)
        previewDubbing.updateSettings(next, preferences.value.engines.fallbackDubbingId)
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

    fun applyCustomModel(role: EngineRole, rawModelId: String, asPrimary: Boolean) = viewModelScope.launch {
        val cleanId = rawModelId.trim().removePrefix("models/")
        if (cleanId.isEmpty()) {
            _statusBanner.value = "أدخل اسم الموديل أولاً"
            return@launch
        }
        val e = preferences.value.engines
        val updated = when (role) {
            EngineRole.ASR -> if (asPrimary) {
                e.copy(primaryAsrId = cleanId, smartAutoSelect = false)
            } else {
                e.copy(fallbackAsrId = cleanId)
            }
            EngineRole.TRANSLATION -> if (asPrimary) {
                e.copy(primaryTranslationId = cleanId, smartAutoSelect = false)
            } else {
                e.copy(fallbackTranslationId = cleanId)
            }
            EngineRole.DUBBING -> if (asPrimary) {
                e.copy(primaryDubbingId = cleanId, smartAutoSelect = false)
            } else {
                e.copy(fallbackDubbingId = cleanId)
            }
            else -> e
        }
        repository.settingsStore.updateEngines(updated)
        if (role == EngineRole.DUBBING && asPrimary) {
            val nextDub = preferences.value.dubbing.copy(ttsProviderId = cleanId)
            repository.settingsStore.updateDubbing(nextDub)
            previewDubbing.updateSettings(nextDub, updated.fallbackDubbingId)
        }
        val slot = if (asPrimary) "كأساسي" else "كاحتياطي"
        _statusBanner.value = "تم تعيين $cleanId $slot لقسم ${role.labelAr.substringBefore(" ")}"
    }

    fun fetchAvailableModels() = viewModelScope.launch {
        val apiKey = repository.getDecryptedGeminiKey()
        if (apiKey.isBlank()) {
            _modelsFetchMessage.value = "أضف مفتاح Gemini API أولاً لجلب قائمة الموديلات من حسابك."
            return@launch
        }
        _fetchingModels.value = true
        _modelsFetchMessage.value = "جارٍ جلب الموديلات المتاحة من حسابك..."
        try {
            val models = geminiEngine.listAvailableModels(apiKey)
            _availableModels.value = models
            _modelsFetchMessage.value = if (models.isNotEmpty()) {
                "تم جلب ${models.size} موديل متاح على مفتاحك. اضغط على أي موديل لتعيينه فوراً."
            } else {
                "لم يتم العثور على موديلات متوافقة على هذا المفتاح."
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _modelsFetchMessage.value = "تعذر جلب الموديلات: ${e.localizedMessage ?: "تحقق من الاتصال والمفتاح"}"
        } finally {
            _fetchingModels.value = false
        }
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

    // --- Encrypted Single Gemini API Key (BYOK) ---
    fun saveAndTestGeminiKey(plainKey: String) = viewModelScope.launch {
        _keyTesting.value = true
        _keyTestOk.value = null
        _keyTestMessage.value = "جارٍ تشفير المفتاح واختبار الاتصال المباشر بـ Gemini API..."
        val result: KeyTestResult = repository.saveAndTestGeminiKey(plainKey, geminiEngine)
        _keyTesting.value = false
        _keyTestOk.value = result.ok
        _keyTestMessage.value = "${result.statusLabelAr} (${result.latencyMs}ms): ${result.detailAr}"
        _statusBanner.value = if (result.ok) {
            "تم حفظ مفتاح Gemini API واختباره بنجاح ✓"
        } else {
            result.statusLabelAr
        }
        if (result.ok) {
            fetchAvailableModels()
        }
    }

    fun retestSavedGeminiKey() = viewModelScope.launch {
        _keyTesting.value = true
        _keyTestOk.value = null
        _keyTestMessage.value = "جارٍ إعادة اختبار الاتصال بـ Gemini API..."
        val result: KeyTestResult = repository.testSavedGeminiKey(geminiEngine)
        _keyTesting.value = false
        _keyTestOk.value = result.ok
        _keyTestMessage.value = "${result.statusLabelAr} (${result.latencyMs}ms): ${result.detailAr}"
        if (result.ok) {
            fetchAvailableModels()
        }
    }

    fun deleteGeminiKey() = viewModelScope.launch {
        repository.deleteGeminiKey()
        _availableModels.value = emptyList()
        _modelsFetchMessage.value = null
        _keyTestOk.value = null
        _keyTestMessage.value = "تم حذف مفتاح Gemini API من الجهاز."
        _statusBanner.value = "تم حذف المفتاح المشفر"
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
        _availableModels.value = emptyList()
        _modelsFetchMessage.value = null
        _keyTestOk.value = null
        _keyTestMessage.value = null
        _statusBanner.value = "تم مسح جميع البيانات والمفتاح والإعدادات بنجاح"
    }

    fun buildExportText(): String {
        return history.value.joinToString("\n\n") { item ->
            val dialectName = DialectCatalog.findById(item.dialectId).nameAr
            "[${item.detectedLanguage} -> $dialectName | ${item.latencyMs}ms]\nالأصل: ${item.sourceText}\nالترجمة: ${item.translatedText}"
        }
    }

    // --- Gemini TTS Preview ---
    fun testDubbingVoice() {
        val sample = twoLineDisplay.value.let { (l1, l2) ->
            val t = "$l1 $l2".trim()
            t.ifBlank { "مرحباً، هذا اختبار مباشر لصوت الدبلجة العربية عبر محرك Gemini في تطبيق فيروز." }
        }
        previewDubbing.speakTestSample(sample)
    }

    // --- Real Direct Gemini Streaming Translation Test ---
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

                val apiKey = repository.getDecryptedGeminiKey()
                if (apiKey.isBlank()) {
                    _sandboxState.value = SandboxTranslationState.Error("أضف مفتاح Gemini API أولاً من أعلى الشاشة الرئيسية أو شاشة المحركات.")
                    return@launch
                }

                val decision = currentEngineDecision()
                val primaryModel = decision.translationProvider.id
                val fallbackModel = prefs.engines.fallbackTranslationId
                var finalArabic = ""
                geminiEngine.streamTranslateText(
                    apiKey = apiKey,
                    sourceText = clean,
                    languageSettings = prefs.language,
                    glossary = glossary.value,
                    recentContext = SessionRuntimeBus.segments.value.takeLast(4).map { it.translatedText },
                    primaryModelId = primaryModel,
                    fallbackModelId = fallbackModel
                ).collect { partial ->
                    finalArabic = partial
                    _sandboxState.value = SandboxTranslationState.Streaming(partial)
                    val maxChars = SubtitleFormatter.estimateMaxCharsPerLine(prefs.overlay.widthDp, prefs.overlay.fontSizeSp)
                    val lines = SubtitleFormatter.formatTwoLines(partial, maxChars)
                    SessionRuntimeBus.setTwoLines(lines)
                }

                val elapsed = (System.currentTimeMillis() - start).coerceAtLeast(1L)
                if (finalArabic.isBlank()) {
                    _sandboxState.value = SandboxTranslationState.Error("أعاد محرك Gemini استجابة فارغة.")
                    performanceTracker.recordTranslation(elapsed, 0, 0L, false)
                    return@launch
                }

                pushResultToOverlayAndDubbing(clean, finalArabic.trim(), elapsed, primaryModel)
                _sandboxState.value = SandboxTranslationState.Success(finalArabic.trim(), elapsed, fromCache = false)

                if (prefs.privacy.enableTranslationCache) {
                    repository.storeCachedTranslation(clean, dialectId, finalArabic.trim())
                }
                if (prefs.privacy.saveHistory) {
                    repository.saveHistory(clean, finalArabic.trim(), dialectId, "تلقائي", primaryModel, elapsed)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Sandbox translation failed", e)
                val msg = e.localizedMessage ?: "فشلت الترجمة. تحقق من صحة مفتاح Gemini API والاتصال بالإنترنت."
                _sandboxState.value = SandboxTranslationState.Error(msg)
                repository.logEvent("ERROR", "GeminiTranslation", msg)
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

    // --- Real Side-by-Side Gemini Model Comparison ---
    fun runEngineComparison(sampleText: String) {
        val clean = sampleText.trim().ifBlank { "I didn't mean to freak you out, let's grab coffee and talk it over." }
        viewModelScope.launch {
            val apiKey = repository.getDecryptedGeminiKey()
            if (apiKey.isBlank()) {
                _comparisonResults.value = listOf(
                    EngineComparisonResult(
                        providerId = ProviderCatalog.GEMINI_KEY_ID,
                        providerName = "Gemini API",
                        translatedOutput = "",
                        latencyMs = 0L,
                        error = "أضف مفتاح Gemini API أولاً لتشغيل المقارنة."
                    )
                )
                return@launch
            }

            _comparing.value = true
            _comparisonResults.value = emptyList()
            val prefs = preferences.value
            val results = mutableListOf<EngineComparisonResult>()
            val targets = linkedMapOf(
                "gemini-4-hydrogen" to "Gemini 4 Hydrogen",
                "gemini-helium" to "Gemini Helium",
                "gemini-3.8-flash" to "Gemini 3.8 Flash",
                "gemini-3.5-flash-lite" to "Gemini 3.5 Flash-Lite"
            )
            val activeCustom = prefs.engines.primaryTranslationId.trim()
            if (activeCustom.isNotBlank() && activeCustom !in targets) {
                targets[activeCustom] = "$activeCustom (مخصّص)"
            }

            for ((id, label) in targets) {
                try {
                    val (out, ms) = geminiEngine.translateWithSpecificModel(
                        apiKey = apiKey,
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
