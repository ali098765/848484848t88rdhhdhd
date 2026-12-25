package com.example.core.pipeline

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.example.core.model.DubbingMode
import com.example.core.model.DubbingSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.ArrayDeque
import java.util.Locale

data class DubbingQueueItem(
    val segmentId: String,
    val sequenceId: Long,
    val translatedArabicText: String,
    val speakerLabel: String?,
    val createdAtMs: Long,
    val expiresAtMs: Long
)

data class TtsVoiceInfo(
    val name: String,
    val localeTag: String,
    val labelAr: String,
    val isOffline: Boolean
)

/**
 * Pure testable dubbing queue enforcing:
 * - Reads ONLY translated Arabic text (never raw/source/untranslated text).
 * - Preserves dialogue order and drops expired stale lines.
 * - Cancels superseded older text for the same segmentId.
 * - Prevents duplicate speech and instant Mute keeps translation running uninterrupted.
 */
class DubbingQueueController(
    private val duplicateDetector: DuplicateDetector = DuplicateDetector(windowMs = 4500L)
) {
    private val queue = ArrayDeque<DubbingQueueItem>()
    private val lock = Any()

    @Volatile
    var cancelledStaleCount: Int = 0
        private set

    fun enqueueTranslatedOnly(
        segmentId: String,
        sequenceId: Long,
        translatedArabicText: String,
        isPartial: Boolean,
        speakerLabel: String?,
        settings: DubbingSettings,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        if (settings.mode != DubbingMode.SUBTITLE_AND_DUBBING || settings.muted) return false
        if (isPartial) return false // Speak only stabilized translated text!
        val clean = translatedArabicText.trim()
        if (clean.isEmpty()) return false
        if (duplicateDetector.isDuplicate(clean, nowMs)) return false

        synchronized(lock) {
            // Cancel older queued copy for the same segmentId if updated
            val removed = queue.removeAll { it.segmentId == segmentId }
            if (removed) cancelledStaleCount++

            // Purge expired stale entries
            val before = queue.size
            queue.removeAll { nowMs > it.expiresAtMs }
            cancelledStaleCount += (before - queue.size).coerceAtLeast(0)

            queue.addLast(
                DubbingQueueItem(
                    segmentId = segmentId,
                    sequenceId = sequenceId,
                    translatedArabicText = clean,
                    speakerLabel = speakerLabel,
                    createdAtMs = nowMs,
                    expiresAtMs = nowMs + settings.maxSegmentTtlMs.coerceAtLeast(1500L)
                )
            )
            // Keep maximum 3 pending lines so dubbing never lags minutes behind video
            while (queue.size > 3) {
                queue.removeFirst()
                cancelledStaleCount++
            }
        }
        return true
    }

    fun pollNextValid(nowMs: Long = System.currentTimeMillis()): DubbingQueueItem? {
        synchronized(lock) {
            while (queue.isNotEmpty()) {
                val item = queue.removeFirst()
                if (nowMs <= item.expiresAtMs) return item
                cancelledStaleCount++
            }
            return null
        }
    }

    fun clear() {
        synchronized(lock) {
            queue.clear()
        }
    }

    fun size(): Int = synchronized(lock) { queue.size }
}

/**
 * Real Android TextToSpeech dubbing engine reading strictly translated Arabic text.
 * Supports third-party installed Arabic engines (e.g., Google TTS, Faseeh/RHVoice, Natiq).
 */
class AndroidDubbingEngine(context: Context) {
    private val appContext = context.applicationContext
    private var tts: TextToSpeech? = null
    private val queueController = DubbingQueueController()

    @Volatile
    private var currentSettings: DubbingSettings = DubbingSettings()

    @Volatile
    private var isReady: Boolean = false

    @Volatile
    private var isSpeaking: Boolean = false

    private val _availableVoices = MutableStateFlow<List<TtsVoiceInfo>>(emptyList())
    val availableVoices: StateFlow<List<TtsVoiceInfo>> = _availableVoices.asStateFlow()

    private val _statusText = MutableStateFlow("جارٍ تهيئة محرك الدبلجة المحلي...")
    val statusText: StateFlow<String> = _statusText.asStateFlow()

    private val _installedEngines = MutableStateFlow<List<Pair<String, String>>>(emptyList())
    val installedEngines: StateFlow<List<Pair<String, String>>> = _installedEngines.asStateFlow()

    private var onLatencyCallback: ((Long) -> Unit)? = null

    init {
        initialize(null)
    }

