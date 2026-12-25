package com.example.core.model

enum class EngineRole(val labelAr: String) {
    ASR("التعرف الصوتي (ASR)"),
    TRANSLATION("الترجمة الذكية"),
    DUBBING("الدبلجة الصوتية (TTS)"),
    VAD("كشف النشاط الصوتي (VAD)"),
    AUDIO_EVENTS("الأصوات غير الكلامية")
}

enum class PricingTier(val labelAr: String) {
    FREE_LOCAL("مجاني محلياً"),
    FREE_TIER_LIMITED("حصة مجانية محدودة"),
    FREE_CREDIT("رصيد تجريبي مجاني"),
    PAID_REQUIRED("يتطلب دفعاً")
}

enum class ProcessingLocation(val labelAr: String) {
    ON_DEVICE("على الجهاز فقط"),
    CLOUD_FIREBASE("سحابي (Firebase AI Logic)"),
    CLOUD_BYOK("سحابي (مفتاحك BYOK)"),
    SELF_HOSTED("خادمك الخاص (WebSocket)")
}

data class ProviderDescriptor(
    val id: String,
    val name: String,
    val vendor: String,
    val roles: Set<EngineRole>,
    val pricingTier: PricingTier,
    val freeQuotaAr: String,
    val paidRateAr: String,
    val requiresApiKey: Boolean,
    val requiresEndpoint: Boolean = false,
    val supportsStreaming: Boolean,
    val supportsDiarization: Boolean = false,
    val supportsArabicDialects: Boolean = false,
    val location: ProcessingLocation,
    val latencyScore: Int, // 1..100 (higher = faster)
    val accuracyScore: Int, // 1..100 (higher = more accurate)
    val lowEndDeviceFriendly: Boolean,
    val notesAr: String,
    val defaultEndpoint: String = ""
)

data class DialectInfo(
    val id: String,
    val nameAr: String,
    val regionAr: String,
    val styleTag: String,
    val sampleStyleAr: String,
    val builtinGlossary: Map<String, String>
)

data class AudioDspSettings(
    val sensitivity: Int = 65, // 0..100 (VAD threshold sensitivity, NOT gain!)
    val autoSensitivity: Boolean = true,
    val digitalGainDb: Float = 0f, // -6..+18 dB (independent amplification!)
    val voiceEnhancementEnabled: Boolean = true,
    val noiseSuppressionEnabled: Boolean = true,
    val noiseSuppressionStrength: Int = 45, // 0..100
    val highPassFilterEnabled: Boolean = true,
    val preRollMs: Int = 200, // Prevents clipping word starts
    val hangoverMs: Int = 350, // Prevents clipping word endings
    val sampleRateHz: Int = 16000
)

data class ChunkQueueSettings(
    val chunkSizeMs: Int = 0, // 0 = smallest practical supported frame (20ms / minBuffer)
    val autoChunkSize: Boolean = true,
    val maxLatencyQueueMs: Int = 0, // 0 = minimum practical queue (single active frame)
    val autoLatencyQueue: Boolean = true,
    val dropOldestOnBackpressure: Boolean = true,
    val duplicateSuppressionWindowMs: Long = 3500L
)

enum class DubbingMode(val labelAr: String) {
    SUBTITLE_ONLY("الترجمة النصية فقط"),
    SUBTITLE_AND_DUBBING("الترجمة النصية مع الدبلجة")
}

data class DubbingSettings(
    val mode: DubbingMode = DubbingMode.SUBTITLE_ONLY,
    val muted: Boolean = false,
    val ttsProviderId: String = "android_tts",
    val selectedVoiceName: String = "",
    val preferredGender: String = "auto", // auto, male, female
    val speechRate: Float = 1.05f,
    val pitch: Float = 1.0f,
    val volume: Float = 0.9f,
    val toneStyle: String = "طبيعي",
    val speakerVoices: Map<String, String> = emptyMap(),
    val maxSegmentTtlMs: Long = 6000L
)

data class OverlaySettings(
    val enabled: Boolean = true,
    val xPx: Int = 40,
    val yPx: Int = 180,
    val widthDp: Int = 320,
    val heightDp: Int = 86,
    val backgroundOpacity: Float = 0.78f, // 0..1 (0..100%)
    val fontSizeSp: Float = 16f,
    val textColorHex: Long = 0xFFF0F9FF,
    val backgroundColorHex: Long = 0xFF060D1F,
    val cornerRadiusDp: Int = 16,
    val showText: Boolean = true,
    val secureFlag: Boolean = false
)

