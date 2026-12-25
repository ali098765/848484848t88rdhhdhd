package com.example.core.pipeline

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log
import com.example.core.model.DubbingMode
import com.example.core.model.DubbingSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.ArrayDeque

private const val TAG = "GeminiDubbingEngine"

data class DubbingQueueItem(
    val segmentId: String,
    val sequenceId: Long,
    val translatedArabicText: String,
    val speakerLabel: String?,
    val createdAtMs: Long,
    val expiresAtMs: Long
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
        if (isPartial) return false
        val clean = translatedArabicText.trim()
        if (clean.isEmpty()) return false
        if (duplicateDetector.isDuplicate(clean, nowMs)) return false

        synchronized(lock) {
            val removed = queue.removeAll { it.segmentId == segmentId }
            if (removed) cancelledStaleCount++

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
 * Gemini-only neural dubbing engine calling Gemini TTS REST API directly with the user's
 * encrypted BYOK key and playing decoded PCM16 audio via Android AudioTrack.
 */
class GeminiDubbingEngine(
    private val geminiEngine: GeminiAiEngine,
    private val apiKeyProvider: suspend () -> String
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val queueController = DubbingQueueController()

    @Volatile
    private var currentSettings: DubbingSettings = DubbingSettings()

    @Volatile
    private var fallbackModelId: String = "gemini-3.8-flash-lite-tts"

    @Volatile
    private var activeTrack: AudioTrack? = null

    private var playbackJob: Job? = null

    private val _statusText = MutableStateFlow("محرك دبلجة Gemini TTS جاهز")
    val statusText: StateFlow<String> = _statusText.asStateFlow()

    private var onLatencyCallback: ((Long) -> Unit)? = null

    fun setLatencyListener(cb: (Long) -> Unit) {
        onLatencyCallback = cb
    }

    fun updateSettings(settings: DubbingSettings, fallbackTtsModelId: String = "gemini-3.8-flash-lite-tts") {
        val wasMuted = currentSettings.muted
        currentSettings = settings
        fallbackModelId = fallbackTtsModelId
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
        if (accepted && (playbackJob == null || playbackJob?.isActive != true)) {
            startDrainLoop()
        }
    }

    fun speakTestSample(sampleText: String = "مرحباً، هذا اختبار لصوت الدبلجة العربية عبر محرك Gemini في تطبيق فيروز.") {
        stopSpeakingNow()
        playbackJob = scope.launch {
            synthesizeAndPlay(
                text = sampleText,
                speakerLabel = null,
                createdAtMs = System.currentTimeMillis()
            )
        }
    }

    private fun startDrainLoop() {
        playbackJob = scope.launch {
            while (isActive && !currentSettings.muted && currentSettings.mode == DubbingMode.SUBTITLE_AND_DUBBING) {
                val next = queueController.pollNextValid() ?: break
                synthesizeAndPlay(next.translatedArabicText, next.speakerLabel, next.createdAtMs)
            }
        }
    }

    private suspend fun synthesizeAndPlay(text: String, speakerLabel: String?, createdAtMs: Long) {
        val apiKey = runCatching { apiKeyProvider() }.getOrDefault("")
        if (apiKey.isBlank()) {
            _statusText.value = "أضف مفتاح Gemini API لتفعيل الدبلجة الصوتية."
            return
        }
        val settings = currentSettings
        val desiredVoice = if (!speakerLabel.isNullOrBlank()) {
            settings.speakerVoices[speakerLabel] ?: settings.selectedVoiceName
        } else {
            settings.selectedVoiceName
        }.ifBlank { "Kore" }

        try {
            _statusText.value = "جارٍ توليد الدبلجة عبر Gemini TTS..."
            val audio = geminiEngine.synthesizeSpeech(
                apiKey = apiKey,
                arabicText = text,
                voiceName = desiredVoice,
                toneStyle = settings.toneStyle,
                primaryModelId = settings.ttsProviderId.ifBlank { "gemini-3.8-flash-tts" },
                fallbackModelId = fallbackModelId
            )
            onLatencyCallback?.invoke((System.currentTimeMillis() - createdAtMs).coerceAtLeast(1L))
            _statusText.value = "يعمل بصوت $desiredVoice (${audio.modelUsed})"
            playPcm16(audio.pcm16Bytes, audio.sampleRateHz, settings.volume.coerceIn(0f, 1f))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Gemini TTS failed", e)
            _statusText.value = e.localizedMessage ?: "تعذر تشغيل دبلجة Gemini TTS."
        }
    }

    private suspend fun playPcm16(pcmBytes: ByteArray, sampleRateHz: Int, volume: Float) = withContext(Dispatchers.IO) {
        if (pcmBytes.isEmpty()) return@withContext
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRateHz,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)

        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRateHz)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(minBuf.coerceAtLeast(pcmBytes.size.coerceAtMost(32768)))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        activeTrack = track
        try {
            track.setVolume(volume)
            track.play()
            var offset = 0
            val chunkSize = 4096
            while (offset < pcmBytes.size && isActive && !currentSettings.muted) {
                val toWrite = (pcmBytes.size - offset).coerceAtMost(chunkSize)
                val written = track.write(pcmBytes, offset, toWrite)
                if (written <= 0) break
                offset += written
            }
            if (!currentSettings.muted) {
                runCatching { track.stop() }
            }
        } finally {
            runCatching { track.release() }
            if (activeTrack === track) activeTrack = null
        }
    }

    fun stopSpeakingNow() {
        queueController.clear()
        playbackJob?.cancel()
        playbackJob = null
        runCatching {
            activeTrack?.pause()
            activeTrack?.flush()
            activeTrack?.stop()
        }
    }

    fun shutdown() {
        stopSpeakingNow()
        scope.cancel()
    }
}
