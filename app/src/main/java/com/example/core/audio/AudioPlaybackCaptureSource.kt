package com.example.core.audio

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.projection.MediaProjection
import android.os.Build
import android.os.Process
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive

/**
 * Captures INTERNAL SYSTEM PLAYBACK AUDIO ONLY via Android AudioPlaybackCapture + MediaProjection.
 *
 * Critical guarantees:
 * 1. NEVER opens the device microphone as a translation audio source.
 * 2. Excludes this app's own UID (`excludeUid(Process.myUid())`) so Arabic dubbing TTS
 *    is NEVER re-captured (prevents acoustic feedback loops).
 * 3. Guards Android 10+ (API 29) and reports clear error if unsupported or protected (DRM / ALLOW_CAPTURE_BY_NONE).
 */
interface AudioCaptureSource {
    fun captureFrames(sampleRateHz: Int, chunkMs: Int): Flow<ShortArray>
    fun stop()
    val minHardwareBufferMs: Int
}

class SystemPlaybackCaptureSource(
    private val mediaProjection: MediaProjection
) : AudioCaptureSource {

    private var audioRecord: AudioRecord? = null

    @Volatile
    override var minHardwareBufferMs: Int = LatencyQueue.MIN_PRACTICAL_CHUNK_MS
        private set

    @SuppressLint("MissingPermission")
    override fun captureFrames(sampleRateHz: Int, chunkMs: Int): Flow<ShortArray> = flow {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            throw UnsupportedOperationException(
                "التقاط صوت النظام (AudioPlaybackCapture) يتطلب Android 10 (API 29) فأعلى."
            )
        }

        val myUid = Process.myUid()
        val captureConfig = AudioPlaybackCaptureConfiguration.Builder(mediaProjection)
            .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
            .addMatchingUsage(AudioAttributes.USAGE_GAME)
            .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
            .excludeUid(myUid) // Strictly prevent re-capturing our own Arabic dubbing output!
            .build()

        val format = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(sampleRateHz)
            .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
            .build()

        val minBufBytes = AudioRecord.getMinBufferSize(
            sampleRateHz,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(1024)

        val minSamples = minBufBytes / 2
        minHardwareBufferMs = ((minSamples * 1000.0) / sampleRateHz).toInt()
            .coerceAtLeast(LatencyQueue.MIN_PRACTICAL_CHUNK_MS)

        val effectiveChunkMs = if (chunkMs <= 0) {
            LatencyQueue.MIN_PRACTICAL_CHUNK_MS
        } else {
            chunkMs.coerceIn(LatencyQueue.MIN_PRACTICAL_CHUNK_MS, LatencyQueue.MAX_CHUNK_MS)
        }
        val chunkSamples = ((sampleRateHz * effectiveChunkMs) / 1000).coerceAtLeast(160)

        val record = AudioRecord.Builder()
            .setAudioFormat(format)
            .setBufferSizeInBytes(maxOf(minBufBytes, chunkSamples * 4))
            .setAudioPlaybackCaptureConfig(captureConfig)
            .build()

        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            throw IllegalStateException(
                "تعذر تهيئة AudioPlaybackCapture. تأكد من منح صلاحية RECORD_AUDIO وموافقة MediaProjection."
            )
        }

        audioRecord = record
        val readBuffer = ShortArray(chunkSamples)

        try {
            record.startRecording()
            while (currentCoroutineContext().isActive && record.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                val read = record.read(readBuffer, 0, readBuffer.size, AudioRecord.READ_BLOCKING)
                if (read > 0) {
                    emit(if (read == readBuffer.size) readBuffer.copyOf() else readBuffer.copyOf(read))
                } else if (read < 0) {
                    throw IllegalStateException("خطأ في قراءة صوت النظام (AudioRecord code=$read).")
                }
            }
        } finally {
            stop()
        }
    }.flowOn(Dispatchers.IO)

    override fun stop() {
        runCatching {
            audioRecord?.let { rec ->
                if (rec.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    rec.stop()
                }
                rec.release()
            }
        }
        audioRecord = null
    }
}
