package com.example.core.pipeline

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.TimeUnit

data class KeyTestResult(
    val ok: Boolean,
    val statusLabelAr: String,
    val latencyMs: Long,
    val detailAr: String
)

/**
 * Real HTTP/WebSocket connectivity verifier for BYOK API keys and self-hosted ASR servers.
 * Never simulates success — surfaces exact HTTP codes, auth errors, and measured RTT latency.
 */
class ExternalProviderClient {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .build()

    suspend fun testApiKey(
        providerId: String,
        apiKey: String,
        customEndpoint: String = ""
    ): KeyTestResult = withContext(Dispatchers.IO) {
        val trimmedKey = apiKey.trim()
        val endpoint = customEndpoint.trim()

        if (providerId in setOf("whisper_livekit", "parakeet_self_hosted", "sherpa_zipformer", "vosk_local")) {
            if (endpoint.isBlank()) {
                return@withContext KeyTestResult(
                    false, "ينقص عنوان الخادم", 0L,
                    "أدخل رابط WebSocket (wss://...) أو مسار خادمك المحلي لاختبار الاتصال."
                )
            }
            return@withContext probeHttpOrWsEndpoint(endpoint)
        }

        if (trimmedKey.isBlank()) {
            return@withContext KeyTestResult(
                false, "المفتاح فارغ", 0L,
                "أدخل API Key صالحاً قبل الاختبار."
            )
        }

        val request = when (providerId) {
            "openai_live_transcribe", "openai_realtime_translate", "openai_tts" -> Request.Builder()
                .url("https://api.openai.com/v1/models")
                .addHeader("Authorization", "Bearer $trimmedKey")
                .build()

            "deepgram_nova3" -> Request.Builder()
                .url("https://api.deepgram.com/v1/projects")
                .addHeader("Authorization", "Token $trimmedKey")
                .build()

            "assemblyai_streaming" -> Request.Builder()
                .url("https://api.assemblyai.com/v2/transcript?limit=1")
                .addHeader("Authorization", trimmedKey)
                .build()

            "groq_whisper_turbo" -> Request.Builder()
                .url("https://api.groq.com/openai/v1/models")
                .addHeader("Authorization", "Bearer $trimmedKey")
                .build()

            "elevenlabs_tts" -> Request.Builder()
                .url("https://api.elevenlabs.io/v1/user")
                .addHeader("xi-api-key", trimmedKey)
                .build()

            "azure_speech_tts" -> {
                val base = endpoint.ifBlank { "https://eastus.api.cognitive.microsoft.com" }.trimEnd('/')
                val tokenUrl = if (base.contains("tts.speech")) {
                    base.replace("tts.speech", "api.cognitive.microsoft.com").let { "$it/sts/v1.0/issueToken" }
                } else {
                    "$base/sts/v1.0/issueToken"
                }
                Request.Builder()
                    .url(tokenUrl)
                    .addHeader("Ocp-Apim-Subscription-Key", trimmedKey)
                    .post(okhttp3.RequestBody.create(null, ByteArray(0)))
                    .build()
            }

            "gemini_transcribe_live" -> Request.Builder()
                .url("https://generativelanguage.googleapis.com/v1beta/models?key=$trimmedKey")
                .build()

            else -> {
                if (endpoint.isBlank()) {
                    return@withContext KeyTestResult(
                        false, "مزود غير معروف", 0L,
                        "أدخل عنوان اختبار HTTPS للمزود المخصص."
                    )
                }
                Request.Builder()
                    .url(endpoint)
                    .addHeader("Authorization", "Bearer $trimmedKey")
                    .build()
            }
        }

        val start = System.currentTimeMillis()
        try {
            client.newCall(request).execute().use { resp ->
                val elapsed = (System.currentTimeMillis() - start).coerceAtLeast(1L)
                when {
                    resp.isSuccessful -> KeyTestResult(
                        true, "متصل وصالح", elapsed,
                        "تم التحقق بنجاح (HTTP ${resp.code}) خلال ${elapsed}ms. ملاحظة: صلاحية المفتاح لا تعني أن الخدمة مجانية."
                    )
                    resp.code == 401 || resp.code == 403 -> KeyTestResult(
                        false, "مفتاح مرفوض (${resp.code})", elapsed,
                        "المفتاح غير صالح أو منتهي الصلاحية أو يفتقر للصلاحيات."
                    )
                    resp.code == 429 -> KeyTestResult(
                        false, "تجاوز الحصة (429)", elapsed,
                        "المفتاح صحيح غالباً لكن تم تجاوز حد الاستخدام أو نفد الرصيد المجاني."
                    )
                    else -> KeyTestResult(
                        false, "خطأ HTTP ${resp.code}", elapsed,
                        "استجابة غير متوقعة من الخادم: ${resp.message}"
                    )
                }
            }
        } catch (e: Exception) {
            val elapsed = (System.currentTimeMillis() - start).coerceAtLeast(1L)
            KeyTestResult(
                false, "فشل الاتصال", elapsed,
                e.localizedMessage ?: "تحقق من اتصال الإنترنت وعنوان الخادم."
            )
        }
    }

    private fun probeHttpOrWsEndpoint(rawUrl: String): KeyTestResult {
        val probeUrl = when {
            rawUrl.startsWith("wss://") -> rawUrl.replaceFirst("wss://", "https://")
            rawUrl.startsWith("ws://") -> rawUrl.replaceFirst("ws://", "http://")
            else -> rawUrl
        }
        val start = System.currentTimeMillis()
        return try {
            val req = Request.Builder().url(probeUrl).build()
            client.newCall(req).execute().use { resp ->
                val elapsed = (System.currentTimeMillis() - start).coerceAtLeast(1L)
                KeyTestResult(
                    ok = resp.code < 500,
                    statusLabelAr = "الخادم يستجيب (${resp.code})",
                    latencyMs = elapsed,
                    detailAr = "تم الوصول إلى الخادم خلال ${elapsed}ms."
                )
            }
        } catch (e: Exception) {
            val elapsed = (System.currentTimeMillis() - start).coerceAtLeast(1L)
            KeyTestResult(
                false, "تعذر الوصول للخادم", elapsed,
                e.localizedMessage ?: "تأكد من تشغيل خادم WhisperLiveKit/ASR وأن الرابط آمن (wss://)."
            )
        }
    }

    /**
     * Reusable persistent WebSocket connector with ping/pong keepalive and listener hooks
     * for streaming ASR providers (Deepgram, AssemblyAI, OpenAI Realtime, WhisperLiveKit).
     */
    fun openStreamingWebSocket(
        url: String,
        headers: Map<String, String> = emptyMap(),
        onOpen: () -> Unit,
        onMessage: (String) -> Unit,
        onClosed: (Int, String) -> Unit,
        onFailure: (Throwable) -> Unit
    ): WebSocket {
        val builder = Request.Builder().url(url)
        headers.forEach { (k, v) -> builder.addHeader(k, v) }
        return client.newWebSocket(builder.build(), object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) = onOpen()
            override fun onMessage(webSocket: WebSocket, text: String) = onMessage(text)
            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) = onClosed(code, reason)
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) = onFailure(t)
        })
    }
}
