package com.example

import com.example.core.audio.AudioDspProcessor
import com.example.core.audio.LatencyQueue
import com.example.core.model.AudioDspSettings
import com.example.core.model.ChunkQueueSettings
import com.example.core.model.DialectCatalog
import com.example.core.model.DubbingMode
import com.example.core.model.DubbingSettings
import com.example.core.model.EngineSelectionSettings
import com.example.core.model.GlossaryTermItem
import com.example.core.model.LanguageSettings
import com.example.core.model.OperatingPreset
import com.example.core.pipeline.DubbingQueueController
import com.example.core.pipeline.DuplicateDetector
import com.example.core.pipeline.EngineManager
import com.example.core.pipeline.SubtitleFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sin

class FayroozCoreTests {

    private fun makeSineFrame(samples: Int, amplitude: Double, freqHz: Double = 440.0, sampleRate: Int = 16000): ShortArray {
        return ShortArray(samples) { i ->
            val v = sin(2.0 * Math.PI * freqHz * i / sampleRate) * amplitude * Short.MAX_VALUE
            v.toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
    }

    @Test
    fun `sensitivity is strictly decoupled from digital gain`() {
        val quietFrame = makeSineFrame(320, amplitude = 0.015)

        val lowSensHighGain = AudioDspProcessor(
            AudioDspSettings(sensitivity = 0, autoSensitivity = false, digitalGainDb = 15f, voiceEnhancementEnabled = true, noiseSuppressionEnabled = false)
        )
        val highSensZeroGain = AudioDspProcessor(
            AudioDspSettings(sensitivity = 98, autoSensitivity = false, digitalGainDb = 0f, voiceEnhancementEnabled = false, noiseSuppressionEnabled = false)
        )

        val resLow = lowSensHighGain.process(quietFrame)
        val resHigh = highSensZeroGain.process(quietFrame)

        // Sensitivity=0 must NOT detect quiet speech even when digital gain is +15dB
        assertFalse("Low sensitivity should not trigger VAD on quiet speech despite high gain", resLow.isSpeech)
        // Sensitivity=98 MUST detect quiet whisper even with 0dB gain
        assertTrue("High sensitivity should detect whisper even with 0dB gain", resHigh.isSpeech)
    }

    @Test
    fun `pre-roll attaches silent lead-in frame when speech begins`() {
        val dsp = AudioDspProcessor(
            AudioDspSettings(sensitivity = 80, autoSensitivity = false, preRollMs = 200, hangoverMs = 200)
        )
        val silence = ShortArray(320) { 0 } // 20ms
        val speech = makeSineFrame(320, amplitude = 0.25)

        dsp.process(silence)
        val started = dsp.process(speech)
        assertTrue(started.isSpeech)
        assertTrue("Pre-roll should be prepended to prevent clipping word start", started.includesPreRoll)
        assertTrue(started.pcm16.size > speech.size)
    }

    @Test
    fun `chunk zero and queue zero use minimum practical floor and drop oldest`() {
        val queue = LatencyQueue(ChunkQueueSettings(chunkSizeMs = 0, autoChunkSize = false, maxLatencyQueueMs = 0, autoLatencyQueue = false))
        assertEquals(LatencyQueue.MIN_PRACTICAL_CHUNK_MS, queue.effectiveChunkSizeMs())
        assertEquals(LatencyQueue.MIN_PRACTICAL_QUEUE_MS, queue.effectiveMaxQueueMs())

        queue.enqueue(ShortArray(320), 20, true, nowMs = 1000L)
        queue.enqueue(ShortArray(320), 20, true, nowMs = 1020L)
        queue.enqueue(ShortArray(320), 20, true, nowMs = 1040L)

        // Queue=0 keeps ONLY the single newest packet to prevent stale buildup
        assertEquals(1, queue.size())
        assertEquals(2L, queue.droppedFramesCount)
        val newest = queue.dequeueLatestValid(nowMs = 1045L)
        assertNotNull(newest)
        assertEquals(3L, newest!!.sequenceId)
    }

    @Test
    fun `subtitle formatter strictly caps at two lines with zero ellipsis`() {
        val longText = "هذه جملة طويلة جداً للاختبار والتأكد من أن النافذة العائمة تعرض أحدث سطرين فقط دون أي نقاط حذف أبداً نهائياً مهما طال الكلام."
        val (l1, l2) = SubtitleFormatter.formatTwoLines(longText, maxCharsPerLine = 26)
        assertTrue(l1.isNotBlank())
        assertTrue(l2.isNotBlank())
        assertFalse(l1.contains("..."))
        assertFalse(l2.contains("..."))
        assertFalse(l1.contains("…"))
        assertFalse(l2.contains("…"))
        assertTrue("Must preserve latest ending words", l2.contains("الكلام"))
    }

    @Test
    fun `duplicate detector suppresses repeated text inside window`() {
        val dedup = DuplicateDetector(windowMs = 3000L)
        assertFalse(dedup.isDuplicate("هلا والله شخبارك", nowMs = 1000L))
        assertTrue(dedup.isDuplicate("هلا والله شخبارك!", nowMs = 2500L))
        assertFalse(dedup.isDuplicate("هلا والله شخبارك", nowMs = 5000L))
    }

    @Test
    fun `dubbing queue ignores partial, muted, and expired items`() {
        val q = DubbingQueueController()
        val activeDub = DubbingSettings(mode = DubbingMode.SUBTITLE_AND_DUBBING, muted = false, maxSegmentTtlMs = 2000L)
        val mutedDub = activeDub.copy(muted = true)

        assertFalse(q.enqueueTranslatedOnly("s1", 1, "مرحباً", isPartial = true, speakerLabel = null, settings = activeDub, nowMs = 1000L))
        assertFalse(q.enqueueTranslatedOnly("s2", 2, "أهلاً", isPartial = false, speakerLabel = null, settings = mutedDub, nowMs = 1000L))
        assertTrue(q.enqueueTranslatedOnly("s3", 3, "شلونك اليوم؟", isPartial = false, speakerLabel = null, settings = activeDub, nowMs = 1000L))

        // Expired after TTL
        assertNull(q.pollNextValid(nowMs = 4500L))
        assertTrue(q.cancelledStaleCount >= 1)
    }

    @Test
    fun `dialect catalog includes msa and all 20 arabic dialects with fidelity rules`() {
        val required = listOf(
            "iraqi", "kuwaiti", "emirati", "bahraini", "qatari", "omani", "yemeni",
            "hijazi", "najdi", "syrian", "lebanese", "palestinian", "jordanian",
            "sudanese", "tunisian", "libyan", "egyptian", "moroccan", "algerian", "mauritanian"
        )
        val ids = DialectCatalog.allDialects.map { it.id }.toSet()
        required.forEach { d ->
            assertTrue("Missing dialect: $d", d in ids)
        }

        val iraqi = DialectCatalog.findById("iraqi")
        val prompt = DialectCatalog.buildSystemInstruction(
            dialect = iraqi,
            languageSettings = LanguageSettings(selectedDialectId = "iraqi"),
            personalGlossary = listOf(GlossaryTermItem(sourceTerm = "GPU", targetTerm = "كرت الشاشة", dialectId = "global")),
            recentContext = listOf("هسة بدينا")
        )
        assertTrue(prompt.contains("العراقية"))
        assertTrue(prompt.contains("لا تحذف"))
        assertTrue(prompt.contains("كرت الشاشة"))
        assertTrue(prompt.contains("لا تحول الكلام إلى الفصحى"))
    }

    @Test
    fun `engine manager uses gemini 4 hydrogen default and helium fast fallback`() {
        val mgr = EngineManager()
        val fast = mgr.selectEngines(
            settings = EngineSelectionSettings(smartAutoSelect = true),
            dialectId = "msa_modern",
            networkRttMs = 950L,
            isOnline = true,
            isLowEndDevice = true,
            preferFreeOnly = true,
            availableApiKeyProviders = setOf(com.example.core.model.ProviderCatalog.GEMINI_KEY_ID)
        )
        assertEquals("gemini-helium", fast.asrProvider.id)
        assertEquals("gemini-helium", fast.translationProvider.id)
        assertEquals("gemini-3.8-flash-lite-tts", fast.dubbingProvider.id)

        val dialectChoice = mgr.selectEngines(
            settings = EngineSelectionSettings(smartAutoSelect = true),
            dialectId = "iraqi",
            networkRttMs = 150L,
            isOnline = true,
            isLowEndDevice = false,
            preferFreeOnly = false,
            availableApiKeyProviders = setOf(com.example.core.model.ProviderCatalog.GEMINI_KEY_ID)
        )
        assertEquals("gemini-4-hydrogen", dialectChoice.asrProvider.id)
        assertEquals("gemini-4-hydrogen", dialectChoice.translationProvider.id)
        assertEquals("gemini-3.8-flash-tts", dialectChoice.dubbingProvider.id)

        val customManual = mgr.selectEngines(
            settings = EngineSelectionSettings(
                smartAutoSelect = false,
                primaryAsrId = "gemini-custom-test",
                primaryTranslationId = "models/gemini-custom-mt",
                primaryDubbingId = "gemini-custom-tts"
            ),
            dialectId = "iraqi",
            networkRttMs = 150L,
            isOnline = true,
            isLowEndDevice = false,
            preferFreeOnly = false,
            availableApiKeyProviders = setOf(com.example.core.model.ProviderCatalog.GEMINI_KEY_ID)
        )
        assertEquals("gemini-custom-test", customManual.asrProvider.id)
        assertEquals("gemini-custom-mt", customManual.translationProvider.id)
        assertEquals("gemini-custom-tts", customManual.dubbingProvider.id)

        // Ensure zero external providers exist in catalog
        val banned = listOf("openai", "groq", "deepgram", "assemblyai", "azure", "elevenlabs", "whisper", "sherpa", "vosk", "parakeet", "firebase")
        com.example.core.model.ProviderCatalog.providers.forEach { p ->
            val blob = "${p.id} ${p.name} ${p.vendor}".lowercase()
            banned.forEach { word ->
                assertFalse("Banned provider word '$word' found in ${p.id}", blob.contains(word))
            }
        }
    }

    @Test
    fun `all 10 operating presets are configured`() {
        assertEquals(10, OperatingPreset.entries.size)
        assertEquals(0, OperatingPreset.LOWEST_LATENCY.chunkQueue.chunkSizeMs)
        assertEquals(0, OperatingPreset.LOWEST_LATENCY.chunkQueue.maxLatencyQueueMs)
    }
}
