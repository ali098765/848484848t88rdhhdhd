package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Book
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import com.example.core.model.DialectCatalog
import com.example.ui.components.GlassCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.SettingToggleRow
import com.example.ui.components.StatusPill
import com.example.ui.theme.CyanNeon
import com.example.ui.theme.NavyBorder
import com.example.ui.theme.NavyDeep
import com.example.ui.theme.NavySurfaceElevated
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusMint
import com.example.ui.viewmodel.FayroozViewModel

@Composable
fun LanguageDialectsScreen(vm: FayroozViewModel) {
    val prefs by vm.preferences.collectAsStateWithLifecycle()
    val glossary by vm.glossary.collectAsStateWithLifecycle()
    val lang = prefs.language
    val selectedDialect = remember(lang.selectedDialectId) { DialectCatalog.findById(lang.selectedDialectId) }

    var newSourceTerm by remember { mutableStateOf("") }
    var newTargetTerm by remember { mutableStateOf("") }
    var searchDialect by remember { mutableStateOf("") }

    val filteredDialects = remember(searchDialect) {
        if (searchDialect.isBlank()) DialectCatalog.allDialects
        else DialectCatalog.allDialects.filter {
            it.nameAr.contains(searchDialect) || it.regionAr.contains(searchDialect)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(NavyDeep),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            GlassCard {
                SectionHeader(
                    title = "التعرف التلقائي على لغة المتحدث",
                    subtitle = "اللغة النهائية للترجمة: العربية دائماً",
                    icon = Icons.Rounded.Language
                )
                SettingToggleRow(
                    title = "اكتشاف اللغة وتغيّرها تلقائياً",
                    subtitle = "لا يطالبك بتحديد لغة المتحدث كل مرة ويدعم أكثر من متحدث",
                    checked = lang.autoDetectSource,
                    onCheckedChange = { vm.updateLanguage(lang.copy(autoDetectSource = it)) }
                )
                SettingToggleRow(
                    title = "الكلام المختلط بين لغتين (Code-Switching)",
                    subtitle = "يتعامل بسلاسة مع خلط العربية والإنجليزية أو غيرها",
                    checked = lang.codeSwitchingEnabled,
                    onCheckedChange = { vm.updateLanguage(lang.copy(codeSwitchingEnabled = it)) }
                )
                SettingToggleRow(
                    title = "تمييز المتحدثين (Speaker Diarization)",
                    subtitle = "يمنع دمج كلام شخصين ويحافظ على ترتيب الحوار",
                    checked = lang.speakerDiarizationEnabled,
                    onCheckedChange = { vm.updateLanguage(lang.copy(speakerDiarizationEnabled = it)) }
                )
                SettingToggleRow(
                    title = "وصف الأصوات غير الكلامية اختيارياً",
                    subtitle = "ضحك، صراخ، بكاء، موسيقى، مؤثرات صوتية",
                    checked = lang.showNonSpeechTagsInSubtitle,
                    onCheckedChange = { vm.updateLanguage(lang.copy(showNonSpeechTagsInSubtitle = it)) }
                )
                if (!lang.autoDetectSource) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        DialectCatalog.sourceLanguages.forEach { (code, label) ->
                            FilterChip(
                                selected = lang.manualSourceLanguage == code,
                                onClick = { vm.updateLanguage(lang.copy(manualSourceLanguage = code)) },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            }
        }

        // Strict Translation Fidelity Rules
        item {
            GlassCard(borderColor = StatusMint.copy(alpha = 0.45f)) {
                SectionHeader(
                    title = "قواعد الأمانة في الترجمة",
                    subtitle = "ضبط أسلوب المترجم دون تحريف أو تلطيف",
                    icon = Icons.Rounded.Verified
                )
                val f = lang.fidelity
                SettingToggleRow("عدم حذف الشتائم أو الأخطاء الأصلية", "ترجمة مطابقة للأصل كما قيل", f.preserveProfanityAndErrors) {
                    vm.updateLanguage(lang.copy(fidelity = f.copy(preserveProfanityAndErrors = it)))
                }
                SettingToggleRow("منع اختراع كلام غير موجود", "لا شروح ولا إضافات من الذكاء الاصطناعي", f.forbidInventingContent) {
                    vm.updateLanguage(lang.copy(fidelity = f.copy(forbidInventingContent = it)))
                }
                SettingToggleRow("عدم التحويل للفصحى إلا عند اختيارها", "الالتزام الكامل باللهجة المحددة", f.neverForceMsaUnlessSelected) {
                    vm.updateLanguage(lang.copy(fidelity = f.copy(neverForceMsaUnlessSelected = it)))
                }
                SettingToggleRow("الحفاظ على الأسماء والأماكن", "عدم ترجمة أسماء العلم", f.preserveProperNames) {
                    vm.updateLanguage(lang.copy(fidelity = f.copy(preserveProperNames = it)))
                }
                SettingToggleRow("علامات الترقيم الذكية", "ترقيم طبيعي يسهل القراءة السريعة", f.smartPunctuation) {
                    vm.updateLanguage(lang.copy(fidelity = f.copy(smartPunctuation = it)))
                }
                OutlinedTextField(
                    value = lang.customStyleInstruction,
                    onValueChange = { vm.updateLanguage(lang.copy(customStyleInstruction = it)) },
                    label = { Text("تخصيص إضافي لأسلوب الترجمة (اختياري)") },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 2
                )
            }
        }

        // Personal & Technical Glossary
        item {
            GlassCard {
                SectionHeader(
                    title = "القاموس الشخصي والمصطلحات الفنية",
                    subtitle = "تُعطى الأولوية القصوى في الترجمة (${glossary.size} مصطلح)",
                    icon = Icons.Rounded.Book
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newSourceTerm,
                        onValueChange = { newSourceTerm = it },
                        label = { Text("الكلمة الأصلية") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("glossary_source_input")
                    )
                    OutlinedTextField(
                        value = newTargetTerm,
                        onValueChange = { newTargetTerm = it },
                        label = { Text("الترجمة المعتمدة") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("glossary_target_input")
                    )
                }
                Button(
                    onClick = {
                        vm.addGlossaryTerm(newSourceTerm, newTargetTerm, lang.selectedDialectId, "شخصي")
                        newSourceTerm = ""
                        newTargetTerm = ""
                    },
                    enabled = newSourceTerm.isNotBlank() && newTargetTerm.isNotBlank(),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("add_glossary_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = CyanNeon, contentColor = NavyDeep)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("إضافة إلى قاموس ${selectedDialect.nameAr}", fontWeight = FontWeight.Bold)
                }
                glossary.forEach { term ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = NavySurfaceElevated,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("${term.sourceTerm}  ←  ${term.targetTerm}", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            IconButton(onClick = { vm.deleteGlossaryTerm(term.id) }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "حذف المصطلح", tint = StatusCoral)
                            }
                        }
                    }
                }
            }
        }

        // All 20 Arabic Dialects + 3 MSA Styles
        item {
            OutlinedTextField(
                value = searchDialect,
                onValueChange = { searchDialect = it },
                label = { Text("ابحث في الفصحى والـ 20 لهجة عربية") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("search_dialect_input")
            )
        }

        items(filteredDialects, key = { it.id }) { dialect ->
            val selected = dialect.id == lang.selectedDialectId
            Surface(
                onClick = { vm.updateLanguage(lang.copy(selectedDialectId = dialect.id)) },
                shape = RoundedCornerShape(16.dp),
                color = if (selected) CyanNeon.copy(alpha = 0.14f) else NavySurfaceElevated,
                border = BorderStroke(1.dp, if (selected) CyanNeon else NavyBorder),
                modifier = Modifier.fillMaxWidth().testTag("dialect_${dialect.id}")
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(dialect.nameAr, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = if (selected) CyanNeon else MaterialTheme.colorScheme.onSurface)
                        StatusPill(if (selected) "مختارة ✓" else dialect.regionAr, if (selected) CyanNeon else StatusMint)
                    }
                    Text(dialect.sampleStyleAr, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (dialect.builtinGlossary.isNotEmpty()) {
                        Text(
                            "قاموس مدمج: " + dialect.builtinGlossary.entries.take(3).joinToString(" • ") { "${it.key}=${it.value}" },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
