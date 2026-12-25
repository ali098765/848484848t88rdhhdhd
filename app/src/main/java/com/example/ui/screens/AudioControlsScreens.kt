package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.Queue
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.model.DubbingMode
import com.example.ui.components.GlassCard
import com.example.ui.components.MetricChip
import com.example.ui.components.SectionHeader
import com.example.ui.components.SettingToggleRow
import com.example.ui.components.StatusPill
import com.example.ui.theme.CyanNeon
import com.example.ui.theme.NavyDeep
import com.example.ui.theme.NavySurfaceElevated
import com.example.ui.theme.SkyElectric
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusMint
import com.example.ui.viewmodel.FayroozViewModel
import kotlin.math.roundToInt

@Composable
fun AudioControlsScreen(vm: FayroozViewModel) {
    val prefs by vm.preferences.collectAsStateWithLifecycle()
    val voices by vm.availableVoices.collectAsStateWithLifecycle()
    val ttsEngines by vm.installedTtsEngines.collectAsStateWithLifecycle()
    val ttsStatus by vm.ttsStatusText.collectAsStateWithLifecycle()

    var activeTab by remember { mutableStateOf("dsp") } // dsp, chunk_queue, dubbing

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(NavyDeep),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(selected = activeTab == "dsp", onClick = { activeTab = "dsp" }, label = { Text("الصوت والحساسية") }, modifier = Modifier.weight(1f).testTag("tab_dsp"))
                FilterChip(selected = activeTab == "chunk_queue", onClick = { activeTab = "chunk_queue" }, label = { Text("Chunk و Queue") }, modifier = Modifier.weight(1f).testTag("tab_chunk_queue"))
                FilterChip(selected = activeTab == "dubbing", onClick = { activeTab = "dubbing" }, label = { Text("الدبلجة") }, modifier = Modifier.weight(1f).testTag("tab_dubbing"))
            }
        }

        when (activeTab) {
            "dsp" -> {
                item {
                    val d = prefs.dsp
                    GlassCard {
                        SectionHeader(
                            title = "مصدر الصوت: صوت النظام فقط",
                            subtitle = "الميكروفون غير مستخدم أبداً • صوت الدبلجة مستثنى عبر excludeUid",
                            icon = Icons.Rounded.GraphicEq
                        )
                        Text(
                            "توضيح تقني: قد يطلب Android صلاحية RECORD_AUDIO كشرط إلزامي لتشغيل AudioPlaybackCapture، لكن مصدر الالتقاط يظل صوت التطبيقات الداخلي فقط دون صوت البيئة المحيطة.",
                            style = MaterialTheme.typography.bodySmall,
                            color = StatusAmber
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(16000, 24000, 48000).forEach { sr ->
                                FilterChip(
                                    selected = d.sampleRateHz == sr,
                                    onClick = { vm.updateDsp(d.copy(sampleRateHz = sr)) },
                                    label = { Text("${sr / 1000}kHz") },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
                item {
                    val d = prefs.dsp
                    GlassCard(borderColor = CyanNeon.copy(alpha = 0.45f)) {
                        SectionHeader(
                            title = "الحساسية وتحسين الصوت (منفصلان تماماً)",
                            subtitle = "Sensitivity تتحكم بعتبة VAD • Gain يضخّم الصوت بمحدد أمان",
                            icon = Icons.Rounded.Hearing
                        )
                        SettingToggleRow("ضبط الحساسية التلقائي الذكي", "يتكيف مع مستوى الضوضاء المحيطة", d.autoSensitivity) {
                            vm.updateDsp(d.copy(autoSensitivity = it))
                        }
                        LabeledSlider(
                            label = "حساسية الصوت (Audio Sensitivity): ${d.sensitivity} / 100",
                            value = d.sensitivity.toFloat(),
                            range = 0f..100f,
                            enabled = !d.autoSensitivity,
                            helper = "0 = أقل حساسية عملية • 100 = أعلى حساسية عملية لالتقاط الهمس (دون تضخيم الصوت)",
                            onValueChange = { vm.updateDsp(d.copy(sensitivity = it.roundToInt())) }
                        )
                        SettingToggleRow("تضخيم وتحسين وضوح الكلام (مستقل)", "مع Soft Limiter لمنع التشويه", d.voiceEnhancementEnabled) {
                            vm.updateDsp(d.copy(voiceEnhancementEnabled = it))
                        }
                        LabeledSlider(
                            label = "مقدار التضخيم (Digital Gain): ${"%.1f".format(d.digitalGainDb)} dB",
                            value = d.digitalGainDb,
                            range = -6f..18f,
                            enabled = d.voiceEnhancementEnabled,
                            helper = "منفصل تماماً عن إعداد الحساسية لتجنب خلط القياس بالتضخيم",
                            onValueChange = { vm.updateDsp(d.copy(digitalGainDb = it)) }
                        )
                        SettingToggleRow("إزالة الضوضاء (Noise Suppression)", "تخميد ضجيج الخلفية بلطف", d.noiseSuppressionEnabled) {
                            vm.updateDsp(d.copy(noiseSuppressionEnabled = it))
                        }
                        LabeledSlider(
                            label = "شدة عزل الضوضاء: ${d.noiseSuppressionStrength}%",
                            value = d.noiseSuppressionStrength.toFloat(),
                            range = 0f..100f,
                            enabled = d.noiseSuppressionEnabled,
                            helper = "موازنة بين نقاء الخلفية وعدم حذف الكلمات الهادئة",
                            onValueChange = { vm.updateDsp(d.copy(noiseSuppressionStrength = it.roundToInt())) }
                        )
                        SettingToggleRow("مرشح الترددات العالية (High-Pass ~80Hz)", "يزيل الهدير المنخفض والضوضاء الثقيلة", d.highPassFilterEnabled) {
                            vm.updateDsp(d.copy(highPassFilterEnabled = it))
                        }
                        LabeledSlider(
                            label = "مخزن بداية الكلمة (Pre-Roll): ${d.preRollMs}ms",
                            value = d.preRollMs.toFloat(),
                            range = 0f..400f,
                            enabled = true,
                            helper = "يمنع قص أول حرف من الكلمات السريعة والهمس",
                            onValueChange = { vm.updateDsp(d.copy(preRollMs = it.roundToInt())) }
                        )
                        LabeledSlider(
                            label = "مهلة نهاية الكلمة (Hangover): ${d.hangoverMs}ms",
                            value = d.hangoverMs.toFloat(),
                            range = 100f..800f,
                            enabled = true,
                            helper = "يمنع قص أواخر الجمل والوقفات القصيرة",
                            onValueChange = { vm.updateDsp(d.copy(hangoverMs = it.roundToInt())) }
                        )
                    }
                }
            }

            "chunk_queue" -> {
                item {
                    val cq = prefs.chunkQueue
                    GlassCard(borderColor = CyanNeon.copy(alpha = 0.45f)) {
                        SectionHeader(
                            title = "حجم الدفعة الصوتية (Audio Chunk Size)",
                            subtitle = "الافتراضي 0 = أقل حجم عملي مدعوم (20ms / minBuffer) وليس صوتاً فارغاً",
                            icon = Icons.Rounded.Speed
                        )
                        SettingToggleRow("ضبط حجم الدفعة تلقائياً", "يتأقلم حسب سرعة الإنترنت (RTT)", cq.autoChunkSize) {
                            vm.updateChunkQueue(cq.copy(autoChunkSize = it))
                        }
                        LabeledSlider(
                            label = "Chunk Size: ${if (cq.chunkSizeMs == 0) "0 (أقل حجم عملي)" else "${cq.chunkSizeMs} ms"}",
                            value = cq.chunkSizeMs.toFloat(),
                            range = 0f..500f,
                            enabled = !cq.autoChunkSize,
                            helper = "قيم أصغر = سرعة أعلى؛ قيم أكبر = دقة سياقية أعلى واستهلاك طلبات أقل",
                            onValueChange = { vm.updateChunkQueue(cq.copy(chunkSizeMs = it.roundToInt())) }
                        )
                        val speedLabel = when {
                            cq.chunkSizeMs <= 40 -> "أعلى سرعة"
                            cq.chunkSizeMs <= 160 -> "متوازن"
                            else -> "بطيء نسبياً"
                        }
                        val accLabel = when {
                            cq.chunkSizeMs <= 40 -> "جيد جداً"
                            cq.chunkSizeMs <= 160 -> "ممتاز"
                            else -> "أعلى دقة"
                        }
                        val bwLabel = when {
                            cq.chunkSizeMs <= 40 -> "أعلى طلباً"
                            cq.chunkSizeMs <= 160 -> "متوسط"
                            else -> "اقتصادي"
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MetricChip("السرعة", speedLabel, CyanNeon, Modifier.weight(1f))
                            MetricChip("الدقة", accLabel, StatusMint, Modifier.weight(1f))
                            MetricChip("الاستهلاك", bwLabel, StatusAmber, Modifier.weight(1f))
                        }
                    }
                }
                item {
                    val cq = prefs.chunkQueue
                    GlassCard(borderColor = SkyElectric.copy(alpha = 0.45f)) {
                        SectionHeader(
                            title = "طابور التأخير الأقصى (Maximum Latency Queue)",
                            subtitle = "الافتراضي 0 = أقل طابور عملي (إطار نشط واحد فقط)",
                            icon = Icons.Rounded.Queue
                        )
                        SettingToggleRow("ضبط الطابور تلقائياً حسب الإنترنت", "يرفع المرونة مؤقتاً عند البطء فقط", cq.autoLatencyQueue) {
                            vm.updateChunkQueue(cq.copy(autoLatencyQueue = it))
                        }
                        LabeledSlider(
                            label = "Max Latency Queue: ${if (cq.maxLatencyQueueMs == 0) "0 (أقل طابور عملي)" else "${cq.maxLatencyQueueMs} ms"}",
                            value = cq.maxLatencyQueueMs.toFloat(),
                            range = 0f..3000f,
                            enabled = !cq.autoLatencyQueue,
                            helper = "يمنع تراكم الصوت القديم ويعطي الأولوية لأحدث كلام مع حفظ ترتيب الحوار",
                            onValueChange = { vm.updateChunkQueue(cq.copy(maxLatencyQueueMs = it.roundToInt())) }
                        )
                        SettingToggleRow("إسقاط الأقدم عند الضغط (Drop-Oldest)", "يتخلص بأمان من الإطارات المتأخرة", cq.dropOldestOnBackpressure) {
                            vm.updateChunkQueue(cq.copy(dropOldestOnBackpressure = it))
                        }
                    }
                }
            }

            "dubbing" -> {
                item {
                    val d = prefs.dubbing
                    GlassCard(borderColor = CyanNeon.copy(alpha = 0.45f)) {
                        SectionHeader(
                            title = "نظام الدبلجة الصوتية (النص المترجم فقط)",
                            subtitle = ttsStatus,
                            icon = Icons.Rounded.RecordVoiceOver
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            DubbingMode.entries.forEach { m ->
                                FilterChip(
                                    selected = d.mode == m,
                                    onClick = { vm.updateDubbing(d.copy(mode = m)) },
                                    label = { Text(if (m == DubbingMode.SUBTITLE_ONLY) "نص فقط" else "نص + دبلجة") },
                                    modifier = Modifier.weight(1f).testTag("dub_mode_${m.name}")
                                )
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { vm.toggleMuteDubbing() },
                                modifier = Modifier.weight(1f).height(48.dp).testTag("dub_screen_mute_button"),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (d.muted) StatusAmber else NavySurfaceElevated,
                                    contentColor = if (d.muted) NavyDeep else MaterialTheme.colorScheme.onSurface
                                )
                            ) {
                                Icon(if (d.muted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text(if (d.muted) "إلغاء الكتم" else "كتم الدبلجة فقط")
                            }
                            OutlinedButton(
                                onClick = { vm.testDubbingVoice() },
                                modifier = Modifier.weight(1f).height(48.dp).testTag("dub_test_voice_button")
                            ) { Text("اختبار الصوت") }
                        }
                        Text(
                            "ضمان أساسي: الدبلجة تقرأ النص العربي المترجم المستقر فقط عبر طابور مستقل مع إلغاء الجمل القديمة المنتهية، ولا تعيد قراءة صوت الممثل الأصلي أبداً.",
                            style = MaterialTheme.typography.bodySmall,
                            color = StatusMint
                        )
                    }
                }
                item {
                    val d = prefs.dubbing
                    GlassCard {
                        LabeledSlider("سرعة القراءة: ${"%.2f".format(d.speechRate)}x", d.speechRate, 0.6f..1.8f, true, "اضبط السرعة لمواكبة سرعة المشهد") {
                            vm.updateDubbing(d.copy(speechRate = it))
                        }
                        LabeledSlider("طبقة الصوت (Pitch): ${"%.2f".format(d.pitch)}", d.pitch, 0.6f..1.6f, true, "أقل = أعمق • أعلى = أحد") {
                            vm.updateDubbing(d.copy(pitch = it))
                        }
                        LabeledSlider("مستوى الصوت: ${(d.volume * 100).roundToInt()}%", d.volume, 0f..1f, true, "مستقل عن صوت التطبيقات الأخرى") {
                            vm.updateDubbing(d.copy(volume = it))
                        }
                        LabeledSlider("صلاحية جملة الدبلجة (TTL): ${d.maxSegmentTtlMs / 1000} ثوانٍ", d.maxSegmentTtlMs.toFloat(), 2000f..12000f, true, "إلغاء الجمل القديمة التي لم تعد متزامنة") {
                            vm.updateDubbing(d.copy(maxSegmentTtlMs = it.toLong()))
                        }
                        if (ttsEngines.isNotEmpty()) {
                            Text("محركات TTS المثبتة على الجهاز (مثل Google / فصيح / ناطق):", style = MaterialTheme.typography.labelLarge, color = CyanNeon)
                            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                ttsEngines.forEach { (pkg, label) ->
                                    FilterChip(
                                        selected = false,
                                        onClick = { vm.switchLocalTtsEngine(pkg) },
                                        label = { Text(label.ifBlank { pkg.substringAfterLast('.') }) }
                                    )
                                }
                            }
                        }
                        if (voices.isNotEmpty()) {
                            Text("الأصوات العربية المتوفرة:", style = MaterialTheme.typography.labelLarge, color = CyanNeon)
                            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                voices.forEach { v ->
                                    FilterChip(
                                        selected = d.selectedVoiceName == v.name,
                                        onClick = { vm.updateDubbing(d.copy(selectedVoiceName = v.name)) },
                                        label = { Text("${v.labelAr}${if (v.isOffline) " (محلي)" else ""}") }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    enabled: Boolean,
    helper: String,
    onValueChange: (Float) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
        )
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            enabled = enabled,
            colors = SliderDefaults.colors(
                thumbColor = CyanNeon,
                activeTrackColor = CyanNeon
            )
        )
        Text(
            text = helper,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
