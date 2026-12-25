package com.example.core.audio

import com.example.core.model.ChunkQueueSettings
import java.util.ArrayDeque
import java.util.concurrent.atomic.AtomicLong

data class AudioPacket(
    val sequenceId: Long,
    val pcm16: ShortArray,
    val durationMs: Int,
    val capturedAtMs: Long,
    val isSpeech: Boolean
)

/**
 * Bounded latency queue honoring:
 * - maxLatencyQueueMs = 0 -> minimum practical queue (single newest active frame, NOT empty audio!).
 * - Strict Drop-Oldest under backpressure to prevent stale audio pileup.
 * - Monotonic sequenceId to preserve dialogue ordering.
 * - Adaptive auto-tuning based on measured network RTT.
 */
class LatencyQueue(
    private var settings: ChunkQueueSettings = ChunkQueueSettings()
) {
    private val queue = ArrayDeque<AudioPacket>()
    private val lock = Any()
    private val seqCounter = AtomicLong(0L)

    @Volatile
    var droppedFramesCount: Long = 0L
        private set

    @Volatile
    private var recentRttMs: Long = 120L

    fun updateSettings(newSettings: ChunkQueueSettings) {
        synchronized(lock) {
            settings = newSettings
            enforceBudgetLocked(System.currentTimeMillis())
        }
    }

    fun reportNetworkRtt(rttMs: Long) {
        recentRttMs = rttMs.coerceIn(20L, 5000L)
    }

    /**
     * Effective chunk duration in ms.
     * 0 means the minimum practical frame supported (20ms), never empty audio.
     */
    fun effectiveChunkSizeMs(deviceMinMs: Int = MIN_PRACTICAL_CHUNK_MS): Int {
        val baseFloor = maxOf(MIN_PRACTICAL_CHUNK_MS, deviceMinMs)
        return if (settings.autoChunkSize) {
            when {
                recentRttMs > 900L -> maxOf(baseFloor, 120)
                recentRttMs > 450L -> maxOf(baseFloor, 60)
                else -> baseFloor
            }
        } else {
            if (settings.chunkSizeMs <= 0) baseFloor else settings.chunkSizeMs.coerceIn(baseFloor, MAX_CHUNK_MS)
        }
    }

    /**
     * Effective maximum latency budget in ms.
     * 0 means minimum practical queue (1 active frame ~40ms window).
     */
    fun effectiveMaxQueueMs(): Int {
        if (settings.autoLatencyQueue) {
            return when {
                recentRttMs > 1200L -> 320
                recentRttMs > 600L -> 180
                else -> MIN_PRACTICAL_QUEUE_MS
            }
        }
        return if (settings.maxLatencyQueueMs <= 0) {
            MIN_PRACTICAL_QUEUE_MS
        } else {
            settings.maxLatencyQueueMs.coerceIn(MIN_PRACTICAL_QUEUE_MS, MAX_QUEUE_MS)
        }
    }

    fun enqueue(pcm16: ShortArray, durationMs: Int, isSpeech: Boolean, nowMs: Long = System.currentTimeMillis()): AudioPacket {
        val packet = AudioPacket(
            sequenceId = seqCounter.incrementAndGet(),
            pcm16 = pcm16,
            durationMs = durationMs.coerceAtLeast(1),
            capturedAtMs = nowMs,
            isSpeech = isSpeech
        )
        synchronized(lock) {
            queue.addLast(packet)
            enforceBudgetLocked(nowMs)
        }
        return packet
    }

    fun dequeueLatestValid(nowMs: Long = System.currentTimeMillis()): AudioPacket? {
        synchronized(lock) {
            val budget = effectiveMaxQueueMs().toLong()
            // Discard stale packets older than budget (never replay obsolete audio after stall)
            while (queue.isNotEmpty() && (nowMs - queue.first().capturedAtMs) > budget && queue.size > 1) {
                queue.removeFirst()
                droppedFramesCount++
            }
            return if (queue.isEmpty()) null else queue.removeFirst()
        }
    }

    fun clear() {
        synchronized(lock) {
            queue.clear()
        }
    }

    fun size(): Int = synchronized(lock) { queue.size }

    fun bufferedDurationMs(): Int = synchronized(lock) { queue.sumOf { it.durationMs } }

    private fun enforceBudgetLocked(nowMs: Long) {
        val budgetMs = effectiveMaxQueueMs()
        val singleFrameMode = !settings.autoLatencyQueue && settings.maxLatencyQueueMs == 0
        if (singleFrameMode) {
            // Keep strictly the single newest packet to guarantee minimum practical latency
            while (queue.size > 1) {
                queue.removeFirst()
                droppedFramesCount++
            }
            return
        }
        while (queue.size > 1) {
            val totalMs = queue.sumOf { it.durationMs }
            val oldestExpired = (nowMs - queue.first().capturedAtMs) > budgetMs
            if (totalMs > budgetMs || oldestExpired) {
                if (settings.dropOldestOnBackpressure) {
                    queue.removeFirst()
                    droppedFramesCount++
                } else {
                    break
                }
            } else {
                break
            }
        }
    }

    companion object {
        const val MIN_PRACTICAL_CHUNK_MS = 20
        const val MAX_CHUNK_MS = 500
        const val MIN_PRACTICAL_QUEUE_MS = 40
        const val MAX_QUEUE_MS = 3000
    }
}
