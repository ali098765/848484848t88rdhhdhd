package com.example.core.model

/**
 * Gemini-only direct REST API catalog (personal BYOK key) plus built-in local DSP/event modules.
 * Defaults to the latest fast Gemini 4 generation model (`gemini-4-hydrogen`) for ASR & Translation,
 * with `gemini-helium` as fast refresh fallback, and dedicated neural TTS (`gemini-3.8-flash-tts`)
 * for native audio output.
 */
object ProviderCatalog {

    const val GEMINI_KEY_ID = "gemini_api"
    const val GEMINI_API_KEY_URL = "https://aistudio.google.com/app/apikey"

    const val DEFAULT_ASR_MODEL = "gemini-4-hydrogen"
    const val DEFAULT_ASR_FALLBACK_MODEL = "gemini-helium"
    const val DEFAULT_TRANSLATION_MODEL = "gemini-4-hydrogen"
    const val DEFAULT_TRANSLATION_FALLBACK_MODEL = "gemini-helium"
    const val DEFAULT_TTS_MODEL = "gemini-3.8-flash-tts"
    const val DEFAULT_TTS_FALLBACK_MODEL = "gemini-3.8-flash-lite-tts"

    val geminiVoices: List<GeminiVoiceDescriptor> = listOf(
        GeminiVoiceDescriptor("Kore", "كوري (متوازن وواضح)", "ناعم وطبيعي"),
        GeminiVoiceDescriptor("Zephyr", "زفير (مشرق)", "حيوي وسلس"),
        GeminiVoiceDescriptor("Puck", "باك (نشط)", "سريع ومرح"),
        GeminiVoiceDescriptor("Charon", "شارون (عميق)", "هادئ ورزين"),
        GeminiVoiceDescriptor("Fenrir", "فنرير (قوي)", "درامي وحازم"),
        GeminiVoiceDescriptor("Aoede", "أويدي (معبّر)", "دافئ وواضح"),
        GeminiVoiceDescriptor("Leda", "ليدا (هادئ)", "لطيف ومريح"),
        GeminiVoiceDescriptor("Orus", "أوروس (رسمي)", "وثائقي متزن")
    )