    fun initialize(enginePackage: String?) {
        shutdown()
        tts = if (enginePackage.isNullOrBlank()) {
            TextToSpeech(appContext) { status -> onInit(status) }
        } else {
            TextToSpeech(appContext, { status -> onInit(status) }, enginePackage)
        }
    }

    private fun onInit(status: Int) {
        val engine = tts ?: return
        if (status != TextToSpeech.SUCCESS) {
            isReady = false
            _statusText.value = "تعذر تهيئة محرك TTS المحلي على هذا الجهاز."
            return
        }
        val arabicLocale = Locale.forLanguageTag("ar")
        val langResult = engine.setLanguage(arabicLocale)
        if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
            _statusText.value = "حزمة الصوت العربي غير مثبتة في محرك TTS الحالي."
        } else {
            _statusText.value = "محرك الدبلجة العربي جاهز"
        }

        _installedEngines.value = runCatching {
            engine.engines.map { it.name to it.label }
        }.getOrDefault(emptyList())

        _availableVoices.value = runCatching {
            engine.voices.orEmpty()
                .filter { it.locale.language == "ar" }
                .map { v ->
                    TtsVoiceInfo(
                        name = v.name,
                        localeTag = v.locale.toLanguageTag(),
                        labelAr = "${v.locale.displayCountry.ifBlank { "عربي" }} • ${v.name.takeLast(12)}",
                        isOffline = !v.isNetworkConnectionRequired
                    )
                }
        }.getOrDefault(emptyList())

        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                isSpeaking = true
            }

            override fun onDone(utteranceId: String?) {
                isSpeaking = false
                drainNext()
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                isSpeaking = false
                drainNext()
            }
        })
        isReady = true
    }

    fun setLatencyListener(cb: (Long) -> Unit) {
        onLatencyCallback = cb
    }

    fun updateSettings(settings: DubbingSettings) {
        val wasMuted = currentSettings.muted
        currentSettings = settings
        if (settings.muted && !wasMuted) {
            stopSpeakingNow()
        }
    }

    fun enqueueTranslated(
        segmentId: String,
        sequenceId: Long,
        translatedArabicText: String,
        isPartial: Boolean,
        speakerLabel: String? = null
    ) {
        val accepted = queueController.enqueueTranslatedOnly(
            segmentId = segmentId,
            sequenceId = sequenceId,
            translatedArabicText = translatedArabicText,
            isPartial = isPartial,
            speakerLabel = speakerLabel,
            settings = currentSettings
        )
        if (accepted && !isSpeaking) {
            drainNext()
        }
    }

    fun speakTestSample(sampleText: String = "مرحباً، هذا اختبار لصوت الدبلجة العربية في تطبيق فيروز للذكاء الاصطناعي.") {
        if (!isReady) {
            _statusText.value = "محرك الدبلجة غير جاهز بعد أو لا يحتوي على صوت عربي."
            return
        }
        speakInternal(sampleText, "test_sample_${System.currentTimeMillis()}", null)
    }

    fun stopSpeakingNow() {
        queueController.clear()
        isSpeaking = false
        runCatching { tts?.stop() }
    }

    fun shutdown() {
        stopSpeakingNow()
        runCatching { tts?.shutdown() }
        tts = null
        isReady = false
    }

    private fun drainNext() {
        if (!isReady || currentSettings.muted || currentSettings.mode != DubbingMode.SUBTITLE_AND_DUBBING) return
        val next = queueController.pollNextValid() ?: return
        val waitMs = (System.currentTimeMillis() - next.createdAtMs).coerceAtLeast(0L)
        onLatencyCallback?.invoke(waitMs)
        speakInternal(next.translatedArabicText, next.segmentId, next.speakerLabel)
    }

    private fun speakInternal(text: String, utteranceId: String, speakerLabel: String?) {
        val engine = tts ?: return
        engine.setSpeechRate(currentSettings.speechRate.coerceIn(0.6f, 1.8f))
        engine.setPitch(currentSettings.pitch.coerceIn(0.6f, 1.6f))

        val desiredVoiceName = if (!speakerLabel.isNullOrBlank()) {
            currentSettings.speakerVoices[speakerLabel] ?: currentSettings.selectedVoiceName
        } else {
            currentSettings.selectedVoiceName
        }
        if (desiredVoiceName.isNotBlank()) {
            val match: Voice? = runCatching {
                engine.voices?.firstOrNull { it.name == desiredVoiceName }
            }.getOrNull()
            if (match != null) {
                engine.voice = match
            }
        }

        val params = Bundle().apply {
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, currentSettings.volume.coerceIn(0f, 1f))
        }
        isSpeaking = true
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
    }
}
