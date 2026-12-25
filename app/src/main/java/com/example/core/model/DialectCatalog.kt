package com.example.core.model

/**
 * Full catalog of Modern Standard Arabic styles + ALL 20 requested Arabic dialects,
 * each with a built-in idiom glossary and strict translation fidelity prompt builder.
 */
object DialectCatalog {

    val allDialects: List<DialectInfo> = listOf(
        DialectInfo(
            "msa_modern", "الفصحى الإعلامية", "العالم العربي", "فصحى",
            "لغة إخبارية واضحة وسلسة تناسب البرامج والوثائقيات.",
            mapOf("by the way" to "بالمناسبة", "never mind" to "لا بأس", "no way" to "مستحيل")
        ),
        DialectInfo(
            "msa_simple", "الفصحى المبسطة", "العالم العربي", "فصحى",
            "عربية فصيحة قريبة من الفهم اليومي السريع دون تكلف.",
            mapOf("hang on" to "انتظر لحظة", "makes sense" to "هذا منطقي")
        ),
        DialectInfo(
            "msa_literary", "الفصحى الأدبية", "العالم العربي", "فصحى",
            "أسلوب بلاغي راقٍ للأعمال الدرامية والتاريخية والكتب.",
            mapOf("farewell" to "وداعاً", "destiny" to "القدر")
        ),
        DialectInfo(
            "iraqi", "العراقية", "العراق", "عامية عراقية",
            "شبيك؟ ماكو شي، هسة راح يجي.",
            mapOf("what's up" to "شكو ماكو", "now" to "هسة", "nothing" to "ماكو شي", "very good" to "خوش")
        ),
        DialectInfo(
            "kuwaiti", "الكويتية", "الخليج", "عامية كويتية",
            "شالسالفة؟ وايد زين، صج والله.",
            mapOf("what happened" to "شالسالفة", "very" to "وايد", "really" to "صج", "now" to "الحين")
        ),
        DialectInfo(
            "emirati", "الإماراتية", "الخليج", "عامية إماراتية",
            "شحالك؟ وايد زين، فديتك.",
            mapOf("how are you" to "شحالك", "very" to "وايد", "yes" to "هي", "let's go" to "يلا نروح")
        ),
        DialectInfo(
            "bahraini", "البحرينية", "الخليج", "عامية بحرينية",
            "شخبارك؟ وايد حلو، صج ما ينصدق.",
            mapOf("how are you" to "شخبارك", "really" to "صج", "good" to "زين", "quickly" to "بسرعة")
        ),
        DialectInfo(
            "qatari", "القطرية", "الخليج", "عامية قطرية",
            "شلونك؟ واجد زين، ما عليه.",
            mapOf("how are you" to "شلونك", "very" to "واجد", "no problem" to "ما عليه", "now" to "الحين")
        ),
        DialectInfo(
            "omani", "العمانية", "الخليج", "عامية عمانية",
            "موه الأخبار؟ واجد غاوي، تو بس.",
            mapOf("what's the news" to "موه الأخبار", "beautiful" to "غاوي", "now" to "تو", "very" to "واجد")
        ),
        DialectInfo(
            "yemeni", "اليمنية", "اليمن", "عامية يمنية",
            "أشتي أفهمك، قوي جداً، ما بش مشكلة.",
            mapOf("I want" to "أشتي", "there is no" to "ما بش", "how are you" to "كيف حالك", "good" to "حالي")
        ),
        DialectInfo(
            "hijazi", "الحجازية", "السعودية", "عامية حجازية",
            "إيش السالفة؟ دحين جايين، مرة حلو.",
            mapOf("what" to "إيش", "now" to "دحين", "very" to "مرة", "come on" to "يا سيدي")
        ),
        DialectInfo(
            "najdi", "النجدية", "السعودية", "عامية نجدية",
            "وش السالفة؟ أبد، الحين بنروح، زين.",
            mapOf("what" to "وش", "now" to "الحين", "not at all" to "أبد", "good" to "زين")
        ),
        DialectInfo(
            "syrian", "السورية", "الشام", "عامية سورية",
            "شو صار؟ هلق جاية، كتير منيح.",
            mapOf("what" to "شو", "now" to "هلق", "very" to "كتير", "good" to "منيح")
        ),
        DialectInfo(
            "lebanese", "اللبنانية", "الشام", "عامية لبنانية",
            "شو في؟ هلّأ منشوف، كتير مهضوم.",
            mapOf("what's up" to "شو في", "now" to "هلّأ", "very" to "كتير", "cute/funny" to "مهضوم")
        ),
        DialectInfo(
            "palestinian", "الفلسطينية", "الشام", "عامية فلسطينية",
            "إيش في؟ هلقيت جاي، منيح كثير.",
            mapOf("what" to "إيش", "now" to "هلقيت", "good" to "منيح", "wait" to "استنى")
        ),
        DialectInfo(
            "jordanian", "الأردنية", "الشام", "عامية أردنية",
            "شو الوضع؟ هسّا بنشوف، والله كويس.",
            mapOf("how's it going" to "شو الوضع", "now" to "هسّا", "really" to "عن جد", "good" to "كويس")
        ),
        DialectInfo(
            "sudanese", "السودانية", "السودان", "عامية سودانية",
            "يا زول شنو الحصل؟ هسي بجيك، شديد.",
            mapOf("buddy/guy" to "يا زول", "what" to "شنو", "now" to "هسي", "very" to "شديد")
        ),
        DialectInfo(
            "tunisian", "التونسية", "المغرب العربي", "عامية تونسية",
            "شنوّة أحوالك؟ برشا باهي، توّا جاي.",
            mapOf("how are you" to "شنوّة أحوالك", "very" to "برشا", "good" to "باهي", "now" to "توّا")
        ),
        DialectInfo(
            "libyan", "الليبية", "شمال أفريقيا", "عامية ليبية",
            "شن الجو؟ باهي بكل، توا نشوفو.",
            mapOf("what's up" to "شن الجو", "very" to "بكل", "good" to "باهي", "now" to "توا")
        ),
        DialectInfo(
            "egyptian", "المصرية", "مصر", "عامية مصرية",
            "إيه الأخبار؟ دلوقتي حالاً، تمام أوي.",
            mapOf("what's up" to "إيه الأخبار", "now" to "دلوقتي", "very" to "أوي", "okay" to "تمام")
        ),
        DialectInfo(
            "moroccan", "المغربية", "المغرب العربي", "دارجة مغربية",
            "شنو كاين؟ زوين بزاف، دابا غادي نجي.",
            mapOf("what's happening" to "شنو كاين", "very" to "بزاف", "now" to "دابا", "good" to "زوين")
        ),
        DialectInfo(
            "algerian", "الجزائرية", "المغرب العربي", "دارجة جزائرية",
            "واش راك؟ مليح بزاف، درك نروحو.",
            mapOf("how are you" to "واش راك", "very" to "بزاف", "now" to "درك", "good" to "مليح")
        ),
        DialectInfo(
            "mauritanian", "الموريتانية", "المغرب العربي", "حسانية",
            "اشحالك؟ زين بالمرّة، ذرك انجيك.",
            mapOf("how are you" to "اشحالك", "now" to "ذرك", "good" to "زين", "very" to "بالمرّة")
        )
    )

