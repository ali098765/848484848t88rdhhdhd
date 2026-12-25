package com.example.core.pipeline

import android.util.Base64
import android.util.Log
import com.example.core.model.AvailableGeminiModel
import com.example.core.model.DialectCatalog
import com.example.core.model.GlossaryTermItem
import com.example.core.model.LanguageSettings
import com.example.core.model.ProviderCatalog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit

private const val TAG = "GeminiAiEngine"
private const val GEMINI_BASE_URL = "https://generativelanguage.googleapis.com/v1beta"
private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

data class KeyTestResult(
    val ok: Boolean,
    val statusLabelAr: String,
    val latencyMs: Long,
    val detailAr: String,
    val httpCode: Int? = null
)

data class AudioTranslationOutput(
    val sourceText: String,
    val translatedArabic: String,
    val detectedLanguage: String,
    val speakerLabel: String,
    val nonSpeechEvent: String,
    val latencyMs: Long,
    val modelUsed: String
)

data class GeminiAudioBytes(
    val pcm16Bytes: ByteArray,
    val sampleRateHz: Int,
    val modelUsed: String
)

class GeminiApiException(
    message: String,
    val httpCode: Int? = null,
    val isRetryableModelError: Boolean = false
) : IOException(message)

/**
 * Direct Gemini REST API engine powered exclusively by the user's personal BYOK API key
 * (encrypted locally via Android Keystore). Zero Firebase dependencies.
 *
 * Defaults to Gemini 4 Hydrogen (`gemini-4-hydrogen`) with Gemini Helium (`gemini-helium`)
 * fast failover for ASR & Translation, and `gemini-3.8-flash-tts` for neural Arabic dubbing.
 */
