package com.example.service

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.example.MainActivity
import com.example.R
import com.example.core.audio.AcousticEventDetector
import com.example.core.audio.AudioDspProcessor
import com.example.core.audio.LatencyQueue
import com.example.core.audio.SystemPlaybackCaptureSource
import com.example.core.model.AudioEventType
import com.example.core.model.SessionStatus
import com.example.core.model.TranscriptSegment
import com.example.core.pipeline.DuplicateDetector
import com.example.core.pipeline.EngineManager
import com.example.core.pipeline.GeminiAiEngine
import com.example.core.pipeline.GeminiDubbingEngine
import com.example.core.pipeline.PerformanceTracker
import com.example.core.pipeline.SubtitleFormatter
import com.example.data.local.AppPreferencesState
import com.example.data.repository.FayroozRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong

private const val TAG = "FayroozCaptureService"
private const val CHANNEL_ID = "fayrooz_capture_channel"
private const val NOTIF_ID = 7001

/**
 * Long-running ForegroundService strictly typed as `mediaProjection`.
 * Captures INTERNAL SYSTEM AUDIO ONLY via AudioPlaybackCapture (excluding own UID).
 * Uses direct Gemini REST API with the user's encrypted BYOK key for ASR, translation, and dubbing.
 */
class FayroozCaptureService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var repository: FayroozRepository
    private val geminiEngine = GeminiAiEngine()
    private val engineManager = EngineManager()
    private val dspProcessor = AudioDspProcessor()
    private val latencyQueue = LatencyQueue()
    private val eventDetector = AcousticEventDetector()
    private val duplicateDetector = DuplicateDetector()
    private val performanceTracker = PerformanceTracker()
    private var dubbingEngine: GeminiDubbingEngine? = null
    private var overlay: FloatingSubtitleOverlay? = null

    private var mediaProjection: MediaProjection? = null
    private var captureSource: SystemPlaybackCaptureSource? = null
    private var captureJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private val seqCounter = AtomicLong(0L)
    private val recentContext = ArrayDeque<String>()

    @Volatile
    private var currentPrefs = AppPreferencesState()

    override fun onCreate() {
        super.onCreate()
        repository = FayroozRepository(applicationContext)
        dubbingEngine = GeminiDubbingEngine(geminiEngine) {
            repository.getDecryptedGeminiKey()
        }.also {
            it.setLatencyListener { dubMs -> performanceTracker.recordDubbing(dubMs) }
        }
        createNotificationChannel()
        overlay = FloatingSubtitleOverlay(
            context = applicationContext,
            onBoundsChanged = { x, y, w, h ->
                scope.launch {
                    val latest = currentPrefs.overlay.copy(xPx = x, yPx = y, widthDp = w, heightDp = h)
                    repository.settingsStore.updateOverlay(latest)
                }
            },
            onCloseRequested = {
                overlay?.hide()
            }
        )

        scope.launch {
            repository.settingsStore.preferencesFlow.collect { prefs ->
                currentPrefs = prefs
                dspProcessor.updateSettings(prefs.dsp)
                latencyQueue.updateSettings(prefs.chunkQueue)
                dubbingEngine?.updateSettings(prefs.dubbing, prefs.engines.fallbackDubbingId)
                launch(Dispatchers.Main) {
                    if (overlay?.isShowing() == true) {
                        overlay?.applySettings(prefs.overlay)
                    }
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopCaptureSession("تم إيقاف الجلسة")
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_TOGGLE_MUTE -> {
                scope.launch {
                    val toggled = currentPrefs.dubbing.copy(muted = !currentPrefs.dubbing.muted)
                    repository.settingsStore.updateDubbing(toggled)
                    dubbingEngine?.updateSettings(toggled)
                    updateNotification("الدبلجة: ${if (toggled.muted) "مكتومة" else "نشطة"} • الترجمة مستمرة")
                }
                return START_STICKY
            }
            ACTION_SHOW_OVERLAY_ONLY -> {
                startForegroundCompat("عرض النافذة العائمة جاهز")
                launchOverlayIfAllowed()
                return START_STICKY
            }
            ACTION_START -> {
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                val resultData = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(EXTRA_RESULT_DATA)
                }

                // Android 14+ mandates startForeground(mediaProjection) BEFORE getMediaProjection()
                startForegroundCompat("جارٍ بدء التقاط صوت النظام...")
                if (resultCode != Activity.RESULT_OK || resultData == null) {
                    SessionRuntimeBus.updateStatus(SessionStatus.ERROR, "لم تُمنح صلاحية MediaProjection.")
                    stopSelf()
                    return START_NOT_STICKY
                }
                startProjectionAndCapture(resultCode, resultData)
            }
        }
        return START_STICKY
    }

    private fun startForegroundCompat(contentText: String) {
        val notification = buildNotification(contentText)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceCompat.startForeground(
                this,
                NOTIF_ID,
                notification,
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                } else {
                    0
                }
            )
        } else {
            startForeground(NOTIF_ID, notification)
        }
    }

    private fun launchOverlayIfAllowed() {
        if (currentPrefs.overlay.enabled) {
            scope.launch(Dispatchers.Main) {
                val shown = overlay?.show(currentPrefs.overlay) == true
                if (shown) {
                    val (l1, l2) = SessionRuntimeBus.twoLineDisplay.value
                    overlay?.updateTwoLines(l1.ifBlank { "Fayrooz AI جاهز" }, l2)
                }
            }
        }
    }

    private fun startProjectionAndCapture(resultCode: Int, data: Intent) {
        stopCaptureSession("إعادة تهيئة الجلسة")
        performanceTracker.resetSession()
        launchOverlayIfAllowed()

        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "FayroozAI:CaptureWake").apply {
            acquire(60 * 60 * 1000L) // 1 hour safe cap
        }

        val projManager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val projection = runCatching {
            projManager.getMediaProjection(resultCode, data)
        }.getOrNull()

        if (projection == null) {
            SessionRuntimeBus.updateStatus(SessionStatus.PROJECTION_LOST, "تعذر إنشاء جلسة MediaProjection.")
            stopSelf()
            return
        }

        projection.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() {
                super.onStop()
                scope.launch {
                    repository.logEvent("WARN", TAG, "MediaProjection revoked/stopped by system.")
                }
                SessionRuntimeBus.updateStatus(
                    SessionStatus.PROJECTION_LOST,
                    "توقفت صلاحية التقاط صوت النظام. أعد الموافقة للمتابعة (Android 14+)."
                )
                stopCaptureSession("توقف الالتقاط من النظام")
                stopSelf()
            }
        }, null)

        mediaProjection = projection
        captureSource = SystemPlaybackCaptureSource(projection)
        SessionRuntimeBus.updateStatus(SessionStatus.CAPTURING, "يلتقط صوت النظام فقط (الميكروفون معطل)")
        updateNotification("يلتقط صوت النظام • الترجمة الفورية نشطة")

        captureJob = scope.launch {
            val speechAccumulator = mutableListOf<Short>()
            var silentMs = 0
            var chunkMsAccum = 0

            try {
                val sampleRate = currentPrefs.dsp.sampleRateHz
                val chunkMs = latencyQueue.effectiveChunkSizeMs()
                captureSource?.captureFrames(sampleRate, chunkMs)?.collect { rawPcm ->
                    val frameStart = System.currentTimeMillis()
                    val processed = dspProcessor.process(rawPcm, frameStart)
                    val frameDurMs = ((rawPcm.size * 1000.0) / sampleRate).toInt().coerceAtLeast(1)
                    val event = eventDetector.classify(processed.pcm16, processed.rmsNormalized, processed.isSpeech)

                    latencyQueue.enqueue(processed.pcm16, frameDurMs, processed.isSpeech, frameStart)
                    performanceTracker.recordCapture(
                        ms = (System.currentTimeMillis() - frameStart).coerceAtLeast(1L),
                        rms = processed.rmsNormalized,
                        isSpeech = processed.isSpeech,
                        event = event,
                        dropped = latencyQueue.droppedFramesCount,
                        qDepth = latencyQueue.size()
                    )

                    if (processed.isSpeech) {
                        silentMs = 0
                        chunkMsAccum += frameDurMs
                        speechAccumulator.addAll(processed.pcm16.toList())
                        if (SessionRuntimeBus.status.value == SessionStatus.AUDIO_PAUSED) {
                            SessionRuntimeBus.updateStatus(SessionStatus.CAPTURING, "عاد مصدر الصوت للعمل")
                        }
                    } else {
                        silentMs += frameDurMs
                        if (silentMs >= 4500 && speechAccumulator.isEmpty()) {
                            SessionRuntimeBus.updateStatus(SessionStatus.AUDIO_PAUSED, "لا يوجد صوت حالياً من التطبيقات")
                        }
                    }

                    // Flush accumulated utterance (~1.8s max or 550ms silence boundary) to Gemini AI Logic
                    val shouldFlush = (speechAccumulator.isNotEmpty() && silentMs >= 550 && chunkMsAccum >= 350) ||
                        chunkMsAccum >= 1900

                    if (shouldFlush) {
                        val utterancePcm = speechAccumulator.toShortArray()
                        speechAccumulator.clear()
                        chunkMsAccum = 0
                        processUtteranceAsync(utterancePcm, sampleRate, event)
                    }

                    SessionRuntimeBus.updateTelemetry(performanceTracker.snapshot(applicationContext))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Capture loop failed", e)
                repository.logEvent("ERROR", TAG, e.localizedMessage ?: "Capture error")
                SessionRuntimeBus.updateStatus(
                    SessionStatus.ERROR,
                    e.localizedMessage ?: "حدث خطأ في التقاط صوت النظام."
                )
            }
        }
    }

    private fun processUtteranceAsync(pcm16: ShortArray, sampleRateHz: Int, acousticEvent: AudioEventType) {
        scope.launch {
            val prefs = currentPrefs
            val apiKey = repository.getDecryptedGeminiKey()
            if (apiKey.isBlank()) {
                SessionRuntimeBus.updateStatus(
                    SessionStatus.ERROR,
                    "أضف مفتاح Gemini API أولاً من أعلى الرئيسية أو شاشة المحركات."
                )
                return@launch
            }
            val glossary = runCatching { repository.glossary.first() }.getOrDefault(emptyList())
            val decision = engineManager.selectEngines(
                settings = prefs.engines,
                dialectId = prefs.language.selectedDialectId,
                networkRttMs = 180L,
                isOnline = true,
                isLowEndDevice = false,
                preferFreeOnly = false,
                availableApiKeyProviders = setOf(com.example.core.model.ProviderCatalog.GEMINI_KEY_ID)
            )
            performanceTracker.setActiveEngineLabel("${decision.asrProvider.name} / ${decision.translationProvider.name}")

            val sentBytes = (pcm16.size * 2).toLong()
            try {
                val res = geminiEngine.transcribeAndTranslatePcm(
                    apiKey = apiKey,
                    pcm16 = pcm16,
                    sampleRateHz = sampleRateHz,
                    languageSettings = prefs.language,
                    glossary = glossary,
                    recentContext = recentContext.toList(),
                    primaryModelId = decision.asrProvider.id,
                    fallbackModelId = prefs.engines.fallbackAsrId
                )
                performanceTracker.recordAsr(res.latencyMs / 2, sentBytes)
                if (res.translatedArabic.isBlank()) {
                    performanceTracker.recordTranslation(res.latencyMs / 2, 0, 0L, true)
                    return@launch
                }
                if (duplicateDetector.isDuplicate(res.translatedArabic)) {
                    performanceTracker.recordDuplicate()
                    return@launch
                }

                val uiStart = System.currentTimeMillis()
                val mappedEvent = when (res.nonSpeechEvent.lowercase()) {
                    "laughter" -> AudioEventType.LAUGHTER
                    "screaming" -> AudioEventType.SCREAMING
                    "crying" -> AudioEventType.CRYING
                    "music" -> AudioEventType.MUSIC
                    "sfx" -> AudioEventType.SFX
                    "ambient" -> AudioEventType.AMBIENT
                    "silence" -> AudioEventType.SILENCE
                    else -> acousticEvent
                }
                val seg = TranscriptSegment(
                    id = UUID.randomUUID().toString(),
                    sequenceId = seqCounter.incrementAndGet(),
                    sourceText = res.sourceText,
                    translatedText = res.translatedArabic,
                    detectedLanguage = res.detectedLanguage,
                    speakerLabel = if (prefs.language.speakerDiarizationEnabled) res.speakerLabel.ifBlank { null } else null,
                    eventTag = if (prefs.language.detectNonSpeechEvents) mappedEvent else null,
                    isPartial = false,
                    latencyMs = res.latencyMs
                )

                val maxChars = SubtitleFormatter.estimateMaxCharsPerLine(prefs.overlay.widthDp, prefs.overlay.fontSizeSp)
                val updatedList = SessionRuntimeBus.segments.value + seg
                val twoLines = SubtitleFormatter.formatFromSegments(
                    segments = updatedList,
                    maxCharsPerLine = maxChars,
                    includeEventTags = prefs.language.showNonSpeechTagsInSubtitle
                )
                SessionRuntimeBus.pushSegment(seg, twoLines)
                overlay?.updateTwoLines(twoLines.first, twoLines.second)
                performanceTracker.recordDisplay((System.currentTimeMillis() - uiStart).coerceAtLeast(1L))
                performanceTracker.recordTranslation(
                    ms = res.latencyMs / 2,
                    words = res.translatedArabic.split(" ").count { it.isNotBlank() },
                    receivedBytes = res.translatedArabic.toByteArray().size.toLong(),
                    success = true
                )

                // Independent dubbing strictly receives ONLY the translated Arabic text
                dubbingEngine?.enqueueTranslated(
                    segmentId = seg.id,
                    sequenceId = seg.sequenceId,
                    translatedArabicText = seg.translatedText,
                    isPartial = false,
                    speakerLabel = seg.speakerLabel
                )

                // Short context memory
                recentContext.addLast(res.translatedArabic)
                while (recentContext.size > 5) recentContext.removeFirst()

                if (prefs.privacy.saveHistory) {
                    repository.saveHistory(
                        source = res.sourceText,
                        translated = res.translatedArabic,
                        dialectId = prefs.language.selectedDialectId,
                        detectedLanguage = res.detectedLanguage,
                        engineName = res.modelUsed,
                        latencyMs = res.latencyMs
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Gemini audio translation failed", e)
                performanceTracker.recordTranslation(0L, 0, 0L, false)
                repository.logEvent("ERROR", "GeminiAudio", e.localizedMessage ?: "Audio AI error")
                SessionRuntimeBus.updateStatus(SessionStatus.RECONNECTING, "خطأ مؤقت: ${e.localizedMessage ?: "فشل التحليل"}")
            } finally {
                SessionRuntimeBus.updateTelemetry(performanceTracker.snapshot(applicationContext))
            }
        }
    }

    private fun stopCaptureSession(reason: String) {
        captureJob?.cancel()
        captureJob = null
        captureSource?.stop()
        captureSource = null
        runCatching { mediaProjection?.stop() }
        mediaProjection = null
        latencyQueue.clear()
        dspProcessor.reset()
        dubbingEngine?.stopSpeakingNow()
        runCatching { wakeLock?.takeIf { it.isHeld }?.release() }
        wakeLock = null
        if (SessionRuntimeBus.status.value != SessionStatus.PROJECTION_LOST) {
            SessionRuntimeBus.updateStatus(SessionStatus.IDLE, reason)
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(
                CHANNEL_ID,
                "خدمة الترجمة الفورية لصوت النظام",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "إبقاء خدمة التقاط صوت النظام والنافذة العائمة نشطة بأمان"
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm?.createNotificationChannel(ch)
        }
    }

    private fun buildNotification(text: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val muteIntent = PendingIntent.getService(
            this, 1,
            Intent(this, FayroozCaptureService::class.java).apply { action = ACTION_TOGGLE_MUTE },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this, 2,
            Intent(this, FayroozCaptureService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Fayrooz AI • الترجمة الفورية")
            .setContentText(text)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .addAction(android.R.drawable.ic_lock_silent_mode, "كتم الدبلجة", muteIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "إيقاف", stopIntent)
            .build()
    }

    private fun updateNotification(text: String) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIF_ID, buildNotification(text))
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        stopCaptureSession("إغلاق الخدمة")
        overlay?.hide()
        dubbingEngine?.shutdown()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.example.action.START_CAPTURE"
        const val ACTION_STOP = "com.example.action.STOP_CAPTURE"
        const val ACTION_TOGGLE_MUTE = "com.example.action.TOGGLE_MUTE"
        const val ACTION_SHOW_OVERLAY_ONLY = "com.example.action.SHOW_OVERLAY_ONLY"
        const val EXTRA_RESULT_CODE = "extra_result_code"
        const val EXTRA_RESULT_DATA = "extra_result_data"
    }
}
