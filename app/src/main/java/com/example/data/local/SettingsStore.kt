package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.model.AudioDspSettings
import com.example.core.model.ChunkQueueSettings
import com.example.core.model.DubbingMode
import com.example.core.model.DubbingSettings
import com.example.core.model.EngineSelectionSettings
import com.example.core.model.LanguageSettings
import com.example.core.model.OperatingPreset
import com.example.core.model.OverlaySettings
import com.example.core.model.PrivacySettings
import com.example.core.model.TranslationFidelityRules
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.fayroozDataStore by preferencesDataStore(name = "fayrooz_settings")

data class AppPreferencesState(
    val activePresetId: String = OperatingPreset.SMART_AUTO.id,
    val dsp: AudioDspSettings = AudioDspSettings(),
    val chunkQueue: ChunkQueueSettings = ChunkQueueSettings(),
    val dubbing: DubbingSettings = DubbingSettings(),
    val overlay: OverlaySettings = OverlaySettings(),
    val language: LanguageSettings = LanguageSettings(),
    val engines: EngineSelectionSettings = EngineSelectionSettings(),
    val privacy: PrivacySettings = PrivacySettings()
)

class SettingsStore(private val context: Context) {

    private object Keys {
        val PRESET_ID = stringPreferencesKey("preset_id")

        // DSP & Sensitivity
        val SENSITIVITY = intPreferencesKey("dsp_sensitivity")
        val AUTO_SENSITIVITY = booleanPreferencesKey("dsp_auto_sensitivity")
        val DIGITAL_GAIN_DB = floatPreferencesKey("dsp_gain_db")
        val VOICE_ENHANCE = booleanPreferencesKey("dsp_voice_enhance")
        val NOISE_SUPPRESS = booleanPreferencesKey("dsp_ns_enabled")
        val NOISE_STRENGTH = intPreferencesKey("dsp_ns_strength")
        val HIGH_PASS = booleanPreferencesKey("dsp_high_pass")
        val PRE_ROLL_MS = intPreferencesKey("dsp_pre_roll_ms")
        val HANGOVER_MS = intPreferencesKey("dsp_hangover_ms")
        val SAMPLE_RATE = intPreferencesKey("dsp_sample_rate")

        // Chunk & Queue (Defaults strictly 0 = minimum practical!)
        val CHUNK_SIZE_MS = intPreferencesKey("chunk_size_ms")
        val AUTO_CHUNK = booleanPreferencesKey("auto_chunk")
        val MAX_QUEUE_MS = intPreferencesKey("max_queue_ms")
        val AUTO_QUEUE = booleanPreferencesKey("auto_queue")
        val DROP_OLDEST = booleanPreferencesKey("drop_oldest")

        // Dubbing
        val DUBBING_MODE = stringPreferencesKey("dubbing_mode")
        val DUBBING_MUTED = booleanPreferencesKey("dubbing_muted")
        val TTS_PROVIDER = stringPreferencesKey("tts_provider")
        val TTS_VOICE = stringPreferencesKey("tts_voice")
        val TTS_GENDER = stringPreferencesKey("tts_gender")
        val TTS_RATE = floatPreferencesKey("tts_rate")
        val TTS_PITCH = floatPreferencesKey("tts_pitch")
        val TTS_VOLUME = floatPreferencesKey("tts_volume")
        val TTS_TONE = stringPreferencesKey("tts_tone")

        // Floating Overlay
        val OV_ENABLED = booleanPreferencesKey("ov_enabled")
        val OV_X = intPreferencesKey("ov_x")
        val OV_Y = intPreferencesKey("ov_y")
        val OV_W_DP = intPreferencesKey("ov_w_dp")
        val OV_H_DP = intPreferencesKey("ov_h_dp")
        val OV_OPACITY = floatPreferencesKey("ov_opacity")
        val OV_FONT_SP = floatPreferencesKey("ov_font_sp")
        val OV_TEXT_COLOR = longPreferencesKey("ov_text_color")
        val OV_BG_COLOR = longPreferencesKey("ov_bg_color")
        val OV_RADIUS_DP = intPreferencesKey("ov_radius_dp")
        val OV_SHOW_TEXT = booleanPreferencesKey("ov_show_text")
        val OV_SECURE = booleanPreferencesKey("ov_secure")

