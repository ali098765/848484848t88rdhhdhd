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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.model.AvailableGeminiModel
import com.example.core.model.EngineRole
import com.example.core.model.PricingTier
import com.example.core.model.ProviderCatalog
import com.example.core.model.ProviderDescriptor
import com.example.ui.components.GeminiApiKeyCard
import com.example.ui.components.GlassCard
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

@Composable
fun EnginesScreen(vm: FayroozViewModel) {
    val prefs by vm.preferences.collectAsStateWithLifecycle()
    val results by vm.comparisonResults.collectAsStateWithLifecycle()
    val comparing by vm.comparing.collectAsStateWithLifecycle()
    val geminiKeyEntry by vm.geminiKeyEntry.collectAsStateWithLifecycle()
    val keyTesting by vm.keyTesting.collectAsStateWithLifecycle()
    val keyTestMessage by vm.keyTestMessage.collectAsStateWithLifecycle()
    val keyTestOk by vm.keyTestOk.collectAsStateWithLifecycle()
    val availableModels by vm.availableModels.collectAsStateWithLifecycle()
    val fetchingModels by vm.fetchingModels.collectAsStateWithLifecycle()
    val modelsFetchMessage by vm.modelsFetchMessage.collectAsStateWithLifecycle()

    val decision = remember(prefs.engines, prefs.language.selectedDialectId, geminiKeyEntry) { vm.currentEngineDecision() }

    var selectedRole by remember { mutableStateOf(EngineRole.TRANSLATION) }
    var manualModelInput by remember { mutableStateOf("") }
    var modelFilterQuery by remember { mutableStateOf("") }
    var compareSample by remember { mutableStateOf("I didn't mean to freak you out, let's grab coffee and talk it over.") }

    val activePrimaryId = when (selectedRole) {
        EngineRole.ASR -> prefs.engines.primaryAsrId
        EngineRole.TRANSLATION -> prefs.engines.primaryTranslationId
        EngineRole.DUBBING -> prefs.engines.primaryDubbingId
        else -> ""
    }
    val activeFallbackId = when (selectedRole) {
        EngineRole.ASR -> prefs.engines.fallbackAsrId
        EngineRole.TRANSLATION -> prefs.engines.fallbackTranslationId
        EngineRole.DUBBING -> prefs.engines.fallbackDubbingId
        else -> ""
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(NavyDeep),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Unified Gemini API Key setup card at the top of Engines screen
        item(key = "engines_gemini_key_card") {
            GeminiApiKeyCard(
                storedEntry = geminiKeyEntry,
                isTesting = keyTesting,
                testMessage = keyTestMessage,
                testOk = keyTestOk,
                onSaveAndTest = { vm.saveAndTestGeminiKey(it) },
                onRetest = { vm.retestSavedGeminiKey() },
                onDelete = { vm.deleteGeminiKey() }
            )
        }

        // Active Gemini Engine Manager summary
        item {
            GlassCard(borderColor = CyanNeon.copy(alpha = 0.45f)) {
                SectionHeader(
                    title = "إدارة نماذج Gemini (الافتراضي: Gemini 4 Hydrogen)",
                    subtitle = decision.reasonAr,
                    icon = Icons.Rounded.Memory
                )
                SettingToggleRow(
                    title = "الاختيار التلقائي الذكي بين نماذج Gemini 4",
                    subtitle = "يستخدم Gemini 4 Hydrogen افتراضياً ويتحول تلقائياً لـ Gemini Helium عند البطء",
                    checked = prefs.engines.smartAutoSelect,
                    onCheckedChange = { vm.updateEngines(prefs.engines.copy(smartAutoSelect = it)) }
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    StatusPill("التعرف: ${decision.asrProvider.id} (احتياطي: ${prefs.engines.fallbackAsrId})", CyanNeon)
                    StatusPill("الترجمة: ${decision.translationProvider.id} (احتياطي: ${prefs.engines.fallbackTranslationId})", SkyElectric)
                    StatusPill("الدبلجة: ${decision.dubbingProvider.id} (احتياطي: ${prefs.engines.fallbackDubbingId})", StatusMint)
                }
            }
        }

        // Role Filter Chips
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(EngineRole.ASR, EngineRole.TRANSLATION, EngineRole.DUBBING).forEach { role ->
                    FilterChip(
                        selected = selectedRole == role,
                        onClick = { selectedRole = role },
                        label = { Text(role.labelAr.substringBefore(" ")) },
                        modifier = Modifier.weight(1f).testTag("role_chip_${role.name}")
                    )
                }
            }
        }

        // Manual Model Entry + Auto-Fetch from Account API Card
        item(key = "manual_and_fetch_models_card") {
            GlassCard(borderColor = SkyElectric.copy(alpha = 0.55f)) {
                SectionHeader(
                    title = "جلب موديلات حسابك أو كتابة الموديل يدوياً",
                    subtitle = "إذا لم يكن الموديل الافتراضي مفعّلاً على مفتاحك المجاني يمكنك التبديل فوراً لقسم ${selectedRole.labelAr.substringBefore(" ")}",
                    icon = Icons.Rounded.CloudDownload
                )

                Button(
                    onClick = { vm.fetchAvailableModels() },
                    enabled = !fetchingModels,
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("fetch_models_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = SkyElectric, contentColor = NavyDeep)
                ) {
                    if (fetchingModels) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = NavyDeep, strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("جارٍ جلب القائمة...", fontWeight = FontWeight.Bold)
                    } else {
                        Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("جلب قائمة الموديلات المتاحة من حسابي", fontWeight = FontWeight.Bold)
                    }
                }

                if (!modelsFetchMessage.isNullOrBlank()) {
                    Text(
                        text = modelsFetchMessage.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (availableModels.isNotEmpty()) StatusMint else StatusAmber
                    )
                }

                if (availableModels.isNotEmpty()) {
                    OutlinedTextField(
                        value = modelFilterQuery,
                        onValueChange = { modelFilterQuery = it },
                        label = { Text("ابحث داخل الموديلات المجلوبة...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("filter_fetched_models_input"),
                        shape = RoundedCornerShape(12.dp)
                    )
                    val filteredModels = remember(availableModels, modelFilterQuery, selectedRole) {
                        val base = if (selectedRole == EngineRole.DUBBING) {
                            availableModels.sortedByDescending { it.isTtsCandidate }
                        } else {
                            availableModels
                        }
                        if (modelFilterQuery.isBlank()) base
                        else base.filter {
                            it.id.contains(modelFilterQuery, ignoreCase = true) ||
                                it.displayName.contains(modelFilterQuery, ignoreCase = true)
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        filteredModels.take(30).forEach { m: AvailableGeminiModel ->
                            val isSelected = activePrimaryId == m.id
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    manualModelInput = m.id
                                    vm.applyCustomModel(selectedRole, m.id, asPrimary = true)
                                },
                                label = {
                                    Text(if (m.isTtsCandidate) "${m.id} 🔊" else m.id)
                                },
                                modifier = Modifier.testTag("fetched_model_${m.id}")
                            )
                        }
                    }
                }

                // Manual model name input field
                OutlinedTextField(
                    value = manualModelInput,
                    onValueChange = { manualModelInput = it },
                    label = { Text("كتابة اسم الموديل يدوياً") },
                    placeholder = {
                        Text(
                            if (selectedRole == EngineRole.DUBBING) "مثال: gemini-3.8-flash-lite-tts"
                            else "مثال: gemini-4-hydrogen أو gemini-helium"
                        )
                    },
                    leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null, tint = CyanNeon) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = CyanNeon,
                        unfocusedBorderColor = NavyBorder,
                        focusedContainerColor = NavySurfaceElevated,
                        unfocusedContainerColor = NavySurfaceElevated
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("manual_model_input")
                )

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { vm.applyCustomModel(selectedRole, manualModelInput, asPrimary = true) },
                        enabled = manualModelInput.isNotBlank(),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("apply_manual_primary_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = CyanNeon, contentColor = NavyDeep)
                    ) {
                        Text("تعيين كأساسي", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = { vm.applyCustomModel(selectedRole, manualModelInput, asPrimary = false) },
                        enabled = manualModelInput.isNotBlank(),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("apply_manual_fallback_button")
                    ) {
                        Text("تعيين كاحتياطي")
                    }
                }
            }
        }

        // Built-in recommended Gemini models for selected role
        val roleProviders = ProviderCatalog.byRole(selectedRole)
        items(roleProviders, key = { "${selectedRole.name}_${it.id}" }) { p ->
            val isPrimary = activePrimaryId == p.id
            val isFallback = activeFallbackId == p.id
            GeminiModelCard(
                provider = p,
                isPrimary = isPrimary,
                isFallback = isFallback,
                onSetPrimary = { vm.applyCustomModel(selectedRole, p.id, asPrimary = true) },
                onSetFallback = { vm.applyCustomModel(selectedRole, p.id, asPrimary = false) }
            )
        }

        // Side-by-side live Gemini model comparison
        item {
            GlassCard {
                SectionHeader(
                    title = "مقارنة سرعة ودقة نماذج Gemini",
                    subtitle = "يقارن بين Gemini 4 Hydrogen و Helium و 3.8 Flash و Flash-Lite مباشرة باستخدام مفتاحك",
                    icon = Icons.Rounded.CompareArrows
                )
                OutlinedTextField(
                    value = compareSample,
                    onValueChange = { compareSample = it },
                    label = { Text("العينة النصية للمقارنة") },
                    modifier = Modifier.fillMaxWidth().testTag("compare_sample_input"),
                    maxLines = 2
                )
                Button(
                    onClick = { vm.runEngineComparison(compareSample) },
                    enabled = !comparing,
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("run_comparison_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = CyanNeon, contentColor = NavyDeep)
                ) {
                    if (comparing) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = NavyDeep, strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("تشغيل المقارنة المباشرة", fontWeight = FontWeight.Bold)
                    }
                }
                results.forEach { r ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = NavySurfaceElevated,
                        border = BorderStroke(1.dp, NavyBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(r.providerName, style = MaterialTheme.typography.titleSmall, color = CyanNeon)
                                Text(
                                    if (r.error == null) "${r.latencyMs}ms" else "تنبيه",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (r.error == null) StatusMint else StatusCoral
                                )
                            }
                            Text(
                                r.error ?: r.translatedOutput,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GeminiModelCard(
    provider: ProviderDescriptor,
    isPrimary: Boolean,
    isFallback: Boolean,
    onSetPrimary: () -> Unit,
    onSetFallback: () -> Unit
) {
    val tierColor = when (provider.pricingTier) {
        PricingTier.FREE_LOCAL -> StatusMint
        PricingTier.FREE_TIER_LIMITED -> CyanNeon
        PricingTier.PAID_REQUIRED -> StatusCoral
    }
    GlassCard(borderColor = if (isPrimary) CyanNeon else if (isFallback) StatusAmber.copy(alpha = 0.7f) else NavyBorder) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(provider.name, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
                Text(provider.vendor, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            StatusPill(provider.pricingTier.labelAr, tierColor)
        }
        Text(provider.notesAr, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("التوفر: ${provider.freeQuotaAr}", style = MaterialTheme.typography.labelMedium, color = StatusMint)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatusPill("سرعة ${provider.latencyScore}", SkyElectric)
            StatusPill("دقة ${provider.accuracyScore}", CyanNeon)
            if (provider.supportsStreaming) StatusPill("بث حي", StatusMint)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onSetPrimary,
                modifier = Modifier.weight(1f).height(48.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isPrimary) CyanNeon else NavySurfaceElevated,
                    contentColor = if (isPrimary) NavyDeep else MaterialTheme.colorScheme.onSurface
                )
            ) { Text(if (isPrimary) "أساسي ✓" else "تعيين كأساسي") }
            OutlinedButton(
                onClick = onSetFallback,
                modifier = Modifier.weight(1f).height(48.dp)
            ) { Text(if (isFallback) "احتياطي ✓" else "تعيين كاحتياطي") }
        }
    }
}
