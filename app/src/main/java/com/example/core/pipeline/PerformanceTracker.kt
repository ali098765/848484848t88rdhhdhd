package com.example.core.pipeline

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import com.example.core.model.AudioEventType
import com.example.core.model.PerformanceSnapshot
import com.example.core.model.SelfDiagnosisItem
import kotlin.math.roundToInt

/**
 * Real telemetry tracker measuring stage latencies, P95 latency, failure rate,
 * duplicate count, RAM, battery level/temperature, and automatic self-diagnosis recommendations.
 */
class PerformanceTracker {
    private val endToEndSamples = ArrayDeque<Long>()
    private val lock = Any()

    @Volatile private var captureMs = 0L
    @Volatile private var asrMs = 0L
    @Volatile private var translationMs = 0L
    @Volatile private var displayMs = 0L
    @Volatile private var dubbingMs = 0L
    @Volatile private var wordsTotal = 0
    @Volatile private var sessionStartedAtMs = System.currentTimeMillis()
    @Volatile private var totalAttempts = 0
    @Volatile private var failedAttempts = 0
    @Volatile private var duplicateCount = 0
    @Volatile private var droppedFrames = 0L
    @Volatile private var queueDepth = 0
    @Volatile private var bytesSent = 0L
    @Volatile private var bytesReceived = 0L
    @Volatile private var apiCalls = 0
    @Volatile private var estimatedCostUsd = 0.0
    @Volatile private var audioLevelRms = 0f
    @Volatile private var isSpeechDetected = false
    @Volatile private var currentEvent = AudioEventType.SILENCE
    @Volatile private var activeEngineLabel = "Gemini Hydrogen / Live"

    fun resetSession() {
        synchronized(lock) { endToEndSamples.clear() }
        captureMs = 0L; asrMs = 0L; translationMs = 0L; displayMs = 0L; dubbingMs = 0L
        wordsTotal = 0; totalAttempts = 0; failedAttempts = 0; duplicateCount = 0
        droppedFrames = 0L; queueDepth = 0; bytesSent = 0L; bytesReceived = 0L
        apiCalls = 0; estimatedCostUsd = 0.0
        sessionStartedAtMs = System.currentTimeMillis()
    }

    fun recordCapture(ms: Long, rms: Float, isSpeech: Boolean, event: AudioEventType, dropped: Long, qDepth: Int) {
        captureMs = ms
        audioLevelRms = rms
        isSpeechDetected = isSpeech
        currentEvent = event
        droppedFrames = dropped
        queueDepth = qDepth
    }

    fun recordAsr(ms: Long, sentBytes: Long = 0L) {
        asrMs = ms
        bytesSent += sentBytes
    }

    fun recordTranslation(ms: Long, words: Int, receivedBytes: Long = 0L, success: Boolean, costDeltaUsd: Double = 0.0) {
        translationMs = ms
        bytesReceived += receivedBytes
        apiCalls++
        totalAttempts++
        if (success) {
            wordsTotal += words
            estimatedCostUsd += costDeltaUsd
            val total = captureMs + asrMs + ms + displayMs
            synchronized(lock) {
                endToEndSamples.addLast(total)
                while (endToEndSamples.size > 120) endToEndSamples.removeFirst()
            }
        } else {
            failedAttempts++
        }
    }

    fun recordDisplay(ms: Long) {
        displayMs = ms
    }

    fun recordDubbing(ms: Long) {
        dubbingMs = ms
    }

    fun recordDuplicate() {
        duplicateCount++
    }

    fun setActiveEngineLabel(label: String) {
        activeEngineLabel = label
    }