        // Language & Dialects
        val AUTO_DETECT_LANG = booleanPreferencesKey("lang_auto")
        val MANUAL_LANG = stringPreferencesKey("lang_manual")
        val CODE_SWITCH = booleanPreferencesKey("lang_code_switch")
        val DIARIZATION = booleanPreferencesKey("lang_diarization")
        val NON_SPEECH = booleanPreferencesKey("lang_non_speech")
        val SHOW_EVENT_TAGS = booleanPreferencesKey("lang_show_events")
        val DIALECT_ID = stringPreferencesKey("dialect_id")
        val CUSTOM_STYLE = stringPreferencesKey("custom_style")
        val FID_PROFANITY = booleanPreferencesKey("fid_profanity")
        val FID_NO_INVENT = booleanPreferencesKey("fid_no_invent")
        val FID_MEANING = booleanPreferencesKey("fid_meaning")
        val FID_NO_FORCE_MSA = booleanPreferencesKey("fid_no_force_msa")
        val FID_NAMES = booleanPreferencesKey("fid_names")
        val FID_PUNCT = booleanPreferencesKey("fid_punct")

        // Engines
        val ENG_SMART = booleanPreferencesKey("eng_smart")
        val ENG_ASR_PRI = stringPreferencesKey("eng_asr_pri")
        val ENG_ASR_FB = stringPreferencesKey("eng_asr_fb")
        val ENG_MT_PRI = stringPreferencesKey("eng_mt_pri")
        val ENG_MT_FB = stringPreferencesKey("eng_mt_fb")
        val ENG_TTS_PRI = stringPreferencesKey("eng_tts_pri")
        val ENG_TTS_FB = stringPreferencesKey("eng_tts_fb")

        // Privacy
        val SAVE_HISTORY = booleanPreferencesKey("priv_save_history")
        val ENABLE_CACHE = booleanPreferencesKey("priv_cache")
        val RETENTION_DAYS = intPreferencesKey("priv_retention_days")
    }