data class TranslationFidelityRules(
    val preserveProfanityAndErrors: Boolean = true,
    val forbidInventingContent: Boolean = true,
    val preserveSpeakerMeaning: Boolean = true,
    val neverForceMsaUnlessSelected: Boolean = true,
    val preserveProperNames: Boolean = true,
    val smartPunctuation: Boolean = true
)

data class LanguageSettings(
    val autoDetectSource: Boolean = true,
    val manualSourceLanguage: String = "auto",
    val codeSwitchingEnabled: Boolean = true,
    val speakerDiarizationEnabled: Boolean = true,
    val detectNonSpeechEvents: Boolean = true,
    val showNonSpeechTagsInSubtitle: Boolean = true,
    val selectedDialectId: String = "msa_modern",
    val customStyleInstruction: String = "",
    val fidelity: TranslationFidelityRules = TranslationFidelityRules()
)

data class EngineSelectionSettings(
    val smartAutoSelect: Boolean = true,
    val primaryAsrId: String = "gemini_live",
    val fallbackAsrId: String = "deepgram_nova3",
    val primaryTranslationId: String = "gemini_hydrogen",
    val fallbackTranslationId: String = "gemini_flash_lite",
    val primaryDubbingId: String = "android_tts",
    val fallbackDubbingId: String = "gemini_tts"
)

data class PrivacySettings(
    val saveHistory: Boolean = false,
    val enableTranslationCache: Boolean = true,
    val retentionDays: Int = 7,
    val storeRawAudioNever: Boolean = true
)