class GeminiAiEngine(
    private val httpClient: OkHttpClient = defaultClient()
) {

    suspend fun testApiKey(apiKey: String): KeyTestResult = withContext(Dispatchers.IO) {
        val clean = apiKey.trim()
        if (clean.isEmpty()) {
            return@withContext KeyTestResult(
                ok = false,
                statusLabelAr = "المفتاح فارغ",
                latencyMs = 0L,
                detailAr = "أدخل مفتاح Gemini API أولاً."
            )
        }
        val request = Request.Builder()
            .url("$GEMINI_BASE_URL/models")
            .header("x-goog-api-key", clean)
            .get()
            .build()

        val start = System.currentTimeMillis()
        try {
            httpClient.newCall(request).execute().use { resp ->
                val latency = (System.currentTimeMillis() - start).coerceAtLeast(1L)
                val body = resp.body?.string().orEmpty()
                if (resp.isSuccessful) {
                    val count = runCatching { JSONObject(body).optJSONArray("models")?.length() ?: 0 }.getOrDefault(0)
                    KeyTestResult(
                        ok = true,
                        statusLabelAr = "متصل وصالح ✓",
                        latencyMs = latency,
                        detailAr = "تم التحقق بنجاح من مفتاح Gemini API ($count نموذج متاح).",
                        httpCode = resp.code
                    )
                } else {
                    val errMsg = extractApiError(body, resp.code)
                    KeyTestResult(
                        ok = false,
                        statusLabelAr = when (resp.code) {
                            400, 401, 403 -> "مفتاح غير صالح أو مرفوض (${resp.code})"
                            429 -> "تم تجاوز الحصة (429)"
                            else -> "خطأ اتصال (${resp.code})"
                        },
                        latencyMs = latency,
                        detailAr = errMsg,
                        httpCode = resp.code
                    )
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val latency = (System.currentTimeMillis() - start).coerceAtLeast(1L)
            KeyTestResult(
                ok = false,
                statusLabelAr = "تعذر الوصول للخادم",
                latencyMs = latency,
                detailAr = e.localizedMessage ?: "تحقق من اتصال الإنترنت ثم أعد المحاولة."
            )
        }
    }

    /**
     * Fetches the live list of generateContent-capable models enabled for this user's Gemini API key.
     */
    suspend fun listAvailableModels(apiKey: String): List<AvailableGeminiModel> = withContext(Dispatchers.IO) {
        val clean = requireKey(apiKey)
        val collected = mutableListOf<AvailableGeminiModel>()
        var pageToken: String? = null
        var pages = 0

        do {
            currentCoroutineContext().ensureActive()
            val url = buildString {
                append("$GEMINI_BASE_URL/models?pageSize=100")
                if (!pageToken.isNullOrBlank()) {
                    append("&pageToken=").append(pageToken)
                }
            }
            val request = Request.Builder()
                .url(url)
                .header("x-goog-api-key", clean)
                .get()
                .build()

            httpClient.newCall(request).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw buildHttpException(body, resp.code)
                }
                val root = JSONObject(body)
                val modelsArr = root.optJSONArray("models")
                if (modelsArr != null) {
                    for (i in 0 until modelsArr.length()) {
                        val obj = modelsArr.optJSONObject(i) ?: continue
                        val rawName = obj.optString("name", "").trim()
                        val id = rawName.removePrefix("models/").trim()
                        if (id.isEmpty()) continue
                        val methodsArr = obj.optJSONArray("supportedGenerationMethods")
                        val methods = buildList {
                            if (methodsArr != null) {
                                for (j in 0 until methodsArr.length()) {
                                    add(methodsArr.optString(j))
                                }
                            }
                        }
                        if (methods.isNotEmpty() && methods.none { it == "generateContent" || it == "streamGenerateContent" }) {
                            continue
                        }
                        // Skip embedding/imagen/veo-only models irrelevant to translation/dubbing
                        val lower = id.lowercase()
                        if ("embedding" in lower || "aqa" in lower || "imagen" in lower || "veo" in lower) continue
                        val isTts = "tts" in lower || "audio" in lower
                        collected += AvailableGeminiModel(
                            id = id,
                            displayName = obj.optString("displayName", id).ifBlank { id },
                            description = obj.optString("description", "").trim(),
                            supportedMethods = methods,
                            isTtsCandidate = isTts
                        )
                    }
                }
                pageToken = root.optString("nextPageToken", "").takeIf { it.isNotBlank() }
            }
            pages++
        } while (pageToken != null && pages < 4)

        collected
            .distinctBy { it.id }
            .sortedWith(
                compareByDescending<AvailableGeminiModel> { it.id.contains("gemini-4") || it.id.contains("helium") }
                    .thenByDescending { it.id.contains("gemini-3") }
                    .thenBy { it.id }
            )
    }

    fun streamTranslateText(
        apiKey: String,
        sourceText: String,
        languageSettings: LanguageSettings,
        glossary: List<GlossaryTermItem>,
        recentContext: List<String>,
        primaryModelId: String = ProviderCatalog.DEFAULT_TRANSLATION_MODEL,
        fallbackModelId: String = ProviderCatalog.DEFAULT_TRANSLATION_FALLBACK_MODEL
    ): Flow<String> = flow {
        val cleanKey = requireKey(apiKey)
        val dialect = DialectCatalog.findById(languageSettings.selectedDialectId)
        val systemRules = DialectCatalog.buildSystemInstruction(dialect, languageSettings, glossary, recentContext)
        val payload = buildTextPayload("$systemRules\n\nالنص الأصلي:\n$sourceText")

        val modelChain = linkedSetOf(
            normalizeModelId(primaryModelId).ifBlank { ProviderCatalog.DEFAULT_TRANSLATION_MODEL },
            normalizeModelId(fallbackModelId).ifBlank { ProviderCatalog.DEFAULT_TRANSLATION_FALLBACK_MODEL },
            "gemini-4-hydrogen",
            "gemini-helium",
            "gemini-3.8-flash",
            "gemini-3.5-flash-lite"
        ).toList()

        var lastError: Exception? = null
        for (modelId in modelChain) {
            currentCoroutineContext().ensureActive()
            val accumulated = StringBuilder()
            try {
                streamSseGenerate(cleanKey, modelId, payload) { delta ->
                    accumulated.append(delta)
                }
                if (accumulated.isNotBlank()) {
                    emit(accumulated.toString().trim())
                    return@flow
                }
                val nonStreamText = generateOnce(cleanKey, modelId, payload)
                if (nonStreamText.isNotBlank()) {
                    emit(nonStreamText.trim())
                    return@flow
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: GeminiApiException) {
                lastError = e
                Log.w(TAG, "Translation model $modelId failed (HTTP ${e.httpCode}): ${e.message}")
                if (!e.isRetryableModelError) throw e
            } catch (e: Exception) {
                lastError = e
                Log.w(TAG, "Translation model $modelId IO error: ${e.message}")
            }
        }
        throw lastError ?: GeminiApiException("تعذر الحصول على ترجمة من Gemini API.")
    }.flowOn(Dispatchers.IO)

    suspend fun translateWithSpecificModel(
        apiKey: String,
        modelId: String,
        sourceText: String,
        languageSettings: LanguageSettings,
        glossary: List<GlossaryTermItem>,
        recentContext: List<String>
    ): Pair<String, Long> = withContext(Dispatchers.IO) {
        val cleanKey = requireKey(apiKey)
        val cleanModel = normalizeModelId(modelId)
        val dialect = DialectCatalog.findById(languageSettings.selectedDialectId)
        val systemRules = DialectCatalog.buildSystemInstruction(dialect, languageSettings, glossary, recentContext)
        val payload = buildTextPayload("$systemRules\n\nالنص الأصلي:\n$sourceText")

        val start = System.currentTimeMillis()
        val text = generateOnce(cleanKey, cleanModel, payload)
        val elapsed = (System.currentTimeMillis() - start).coerceAtLeast(1L)
        text.trim() to elapsed
    }

    suspend fun transcribeAndTranslatePcm(
        apiKey: String,
        pcm16: ShortArray,
        sampleRateHz: Int,
        languageSettings: LanguageSettings,
        glossary: List<GlossaryTermItem>,
        recentContext: List<String>,
        primaryModelId: String = ProviderCatalog.DEFAULT_ASR_MODEL,
        fallbackModelId: String = ProviderCatalog.DEFAULT_ASR_FALLBACK_MODEL
    ): AudioTranslationOutput = withContext(Dispatchers.IO) {
        val cleanKey = requireKey(apiKey)
        val start = System.currentTimeMillis()
        val wavBytes = encodePcm16ToWav(pcm16, sampleRateHz)
        val wavBase64 = Base64.encodeToString(wavBytes, Base64.NO_WRAP)

        val dialect = DialectCatalog.findById(languageSettings.selectedDialectId)
        val rules = DialectCatalog.buildSystemInstruction(dialect, languageSettings, glossary, recentContext)
        val sourceHint = if (languageSettings.autoDetectSource || languageSettings.manualSourceLanguage == "auto") {
            "اكتشف لغة المتحدث تلقائياً (بما في ذلك الكلام المختلط أو تعدد اللغات)."
        } else {
            "لغة المتحدث المتوقعة: ${languageSettings.manualSourceLanguage} (مع اكتشاف أي تبديل لغة تلقائياً)."
        }

        val payload = JSONObject().apply {
            put(
                "contents",
                JSONArray().put(
                    JSONObject().put(
                        "parts",
                        JSONArray()
                            .put(
                                JSONObject().put(
                                    "inlineData",
                                    JSONObject()
                                        .put("mimeType", "audio/wav")
                                        .put("data", wavBase64)
                                )
                            )
                            .put(
                                JSONObject().put(
                                    "text",
                                    "$rules\n$sourceHint\n" +
                                        "حلّل الصوت المرفق بدقة وأرجع JSON فقط بالحقول: sourceText, translatedArabic, detectedLanguage, speakerLabel, nonSpeechEvent. " +
                                        "إذا كان الصوت صمتاً أو ضجيجاً فقط فاجعل sourceText وtranslatedArabic فارغين."
                                )
                            )
                    )
                )
            )
            put(
                "generationConfig",
                JSONObject()
                    .put("responseMimeType", "application/json")
                    .put(
                        "responseSchema",
                        JSONObject()
                            .put("type", "OBJECT")
                            .put(
                                "properties",
                                JSONObject()
                                    .put("sourceText", JSONObject().put("type", "STRING"))
                                    .put("translatedArabic", JSONObject().put("type", "STRING"))
                                    .put("detectedLanguage", JSONObject().put("type", "STRING"))
                                    .put("speakerLabel", JSONObject().put("type", "STRING"))
                                    .put("nonSpeechEvent", JSONObject().put("type", "STRING"))
                            )
                    )
            )
        }

        val modelChain = linkedSetOf(
            normalizeModelId(primaryModelId).ifBlank { ProviderCatalog.DEFAULT_ASR_MODEL },
            normalizeModelId(fallbackModelId).ifBlank { ProviderCatalog.DEFAULT_ASR_FALLBACK_MODEL },
            "gemini-4-hydrogen",
            "gemini-helium",
            "gemini-3.8-flash",
            "gemini-3.5-flash-lite"
        ).toList()

        var rawJson = ""
        var usedModel = modelChain.first()
        var lastError: Exception? = null

        for (modelId in modelChain) {
            currentCoroutineContext().ensureActive()
            try {
                rawJson = generateOnce(cleanKey, modelId, payload)
                usedModel = modelId
                break
            } catch (e: CancellationException) {
                throw e
            } catch (e: GeminiApiException) {
                lastError = e
                Log.w(TAG, "Audio model $modelId failed (HTTP ${e.httpCode}): ${e.message}")
                if (!e.isRetryableModelError) throw e
            } catch (e: Exception) {
                lastError = e
                Log.w(TAG, "Audio model $modelId IO error: ${e.message}")
            }
        }

        if (rawJson.isBlank() && lastError != null) {
            throw lastError
        }

        val latency = (System.currentTimeMillis() - start).coerceAtLeast(1L)
        if (rawJson.isBlank()) {
            return@withContext AudioTranslationOutput("", "", "غير معروف", "", "silence", latency, usedModel)
        }

        val cleaned = rawJson.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
        val json = runCatching { JSONObject(cleaned) }.getOrNull()
            ?: return@withContext AudioTranslationOutput("", cleaned, "تلقائي", "", "speech", latency, usedModel)

        AudioTranslationOutput(
            sourceText = json.optString("sourceText", "").trim(),
            translatedArabic = json.optString("translatedArabic", "").trim(),
            detectedLanguage = json.optString("detectedLanguage", "تلقائي").trim(),
            speakerLabel = json.optString("speakerLabel", "").trim(),
            nonSpeechEvent = json.optString("nonSpeechEvent", "speech").trim(),
            latencyMs = latency,
            modelUsed = usedModel
        )
    }

    /**
     * Synthesizes Arabic speech directly from translated text via Gemini TTS models.
     */
    suspend fun synthesizeSpeech(
        apiKey: String,
        arabicText: String,
        voiceName: String = "Kore",
        toneStyle: String = "طبيعي",
        primaryModelId: String = ProviderCatalog.DEFAULT_TTS_MODEL,
        fallbackModelId: String = ProviderCatalog.DEFAULT_TTS_FALLBACK_MODEL
    ): GeminiAudioBytes = withContext(Dispatchers.IO) {
        val cleanKey = requireKey(apiKey)
        val cleanText = arabicText.trim()
        if (cleanText.isEmpty()) throw GeminiApiException("لا يوجد نص مترجم للدبلجة.")

        val safeVoice = voiceName.ifBlank { "Kore" }
        val prompt = if (toneStyle.isBlank() || toneStyle == "طبيعي") {
            "اقرأ النص العربي التالي بصوت واضح وطبيعي دون إضافة أي كلمة: $cleanText"
        } else {
            "اقرأ النص العربي التالي بأسلوب $toneStyle وبصوت واضح دون إضافة أي كلمة: $cleanText"
        }

        val payload = JSONObject().apply {
            put(
                "contents",
                JSONArray().put(
                    JSONObject().put(
                        "parts",
                        JSONArray().put(JSONObject().put("text", prompt))
                    )
                )
            )
            put(
                "generationConfig",
                JSONObject()
                    .put("responseModalities", JSONArray().put("AUDIO"))
                    .put(
                        "speechConfig",
                        JSONObject().put(
                            "voiceConfig",
                            JSONObject().put(
                                "prebuiltVoiceConfig",
                                JSONObject().put("voiceName", safeVoice)
                            )
                        )
                    )
            )
        }

        val modelChain = linkedSetOf(
            normalizeModelId(primaryModelId).ifBlank { ProviderCatalog.DEFAULT_TTS_MODEL },
            normalizeModelId(fallbackModelId).ifBlank { ProviderCatalog.DEFAULT_TTS_FALLBACK_MODEL },
            "gemini-3.8-flash-tts",
            "gemini-3.8-flash-lite-tts",
            "gemini-3.1-flash-tts-preview"
        ).toList()

        var lastError: Exception? = null
        for (modelId in modelChain) {
            currentCoroutineContext().ensureActive()
            try {
                val request = Request.Builder()
                    .url("$GEMINI_BASE_URL/models/$modelId:generateContent")
                    .header("x-goog-api-key", cleanKey)
                    .post(payload.toString().toRequestBody(JSON_MEDIA))
                    .build()

                httpClient.newCall(request).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        throw buildHttpException(body, resp.code)
                    }
                    val root = JSONObject(body)
                    val parts = root.optJSONArray("candidates")
                        ?.optJSONObject(0)
                        ?.optJSONObject("content")
                        ?.optJSONArray("parts")
                    if (parts != null) {
                        for (i in 0 until parts.length()) {
                            val inline = parts.optJSONObject(i)?.optJSONObject("inlineData") ?: continue
                            val dataB64 = inline.optString("data", "")
                            if (dataB64.isNotBlank()) {
                                val mime = inline.optString("mimeType", "audio/L16;rate=24000")
                                val decoded = Base64.decode(dataB64, Base64.DEFAULT)
                                val (pcmBytes, rate) = unwrapAudioToPcm16(decoded, mime)
                                return@withContext GeminiAudioBytes(pcmBytes, rate, modelId)
                            }
                        }
                    }
                    throw GeminiApiException("لم يُرجع نموذج $modelId بيانات صوتية.", isRetryableModelError = true)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: GeminiApiException) {
                lastError = e
                Log.w(TAG, "TTS model $modelId failed (HTTP ${e.httpCode}): ${e.message}")
                if (!e.isRetryableModelError) throw e
            } catch (e: Exception) {
                lastError = e
                Log.w(TAG, "TTS model $modelId IO error: ${e.message}")
            }
        }
        throw lastError ?: GeminiApiException("تعذر توليد صوت الدبلجة من Gemini API.")
    }

    private fun normalizeModelId(id: String): String = id.trim().removePrefix("models/")

    private fun buildTextPayload(prompt: String): JSONObject {
        return JSONObject().apply {
            put(
                "contents",
                JSONArray().put(
                    JSONObject().put(
                        "parts",
                        JSONArray().put(JSONObject().put("text", prompt))
                    )
                )
            )
            put("generationConfig", JSONObject().put("temperature", 0.2))
        }
    }

    private fun generateOnce(apiKey: String, modelId: String, payload: JSONObject): String {
        val request = Request.Builder()
            .url("$GEMINI_BASE_URL/models/$modelId:generateContent")
            .header("x-goog-api-key", apiKey)
            .post(payload.toString().toRequestBody(JSON_MEDIA))
            .build()

        httpClient.newCall(request).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw buildHttpException(body, resp.code)
            }
            return extractTextFromCandidate(body)
        }
    }

    private fun streamSseGenerate(
        apiKey: String,
        modelId: String,
        payload: JSONObject,
        onDelta: (String) -> Unit
    ) {
        val request = Request.Builder()
            .url("$GEMINI_BASE_URL/models/$modelId:streamGenerateContent?alt=sse")
            .header("x-goog-api-key", apiKey)
            .post(payload.toString().toRequestBody(JSON_MEDIA))
            .build()

        httpClient.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) {
                val errBody = resp.body?.string().orEmpty()
                throw buildHttpException(errBody, resp.code)
            }
            val source = resp.body?.source() ?: return
            while (!source.exhausted()) {
                val line = source.readUtf8Line() ?: break
                if (line.startsWith("data:")) {
                    val jsonStr = line.removePrefix("data:").trim()
                    if (jsonStr.isEmpty() || jsonStr == "[DONE]") continue
                    val delta = extractTextFromCandidate(jsonStr)
                    if (delta.isNotEmpty()) onDelta(delta)
                }
            }
        }
    }

    private fun extractTextFromCandidate(jsonBody: String): String {
        val root = runCatching { JSONObject(jsonBody) }.getOrNull() ?: return ""
        val parts = root.optJSONArray("candidates")
            ?.optJSONObject(0)
            ?.optJSONObject("content")
            ?.optJSONArray("parts") ?: return ""
        val sb = StringBuilder()
        for (i in 0 until parts.length()) {
            val part = parts.optJSONObject(i) ?: continue
            if (part.optBoolean("thought", false)) continue
            val t = part.optString("text", "")
            if (t.isNotEmpty()) sb.append(t)
        }
        return sb.toString()
    }

    private fun buildHttpException(body: String, code: Int): GeminiApiException {
        val msg = extractApiError(body, code)
        val lower = msg.lowercase()
        val isModelError = code == 404 ||
            (code == 400 && ("model" in lower || "not found" in lower || "not supported" in lower || "modality" in lower))
        val retryable = isModelError || code == 429 || code == 500 || code == 503 || code == 504
        return GeminiApiException(msg, code, retryable)
    }

    private fun extractApiError(body: String, code: Int): String {
        val parsed = runCatching {
            JSONObject(body).optJSONObject("error")?.optString("message").orEmpty()
        }.getOrDefault("")
        return parsed.ifBlank {
            when (code) {
                400 -> "طلب غير صالح أو الموديل غير متاح (400)"
                401, 403 -> "مفتاح Gemini API غير صالح أو لا يملك الصلاحية ($code)"
                404 -> "الموديل غير متاح على هذا المفتاح ($code)"
                429 -> "تم تجاوز حد الطلبات المجانية مؤقتاً (429)"
                503, 504 -> "خدمة Gemini مزدحمة مؤقتاً ($code)"
                else -> "فشل الاتصال بـ Gemini API (HTTP $code)"
            }
        }
    }

    private fun requireKey(apiKey: String): String {
        val clean = apiKey.trim()
        if (clean.isEmpty()) {
            throw GeminiApiException(
                "أضف مفتاح Gemini API أولاً من أعلى الرئيسية أو شاشة المحركات.",
                httpCode = 401,
                isRetryableModelError = false
            )
        }
        return clean
    }

    fun unwrapAudioToPcm16(bytes: ByteArray, mimeType: String): Pair<ByteArray, Int> {
        val rateRegex = Regex("rate=(\\d+)")
        var sampleRate = rateRegex.find(mimeType)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 24000
        if (bytes.size > 44 &&
            bytes[0] == 'R'.code.toByte() &&
            bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() &&
            bytes[3] == 'F'.code.toByte()
        ) {
            val wavRate = (bytes[24].toInt() and 0xFF) or
                ((bytes[25].toInt() and 0xFF) shl 8) or
                ((bytes[26].toInt() and 0xFF) shl 16) or
                ((bytes[27].toInt() and 0xFF) shl 24)
            if (wavRate in 8000..48000) sampleRate = wavRate
            return bytes.copyOfRange(44, bytes.size) to sampleRate
        }
        return bytes to sampleRate
    }

    fun encodePcm16ToWav(pcm16: ShortArray, sampleRateHz: Int): ByteArray {
        val dataSize = pcm16.size * 2
        val totalSize = 44 + dataSize
        val out = ByteArrayOutputStream(totalSize)
        fun writeAscii(s: String) = out.write(s.toByteArray(Charsets.US_ASCII))
        fun writeIntLE(v: Int) {
            out.write(v and 0xFF)
            out.write((v shr 8) and 0xFF)
            out.write((v shr 16) and 0xFF)
            out.write((v shr 24) and 0xFF)
        }
        fun writeShortLE(v: Int) {
            out.write(v and 0xFF)
            out.write((v shr 8) and 0xFF)
        }

        writeAscii("RIFF")
        writeIntLE(36 + dataSize)
        writeAscii("WAVE")
        writeAscii("fmt ")
        writeIntLE(16)
        writeShortLE(1)
        writeShortLE(1)
        writeIntLE(sampleRateHz)
        writeIntLE(sampleRateHz * 2)
        writeShortLE(2)
        writeShortLE(16)
        writeAscii("data")
        writeIntLE(dataSize)
        for (sample in pcm16) {
            writeShortLE(sample.toInt())
        }
        return out.toByteArray()
    }

    companion object {
        private fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }
}