    val preferencesFlow: Flow<AppPreferencesState> = context.fayroozDataStore.data.map { p ->
        val mode = runCatching {
            DubbingMode.valueOf(p[Keys.DUBBING_MODE] ?: DubbingMode.SUBTITLE_ONLY.name)
        }.getOrDefault(DubbingMode.SUBTITLE_ONLY)

        AppPreferencesState(
            activePresetId = p[Keys.PRESET_ID] ?: OperatingPreset.SMART_AUTO.id,
            dsp = AudioDspSettings(
                sensitivity = p[Keys.SENSITIVITY] ?: 65,
                autoSensitivity = p[Keys.AUTO_SENSITIVITY] ?: true,
                digitalGainDb = p[Keys.DIGITAL_GAIN_DB] ?: 0f,
                voiceEnhancementEnabled = p[Keys.VOICE_ENHANCE] ?: true,
                noiseSuppressionEnabled = p[Keys.NOISE_SUPPRESS] ?: true,
                noiseSuppressionStrength = p[Keys.NOISE_STRENGTH] ?: 45,
                highPassFilterEnabled = p[Keys.HIGH_PASS] ?: true,
                preRollMs = p[Keys.PRE_ROLL_MS] ?: 200,
                hangoverMs = p[Keys.HANGOVER_MS] ?: 350,
                sampleRateHz = p[Keys.SAMPLE_RATE] ?: 16000
            ),
            chunkQueue = ChunkQueueSettings(
                chunkSizeMs = p[Keys.CHUNK_SIZE_MS] ?: 0,
                autoChunkSize = p[Keys.AUTO_CHUNK] ?: true,
                maxLatencyQueueMs = p[Keys.MAX_QUEUE_MS] ?: 0,
                autoLatencyQueue = p[Keys.AUTO_QUEUE] ?: true,
                dropOldestOnBackpressure = p[Keys.DROP_OLDEST] ?: true
            ),
            dubbing = DubbingSettings(
                mode = mode,
                muted = p[Keys.DUBBING_MUTED] ?: false,
                ttsProviderId = p[Keys.TTS_PROVIDER]?.trim()?.takeIf { it.isNotBlank() && it != "android_tts" } ?: "gemini-3.8-flash-tts",
                selectedVoiceName = p[Keys.TTS_VOICE]?.ifBlank { "Kore" } ?: "Kore",
                preferredGender = p[Keys.TTS_GENDER] ?: "auto",
                speechRate = p[Keys.TTS_RATE] ?: 1.05f,
                pitch = p[Keys.TTS_PITCH] ?: 1.0f,
                volume = p[Keys.TTS_VOLUME] ?: 0.9f,
                toneStyle = p[Keys.TTS_TONE] ?: "طبيعي"
            ),
            overlay = OverlaySettings(
                enabled = p[Keys.OV_ENABLED] ?: true,
                xPx = p[Keys.OV_X] ?: 40,
                yPx = p[Keys.OV_Y] ?: 180,
                widthDp = p[Keys.OV_W_DP] ?: 320,
                heightDp = p[Keys.OV_H_DP] ?: 86,
                backgroundOpacity = p[Keys.OV_OPACITY] ?: 0.78f,
                fontSizeSp = p[Keys.OV_FONT_SP] ?: 16f,
                textColorHex = p[Keys.OV_TEXT_COLOR] ?: 0xFFF0F9FF,
                backgroundColorHex = p[Keys.OV_BG_COLOR] ?: 0xFF060D1F,
                cornerRadiusDp = p[Keys.OV_RADIUS_DP] ?: 16,
                showText = p[Keys.OV_SHOW_TEXT] ?: true,
                secureFlag = p[Keys.OV_SECURE] ?: false
            ),
            language = LanguageSettings(
                autoDetectSource = p[Keys.AUTO_DETECT_LANG] ?: true,
                manualSourceLanguage = p[Keys.MANUAL_LANG] ?: "auto",
                codeSwitchingEnabled = p[Keys.CODE_SWITCH] ?: true,
                speakerDiarizationEnabled = p[Keys.DIARIZATION] ?: true,
                detectNonSpeechEvents = p[Keys.NON_SPEECH] ?: true,
                showNonSpeechTagsInSubtitle = p[Keys.SHOW_EVENT_TAGS] ?: true,
                selectedDialectId = p[Keys.DIALECT_ID] ?: "msa_modern",
                customStyleInstruction = p[Keys.CUSTOM_STYLE] ?: "",
                fidelity = TranslationFidelityRules(
                    preserveProfanityAndErrors = p[Keys.FID_PROFANITY] ?: true,
                    forbidInventingContent = p[Keys.FID_NO_INVENT] ?: true,
                    preserveSpeakerMeaning = p[Keys.FID_MEANING] ?: true,
                    neverForceMsaUnlessSelected = p[Keys.FID_NO_FORCE_MSA] ?: true,
                    preserveProperNames = p[Keys.FID_NAMES] ?: true,
                    smartPunctuation = p[Keys.FID_PUNCT] ?: true
                )
            ),
            engines = EngineSelectionSettings(
                smartAutoSelect = p[Keys.ENG_SMART] ?: true,
                primaryAsrId = p[Keys.ENG_ASR_PRI]?.trim()?.takeIf { it.isNotBlank() && !it.contains("_") } ?: "gemini-4-hydrogen",
                fallbackAsrId = p[Keys.ENG_ASR_FB]?.trim()?.takeIf { it.isNotBlank() && !it.contains("_") } ?: "gemini-helium",
                primaryTranslationId = p[Keys.ENG_MT_PRI]?.trim()?.takeIf { it.isNotBlank() && !it.contains("_") } ?: "gemini-4-hydrogen",
                fallbackTranslationId = p[Keys.ENG_MT_FB]?.trim()?.takeIf { it.isNotBlank() && !it.contains("_") } ?: "gemini-helium",
                primaryDubbingId = p[Keys.ENG_TTS_PRI]?.trim()?.takeIf { it.isNotBlank() && !it.contains("_") } ?: "gemini-3.8-flash-tts",
                fallbackDubbingId = p[Keys.ENG_TTS_FB]?.trim()?.takeIf { it.isNotBlank() && !it.contains("_") } ?: "gemini-3.8-flash-lite-tts"
            ),
            privacy = PrivacySettings(
                saveHistory = p[Keys.SAVE_HISTORY] ?: false,
                enableTranslationCache = p[Keys.ENABLE_CACHE] ?: true,
                retentionDays = p[Keys.RETENTION_DAYS] ?: 7
            )
        )
    }