    val providers: List<ProviderDescriptor> = listOf(
        ProviderDescriptor(
            id = "gemini-4-hydrogen",
            name = "Gemini 4 Hydrogen (الافتراضي)",
            vendor = "Google Gemini API — جيل Gemini 4",
            roles = setOf(EngineRole.ASR, EngineRole.TRANSLATION),
            pricingTier = PricingTier.FREE_TIER_LIMITED,
            freeQuotaAr = "الخيار الافتراضي — يدعم الحصة المجانية في AI Studio",
            paidRateAr = "حسب استهلاك حسابك في AI Studio / Cloud",
            requiresApiKey = true,
            supportsStreaming = true,
            supportsDiarization = true,
            supportsArabicDialects = true,
            location = ProcessingLocation.GEMINI_DIRECT_BYOK,
            latencyScore = 95,
            accuracyScore = 98,
            lowEndDeviceFriendly = true,
            notesAr = "أحدث موديل سريع من جيل Gemini 4 للترجمة الفورية والتعرف الصوتي بـ 20 لهجة عربية."
        ),
        ProviderDescriptor(
            id = "gemini-helium",
            name = "Gemini Helium (Gemini 4 السريع)",
            vendor = "Google Gemini API — جيل Gemini 4",
            roles = setOf(EngineRole.ASR, EngineRole.TRANSLATION),
            pricingTier = PricingTier.FREE_TIER_LIMITED,
            freeQuotaAr = "الاحتياطي السريع من جيل Gemini 4 للأحمال العالية",
            paidRateAr = "اقتصادي ومخصص للاستجابة السريعة",
            requiresApiKey = true,
            supportsStreaming = true,
            supportsDiarization = true,
            supportsArabicDialects = true,
            location = ProcessingLocation.GEMINI_DIRECT_BYOK,
            latencyScore = 97,
            accuracyScore = 96,
            lowEndDeviceFriendly = true,
            notesAr = "نسخة محدثة سريعة من Gemini 4 Hydrogen مثالية للترجمة المتواصلة بأقل تأخير."
        ),
        ProviderDescriptor(
            id = "gemini-3.8-flash",
            name = "Gemini 3.8 Flash",
            vendor = "Google Gemini API (مباشر)",
            roles = setOf(EngineRole.ASR, EngineRole.TRANSLATION),
            pricingTier = PricingTier.FREE_TIER_LIMITED,
            freeQuotaAr = "بديل متوافق في حال عدم تفعيل Gemini 4 على المفتاح",
            paidRateAr = "اقتصادي ومتوازن للجلسات الطويلة",
            requiresApiKey = true,
            supportsStreaming = true,
            supportsDiarization = true,
            supportsArabicDialects = true,
            location = ProcessingLocation.GEMINI_DIRECT_BYOK,
            latencyScore = 94,
            accuracyScore = 94,
            lowEndDeviceFriendly = true,
            notesAr = "بديل متوازن ومستقر بين سرعة الاستجابة ودقة الترجمة."
        ),
        ProviderDescriptor(
            id = "gemini-3.5-flash-lite",
            name = "Gemini 3.5 Flash-Lite",
            vendor = "Google Gemini API (مباشر)",
            roles = setOf(EngineRole.ASR, EngineRole.TRANSLATION),
            pricingTier = PricingTier.FREE_TIER_LIMITED,
            freeQuotaAr = "بديل خفيف وسريع جداً ومناسب للحصص المجانية",
            paidRateAr = "الأقل تكلفة عند الترقية",
            requiresApiKey = true,
            supportsStreaming = true,
            supportsDiarization = false,
            supportsArabicDialects = true,
            location = ProcessingLocation.GEMINI_DIRECT_BYOK,
            latencyScore = 98,
            accuracyScore = 89,
            lowEndDeviceFriendly = true,
            notesAr = "أعلى سرعة وأقل استهلاك للحصة للكلام السريع وأقل تأخير."
        ),
        ProviderDescriptor(
            id = "gemini-3.8-flash-tts",
            name = "Gemini 3.8 Flash TTS (دبلجة افتراضية)",
            vendor = "Google Gemini API (مباشر)",
            roles = setOf(EngineRole.DUBBING),
            pricingTier = PricingTier.FREE_TIER_LIMITED,
            freeQuotaAr = "موديل إخراج الصوت المخصص بمفتاح Gemini الشخصي",
            paidRateAr = "حسب استهلاك التوكن الصوتي في حسابك",
            requiresApiKey = true,
            supportsStreaming = false,
            supportsArabicDialects = true,
            location = ProcessingLocation.GEMINI_DIRECT_BYOK,
            latencyScore = 91,
            accuracyScore = 96,
            lowEndDeviceFriendly = true,
            notesAr = "موديل توليد الصوت العصبي المخصص (Gemini 4 Hydrogen لا يُخرج صوتاً خاماً عبر REST)."
        ),
        ProviderDescriptor(
            id = "gemini-3.8-flash-lite-tts",
            name = "Gemini 3.8 Flash-Lite TTS",
            vendor = "Google Gemini API (مباشر)",
            roles = setOf(EngineRole.DUBBING),
            pricingTier = PricingTier.FREE_TIER_LIMITED,
            freeQuotaAr = "بديل دبلجة سريع واقتصادي بمفتاح Gemini الشخصي",
            paidRateAr = "اقتصادي للجلسات الطويلة",
            requiresApiKey = true,
            supportsStreaming = false,
            supportsArabicDialects = true,
            location = ProcessingLocation.GEMINI_DIRECT_BYOK,
            latencyScore = 96,
            accuracyScore = 90,
            lowEndDeviceFriendly = true,
            notesAr = "المحرك الاحتياطي السريع للدبلجة الصوتية الفورية."
        ),
        ProviderDescriptor(
            id = "silero_vad_dsp",
            name = "Fayrooz DSP + Adaptive VAD",
            vendor = "معالجة محلية مدمجة",
            roles = setOf(EngineRole.VAD),
            pricingTier = PricingTier.FREE_LOCAL,
            freeQuotaAr = "مجاني ومدمج داخل التطبيق",
            paidRateAr = "مجاني",
            requiresApiKey = false,
            supportsStreaming = true,
            location = ProcessingLocation.ON_DEVICE,
            latencyScore = 99,
            accuracyScore = 88,
            lowEndDeviceFriendly = true,
            notesAr = "يفصل الحساسية (0–100) عن التضخيم مع Pre-Roll وHangover."
        ),
        ProviderDescriptor(
            id = "yamnet_events",
            name = "Acoustic Event Detector",
            vendor = "معالجة محلية مدمجة",
            roles = setOf(EngineRole.AUDIO_EVENTS),
            pricingTier = PricingTier.FREE_LOCAL,
            freeQuotaAr = "مجاني ومدمج محلياً",
            paidRateAr = "مجاني",
            requiresApiKey = false,
            supportsStreaming = true,
            location = ProcessingLocation.ON_DEVICE,
            latencyScore = 93,
            accuracyScore = 82,
            lowEndDeviceFriendly = true,
            notesAr = "يميز الصمت والضحك والصراخ والموسيقى والمؤثرات الصوتية."
        )
    )

    fun findById(id: String): ProviderDescriptor? = providers.firstOrNull { it.id == id }

    /**
     * Returns catalog descriptor or builds a dynamic descriptor for any custom / API-fetched model ID.
     */
    fun findOrCustom(id: String, role: EngineRole): ProviderDescriptor {
        findById(id)?.let { return it }
        val cleanId = id.trim().removePrefix("models/")
        return ProviderDescriptor(
            id = cleanId,
            name = "$cleanId (مخصّص)",
            vendor = "Google Gemini API — حسابك الشخصي",
            roles = setOf(role),
            pricingTier = PricingTier.FREE_TIER_LIMITED,
            freeQuotaAr = "تم اختياره يدوياً أو جلبه من قائمة موديلات حسابك",
            paidRateAr = "حسب باقة حسابك في Google AI Studio",
            requiresApiKey = true,
            supportsStreaming = role != EngineRole.DUBBING,
            supportsDiarization = role != EngineRole.DUBBING,
            supportsArabicDialects = true,
            location = ProcessingLocation.GEMINI_DIRECT_BYOK,
            latencyScore = 92,
            accuracyScore = 92,
            lowEndDeviceFriendly = true,
            notesAr = "موديل مخصص تم تحديده من قائمة الحساب أو بالإدخال اليدوي."
        )
    }

    fun byRole(role: EngineRole): List<ProviderDescriptor> =
        providers.filter { role in it.roles }
}
