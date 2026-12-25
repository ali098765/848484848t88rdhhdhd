package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.model.DialectCatalog
import com.example.core.model.DubbingMode
import com.example.core.model.OperatingPreset
import com.example.core.model.SessionStatus
import com.example.ui.components.GeminiApiKeyCard
import com.example.ui.components.GlassCard
import com.example.ui.components.LiveWaveformBar
import com.example.ui.components.MetricChip
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.TwoLineSubtitleBox
import com.example.ui.theme.CyanNeon
import com.example.ui.theme.NavyBorder
import com.example.ui.theme.NavyDeep
import com.example.ui.theme.NavySurfaceElevated
import com.example.ui.theme.SkyElectric
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusMint
import com.example.ui.viewmodel.FayroozViewModel
import com.example.ui.viewmodel.SandboxTranslationState

@Composable
fun HomeScreen(
    vm: FayroozViewModel,
    onRequestStartCapture: () -> Unit,
    onStopCapture: () -> Unit,
    onOpenOverlayPermissionAndShow: () -> Unit,
    onNavigate: (String) -> Unit
) {
    val prefs by vm.preferences.collectAsStateWithLifecycle()
    val status by vm.sessionStatus.collectAsStateWithLifecycle()
    val statusMsg by vm.sessionMessage.collectAsStateWithLifecycle()
    val twoLines by vm.twoLineDisplay.collectAsStateWithLifecycle()
    val telemetry by vm.telemetry.collectAsStateWithLifecycle()
    val sandboxState by vm.sandboxState.collectAsStateWithLifecycle()
    val geminiKeyEntry by vm.geminiKeyEntry.collectAsStateWithLifecycle()
    val keyTesting by vm.keyTesting.collectAsStateWithLifecycle()
    val keyTestMessage by vm.keyTestMessage.collectAsStateWithLifecycle()
    val keyTestOk by vm.keyTestOk.collectAsStateWithLifecycle()

    val decision = remember(prefs.engines, prefs.language.selectedDialectId, geminiKeyEntry) { vm.currentEngineDecision() }
    val activeDialect = remember(prefs.language.selectedDialectId) { DialectCatalog.findById(prefs.language.selectedDialectId) }
    val activePreset = remember(prefs.activePresetId) {
        OperatingPreset.entries.firstOrNull { it.id == prefs.activePresetId } ?: OperatingPreset.SMART_AUTO
    }

    var testInput by remember { mutableStateOf("") }
    val isCapturing = status == SessionStatus.CAPTURING || status == SessionStatus.CONNECTING || status == SessionStatus.AUDIO_PAUSED

    val statusColor = when (status) {
        SessionStatus.CAPTURING -> StatusMint
        SessionStatus.CONNECTING, SessionStatus.RECONNECTING, SessionStatus.AUDIO_PAUSED -> StatusAmber
        SessionStatus.PROJECTION_LOST, SessionStatus.ERROR -> StatusCoral
        else -> CyanNeon
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(NavyDeep),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Prominent Gemini API Key setup card at the VERY TOP when key is missing
        if (geminiKeyEntry == null) {
            item(key = "home_gemini_key_setup") {
                GeminiApiKeyCard(
                    storedEntry = null,
                    isTesting = keyTesting,
                    testMessage = keyTestMessage,
                    testOk = keyTestOk,
                    onSaveAndTest = { vm.saveAndTestGeminiKey(it) },
                    onRetest = { vm.retestSavedGeminiKey() },
                    onDelete = { vm.deleteGeminiKey() }
                )
            }
        }

        // Hero Banner
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.dp, CyanNeon.copy(alpha = 0.35f)),
                color = Color(0xFF0A1630)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(178.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.hero_fayrooz_wave_1798159097891),
                        contentDescription = "خلفية موجات Fayrooz AI الصوتية",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        NavyDeep.copy(alpha = 0.45f),
                                        NavyDeep.copy(alpha = 0.88f)
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "Fayrooz AI",
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = Color.White
                                )
                                Text(
                                    text = "محرك Gemini المباشر • صوت النظام • سطران",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CyanNeon
                                )
                            }
                            StatusPill(text = status.labelAr, color = statusColor)
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            LiveWaveformBar(
                                isActive = isCapturing || sandboxState is SandboxTranslationState.Streaming,
                                rmsLevel = telemetry.audioLevelRms
                            )
                            Text(
                                text = statusMsg,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // Primary Controls: Start/Stop System Audio Capture + Instant Mute Dubbing
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { if (isCapturing) onStopCapture() else onRequestStartCapture() },
                    modifier = Modifier
                        .weight(1.35f)
                        .height(52.dp)
                        .testTag("start_stop_capture_button"),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isCapturing) StatusCoral else CyanNeon,
                        contentColor = NavyDeep
                    )
                ) {
                    Icon(
                        imageVector = if (isCapturing) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                        contentDescription = null
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (isCapturing) "إيقاف الالتقاط" else "بدء صوت النظام",
                        fontWeight = FontWeight.Bold
                    )
                }

                OutlinedButton(
                    onClick = { vm.toggleMuteDubbing() },
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("mute_dubbing_button"),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(
                        1.dp,
                        if (prefs.dubbing.muted) StatusAmber else NavyBorder
                    )
                ) {
                    Icon(
                        imageVector = if (prefs.dubbing.muted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                        contentDescription = "كتم أو تشغيل الدبلجة",
                        tint = if (prefs.dubbing.muted) StatusAmber else CyanNeon
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = if (prefs.dubbing.muted) "مكتوم" else "الدبلجة",
                        color = if (prefs.dubbing.muted) StatusAmber else MaterialTheme.colorScheme.onBackground
                    )
                }
            }
        }

        // Strict 2-Line Floating Subtitle Live Preview
        item {
            GlassCard {
                SectionHeader(
                    title = "معاينة النافذة العائمة (سطران كحد أقصى)",
                    subtitle = "اللهجة النشطة: ${activeDialect.nameAr} • دون نقاط (...)",
                    icon = Icons.Rounded.PictureInPictureAlt
                )
                TwoLineSubtitleBox(
                    line1 = twoLines.first,
                    line2 = twoLines.second,
                    bgColor = Color(prefs.overlay.backgroundColorHex).copy(alpha = prefs.overlay.backgroundOpacity),
                    textColor = Color(prefs.overlay.textColorHex),
                    cornerRadiusDp = prefs.overlay.cornerRadiusDp,
                    showText = prefs.overlay.showText
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onOpenOverlayPermissionAndShow,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("launch_overlay_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("إظهار فوق التطبيقات")
                    }
                    OutlinedButton(
                        onClick = { onNavigate("overlay") },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("customize_overlay_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("تخصيص النافذة")
                    }
                }
            }
        }

        // Direct Gemini API Live Streaming Translation Sandbox
        item {
            GlassCard(borderColor = SkyElectric.copy(alpha = 0.45f)) {
                SectionHeader(
                    title = "اختبار الترجمة الفورية (Gemini API)",
                    subtitle = "النموذج النشط: ${decision.translationProvider.name} بلهجة ${activeDialect.nameAr}",
                    icon = Icons.Rounded.AutoAwesome
                )
                OutlinedTextField(
                    value = testInput,
                    onValueChange = { testInput = it },
                    placeholder = { Text("اكتب أو الصق أي جملة بأي لغة (مثل: What's up? I didn't see that coming!)") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sandbox_input"),
                    maxLines = 3,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = CyanNeon,
                        unfocusedBorderColor = NavyBorder,
                        focusedContainerColor = NavySurfaceElevated,
                        unfocusedContainerColor = NavySurfaceElevated
                    ),
                    shape = RoundedCornerShape(14.dp)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { vm.runLiveTranslationTest(testInput) },
                        enabled = testInput.isNotBlank() && sandboxState !is SandboxTranslationState.Loading,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("sandbox_translate_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = CyanNeon, contentColor = NavyDeep)
                    ) {
                        if (sandboxState is SandboxTranslationState.Loading) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = NavyDeep, strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Rounded.Translate, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("ترجمة فورية الآن", fontWeight = FontWeight.Bold)
                        }
                    }
                    OutlinedButton(
                        onClick = { vm.testDubbingVoice() },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("sandbox_dub_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.RecordVoiceOver, contentDescription = "اختبار دبلجة Gemini TTS")
                    }
                }

                AnimatedVisibility(visible = sandboxState !is SandboxTranslationState.Idle) {
                    when (val st = sandboxState) {
                        is SandboxTranslationState.Streaming -> Text(
                            text = st.partialArabic,
                            style = MaterialTheme.typography.titleMedium,
                            color = CyanNeon
                        )
                        is SandboxTranslationState.Success -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = st.arabicText,
                                style = MaterialTheme.typography.titleMedium,
                                color = StatusMint
                            )
                            Text(
                                text = "${if (st.fromCache) "من الكاش الذكي" else "استجابة مباشرة من Gemini"} • ${st.latencyMs}ms",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        is SandboxTranslationState.Error -> Text(
                            text = "خطأ: ${st.message}",
                            style = MaterialTheme.typography.bodySmall,
                            color = StatusCoral
                        )
                        else -> Unit
                    }
                }
            }
        }

        // Quick Metrics Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MetricChip("P95 التأخير", "${telemetry.p95LatencyMs}ms", CyanNeon, Modifier.weight(1f))
                MetricChip("Chunk", if (prefs.chunkQueue.chunkSizeMs == 0) "0 (أقل)" else "${prefs.chunkQueue.chunkSizeMs}ms", SkyElectric, Modifier.weight(1f))
                MetricChip("Queue", if (prefs.chunkQueue.maxLatencyQueueMs == 0) "0 (أقل)" else "${prefs.chunkQueue.maxLatencyQueueMs}ms", StatusMint, Modifier.weight(1f))
            }
        }

        // Quick Operating Presets Carousel (10 presets)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "أوضاع التشغيل السريعة (10 أوضاع)",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "عرض الكل",
                        style = MaterialTheme.typography.labelLarge,
                        color = CyanNeon,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onNavigate("presets") }
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OperatingPreset.entries.forEach { preset ->
                        val selected = preset.id == activePreset.id
                        FilterChip(
                            selected = selected,
                            onClick = { vm.applyPreset(preset) },
                            label = { Text(preset.titleAr) },
                            modifier = Modifier.testTag("preset_chip_${preset.id}"),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CyanNeon.copy(alpha = 0.22f),
                                selectedLabelColor = CyanNeon
                            )
                        )
                    }
                }
            }
        }

        // Quick Navigation Tiles
        item {
            GlassCard {
                SectionHeader(
                    title = "مركز الإعدادات والتحكم الكامل",
                    subtitle = "الوضع الحالي: ${activePreset.titleAr} • ${prefs.dubbing.mode.labelAr}",
                    icon = Icons.Rounded.Tune
                )
                QuickNavRow(
                    "محرك Gemini ومفتاح API والمقارنة",
                    if (geminiKeyEntry != null) "المفتاح محفوظ ومشفر • ${decision.translationProvider.name}" else "بانتظار إضافة مفتاح Gemini API",
                    Icons.Rounded.Memory
                ) { onNavigate("engines") }
                QuickNavRow(
                    "اللغات واللهجات العربية (20 لهجة + القاموس)",
                    activeDialect.nameAr,
                    Icons.Rounded.Translate
                ) { onNavigate("dialects") }
                QuickNavRow(
                    "إعدادات الصوت، الحساسية، Chunk، Queue، الدبلجة",
                    "حساسية ${prefs.dsp.sensitivity} • ${if (prefs.dubbing.mode == DubbingMode.SUBTITLE_AND_DUBBING) "مع دبلجة Gemini" else "نص فقط"}",
                    Icons.Rounded.GraphicEq
                ) { onNavigate("audio") }
                QuickNavRow(
                    "الأداء والتشخيص والسجل والخصوصية",
                    "RAM ${telemetry.ramUsedMb}MB • بطارية ${telemetry.batteryLevelPct}%",
                    Icons.Rounded.Speed
                ) { onNavigate("diagnostics") }
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun QuickNavRow(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = NavySurfaceElevated,
        border = BorderStroke(1.dp, NavyBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(icon, contentDescription = null, tint = CyanNeon, modifier = Modifier.size(22.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Medium)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        }
    }
}