enum class OperatingPreset(
    val id: String,
    val titleAr: String,
    val descAr: String,
    val dsp: AudioDspSettings,
    val chunkQueue: ChunkQueueSettings,
    val engines: EngineSelectionSettings,
    val dubbingMode: DubbingMode
) {
    LOWEST_LATENCY(
        "lowest_latency",
        "أقل تأخير",
        "أسرع استجابة ممكنة للترجمة الحية (Chunk=0, Queue=0)",
        AudioDspSettings(sensitivity = 68, autoSensitivity = false, noiseSuppressionEnabled = true, preRollMs = 160, hangoverMs = 240),
        ChunkQueueSettings(chunkSizeMs = 0, autoChunkSize = false, maxLatencyQueueMs = 0, autoLatencyQueue = false),
        EngineSelectionSettings(smartAutoSelect = false, primaryAsrId = "gemini_live", fallbackAsrId = "deepgram_nova3", primaryTranslationId = "gemini_flash_lite", fallbackTranslationId = "gemini_hydrogen"),
        DubbingMode.SUBTITLE_ONLY
    ),
    HIGHEST_ACCURACY(
        "highest_accuracy",
        "أعلى دقة",
        "سياق أوسع وتدقيق أعلى للجمل واللهجات",
        AudioDspSettings(sensitivity = 60, autoSensitivity = true, noiseSuppressionEnabled = true, noiseSuppressionStrength = 55, preRollMs = 240, hangoverMs = 450),
        ChunkQueueSettings(chunkSizeMs = 120, autoChunkSize = true, maxLatencyQueueMs = 800, autoLatencyQueue = true),
        EngineSelectionSettings(smartAutoSelect = false, primaryAsrId = "gemini_transcribe_live", fallbackAsrId = "openai_live_transcribe", primaryTranslationId = "gemini_hydrogen", fallbackTranslationId = "gemini_flash_lite"),
        DubbingMode.SUBTITLE_ONLY
    ),
    MOVIES(
        "movies",
        "وضع الأفلام",
        "دبلجة متزامنة وحساس للهمس مع وصف الأحداث الصوتية",
        AudioDspSettings(sensitivity = 78, autoSensitivity = true, digitalGainDb = 3f, voiceEnhancementEnabled = true, noiseSuppressionEnabled = true, preRollMs = 220, hangoverMs = 400),
        ChunkQueueSettings(chunkSizeMs = 40, autoChunkSize = true, maxLatencyQueueMs = 250, autoLatencyQueue = true),
        EngineSelectionSettings(smartAutoSelect = true, primaryAsrId = "gemini_live", fallbackAsrId = "gemini_transcribe_live", primaryTranslationId = "gemini_hydrogen", fallbackTranslationId = "gemini_flash_lite"),
        DubbingMode.SUBTITLE_AND_DUBBING
    ),
    DIALOGUE(
        "dialogue",
        "وضع الحوار",
        "تمييز المتحدثين والحفاظ على تسلسل المحادثة",
        AudioDspSettings(sensitivity = 70, autoSensitivity = true, noiseSuppressionEnabled = true, preRollMs = 200, hangoverMs = 350),
        ChunkQueueSettings(chunkSizeMs = 20, autoChunkSize = true, maxLatencyQueueMs = 150, autoLatencyQueue = true),
        EngineSelectionSettings(smartAutoSelect = true, primaryAsrId = "assemblyai_streaming", fallbackAsrId = "gemini_live", primaryTranslationId = "gemini_hydrogen", fallbackTranslationId = "gemini_flash_lite"),
        DubbingMode.SUBTITLE_AND_DUBBING
    ),
    FAST_SPEECH(
        "fast_speech",
        "الكلام السريع",
        "دفعات قصيرة وطابور مانع للتراكم لمواكبة السرعة",
        AudioDspSettings(sensitivity = 66, autoSensitivity = false, preRollMs = 160, hangoverMs = 200),
        ChunkQueueSettings(chunkSizeMs = 0, autoChunkSize = false, maxLatencyQueueMs = 0, autoLatencyQueue = false),
        EngineSelectionSettings(smartAutoSelect = true, primaryAsrId = "gemini_live", fallbackAsrId = "deepgram_nova3", primaryTranslationId = "gemini_flash_lite", fallbackTranslationId = "gemini_hydrogen"),
        DubbingMode.SUBTITLE_ONLY
    ),
    QUIET_SPEECH(
        "quiet_speech",
        "الكلام الهادئ والهمس",
        "حساسية قصوى لالتقاط الهمس مع تضخيم آمن محكوم بمحدد",
        AudioDspSettings(sensitivity = 94, autoSensitivity = false, digitalGainDb = 8f, voiceEnhancementEnabled = true, noiseSuppressionEnabled = true, noiseSuppressionStrength = 35, preRollMs = 260, hangoverMs = 500),
        ChunkQueueSettings(chunkSizeMs = 40, autoChunkSize = true, maxLatencyQueueMs = 200, autoLatencyQueue = true),
        EngineSelectionSettings(smartAutoSelect = true, primaryAsrId = "gemini_transcribe_live", fallbackAsrId = "gemini_live", primaryTranslationId = "gemini_hydrogen", fallbackTranslationId = "gemini_flash_lite"),
        DubbingMode.SUBTITLE_ONLY
    ),
    NOISY(
        "noisy",
        "وضع الضوضاء",
        "عزل ضوضاء قوي ومرشح ترددات عالية لمنع الضجيج",
        AudioDspSettings(sensitivity = 52, autoSensitivity = true, digitalGainDb = 1.5f, voiceEnhancementEnabled = true, noiseSuppressionEnabled = true, noiseSuppressionStrength = 85, highPassFilterEnabled = true, preRollMs = 200, hangoverMs = 300),
        ChunkQueueSettings(chunkSizeMs = 60, autoChunkSize = true, maxLatencyQueueMs = 300, autoLatencyQueue = true),
        EngineSelectionSettings(smartAutoSelect = true, primaryAsrId = "deepgram_nova3", fallbackAsrId = "gemini_live", primaryTranslationId = "gemini_hydrogen", fallbackTranslationId = "gemini_flash_lite"),
        DubbingMode.SUBTITLE_ONLY
    ),
    DATA_SAVER(
        "data_saver",
        "توفير الإنترنت",
        "بوابة VAD مشددة ودفعات أكبر لخفض استهلاك البيانات",
        AudioDspSettings(sensitivity = 48, autoSensitivity = false, noiseSuppressionEnabled = true, noiseSuppressionStrength = 65, preRollMs = 180, hangoverMs = 260),
        ChunkQueueSettings(chunkSizeMs = 250, autoChunkSize = false, maxLatencyQueueMs = 1000, autoLatencyQueue = true),
        EngineSelectionSettings(smartAutoSelect = false, primaryAsrId = "groq_whisper_turbo", fallbackAsrId = "vosk_local", primaryTranslationId = "gemini_flash_lite", fallbackTranslationId = "gemini_hydrogen"),
        DubbingMode.SUBTITLE_ONLY
    ),
    LOCAL_ONLY(
        "local_only",
        "المعالجة المحلية",
        "أولوية كاملة للمحركات التي تعمل على الجهاز دون إنترنت",
        AudioDspSettings(sensitivity = 68, autoSensitivity = true, noiseSuppressionEnabled = true, preRollMs = 200, hangoverMs = 350),
        ChunkQueueSettings(chunkSizeMs = 0, autoChunkSize = true, maxLatencyQueueMs = 0, autoLatencyQueue = true),
        EngineSelectionSettings(smartAutoSelect = false, primaryAsrId = "sherpa_zipformer", fallbackAsrId = "vosk_local", primaryTranslationId = "local_glossary_fallback", fallbackTranslationId = "gemini_flash_lite", primaryDubbingId = "android_tts", fallbackDubbingId = "android_tts"),
        DubbingMode.SUBTITLE_AND_DUBBING
    ),
    SMART_AUTO(
        "smart_auto",
        "التلقائي الذكي",
        "يختار المحرك والعتبة والطابور تلقائياً حسب الشبكة والجهاز",
        AudioDspSettings(),
        ChunkQueueSettings(),
        EngineSelectionSettings(smartAutoSelect = true),
        DubbingMode.SUBTITLE_ONLY
    )
}