    suspend fun updateDsp(dsp: AudioDspSettings) = context.fayroozDataStore.edit {
        it[Keys.SENSITIVITY] = dsp.sensitivity
        it[Keys.AUTO_SENSITIVITY] = dsp.autoSensitivity
        it[Keys.DIGITAL_GAIN_DB] = dsp.digitalGainDb
        it[Keys.VOICE_ENHANCE] = dsp.voiceEnhancementEnabled
        it[Keys.NOISE_SUPPRESS] = dsp.noiseSuppressionEnabled
        it[Keys.NOISE_STRENGTH] = dsp.noiseSuppressionStrength
        it[Keys.HIGH_PASS] = dsp.highPassFilterEnabled
        it[Keys.PRE_ROLL_MS] = dsp.preRollMs
        it[Keys.HANGOVER_MS] = dsp.hangoverMs
        it[Keys.SAMPLE_RATE] = dsp.sampleRateHz
    }

    suspend fun updateChunkQueue(cq: ChunkQueueSettings) = context.fayroozDataStore.edit {
        it[Keys.CHUNK_SIZE_MS] = cq.chunkSizeMs
        it[Keys.AUTO_CHUNK] = cq.autoChunkSize
        it[Keys.MAX_QUEUE_MS] = cq.maxLatencyQueueMs
        it[Keys.AUTO_QUEUE] = cq.autoLatencyQueue
        it[Keys.DROP_OLDEST] = cq.dropOldestOnBackpressure
    }

    suspend fun updateDubbing(d: DubbingSettings) = context.fayroozDataStore.edit {
        it[Keys.DUBBING_MODE] = d.mode.name
        it[Keys.DUBBING_MUTED] = d.muted
        it[Keys.TTS_PROVIDER] = d.ttsProviderId
        it[Keys.TTS_VOICE] = d.selectedVoiceName
        it[Keys.TTS_GENDER] = d.preferredGender
        it[Keys.TTS_RATE] = d.speechRate
        it[Keys.TTS_PITCH] = d.pitch
        it[Keys.TTS_VOLUME] = d.volume
        it[Keys.TTS_TONE] = d.toneStyle
    }

    suspend fun updateOverlay(ov: OverlaySettings) = context.fayroozDataStore.edit {
        it[Keys.OV_ENABLED] = ov.enabled
        it[Keys.OV_X] = ov.xPx
        it[Keys.OV_Y] = ov.yPx
        it[Keys.OV_W_DP] = ov.widthDp
        it[Keys.OV_H_DP] = ov.heightDp
        it[Keys.OV_OPACITY] = ov.backgroundOpacity
        it[Keys.OV_FONT_SP] = ov.fontSizeSp
        it[Keys.OV_TEXT_COLOR] = ov.textColorHex
        it[Keys.OV_BG_COLOR] = ov.backgroundColorHex
        it[Keys.OV_RADIUS_DP] = ov.cornerRadiusDp
        it[Keys.OV_SHOW_TEXT] = ov.showText
        it[Keys.OV_SECURE] = ov.secureFlag
    }

