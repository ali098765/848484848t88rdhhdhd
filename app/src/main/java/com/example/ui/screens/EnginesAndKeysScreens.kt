package com.example.ui.screens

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.model.EngineRole
import com.example.core.model.PricingTier
import com.example.core.model.ProviderCatalog
import com.example.core.model.ProviderDescriptor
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
    val decision = remember(prefs.engines, prefs.language.selectedDialectId) { vm.currentEngineDecision() }

    var selectedRole by remember { mutableStateOf(EngineRole.ASR) }
    var compareSample by remember { mutableStateOf("I didn't mean to freak you out, let's grab coffee and talk it over.") }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(NavyDeep),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            GlassCard(borderColor = CyanNeon.copy(alpha = 0.45f)) {
                SectionHeader(
                    title = "مدير المحركات الذكي (Engine Manager)",
                    subtitle = decision.reasonAr,
                    icon = Icons.Rounded.Memory
                )
                SettingToggleRow(
                    title = "الاختيار التلقائي الذكي للمحركات",
                    subtitle = "يوازن بين اللغة، اللهجة، سرعة الإنترنت، الجهاز، الكمون، والتكلفة",
                    checked = prefs.engines.smartAutoSelect,
                    onCheckedChange = { vm.updateEngines(prefs.engines.copy(smartAutoSelect = it)) }
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusPill("ASR: ${decision.asrProvider.name.substringBefore(" ")}", CyanNeon)
                    StatusPill("MT: ${decision.translationProvider.name.substringBefore(" ")}", SkyElectric)
                }
            }
        }

        // Side-by-side live model comparison
        item {
            GlassCard {
                SectionHeader(
                    title = "مقارنة جودة المحركات على عينة متطابقة",
                    subtitle = "يقارن بين Gemini Hydrogen (LOW) و Flash-Lite (MINIMAL) فعلياً",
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
                        Text("تشغيل المقارنة الحقيقية", fontWeight = FontWeight.Bold)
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
                                Text(if (r.error == null) "${r.latencyMs}ms" else "فشل", style = MaterialTheme.typography.labelSmall, color = if (r.error == null) StatusMint else StatusCoral)
                            }
                            Text(r.error ?: r.translatedOutput, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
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
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        val roleProviders = ProviderCatalog.byRole(selectedRole)
        items(roleProviders, key = { it.id }) { p ->
            val isPrimary = when (selectedRole) {
                EngineRole.ASR -> prefs.engines.primaryAsrId == p.id
                EngineRole.TRANSLATION -> prefs.engines.primaryTranslationId == p.id
                EngineRole.DUBBING -> prefs.engines.primaryDubbingId == p.id
                else -> false
            }
            val isFallback = when (selectedRole) {
                EngineRole.ASR -> prefs.engines.fallbackAsrId == p.id
                EngineRole.TRANSLATION -> prefs.engines.fallbackTranslationId == p.id
                EngineRole.DUBBING -> prefs.engines.fallbackDubbingId == p.id
                else -> false
            }
            ProviderCard(
                provider = p,
                isPrimary = isPrimary,
                isFallback = isFallback,
                onSetPrimary = {
                    val e = prefs.engines
                    vm.updateEngines(
                        when (selectedRole) {
                            EngineRole.ASR -> e.copy(primaryAsrId = p.id, smartAutoSelect = false)
                            EngineRole.TRANSLATION -> e.copy(primaryTranslationId = p.id, smartAutoSelect = false)
                            EngineRole.DUBBING -> e.copy(primaryDubbingId = p.id, smartAutoSelect = false)
                            else -> e
                        }
                    )
                },
                onSetFallback = {
                    val e = prefs.engines
                    vm.updateEngines(
                        when (selectedRole) {
                            EngineRole.ASR -> e.copy(fallbackAsrId = p.id)
                            EngineRole.TRANSLATION -> e.copy(fallbackTranslationId = p.id)
                            EngineRole.DUBBING -> e.copy(fallbackDubbingId = p.id)
                            else -> e
                        }
                    )
                }
            )
        }
    }
}

@Composable
private fun ProviderCard(
    provider: ProviderDescriptor,
    isPrimary: Boolean,
    isFallback: Boolean,
    onSetPrimary: () -> Unit,
    onSetFallback: () -> Unit
) {
    val tierColor = when (provider.pricingTier) {
        PricingTier.FREE_LOCAL -> StatusMint
        PricingTier.FREE_TIER_LIMITED -> CyanNeon
        PricingTier.FREE_CREDIT -> StatusAmber
        PricingTier.PAID_REQUIRED -> StatusCoral
    }
    GlassCard(borderColor = if (isPrimary) CyanNeon else if (isFallback) StatusAmber.copy(alpha = 0.7f) else NavyBorder) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(provider.name, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
                Text("${provider.vendor} • ${provider.location.labelAr}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            StatusPill(provider.pricingTier.labelAr, tierColor)
        }
        Text(provider.notesAr, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("الحصة المجانية: ${provider.freeQuotaAr}", style = MaterialTheme.typography.labelMedium, color = StatusMint)
        Text("التكلفة المدفوعة: ${provider.paidRateAr}", style = MaterialTheme.typography.labelMedium, color = StatusAmber)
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
            ) { Text(if (isPrimary) "المحرك الأساسي ✓" else "تعيين كأساسي") }
            OutlinedButton(
                onClick = onSetFallback,
                modifier = Modifier.weight(1f).height(48.dp)
            ) { Text(if (isFallback) "احتياطي ✓" else "تعيين كاحتياطي") }
        }
    }
}

