package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.GlassCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.SettingToggleRow
import com.example.ui.theme.CyanNeon
import com.example.ui.theme.NavyDeep
import com.example.ui.theme.StatusMint
import com.example.ui.viewmodel.FayroozViewModel
import kotlin.math.roundToInt

@Composable
fun OverlaySettingsScreen(
    vm: FayroozViewModel,
    onOpenOverlayPermissionAndShow: () -> Unit
) {
    val prefs by vm.preferences.collectAsStateWithLifecycle()
    val twoLines by vm.twoLineDisplay.collectAsStateWithLifecycle()
    val ov = prefs.overlay

    val textColorOptions = listOf(0xFFF0F9FF, 0xFF22D3EE, 0xFFFDE047, 0xFF86EFAC, 0xFFFFFFFF)
    val bgColorOptions = listOf(0xFF060D1F, 0xFF000000, 0xFF102A43, 0xFF1F1638, 0xFF0F2922)

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(NavyDeep),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            GlassCard(borderColor = CyanNeon.copy(alpha = 0.5f)) {
                SectionHeader(
                    title = "إعدادات النافذة العائمة (سطران فقط)",
                    subtitle = "مستطيلة • سحب من المنتصف • تغيير الحجم من الحواف • دون نقاط (...)",
                    icon = Icons.Rounded.Layers
                )
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        modifier = Modifier
                            .width(ov.widthDp.dp.coerceIn(180.dp, 340.dp))
                            .height(ov.heightDp.dp.coerceIn(58.dp, 130.dp)),
                        shape = RoundedCornerShape(ov.cornerRadiusDp.dp),
                        color = Color(ov.backgroundColorHex).copy(alpha = ov.backgroundOpacity),
                        border = BorderStroke(1.dp, CyanNeon.copy(alpha = 0.55f))
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            if (ov.showText) {
                                Text(
                                    text = twoLines.first.ifBlank { "أحدث جملة مترجمة تظهر في السطر الأول" },
                                    color = Color(ov.textColorHex),
                                    fontSize = ov.fontSizeSp.sp,
                                    maxLines = 1
                                )
                                Text(
                                    text = twoLines.second.ifBlank { "والجملة الأحدث منها تظهر مباشرة بالأسفل" },
                                    color = Color(ov.textColorHex),
                                    fontSize = ov.fontSizeSp.sp,
                                    maxLines = 1
                                )
                            } else {
                                Text("النص مخفي مؤقتاً", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                            }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onOpenOverlayPermissionAndShow,
                        modifier = Modifier.weight(1f).height(48.dp).testTag("show_real_overlay_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = CyanNeon, contentColor = NavyDeep)
                    ) {
                        Icon(Icons.Rounded.Visibility, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("تشغيل النافذة الحقيقية", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = { vm.resetOverlayBounds() },
                        modifier = Modifier.height(48.dp).testTag("reset_overlay_button")
                    ) {
                        Icon(Icons.Rounded.RestartAlt, contentDescription = "إعادة الموقع الافتراضي")
                    }
                }
            }
        }

        item {
            GlassCard {
                SettingToggleRow("تفعيل النافذة العائمة", "تُحفظ الأبعاد والموقع تلقائياً", ov.enabled) {
                    vm.updateOverlay(ov.copy(enabled = it))
                }
                SettingToggleRow("إظهار النص المترجم", "يمكن إخفاؤه بسرعة دون إغلاق الجلسة", ov.showText) {
                    vm.updateOverlay(ov.copy(showText = it))
                }
                SettingToggleRow("حماية من التصوير (FLAG_SECURE)", "يستثني النافذة العائمة من تسجيل الشاشة", ov.secureFlag) {
                    vm.updateOverlay(ov.copy(secureFlag = it))
                }

                Text("شفافية الخلفية: ${(ov.backgroundOpacity * 100).roundToInt()}%", style = MaterialTheme.typography.bodyMedium)
                Slider(
                    value = ov.backgroundOpacity,
                    onValueChange = { vm.updateOverlay(ov.copy(backgroundOpacity = it)) },
                    valueRange = 0f..1f
                )

                Text("حجم الخط: ${ov.fontSizeSp.roundToInt()} sp", style = MaterialTheme.typography.bodyMedium)
                Slider(
                    value = ov.fontSizeSp,
                    onValueChange = { vm.updateOverlay(ov.copy(fontSizeSp = it)) },
                    valueRange = 12f..24f
                )

                Text("العرض: ${ov.widthDp} dp", style = MaterialTheme.typography.bodyMedium)
                Slider(
                    value = ov.widthDp.toFloat(),
                    onValueChange = { vm.updateOverlay(ov.copy(widthDp = it.roundToInt())) },
                    valueRange = 180f..420f
                )

                Text("الارتفاع: ${ov.heightDp} dp", style = MaterialTheme.typography.bodyMedium)
                Slider(
                    value = ov.heightDp.toFloat(),
                    onValueChange = { vm.updateOverlay(ov.copy(heightDp = it.roundToInt())) },
                    valueRange = 58f..150f
                )

                Text("استدارة الحواف: ${ov.cornerRadiusDp} dp", style = MaterialTheme.typography.bodyMedium)
                Slider(
                    value = ov.cornerRadiusDp.toFloat(),
                    onValueChange = { vm.updateOverlay(ov.copy(cornerRadiusDp = it.roundToInt())) },
                    valueRange = 0f..30f
                )

                Text("لون النص", style = MaterialTheme.typography.bodyMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    textColorOptions.forEach { hex ->
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Color(hex))
                                .clickable { vm.updateOverlay(ov.copy(textColorHex = hex)) }
                        )
                    }
                }

                Text("لون الخلفية", style = MaterialTheme.typography.bodyMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    bgColorOptions.forEach { hex ->
                        Surface(
                            modifier = Modifier
                                .size(38.dp)
                                .clickable { vm.updateOverlay(ov.copy(backgroundColorHex = hex)) },
                            shape = CircleShape,
                            color = Color(hex),
                            border = BorderStroke(if (ov.backgroundColorHex == hex) 2.dp else 1.dp, if (ov.backgroundColorHex == hex) CyanNeon else StatusMint.copy(alpha = 0.3f))
                        ) {}
                    }
                }
            }
        }
    }
}