    val sourceLanguages: List<Pair<String, String>> = listOf(
        "auto" to "اكتشاف تلقائي (متعدد اللغات)",
        "en" to "الإنجليزية",
        "es" to "الإسبانية",
        "fr" to "الفرنسية",
        "de" to "الألمانية",
        "it" to "الإيطالية",
        "pt" to "البرتغالية",
        "ru" to "الروسية",
        "tr" to "التركية",
        "ja" to "اليابانية",
        "ko" to "الكورية",
        "zh" to "الصينية",
        "hi" to "الهندية",
        "ur" to "الأردية",
        "fa" to "الفارسية",
        "nl" to "الهولندية",
        "sv" to "السويدية",
        "pl" to "البولندية",
        "el" to "اليونانية",
        "he" to "العبرية",
        "ar" to "العربية"
    )

    fun findById(id: String): DialectInfo =
        allDialects.firstOrNull { it.id == id } ?: allDialects.first()

    fun buildSystemInstruction(
        dialect: DialectInfo,
        languageSettings: LanguageSettings,
        personalGlossary: List<GlossaryTermItem>,
        recentContext: List<String>
    ): String {
        val sb = StringBuilder()
        sb.appendLine("أنت محرك ترجمة فوري احترافي في تطبيق Fayrooz AI.")
        sb.appendLine("مهمتك الوحيدة: ترجمة النص المنطوق إلى اللغة العربية بلهجة: ${dialect.nameAr} (${dialect.styleTag}).")
        sb.appendLine("مثال على أسلوب اللهجة: ${dialect.sampleStyleAr}")
        sb.appendLine("قواعد الأمانة الصارمة:")
        if (languageSettings.fidelity.neverForceMsaUnlessSelected && !dialect.id.startsWith("msa_")) {
            sb.appendLine("- التزم باللهجة ${dialect.nameAr} تماماً ولا تحول الكلام إلى الفصحى أبداً.")
        }
        if (languageSettings.fidelity.preserveProfanityAndErrors) {
            sb.appendLine("- لا تحذف أو تلطف أو تعدل الكلمات النابية أو الشتائم أو الأخطاء الموجودة في الكلام الأصلي.")
        }
        if (languageSettings.fidelity.forbidInventingContent) {
            sb.appendLine("- لا تخترع أي كلام غير موجود، ولا تضف شروحاً أو مقدمات أو علامات اقتباس.")
        }
        if (languageSettings.fidelity.preserveSpeakerMeaning) {
            sb.appendLine("- حافظ على معنى المتحدث ونبرته بدقة تامة وصحح فقط أخطاء التعرف الصوتي إن كان الدليل السياقي واضحاً.")
        }
        if (languageSettings.fidelity.preserveProperNames) {
            sb.appendLine("- حافظ على أسماء الأشخاص والأماكن والعلامات التجارية كما هي.")
        }
        if (languageSettings.fidelity.smartPunctuation) {
            sb.appendLine("- استخدم علامات ترقيم ذكية وطبيعية ومناسبة للنص المتدفق.")
        }
        if (languageSettings.codeSwitchingEnabled) {
            sb.appendLine("- تعامل بسلاسة مع الكلام المختلط بين لغتين أو أكثر داخل نفس الجملة.")
        }
        if (languageSettings.customStyleInstruction.isNotBlank()) {
            sb.appendLine("- تفضيل المستخدم الإضافي: ${languageSettings.customStyleInstruction}")
        }
        if (dialect.builtinGlossary.isNotEmpty()) {
            sb.appendLine("قاموس اللهجة المدمج:")
            dialect.builtinGlossary.forEach { (k, v) -> sb.appendLine("  $k => $v") }
        }
        val activeTerms = personalGlossary.filter { it.dialectId == "global" || it.dialectId == dialect.id }
        if (activeTerms.isNotEmpty()) {
            sb.appendLine("القاموس الشخصي والتقني للمستخدم (الأولوية القصوى):")
            activeTerms.forEach { term -> sb.appendLine("  ${term.sourceTerm} => ${term.targetTerm}") }
        }
        if (recentContext.isNotEmpty()) {
            sb.appendLine("سياق آخر الجمل (للفهم فقط، لا تعِد ترجمتها):")
            recentContext.takeLast(4).forEachIndexed { idx, line ->
                sb.appendLine("  ${idx + 1}. $line")
            }
        }
        sb.appendLine("أخرج النص العربي المترجم فقط دون أي تعليق إضافي أو تنسيق Markdown.")
        return sb.toString()
    }
}