@Composable
fun ApiKeysScreen(vm: FayroozViewModel) {
    val keys by vm.apiKeys.collectAsStateWithLifecycle()
    val testMsg by vm.keyTestMessage.collectAsStateWithLifecycle()

    var editingProvider by remember { mutableStateOf<ProviderDescriptor?>(null) }
    var keyInput by remember { mutableStateOf("") }
    var endpointInput by remember { mutableStateOf("") }

    val configurableProviders = remember {
        ProviderCatalog.providers.filter { it.requiresApiKey || it.requiresEndpoint }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(NavyDeep),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            GlassCard(borderColor = StatusAmber.copy(alpha = 0.55f)) {
                SectionHeader(
                    title = "إدارة مفاتيح API (BYOK) المشفرة",
                    subtitle = "مشفرة محلياً عبر Android Keystore AES-256-GCM • لا تُضمّن داخل APK",
                    icon = Icons.Rounded.Lock
                )
                Text(
                    "ملاحظة مهمة: امتلاك API Key لا يجعل الخدمة مجانية تلقائياً. راجع حالة الحصة المجانية أو التكلفة لكل مزود قبل التفعيل. محركات Gemini عبر Firebase AI Logic لا تحتاج مفتاحاً.",
                    style = MaterialTheme.typography.bodySmall,
                    color = StatusAmber
                )
                if (!testMsg.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = CyanNeon.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, CyanNeon.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(testMsg.orEmpty(), modifier = Modifier.padding(10.dp), style = MaterialTheme.typography.bodySmall, color = CyanNeon)
                    }
                }
            }
        }

        items(configurableProviders, key = { it.id }) { p ->
            val stored = keys.firstOrNull { it.providerId == p.id }
            GlassCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(p.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(p.pricingTier.labelAr + " • " + p.freeQuotaAr, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (stored != null) {
                        val badgeColor = when (stored.isValid) {
                            true -> StatusMint
                            false -> StatusCoral
                            null -> StatusAmber
                        }
                        StatusPill(stored.lastTestStatus, badgeColor)
                    }
                }

                if (stored != null) {
                    Text(
                        text = "المفتاح المخزن (مشفر): ${stored.maskedKey}" +
                            (if (stored.customEndpoint.isNotBlank()) "\nالرابط: ${stored.customEndpoint}" else "") +
                            (if (stored.lastTestLatencyMs != null) "\nزمن الاستجابة: ${stored.lastTestLatencyMs}ms" else ""),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            editingProvider = p
                            keyInput = ""
                            endpointInput = stored?.customEndpoint ?: p.defaultEndpoint
                        },
                        modifier = Modifier.weight(1f).height(48.dp).testTag("edit_key_${p.id}"),
                        colors = ButtonDefaults.buttonColors(containerColor = CyanNeon, contentColor = NavyDeep)
                    ) {
                        Icon(if (stored == null) Icons.Rounded.Add else Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (stored == null) "إضافة" else "تعديل")
                    }
                    if (stored != null) {
                        OutlinedButton(
                            onClick = { vm.testApiKey(p.id) },
                            modifier = Modifier.weight(1f).height(48.dp).testTag("test_key_${p.id}")
                        ) {
                            Icon(Icons.Rounded.VerifiedUser, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("اختبار")
                        }
                        IconButton(onClick = { vm.deleteApiKey(p.id) }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "حذف المفتاح", tint = StatusCoral)
                        }
                    }
                }
            }
        }
    }

    editingProvider?.let { p ->
        AlertDialog(
            onDismissRequest = { editingProvider = null },
            title = { Text("إعداد ${p.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (p.requiresApiKey) {
                        OutlinedTextField(
                            value = keyInput,
                            onValueChange = { keyInput = it },
                            label = { Text("API Key (يُشفّر محلياً)") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (p.requiresEndpoint) {
                        OutlinedTextField(
                            value = endpointInput,
                            onValueChange = { endpointInput = it },
                            label = { Text("عنوان الخادم / WebSocket") },
                            placeholder = { Text(p.defaultEndpoint.ifBlank { "wss://..." }) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    vm.saveApiKey(p.id, keyInput, endpointInput)
                    editingProvider = null
                }) { Text("حفظ مشفر") }
            },
            dismissButton = {
                TextButton(onClick = { editingProvider = null }) { Text("إلغاء") }
            }
        )
    }
}