enum class SessionStatus(val labelAr: String) {
    IDLE("جاهز للتشغيل"),
    REQUESTING_PERMISSION("بانتظار الصلاحيات"),
    CONNECTING("جارٍ الاتصال بالمحرك"),
    CAPTURING("يلتقط صوت النظام"),
    RECONNECTING("إعادة اتصال تلقائية"),
    AUDIO_PAUSED("توقف مصدر الصوت"),
    PROJECTION_LOST("تم سحب صلاحية الالتقاط"),
    ERROR("خطأ يحتاج مراجعة")
}

enum class AudioEventType(val labelAr: String) {
    SPEECH("كلام"),
    LAUGHTER("ضحك"),
    SCREAMING("صراخ"),
    CRYING("بكاء"),
    MUSIC("موسيقى"),
    SFX("مؤثرات صوتية"),
    AMBIENT("أصوات محيطة"),
    SILENCE("صمت")
}

data class TranscriptSegment(
    val id: String,
    val sequenceId: Long,
    val sourceText: String,
    val translatedText: String,
    val detectedLanguage: String = "تلقائي",
    val speakerLabel: String? = null,
    val eventTag: AudioEventType? = null,
    val isPartial: Boolean = false,
    val timestampMs: Long = System.currentTimeMillis(),
    val latencyMs: Long = 0L
)

data class ApiKeyEntry(
    val providerId: String,
    val maskedKey: String,
    val customEndpoint: String = "",
    val lastTestStatus: String = "غير مختبر",
    val lastTestLatencyMs: Long? = null,
    val isValid: Boolean? = null,
    val updatedAtMs: Long = System.currentTimeMillis()
)

data class SelfDiagnosisItem(
    val titleAr: String,
    val severity: String, // ok, warn, critical
    val detailAr: String,
    val recommendationAr: String
)

data class PerformanceSnapshot(
    val captureLatencyMs: Long = 0L,
    val asrLatencyMs: Long = 0L,
    val translationLatencyMs: Long = 0L,
    val displayLatencyMs: Long = 0L,
    val dubbingLatencyMs: Long = 0L,
    val avgLatencyMs: Long = 0L,
    val p95LatencyMs: Long = 0L,
    val wordsPerMinute: Float = 0f,
    val recognitionFailureRatePct: Float = 0f,
    val duplicateCount: Int = 0,
    val droppedFrames: Long = 0L,
    val queueDepth: Int = 0,
    val ramUsedMb: Long = 0L,
    val ramMaxMb: Long = 0L,
    val cpuLoadPct: Float = 0f,
    val batteryLevelPct: Int = 0,
    val batteryTempC: Float = 0f,
    val networkBytesSent: Long = 0L,
    val networkBytesReceived: Long = 0L,
    val apiCallsCount: Int = 0,
    val estimatedCostUsd: Double = 0.0,
    val audioLevelRms: Float = 0f,
    val isSpeechDetected: Boolean = false,
    val currentEvent: AudioEventType = AudioEventType.SILENCE,
    val activeEngineLabel: String = "Gemini Live / Hydrogen",
    val diagnosis: List<SelfDiagnosisItem> = emptyList()
)

data class EngineComparisonResult(
    val providerId: String,
    val providerName: String,
    val translatedOutput: String,
    val latencyMs: Long,
    val error: String? = null
)

data class DiagnosticLogItem(
    val id: Long = 0,
    val level: String,
    val tag: String,
    val message: String,
    val timestampMs: Long = System.currentTimeMillis()
)

data class GlossaryTermItem(
    val id: Long = 0,
    val sourceTerm: String,
    val targetTerm: String,
    val dialectId: String, // "global" or specific dialect
    val category: String = "شخصي"
)

data class HistoryItem(
    val id: Long = 0,
    val sourceText: String,
    val translatedText: String,
    val dialectId: String,
    val detectedLanguage: String,
    val engineName: String,
    val latencyMs: Long,
    val timestampMs: Long = System.currentTimeMillis()
)
