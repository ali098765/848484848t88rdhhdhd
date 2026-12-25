# Fayrooz AI — Real-Time System Audio Translation & Dubbing (Android)

تطبيق Android أصيل (Kotlin + Jetpack Compose + Material 3 RTL) للترجمة الفورية من **صوت النظام فقط** إلى اللغة العربية (الفصحى + **20 لهجة عربية**)، مع نافذة عائمة مقيدة بسطرين كحد أقصى دون نقاط (`...`)، ودبلجة صوتية مستقلة تقرأ النص المترجم فقط.

## أبرز المميزات المنفذة
- **التقاط صوت النظام فقط (`AudioPlaybackCapture` + `MediaProjection`)**:
  - لا يستخدم الميكروفون كمصدر ترجمة.
  - يستثني صوت التطبيق نفسه عبر `excludeUid(Process.myUid())` لمنع التغذية الراجعة الصوتية.
  - يعمل داخل `ForegroundService` بنوع `mediaProjection` متوافق مع Android 14+.
- **معالجة صوتية مفصولة (DSP)**:
  - فصل كامل بين **Audio Sensitivity (0–100)** (عتبة VAD للهمس والكلام الهادئ) وبين **Digital Gain (dB)**.
  - مخزن **Pre-Roll** و**Hangover Timer** لمنع قص بدايات ونهايات الكلمات.
  - عزل ضوضاء ومرشح High-Pass قابلان للتعديل بشكل مستقل.
- **حجم الدفعة والطابور (الافتراضي `0`)**:
  - `Chunk Size = 0` يعني أقل حجم عملي مدعوم (`20ms` / حد الجهاز الأدنى) وليس صوتاً فارغاً.
  - `Maximum Latency Queue = 0` يعني أقل طابور عملي (إطار نشط واحد مع سياسة `Drop-Oldest`).
- **محركات الذكاء الاصطناعي وتعدد المزودين**:
  - مدمج مباشرة عبر **Firebase AI Logic** (دون الحاجة لمفتاح API): `gemini-4-hydrogen` (`ThinkingLevel.LOW`) مع تحويل تلقائي عند الأعطال العابرة إلى `gemini-3.5-flash-lite` (`ThinkingLevel.MINIMAL`).
  - دعم مفاتيح المستخدم **BYOK** المشفرة محلياً عبر **Android Keystore (AES-256-GCM)** مع اختبار اتصال فعلي لكل من: OpenAI، Deepgram، AssemblyAI، Groq، Azure Speech، ElevenLabs، أو خادم خاص (`WhisperLiveKit` / `Faster-Whisper` / `Parakeet` / `Sherpa-ONNX` / `Vosk`).
  - **شفافية التكلفة**: توضيح المجاني مقابل المدفوع صراحةً لكل مزود (امتلاك API Key لا يعني أن الخدمة مجانية تلقائياً).
- **اللهجات العربية (الفصحى + 20 لهجة)** مع قواميس مدمجة + قاموس شخصي وتقني + قواعد أمانة صارمة (عدم حذف الشتائم/الأخطاء، عدم اختراع كلام، عدم التحويل للفصحى إلا عند اختيارها).
- **النافذة العائمة (سطران كحد أقصى دون `...`)**:
  - سحب من المنتصف، تغيير العرض والارتفاع من الزاوية/الحواف، شفافية 0–100%، ألوان وخط وحواف قابلة للتخصيص، حفظ تلقائي في `DataStore`، وخيار `FLAG_SECURE`.
- **الدبلجة الصوتية المستقلة**:
  - تقرأ النص العربي المترجم المستقر فقط عبر `DubbingQueueController` مع إلغاء الجمل القديمة (`TTL`) وزر كتم فوري يبقي الترجمة مستمرة.
- **مراقبة الأداء والتشخيص والسجل والخصوصية + 10 أوضاع تشغيل جاهزة**.

## إضافة مزود جديد (Extensible Plug-in Pattern)
1. أضف وصف المزود داخل `ProviderCatalog.kt` (`EngineRole`, `PricingTier`, `freeQuotaAr`, `paidRateAr`, `location`, `supportsStreaming`).
2. نفّذ الواجهة المناسبة من `ProviderInterfaces.kt` (`SpeechRecognitionProvider`, `TranslationProvider`, `DubbingTtsProvider`).
3. أضف مسار اختبار المفتاح داخل `ExternalProviderClient.testApiKey(...)` في `ExternalProviderClients.kt`.

## القيود التقنية المعروفة (Android & APIs)
- التطبيقات المحمية بـ DRM أو `ALLOW_CAPTURE_BY_NONE` (مثل Netflix والمكالمات والبنوك) يمنع Android التقاط صوتها أمنياً.
- منذ Android 14: موافقة `MediaProjection` أحادية الاستخدام ويجب طلبها عند كل جلسة جديدة.
- يتطلب `AudioPlaybackCapture` نظام Android 10 (API 29) فأعلى.
- صلاحية `RECORD_AUDIO` مطلوبة تقنياً لإنشاء `AudioPlaybackCaptureConfiguration` لكنها لا تُستخدم لفتح الميكروفون كمصدر للترجمة.
- اختبار التقاط صوت التطبيقات الأخرى الفعلي وقيود بطارية الشركات المصنعة يتطلب جهاز Android حقيقياً.

## البناء والاختبار
```bash
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug
```

## تحميل APK عبر GitHub Actions
يحتوي المشروع على ملف `.github/workflows/build.yml` يعمل تلقائياً عند كل `push` أو يدوياً عبر `workflow_dispatch`، وبعد انتهاء البناء يمكنك تحميل **`app-debug.apk`** من تبويب **Actions → Artifacts → fayrooz-ai-debug-apk**.