    suspend fun updateLanguage(lang: LanguageSettings) = context.fayroozDataStore.edit {
        it[Keys.AUTO_DETECT_LANG] = lang.autoDetectSource
        it[Keys.MANUAL_LANG] = lang.manualSourceLanguage
        it[Keys.CODE_SWITCH] = lang.codeSwitchingEnabled
        it[Keys.DIARIZATION] = lang.speakerDiarizationEnabled
        it[Keys.NON_SPEECH] = lang.detectNonSpeechEvents
        it[Keys.SHOW_EVENT_TAGS] = lang.showNonSpeechTagsInSubtitle
        it[Keys.DIALECT_ID] = lang.selectedDialectId
        it[Keys.CUSTOM_STYLE] = lang.customStyleInstruction
        it[Keys.FID_PROFANITY] = lang.fidelity.preserveProfanityAndErrors
        it[Keys.FID_NO_INVENT] = lang.fidelity.forbidInventingContent
        it[Keys.FID_MEANING] = lang.fidelity.preserveSpeakerMeaning
        it[Keys.FID_NO_FORCE_MSA] = lang.fidelity.neverForceMsaUnlessSelected
        it[Keys.FID_NAMES] = lang.fidelity.preserveProperNames
        it[Keys.FID_PUNCT] = lang.fidelity.smartPunctuation
    }

    suspend fun updateEngines(eng: EngineSelectionSettings) = context.fayroozDataStore.edit {
        it[Keys.ENG_SMART] = eng.smartAutoSelect
        it[Keys.ENG_ASR_PRI] = eng.primaryAsrId
        it[Keys.ENG_ASR_FB] = eng.fallbackAsrId
        it[Keys.ENG_MT_PRI] = eng.primaryTranslationId
        it[Keys.ENG_MT_FB] = eng.fallbackTranslationId
        it[Keys.ENG_TTS_PRI] = eng.primaryDubbingId
        it[Keys.ENG_TTS_FB] = eng.fallbackDubbingId
    }

    suspend fun updatePrivacy(priv: PrivacySettings) = context.fayroozDataStore.edit {
        it[Keys.SAVE_HISTORY] = priv.saveHistory
        it[Keys.ENABLE_CACHE] = priv.enableTranslationCache
        it[Keys.RETENTION_DAYS] = priv.retentionDays
    }

    suspend fun applyPreset(preset: OperatingPreset) = context.fayroozDataStore.edit {
        it[Keys.PRESET_ID] = preset.id
        it[Keys.SENSITIVITY] = preset.dsp.sensitivity
        it[Keys.AUTO_SENSITIVITY] = preset.dsp.autoSensitivity
        it[Keys.DIGITAL_GAIN_DB] = preset.dsp.digitalGainDb
        it[Keys.VOICE_ENHANCE] = preset.dsp.voiceEnhancementEnabled
        it[Keys.NOISE_SUPPRESS] = preset.dsp.noiseSuppressionEnabled
        it[Keys.NOISE_STRENGTH] = preset.dsp.noiseSuppressionStrength
        it[Keys.HIGH_PASS] = preset.dsp.highPassFilterEnabled
        it[Keys.PRE_ROLL_MS] = preset.dsp.preRollMs
        it[Keys.HANGOVER_MS] = preset.dsp.hangoverMs
        it[Keys.CHUNK_SIZE_MS] = preset.chunkQueue.chunkSizeMs
        it[Keys.AUTO_CHUNK] = preset.chunkQueue.autoChunkSize
        it[Keys.MAX_QUEUE_MS] = preset.chunkQueue.maxLatencyQueueMs
        it[Keys.AUTO_QUEUE] = preset.chunkQueue.autoLatencyQueue
        it[Keys.ENG_SMART] = preset.engines.smartAutoSelect
        it[Keys.ENG_ASR_PRI] = preset.engines.primaryAsrId
        it[Keys.ENG_ASR_FB] = preset.engines.fallbackAsrId
        it[Keys.ENG_MT_PRI] = preset.engines.primaryTranslationId
        it[Keys.ENG_MT_FB] = preset.engines.fallbackTranslationId
        it[Keys.ENG_TTS_PRI] = preset.engines.primaryDubbingId
        it[Keys.ENG_TTS_FB] = preset.engines.fallbackDubbingId
        it[Keys.DUBBING_MODE] = preset.dubbingMode.name
    }

    suspend fun resetAll() = context.fayroozDataStore.edit { it.clear() }
}