    fun snapshot(context: Context? = null): PerformanceSnapshot {
        val samples = synchronized(lock) { endToEndSamples.toList() }
        val avg = if (samples.isNotEmpty()) samples.average().toLong() else (captureMs + asrMs + translationMs + displayMs)
        val p95 = if (samples.isNotEmpty()) {
            val sorted = samples.sorted()
            val idx = ((sorted.size - 1) * 0.95).roundToInt().coerceIn(0, sorted.lastIndex)
            sorted[idx]
        } else avg

        val elapsedMin = ((System.currentTimeMillis() - sessionStartedAtMs).coerceAtLeast(1000L)) / 60_000f
        val wpm = if (elapsedMin > 0f) wordsTotal / elapsedMin else 0f
        val failPct = if (totalAttempts > 0) (failedAttempts * 100f) / totalAttempts else 0f

        val rt = Runtime.getRuntime()
        val ramUsed = (rt.totalMemory() - rt.freeMemory()) / (1024L * 1024L)
        val ramMax = rt.maxMemory() / (1024L * 1024L)

        var batPct = 0
        var batTemp = 0f
        if (context != null) {
            val intent = runCatching {
                context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            }.getOrNull()
            if (intent != null) {
                val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
                if (level >= 0 && scale > 0) batPct = (level * 100) / scale
                batTemp = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f
            }
        }

        val cpuApprox = ((if (isSpeechDetected) 14f else 4f) + (queueDepth * 3.5f) + (if (dubbingMs > 0) 3f else 0f)).coerceIn(1f, 95f)
        val diag = diagnose(p95, failPct, droppedFrames, duplicateCount, ramUsed, ramMax, batTemp)

        return PerformanceSnapshot(
            captureLatencyMs = captureMs,
            asrLatencyMs = asrMs,
            translationLatencyMs = translationMs,
            displayLatencyMs = displayMs,
            dubbingLatencyMs = dubbingMs,
            avgLatencyMs = avg,
            p95LatencyMs = p95,
            wordsPerMinute = wpm,
            recognitionFailureRatePct = failPct,
            duplicateCount = duplicateCount,
            droppedFrames = droppedFrames,
            queueDepth = queueDepth,
            ramUsedMb = ramUsed,
            ramMaxMb = ramMax,
            cpuLoadPct = cpuApprox,
            batteryLevelPct = batPct,
            batteryTempC = batTemp,
            networkBytesSent = bytesSent,
            networkBytesReceived = bytesReceived,
            apiCallsCount = apiCalls,
            estimatedCostUsd = estimatedCostUsd,
            audioLevelRms = audioLevelRms,
            isSpeechDetected = isSpeechDetected,
            currentEvent = currentEvent,
            activeEngineLabel = activeEngineLabel,
            diagnosis = diag
        )
    }

    private fun diagnose(
        p95Ms: Long,
        failPct: Float,
        dropped: Long,
        duplicates: Int,
        ramUsed: Long,
        ramMax: Long,
        batTemp: Float
    ): List<SelfDiagnosisItem> {
        val list = mutableListOf<SelfDiagnosisItem>()
        if (p95Ms > 1800L) {
            list += SelfDiagnosisItem(
                "زمن الاستجابة مرتفع (${p95Ms}ms)",
                "warn",
                "تجاوز P95 حاجز 1.8 ثانية وقد يشعر المستخدم بتأخر الترجمة.",
                "فعّل وضع «أقل تأخير» أو حوّل المحرك إلى Gemini Flash-Lite واجعل Queue=0."
            )
        } else {
            list += SelfDiagnosisItem(
                "الكمون ضمن الحدود الممتازة",
                "ok",
                "متوسط زمن العرض مستقر وسريع للبث المباشر.",
                "يمكنك رفع الدقة تدريجياً إن كانت الشبكة مستقرة."
            )
        }

        if (failPct >= 10f) {
            list += SelfDiagnosisItem(
                "معدل أخطاء مرتفع (${"%.1f".format(failPct)}%)",
                "critical",
                "فشل متكرر في استدعاء المحرك أو ضعف في الاتصال.",
                "راجع حالة API Key أو التبديل التلقائي إلى المحرك الاحتياطي."
            )
        }
        if (dropped > 25L) {
            list += SelfDiagnosisItem(
                "إسقاط إطارات لحماية التأخير ($dropped)",
                "warn",
                "الشبكة أبطأ من سرعة التقاط الصوت، وتم إسقاط القديم منعاً للتراكم.",
                "ارفع Chunk Size تلقائياً أو استخدم وضع «توفير الإنترنت»."
            )
        }
        if (duplicates > 5) {
            list += SelfDiagnosisItem(
                "تكرار ملحوظ تم منعه ($duplicates)",
                "warn",
                "تم رصد جمل متكررة ومنع عرضها في النافذة العائمة.",
                "راجع قيمة Hangover أو نافذة منع التكرار."
            )
        }
        if (ramMax > 0 && ramUsed.toFloat() / ramMax > 0.80f) {
            list += SelfDiagnosisItem(
                "استهلاك الذاكرة مرتفع ($ramUsed/$ramMax MB)",
                "warn",
                "الذاكرة تقترب من الحد الأقصى أثناء الجلسة.",
                "نظف سجل الترجمة وكاش الجلسات أو استخدم وضع المعالجة الخفيفة."
            )
        }
        if (batTemp >= 41f) {
            list += SelfDiagnosisItem(
                "ارتفاع حرارة الجهاز (${batTemp}°C)",
                "warn",
                "قد يؤدي ذلك لتخفيض أداء المعالج في الجلسات الطويلة.",
                "حوّل إلى وضع توفير الإنترنت أو خفف تردد التحديث مؤقتاً."
            )
        }
        return list
    }
}
