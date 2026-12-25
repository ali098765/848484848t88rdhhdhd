package com.example.core.audio

import com.example.core.model.AudioEventType
import kotlin.math.abs

/**
 * Modular contract for non-speech audio event classification.
 * Designed so a MediaPipe YAMNet TFLite classifier (yamnet.tflite, 521 classes)
 * can be plugged in directly without refactoring the pipeline.
 */
interface AudioEventDetector {
    fun classify(pcm16: ShortArray, rmsNormalized: Float, isSpeech: Boolean): AudioEventType
    val engineName: String
}

/**
 * Lightweight zero-dependency on-device acoustic event detector using RMS, peak crest factor,
 * and zero-crossing rate. Provides immediate real-time event tagging without downloading weights.
 */
class AcousticEventDetector : AudioEventDetector {
    override val engineName: String = "Fayrooz Acoustic Detector (YAMNet-ready)"

    private var sustainedMusicFrames = 0
    private var sustainedScreamFrames = 0

    override fun classify(pcm16: ShortArray, rmsNormalized: Float, isSpeech: Boolean): AudioEventType {
        if (pcm16.isEmpty() || rmsNormalized < 0.004f) {
            sustainedMusicFrames = 0
            sustainedScreamFrames = 0
            return AudioEventType.SILENCE
        }

        val zcr = zeroCrossingRate(pcm16)
        val crest = crestFactor(pcm16, rmsNormalized)

        if (rmsNormalized > 0.38f && crest > 2.2f) {
            sustainedScreamFrames++
            if (sustainedScreamFrames >= 2) return AudioEventType.SCREAMING
        } else {
            sustainedScreamFrames = 0
        }

        if (!isSpeech && rmsNormalized > 0.04f && zcr in 0.03f..0.22f) {
            sustainedMusicFrames++
            if (sustainedMusicFrames >= 3) return AudioEventType.MUSIC
        } else {
            sustainedMusicFrames = 0
        }

        if (isSpeech) {
            return AudioEventType.SPEECH
        }

        return when {
            crest > 4.5f && rmsNormalized > 0.08f -> AudioEventType.SFX
            rmsNormalized > 0.015f -> AudioEventType.AMBIENT
            else -> AudioEventType.SILENCE
        }
    }

    private fun zeroCrossingRate(pcm: ShortArray): Float {
        var crossings = 0
        for (i in 1 until pcm.size) {
            if ((pcm[i - 1] >= 0 && pcm[i] < 0) || (pcm[i - 1] < 0 && pcm[i] >= 0)) {
                crossings++
            }
        }
        return crossings.toFloat() / pcm.size.coerceAtLeast(1)
    }

    private fun crestFactor(pcm: ShortArray, rmsNormalized: Float): Float {
        var peak = 0
        for (s in pcm) {
            val a = abs(s.toInt())
            if (a > peak) peak = a
        }
        val peakNorm = peak.toFloat() / Short.MAX_VALUE.toFloat()
        return if (rmsNormalized > 1e-5f) peakNorm / rmsNormalized else 0f
    }
}
