package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.model.DialectCatalog
import com.example.core.model.OperatingPreset
import com.example.ui.components.GlassCard
import com.example.ui.components.MetricChip
import com.example.ui.components.SectionHeader
import com.example.ui.components.SettingToggleRow
import com.example.ui.components.StatusPill
import com.example.ui.theme.CyanNeon
import com.example.ui.theme.NavyBorder
import com.example.ui.theme.NavyDeep
import com.example.ui.theme.NavySurfaceElevated
import com.example.ui.theme.SkyElectric
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusMint
import com.example.ui.viewmodel.FayroozViewModel
import kotlin.math.roundToInt

@Composable
fun DiagnosticsAndMoreScreen(vm: FayroozViewModel, initialTab: String = "perf") {
    val ctx = LocalContext.current
    val prefs by vm.preferences.collectAsStateWithLifecycle()
    val telemetry by vm.telemetry.collectAsStateWithLifecycle()
    val logs by vm.logs.collectAsStateWithLifecycle()
    val history by vm.history.collectAsStateWithLifecycle()
    val cacheCount by vm.cacheCount.collectAsStateWithLifecycle()

    var tab by remember(initialTab) { mutableStateOf(initialTab) }
    var searchHistory by remember { mutableStateOf("") }
    var confirmWipe by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(NavyDeep),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(selected = tab == "perf", onClick = { tab = "perf" }, label = { Text("الأداء") }, modifier = Modifier.weight(1f))
                FilterChip(selected = tab == "history", onClick = { tab = "history" }, label = { Text("السجل") }, modifier = Modifier.weight(1f))
                FilterChip(selected = tab == "presets", onClick = { tab = "presets" }, label = { Text("الأوضاع") }, modifier = Modifier.weight(1f))
                FilterChip(selected = tab == "privacy", onClick = { tab = "privacy" }, label = { Text("الخصوصية") }, modifier = Modifier.weight(1f))
            }
        }

        when (tab) {
            "perf" -> {
                item {
                    GlassCard {
                        SectionHeader(
                            title = "مراقب الأداء والتشخيص (Performance Monitor)",
                            subtitle = "المحرك النشط: ${telemetry.activeEngineLabel}",
                            icon = Icons.Rounded.MonitorHeart
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MetricChip("التقاط الصوت", "${telemetry.captureLatencyMs}ms", CyanNeon, Modifier.weight(1f))
                            MetricChip("التعرف ASR", "${telemetry.asrLatencyMs}ms", SkyElectric, Modifier.weight(1f))
                            MetricChip("الترجمة", "${telemetry.translationLatencyMs}ms", StatusMint, Modifier.weight(1f))
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MetricChip("ظهور النص", "${telemetry.displayLatencyMs}ms", CyanNeon, Modifier.weight(1f))
                            MetricChip("الدبلجة", "${telemetry.dubbingLatencyMs}ms", StatusAmber, Modifier.weight(1f))
                            MetricChip("P95 التأخير", "${telemetry.p95LatencyMs}ms", StatusCoral, Modifier.weight(1f))
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MetricChip("متوسط", "${telemetry.avgLatencyMs}ms", CyanNeon, Modifier.weight(1f))
                            MetricChip("فشل", "${"%.1f".format(telemetry.recognitionFailureRatePct)}%", StatusAmber, Modifier.weight(1f))
                            MetricChip("مكرر", "${telemetry.duplicateCount}", StatusMint, Modifier.weight(1f))
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MetricChip("RAM", "${telemetry.ramUsedMb}/${telemetry.ramMaxMb}M", SkyElectric, Modifier.weight(1f))
                            MetricChip("CPU ≈", "${telemetry.cpuLoadPct.roundToInt()}%", CyanNeon, Modifier.weight(1f))
                            MetricChip("البطارية", "${telemetry.batteryLevelPct}%", StatusMint, Modifier.weight(1f))
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MetricChip("إسقاط إطارات", "${telemetry.droppedFrames}", StatusAmber, Modifier.weight(1f))
                            MetricChip("الحدث الصوتي", telemetry.currentEvent.labelAr, CyanNeon, Modifier.weight(1f))
                            MetricChip("استدعاءات API", "${telemetry.apiCallsCount}", SkyElectric, Modifier.weight(1f))
                        }
                    }
                }
                item {
                    GlassCard {
                        Text("التشخيص الذاتي واقتراحات التحسين", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        telemetry.diagnosis.forEach { d ->
                            val c = when (d.severity) {
                                "critical" -> StatusCoral
                                "warn" -> StatusAmber
                                else -> StatusMint
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = c.copy(alpha = 0.1f),
                                border = BorderStroke(1.dp, c.copy(alpha = 0.4f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(d.titleAr, style = MaterialTheme.typography.titleSmall, color = c, fontWeight = FontWeight.Bold)
                                    Text(d.detailAr, style = MaterialTheme.typography.bodySmall)
                                    Text("الاقتراح: ${d.recommendationAr}", style = MaterialTheme.typography.labelMedium, color = CyanNeon)
                                }
                            }
                        }
                    }
                }
                item {
                    GlassCard {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("سجل الأخطاء والتشخيص (${logs.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            TextButton(onClick = { vm.clearLogs() }) { Text("مسح") }
                        }
                        if (logs.isEmpty()) {
                            Text("لا توجد أخطاء مسجلة حالياً.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            logs.take(25).forEach { log ->
                                Text(
                                    "[${log.level}] ${log.tag}: ${log.message}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (log.level == "ERROR") StatusCoral else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            "history" -> {
                item {
                    GlassCard {
                        SectionHeader(
                            title = "سجل الترجمة والكاش الذكي",
                            subtitle = "كاش الترجمات المتكررة: $cacheCount عنصر",
                            icon = Icons.Rounded.History
                        )
                        SettingToggleRow(
                            title = "حفظ سجل الترجمة اختيارياً",
                            subtitle = "معطل افتراضياً لزيادة الخصوصية",
                            checked = prefs.privacy.saveHistory,
                            onCheckedChange = { vm.updatePrivacy(prefs.privacy.copy(saveHistory = it)) }
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    val text = vm.buildExportText()
                                    if (text.isNotBlank()) {
                                        val share = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_TEXT, text)
                                        }
                                        ctx.startActivity(Intent.createChooser(share, "تصدير سجل الترجمة"))
                                    }
                                },
                                enabled = history.isNotEmpty(),
                                modifier = Modifier.weight(1f).height(48.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = CyanNeon, contentColor = NavyDeep)
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("تصدير")
                            }
                            OutlinedButton(
                                onClick = { vm.clearHistory() },
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) { Text("حذف السجل") }
                            OutlinedButton(
                                onClick = { vm.clearCache() },
                                modifier = Modifier.height(48.dp)
                            ) { Text("الكاش") }
                        }
                        OutlinedTextField(
                            value = searchHistory,
                            onValueChange = { searchHistory = it },
                            label = { Text("ابحث في السجل...") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                val filtered = history.filter {
                    searchHistory.isBlank() || it.sourceText.contains(searchHistory, true) || it.translatedText.contains(searchHistory, true)
                }
                if (filtered.isEmpty()) {
                    item {
                        GlassCard {
                            Text("لا توجد سجلات محفوظة حالياً. فعّل خيار «حفظ سجل الترجمة» أو أجرِ ترجمة جديدة.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                } else {
                    items(filtered, key = { it.id }) { h ->
                        GlassCard {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                StatusPill(DialectCatalog.findById(h.dialectId).nameAr, CyanNeon)
                                Text("${h.engineName} • ${h.latencyMs}ms", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(h.translatedText, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                            Text(h.sourceText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            "presets" -> {
                items(OperatingPreset.entries, key = { it.id }) { preset ->
                    val selected = prefs.activePresetId == preset.id
                    Surface(
                        onClick = { vm.applyPreset(preset) },
                        shape = RoundedCornerShape(16.dp),
                        color = if (selected) CyanNeon.copy(alpha = 0.14f) else NavySurfaceElevated,
                        border = BorderStroke(1.dp, if (selected) CyanNeon else NavyBorder),
                        modifier = Modifier.fillMaxWidth().testTag("preset_card_${preset.id}")
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Rounded.Tune, contentDescription = null, tint = CyanNeon)
                                    Text(preset.titleAr, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                }
                                StatusPill(if (selected) "مفعّل ✓" else "تطبيق", if (selected) StatusMint else CyanNeon)
                            }
                            Text(preset.descAr, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                "حساسية ${preset.dsp.sensitivity} • Chunk ${preset.chunkQueue.chunkSizeMs}ms • Queue ${preset.chunkQueue.maxLatencyQueueMs}ms • ${preset.dubbingMode.labelAr}",
                                style = MaterialTheme.typography.labelSmall,
                                color = SkyElectric
                            )
                        }
                    }
                }
            }

            "privacy" -> {
                item {
                    GlassCard(borderColor = StatusMint.copy(alpha = 0.45f)) {
                        SectionHeader(
                            title = "الخصوصية والأمان",
                            subtitle = "الشفافية الكاملة حول مكان معالجة الصوت وتخزين البيانات",
                            icon = Icons.Rounded.PrivacyTip
                        )
                        Text(
                            "• لا يُحفظ أي صوت خام على الجهاز نهائياً.\n" +
                                "• مفتاح Gemini API الشخصي مشفر محلياً على جهازك عبر Android Keystore (AES-256-GCM).\n" +
                                "• يتصل التطبيق مباشرة بواجهة Gemini API الرسمية باستخدام مفتاحك فقط (بدون خوادم وسيطة أو Firebase).\n" +
                                "• لا يبدأ التقاط صوت النظام إلا بعد موافقة MediaProjection في كل جلسة (Android 14+).\n" +
                                "• صلاحية RECORD_AUDIO مطلوبة تقنياً لآلية AudioPlaybackCapture فقط، والميكروفون غير مستخدم كمصدر ترجمة.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        SettingToggleRow(
                            title = "تفعيل كاش الترجمات المتكررة",
                            subtitle = "يُسرّع الاستجابة ويخفض استهلاك البيانات وAPI",
                            checked = prefs.privacy.enableTranslationCache,
                            onCheckedChange = { vm.updatePrivacy(prefs.privacy.copy(enableTranslationCache = it)) }
                        )
                        Text("مدة الاحتفاظ بالسجل: ${prefs.privacy.retentionDays} أيام", style = MaterialTheme.typography.bodyMedium)
                        Slider(
                            value = prefs.privacy.retentionDays.toFloat(),
                            onValueChange = { vm.updatePrivacy(prefs.privacy.copy(retentionDays = it.roundToInt())) },
                            valueRange = 1f..90f
                        )
                        Button(
                            onClick = { confirmWipe = true },
                            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("wipe_all_data_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = StatusCoral, contentColor = NavyDeep)
                        ) {
                            Icon(Icons.Rounded.DeleteForever, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("حذف جميع البيانات والمفاتيح والإعدادات", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    if (confirmWipe) {
        AlertDialog(
            onDismissRequest = { confirmWipe = false },
            title = { Text("تأكيد المسح الكامل") },
            text = { Text("سيتم حذف سجل الترجمة، الكاش، جميع مفاتيح API المشفرة، السجلات، واستعادة الإعدادات الافتراضية.") },
            confirmButton = {
                Button(
                    onClick = {
                        vm.wipeAllData()
                        confirmWipe = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusCoral, contentColor = NavyDeep)
                ) { Text("مسح الكل") }
            },
            dismissButton = {
                TextButton(onClick = { confirmWipe = false }) { Text("إلغاء") }
            }
        )
    }
}
