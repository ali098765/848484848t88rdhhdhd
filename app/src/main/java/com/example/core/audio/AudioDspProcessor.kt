package com.example.core.audio

import com.example.core.model.AudioDspSettings
import java.util.ArrayDeque
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sqrt

data class ProcessedAudioFrame(
    val pcm16: ShortArray,
    val rmsNormalized: Float,
    val isSpeech: Boolean,
    val vadThreshold: Float,
    val noiseFloor: Float,
    val includesPreRoll: Boolean,
    val timestampMs: Long
)

/**
 * Strictly decouples:
 * 1) Audio Sensitivity (0..100) -> VAD threshold / whisper detection margin (does NOT amplify!).
 * 2) Digital Gain (dB) -> Independent soft-limited amplification.
 * 3) Noise Suppression & High-Pass Filter -> Independent cleanup.
 * 4) Pre-Roll Ring Buffer & Hangover Timer -> Prevents clipping word starts and endings.
 */
class AudioDspProcessor(
    private var settings: AudioDspSettings = AudioDspSettings()
) {
    private var noiseFloorRms: Float = 0.004f
    private var speechActive: Boolean = false
    private var hangoverRemainingMs: Int = 0
    private var hpPrevInput: Float = 0f
    private var hpPrevOutput: Float = 0f
    private val preRollQueue = ArrayDeque<ShortArray>()
    private var preRollBufferedMs: Int = 0

    fun updateSettings(newSettings: AudioDspSettings) {
        settings = newSettings
        trimPreRoll()
    }

    fun reset() {
        noiseFloorRms = 0.004f
        speechActive = false
        hangoverRemainingMs = 0
        hpPrevInput = 0f
        hpPrevOutput = 0f
        preRollQueue.clear()
        preRollBufferedMs = 0
    }

    fun computeVadThreshold(noiseFloor: Float = noiseFloorRms): Float {
        val sens = settings.sensitivity.coerceIn(0, 100)
        // Higher sensitivity = LOWER threshold (detects quieter speech/whispers WITHOUT boosting gain)
        val baseThreshold = 0.045f - (sens / 100f) * 0.0425f // 0.045 (sens=0) down to 0.0025 (sens=100)
        return if (settings.autoSensitivity) {
            maxOf(baseThreshold * 0.85f, noiseFloor * 1.9f).coerceIn(0.0018f, 0.08f)
        } else {
            baseThreshold.coerceIn(0.0018f, 0.08f)
        }
    }

    fun process(rawPcm: ShortArray, timestampMs: Long = System.currentTimeMillis()): ProcessedAudioFrame {
        if (rawPcm.isEmpty()) {
            return ProcessedAudioFrame(
                pcm16 = rawPcm,
                rmsNormalized = 0f,
                isSpeech = false,
                vadThreshold = computeVadThreshold(),
                noiseFloor = noiseFloorRms,
                includesPreRoll = false,
                timestampMs = timestampMs
            )
        }

        val frameDurationMs = ((rawPcm.size * 1000.0) / settings.sampleRateHz.coerceAtLeast(8000)).toInt().coerceAtLeast(1)

        // Stage 1: Compute RAW RMS strictly for VAD (so Gain changes never pollute sensitivity!)
        val rawRms = computeRmsNormalized(rawPcm)

        // Stage 2: Update adaptive noise floor only during non-speech
        if (!speechActive) {
            val alpha = 0.06f
            noiseFloorRms = (1f - alpha) * noiseFloorRms + alpha * minOf(rawRms, 0.03f)
        }

        val threshold = computeVadThreshold(noiseFloorRms)
        val aboveThreshold = rawRms >= threshold

        val wasSpeech = speechActive
        var includesPreRoll = false
        if (aboveThreshold) {
            speechActive = true
            hangoverRemainingMs = settings.hangoverMs
        } else if (speechActive) {
            hangoverRemainingMs -= frameDurationMs
            if (hangoverRemainingMs <= 0) {
                speechActive = false
                hangoverRemainingMs = 0
            }
        }

        // Stage 3: Independent DSP audio shaping (High-Pass -> Noise Suppression -> Digital Gain + Soft Limiter)
        val shaped = shapeSignal(rawPcm, rawRms)

        // Stage 4: Pre-roll handling to avoid clipping the beginning of spoken words
        val outputPcm = if (speechActive && !wasSpeech && preRollQueue.isNotEmpty()) {
            includesPreRoll = true
            val combined = concatFrames(preRollQueue, shaped)
            preRollQueue.clear()
            preRollBufferedMs = 0
            combined
        } else {
            if (!speechActive) {
                enqueuePreRoll(shaped, frameDurationMs)
            }
            shaped
        }

        val outputRms = computeRmsNormalized(outputPcm)
        return ProcessedAudioFrame(
            pcm16 = outputPcm,
            rmsNormalized = outputRms,
            isSpeech = speechActive,
            vadThreshold = threshold,
            noiseFloor = noiseFloorRms,
            includesPreRoll = includesPreRoll,
            timestampMs = timestampMs
        )
    }

    private fun shapeSignal(input: ShortArray, rawRms: Float): ShortArray {
        val out = ShortArray(input.size)
        val gainLinear = if (settings.voiceEnhancementEnabled) {
            10.0.pow(settings.digitalGainDb.coerceIn(-6f, 18f) / 20.0).toFloat()
        } else {
            1f
        }
        // Simple gentle spectral-gate attenuation during quiet noise floor
        val nsAttenuation = if (settings.noiseSuppressionEnabled && rawRms < noiseFloorRms * 1.4f) {
            val strength = settings.noiseSuppressionStrength.coerceIn(0, 100) / 100f
            1f - (strength * 0.72f)
        } else {
            1f
        }

        // 1-pole high-pass ~80Hz at sampleRateHz
        val rc = 1.0f / (2.0f * Math.PI.toFloat() * 80f)
        val dt = 1.0f / settings.sampleRateHz.coerceAtLeast(8000)
        val hpAlpha = rc / (rc + dt)

        for (i in input.indices) {
            var sample = input[i].toFloat() / Short.MAX_VALUE.toFloat()
            if (settings.highPassFilterEnabled) {
                val filtered = hpAlpha * (hpPrevOutput + sample - hpPrevInput)
                hpPrevInput = sample
                hpPrevOutput = filtered
                sample = filtered
            }
            sample *= nsAttenuation
            sample *= gainLinear
            // Soft limiter (prevents harsh digital clipping at high gain)
            sample = softLimit(sample)
            out[i] = (sample * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return out
    }

    private fun softLimit(x: Float): Float {
        val absX = abs(x)
        if (absX <= 0.85f) return x
        val sign = if (x >= 0f) 1f else -1f
        val excess = absX - 0.85f
        return sign * (0.85f + 0.15f * (excess / (excess + 0.15f)))
    }

    private fun enqueuePreRoll(frame: ShortArray, durationMs: Int) {
        if (settings.preRollMs <= 0) return
        preRollQueue.addLast(frame)
        preRollBufferedMs += durationMs
        trimPreRoll()
    }

    private fun trimPreRoll() {
        while (preRollBufferedMs > settings.preRollMs && preRollQueue.isNotEmpty()) {
            val removed = preRollQueue.removeFirst()
            val removedMs = ((removed.size * 1000.0) / settings.sampleRateHz.coerceAtLeast(8000)).toInt().coerceAtLeast(1)
            preRollBufferedMs = (preRollBufferedMs - removedMs).coerceAtLeast(0)
        }
    }

    private fun concatFrames(queue: ArrayDeque<ShortArray>, current: ShortArray): ShortArray {
        var total = current.size
        queue.forEach { total += it.size }
        val result = ShortArray(total)
        var offset = 0
        queue.forEach { f ->
            f.copyInto(result, offset)
            offset += f.size
        }
        current.copyInto(result, offset)
        return result
    }

    companion object {
        fun computeRmsNormalized(pcm: ShortArray): Float {
            if (pcm.isEmpty()) return 0f
            var sumSq = 0.0
            for (s in pcm) {
                val n = s.toDouble() / Short.MAX_VALUE.toDouble()
                sumSq += n * n
            }
            return sqrt(sumSq / pcm.size).toFloat().coerceIn(0f, 1f)
        }

        fun rmsToDb(rms: Float): Float {
            if (rms <= 1e-6f) return -96f
            return (20.0 * log10(rms.toDouble())).toFloat().coerceIn(-96f, 0f)
        }
    }
}
