package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ai.local.LocalModelDownloadState
import com.example.ai.local.OfflineEngineState
import com.example.ai.providers.AiProviderId
import com.example.ai.providers.ProviderHealthState
import com.example.data.remote.CloudflareWorkerGuide
import com.example.security.ProviderKeyConfig
import com.example.ui.components.CyberGlassCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.CyberAmber
import com.example.ui.theme.CyberObsidian
import com.example.ui.theme.CyberPurple
import com.example.ui.theme.CyberRed
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonGreen
import com.example.viewmodel.JeetMainViewModel
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MultiApiAndOfflineSettingsSection(viewModel: JeetMainViewModel) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val activeTextProvider by viewModel.activeTextProvider.collectAsStateWithLifecycle()
    val activeImageProvider by viewModel.activeImageProvider.collectAsStateWithLifecycle()
    val routingBanner by viewModel.lastRoutingBannerBn.collectAsStateWithLifecycle()
    val telemetryMap by viewModel.providerTelemetry.collectAsStateWithLifecycle()
    val testResults by viewModel.providerTestResults.collectAsStateWithLifecycle()
    val modelStatus by viewModel.localModelStatus.collectAsStateWithLifecycle()
    val engineTelemetry by viewModel.localEngineTelemetry.collectAsStateWithLifecycle()

    val configurableProviders = remember {
        listOf(
            AiProviderId.GEMINI_DIRECT,
            AiProviderId.GROQ,
            AiProviderId.CLOUDFLARE_TEXT,
            AiProviderId.OPENAI_CUSTOM,
            AiProviderId.GEMINI_DIRECT_IMAGE,
            AiProviderId.CLOUDFLARE_FLUX,
            AiProviderId.OPENAI_IMAGE
        )
    }

    var selectedEditorProvider by remember { mutableStateOf(AiProviderId.GEMINI_DIRECT) }
    var apiKeyInput by remember { mutableStateOf("") }
    var modelInput by remember { mutableStateOf("") }
    var secondaryIdInput by remember { mutableStateOf("") }
    var baseUrlInput by remember { mutableStateOf("") }
    var extraTokenInput by remember { mutableStateOf("") }
    var providerEnabled by remember { mutableStateOf(true) }
    var showApiKey by remember { mutableStateOf(false) }
    var showExtraToken by remember { mutableStateOf(false) }
    var showCloudflareGuide by remember { mutableStateOf(false) }
    var confirmDeleteModelDialog by remember { mutableStateOf(false) }

    LaunchedEffect(selectedEditorProvider) {
        val cfg = viewModel.getProviderConfig(selectedEditorProvider)
        apiKeyInput = cfg.apiKey
        modelInput = cfg.modelId.ifBlank { selectedEditorProvider.defaultModelId }
        secondaryIdInput = cfg.secondaryId
        baseUrlInput = cfg.baseUrl.ifBlank { selectedEditorProvider.defaultBaseUrl }
        extraTokenInput = cfg.extraToken
        providerEnabled = cfg.enabled
        showApiKey = false
        showExtraToken = false
    }

    var threadsSlider by remember(settings.localThreads) { mutableFloatStateOf(settings.localThreads.toFloat()) }
    var tempSlider by remember(settings.localTemperature) { mutableFloatStateOf(settings.localTemperature) }
    var contextSizeState by remember(settings.localContextSize) { mutableIntStateOf(settings.localContextSize) }

    val ggufPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let { viewModel.importLocalQwenModel(it) }
    }

    if (showCloudflareGuide) {
        AlertDialog(
            onDismissRequest = { showCloudflareGuide = false },
            title = { Text("Cloudflare Worker সেটআপ গাইড") },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CloudflareWorkerGuide.bengaliSteps.forEach { (stepTitle, stepBody) ->
                        Text(stepTitle, style = MaterialTheme.typography.titleSmall, color = NeonCyan)
                        Text(stepBody, style = MaterialTheme.typography.bodySmall)
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    Text("Worker JavaScript কোড:", style = MaterialTheme.typography.titleSmall, color = NeonGreen)
                    Text(
                        text = CloudflareWorkerGuide.workerJsTemplate,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cb?.setPrimaryClip(ClipData.newPlainText("Cloudflare Worker JS", CloudflareWorkerGuide.workerJsTemplate))
                        Toast.makeText(context, "Worker কোড ক্লিপবোর্ডে কপি হয়েছে", Toast.LENGTH_SHORT).show()
                    }
                ) { Text("কোড কপি করুন") }
            },
            dismissButton = {
                TextButton(onClick = { showCloudflareGuide = false }) { Text("বন্ধ করুন") }
            }
        )
    }

    if (confirmDeleteModelDialog) {
        AlertDialog(
            onDismissRequest = { confirmDeleteModelDialog = false },
            title = { Text("অফলাইন মডেল মুছবেন?") },
            text = { Text("বেবি, Qwen3-1.7B GGUF ফাইলটি ফোন থেকে মুছে ফেলতে চাও? ইন্টারনেট ছাড়া AI চালাতে এটি আবার ডাউনলোড করতে হবে।") },
            confirmButton = {
                Button(
                    onClick = {
                        confirmDeleteModelDialog = false
                        viewModel.deleteLocalQwenModel()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CyberRed, contentColor = Color.White)
                ) { Text("হ্যাঁ, মুছুন") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteModelDialog = false }) { Text("বাতিল") }
            }
        )
    }

    // ১) হাইব্রিড AI রাউটিং ও প্রোভাইডার হেলথ কার্ড
    CyberGlassCard(accentColor = NeonCyan) {
        SectionHeader(
            title = "মাল্টি-এআই ও হাইব্রিড রাউটিং",
            subtitle = "সক্রিয় টেক্সট: ${activeTextProvider.displayNameBn} • ছবি: ${activeImageProvider.displayNameBn}",
            badge = when (settings.hybridMode) {
                "ONLINE_ONLY" -> "অনলাইন"
                "OFFLINE_ONLY" -> "অফলাইন"
                else -> "হাইব্রিড"
            },
            badgeColor = if (settings.hybridMode == "OFFLINE_ONLY") NeonGreen else NeonCyan
        )

        if (routingBanner.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            StatusPill(text = routingBanner, color = CyberAmber)
        }

        Spacer(Modifier.height(10.dp))
        Text("কাজের ধরন (হাইব্রিড মোড):", style = MaterialTheme.typography.labelMedium, color = NeonCyan)
        Spacer(Modifier.height(4.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(
                "AUTO" to "স্বয়ংক্রিয় (অনলাইন + অফলাইন)",
                "ONLINE_ONLY" to "শুধু অনলাইন API",
                "OFFLINE_ONLY" to "শুধু অফলাইন Qwen3"
            ).forEach { (mode, label) ->
                FilterChip(
                    selected = settings.hybridMode == mode,
                    onClick = { viewModel.setHybridMode(mode) },
                    label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                    modifier = Modifier.testTag("hybrid_mode_$mode")
                )
            }
        }

        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("স্বয়ংক্রিয় প্রোভাইডার পরিবর্তন (Failover)", style = MaterialTheme.typography.bodyMedium)
                Text("একটি API-তে সীমা শেষ বা ত্রুটি হলে স্বয়ংক্রিয়ভাবে পরের প্রোভাইডারে যাবে", style = MaterialTheme.typography.labelSmall)
            }
            Switch(
                checked = settings.autoProviderSwitching,
                onCheckedChange = { viewModel.setAutoProviderSwitching(it) },
                modifier = Modifier.testTag("auto_failover_switch")
            )
        }

        Spacer(Modifier.height(8.dp))
        Text("প্রাথমিক টেক্সট AI প্রোভাইডার:", style = MaterialTheme.typography.labelMedium, color = NeonCyan)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            FilterChip(
                selected = settings.preferredTextProvider == "AUTO",
                onClick = { viewModel.setPreferredTextProvider("AUTO") },
                label = { Text("স্বয়ংক্রিয় ক্রম", style = MaterialTheme.typography.labelSmall) }
            )
            AiProviderId.textProviders.forEach { p ->
                FilterChip(
                    selected = settings.preferredTextProvider == p.id,
                    onClick = { viewModel.setPreferredTextProvider(p.id) },
                    label = { Text(p.displayNameBn, style = MaterialTheme.typography.labelSmall) }
                )
            }
        }

        Spacer(Modifier.height(10.dp))
        Text("প্রোভাইডার স্বাস্থ্য ও ব্যবহারের হিসাব:", style = MaterialTheme.typography.labelMedium, color = NeonGreen)
        Spacer(Modifier.height(6.dp))
        AiProviderId.entries.forEach { provider ->
            val t = telemetryMap[provider.id]
            val health = t?.health ?: ProviderHealthState.READY
            val badgeCol = when (health) {
                ProviderHealthState.ACTIVE, ProviderHealthState.READY -> NeonGreen
                ProviderHealthState.RATE_LIMITED, ProviderHealthState.COOLDOWN, ProviderHealthState.DEGRADED -> CyberAmber
                ProviderHealthState.UNAUTHENTICATED, ProviderHealthState.OFFLINE -> CyberRed
                ProviderHealthState.NOT_CONFIGURED -> MaterialTheme.colorScheme.onSurfaceVariant
            }
            Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(provider.displayNameBn, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    StatusPill(text = health.labelBn, color = badgeCol)
                }
                if (t != null && (t.totalRequests > 0 || t.lastErrorSummary.isNotBlank())) {
                    Text(
                        text = "অনুরোধ: ${t.totalRequests} (সফল ${t.successCount}) • ~${t.totalTokensEstimated} টোকেন • ${t.lastLatencyMs}ms",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (t.lastErrorSummary.isNotBlank()) {
                        Text(
                            text = t.lastErrorSummary,
                            style = MaterialTheme.typography.labelSmall,
                            color = CyberAmber
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { viewModel.resetProviderCooldowns() },
                modifier = Modifier.weight(1f).height(48.dp)
            ) {
                Icon(Icons.Default.Refresh, contentDescription = "কুলডাউন রিসেট")
                Spacer(Modifier.width(4.dp))
                Text("কুলডাউন রিসেট", style = MaterialTheme.typography.labelMedium)
            }
            OutlinedButton(
                onClick = { viewModel.clearProviderTelemetry() },
                modifier = Modifier.weight(1f).height(48.dp)
            ) {
                Text("হিসাব মুছুন", style = MaterialTheme.typography.labelMedium)
            }
        }
    }

    // ২) অনলাইন AI প্রোভাইডার ও AES-256 কী ভল্ট কার্ড
    CyberGlassCard(accentColor = CyberPurple) {
        SectionHeader(
            title = "অনলাইন API কী ও মডেল ভল্ট",
            subtitle = "সকল কী ফোনের AES-256-GCM ভল্টে এনক্রিপ্টেড থাকবে",
            badge = "AES-256",
            badgeColor = CyberPurple
        )
        Spacer(Modifier.height(8.dp))

        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            configurableProviders.forEach { p ->
                FilterChip(
                    selected = selectedEditorProvider == p,
                    onClick = { selectedEditorProvider = p },
                    label = { Text(p.displayNameBn, style = MaterialTheme.typography.labelSmall) },
                    modifier = Modifier.testTag("vault_select_${p.id}")
                )
            }
        }

        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("${selectedEditorProvider.displayNameBn} সক্রিয় রাখুন", style = MaterialTheme.typography.bodyMedium)
                Text(
                    "সংরক্ষিত কী: ${if (apiKeyInput.isBlank()) "নেই" else "এনক্রিপ্টেড ভল্টে সংরক্ষিত"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = NeonCyan
                )
            }
            Switch(checked = providerEnabled, onCheckedChange = { providerEnabled = it })
        }

        Spacer(Modifier.height(6.dp))
        OutlinedTextField(
            value = apiKeyInput,
            onValueChange = { apiKeyInput = it },
            label = { Text("${selectedEditorProvider.displayNameBn} API Key / Token") },
            singleLine = true,
            leadingIcon = { Icon(Icons.Default.Key, contentDescription = null) },
            trailingIcon = {
                IconButton(
                    onClick = { showApiKey = !showApiKey },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        if (showApiKey) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                        contentDescription = if (showApiKey) "API Key লুকান" else "API Key দেখুন"
                    )
                }
            },
            visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth().testTag("vault_api_key_input")
        )

        Spacer(Modifier.height(6.dp))
        OutlinedTextField(
            value = modelInput,
            onValueChange = { modelInput = it },
            label = { Text("মডেল আইডি (Model ID)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
            selectedEditorProvider.suggestedModels.forEach { m ->
                FilterChip(
                    selected = modelInput == m,
                    onClick = { modelInput = m },
                    label = { Text(m, style = MaterialTheme.typography.labelSmall) }
                )
            }
        }

        if (selectedEditorProvider == AiProviderId.CLOUDFLARE_TEXT || selectedEditorProvider == AiProviderId.CLOUDFLARE_FLUX) {
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = secondaryIdInput,
                onValueChange = { secondaryIdInput = it },
                label = { Text("Cloudflare Account ID (সরাসরি REST-এর জন্য)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = baseUrlInput,
                onValueChange = { baseUrlInput = it },
                label = { Text("Cloudflare Base বা Worker URL (https://...workers.dev)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = extraTokenInput,
                onValueChange = { extraTokenInput = it },
                label = { Text("Worker Bearer Token (ঐচ্ছিক PROXY_SECRET)") },
                singleLine = true,
                trailingIcon = {
                    IconButton(
                        onClick = { showExtraToken = !showExtraToken },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            if (showExtraToken) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = "Worker টোকেন দেখুন বা লুকান"
                        )
                    }
                },
                visualTransformation = if (showExtraToken) VisualTransformation.None else PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(6.dp))
            TextButton(onClick = { showCloudflareGuide = true }) {
                Icon(Icons.Default.HelpOutline, contentDescription = "Cloudflare গাইড")
                Spacer(Modifier.width(4.dp))
                Text("Cloudflare Worker ৪-ধাপের সেটআপ গাইড ও কোড দেখুন")
            }
        } else if (
            selectedEditorProvider == AiProviderId.OPENAI_CUSTOM ||
            selectedEditorProvider == AiProviderId.OPENAI_IMAGE ||
            selectedEditorProvider == AiProviderId.GEMINI_DIRECT
        ) {
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = baseUrlInput,
                onValueChange = { baseUrlInput = it },
                label = { Text("API Base URL") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            if (selectedEditorProvider == AiProviderId.OPENAI_CUSTOM || selectedEditorProvider == AiProviderId.OPENAI_IMAGE) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "টিপস: OpenAI ChatGPT (sk-...) কী এখানে দিয়ে ‘সংরক্ষণ’ ও ‘টেস্ট করুন’ চাপো; উপরের তালিকায় OpenAI ChatGPT API বেছে নিলে মায়াবতী সরাসরি ওটাই ব্যবহার করবে।",
                    style = MaterialTheme.typography.labelSmall,
                    color = NeonCyan
                )
            }
        }

        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    viewModel.saveProviderConfig(
                        ProviderKeyConfig(
                            providerId = selectedEditorProvider.id,
                            apiKey = apiKeyInput,
                            modelId = modelInput,
                            secondaryId = secondaryIdInput,
                            baseUrl = baseUrlInput,
                            extraToken = extraTokenInput,
                            enabled = providerEnabled
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = CyberObsidian),
                modifier = Modifier.weight(1f).height(48.dp).testTag("vault_save_button")
            ) {
                Icon(Icons.Default.Save, contentDescription = null)
                Spacer(Modifier.width(4.dp))
                Text("সংরক্ষণ")
            }

            FilledTonalButton(
                onClick = {
                    viewModel.saveProviderConfig(
                        ProviderKeyConfig(
                            providerId = selectedEditorProvider.id,
                            apiKey = apiKeyInput,
                            modelId = modelInput,
                            secondaryId = secondaryIdInput,
                            baseUrl = baseUrlInput,
                            extraToken = extraTokenInput,
                            enabled = providerEnabled
                        )
                    )
                    viewModel.testProviderConnection(selectedEditorProvider)
                },
                modifier = Modifier.weight(1f).height(48.dp).testTag("vault_test_button")
            ) {
                Icon(Icons.Default.CloudDone, contentDescription = null)
                Spacer(Modifier.width(4.dp))
                Text("টেস্ট করুন")
            }
        }

        Spacer(Modifier.height(6.dp))
        OutlinedButton(
            onClick = {
                viewModel.deleteProviderConfig(selectedEditorProvider)
                apiKeyInput = ""
                secondaryIdInput = ""
                extraTokenInput = ""
            },
            modifier = Modifier.fillMaxWidth().height(48.dp)
        ) {
            Icon(Icons.Default.Delete, contentDescription = "কী মুছুন", tint = CyberRed)
            Spacer(Modifier.width(6.dp))
            Text("এই প্রোভাইডারের কী মুছে ফেলুন", color = CyberRed)
        }

        testResults[selectedEditorProvider.id]?.let { result ->
            Spacer(Modifier.height(8.dp))
            val resColor = if (result.success) NeonGreen else CyberRed
            StatusPill(
                text = "${if (result.success) "সফল" else "ব্যর্থ"} • ${result.latencyMs}ms",
                color = resColor
            )
            Spacer(Modifier.height(4.dp))
            Text(result.messageBn, style = MaterialTheme.typography.bodySmall, color = resColor)
        }
    }

    // ৩) স্থায়ী অফলাইন মায়া AI ইঞ্জিন (Qwen3-1.7B GGUF)
    val modelBadge = when (modelStatus.state) {
        LocalModelDownloadState.READY -> when (engineTelemetry.engineState) {
            OfflineEngineState.READY -> "র‍্যামে প্রস্তুত"
            OfflineEngineState.LOADING -> "লোড হচ্ছে"
            OfflineEngineState.GENERATING -> "উত্তর দিচ্ছে"
            OfflineEngineState.ERROR -> "ইঞ্জিন ত্রুটি"
            OfflineEngineState.UNLOADED -> "ফাইল প্রস্তুত"
        }
        LocalModelDownloadState.DOWNLOADING -> "ডাউনলোড হচ্ছে"
        LocalModelDownloadState.PAUSED -> "পজ করা আছে"
        LocalModelDownloadState.VERIFYING -> "যাচাই হচ্ছে"
        LocalModelDownloadState.ERROR -> "ত্রুটি"
        LocalModelDownloadState.NOT_DOWNLOADED -> "ডাউনলোড প্রয়োজন"
    }
    val modelBadgeColor = when (modelStatus.state) {
        LocalModelDownloadState.READY -> NeonGreen
        LocalModelDownloadState.DOWNLOADING, LocalModelDownloadState.PAUSED, LocalModelDownloadState.VERIFYING -> CyberAmber
        LocalModelDownloadState.ERROR -> CyberRed
        LocalModelDownloadState.NOT_DOWNLOADED -> NeonCyan
    }

    CyberGlassCard(accentColor = NeonGreen) {
        SectionHeader(
            title = "অফলাইন মায়াবতী AI ইঞ্জিন (Qwen3 1.7B)",
            subtitle = "ইন্টারনেট বা API ছাড়া সম্পূর্ণ ফোনের ভেতরে কাজ করে",
            badge = modelBadge,
            badgeColor = modelBadgeColor
        )
        Spacer(Modifier.height(6.dp))

        Text(
            text = "র‍্যাম: ${modelStatus.availableRamMb} MB খালি / ${modelStatus.totalRamMb} MB মোট • " +
                "স্টোরেজ খালি: ${modelStatus.availableStorageMb} MB • CPU কোর: ${modelStatus.cpuCores}টি",
            style = MaterialTheme.typography.labelSmall,
            color = NeonCyan
        )
        if (!engineTelemetry.nativeAvailable) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = "নেটিভ অফলাইন ইঞ্জিন (libmaya_llama.so) এই ডিভাইস আর্কিটেকচারে পাওয়া যায়নি।",
                style = MaterialTheme.typography.bodySmall,
                color = CyberRed
            )
        }
        if (modelStatus.totalRamMb in 1..3200) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = "পরামর্শ: ফোনের র‍্যাম সীমিত হওয়ায় কনটেক্সট সাইজ ১০২৪ বা ২০৪৮ রাখলে সেরা গতি পাবে বেবি।",
                style = MaterialTheme.typography.labelSmall,
                color = CyberAmber
            )
        }

        if (modelStatus.state == LocalModelDownloadState.DOWNLOADING ||
            modelStatus.state == LocalModelDownloadState.PAUSED ||
            modelStatus.state == LocalModelDownloadState.VERIFYING
        ) {
            Spacer(Modifier.height(8.dp))
            val dlMb = modelStatus.downloadedBytes / (1024 * 1024)
            val totalMb = (modelStatus.totalBytes / (1024 * 1024)).coerceAtLeast(1)
            LinearProgressIndicator(
                progress = { modelStatus.progressFraction },
                modifier = Modifier.fillMaxWidth().height(8.dp),
                color = NeonGreen
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "${dlMb} MB / ${totalMb} MB (${(modelStatus.progressFraction * 100).roundToInt()}%)",
                style = MaterialTheme.typography.labelSmall,
                color = NeonGreen
            )
        }

        if (modelStatus.errorMessageBn.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(modelStatus.errorMessageBn, style = MaterialTheme.typography.bodySmall, color = CyberRed)
        }
        if (engineTelemetry.lastErrorBn.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(engineTelemetry.lastErrorBn, style = MaterialTheme.typography.bodySmall, color = CyberAmber)
        }

        Spacer(Modifier.height(10.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when (modelStatus.state) {
                LocalModelDownloadState.DOWNLOADING -> {
                    Button(
                        onClick = { viewModel.pauseLocalModelDownload() },
                        colors = ButtonDefaults.buttonColors(containerColor = CyberAmber, contentColor = CyberObsidian),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Default.Pause, contentDescription = "পজ করুন")
                        Spacer(Modifier.width(4.dp))
                        Text("পজ করুন")
                    }
                }
                LocalModelDownloadState.PAUSED -> {
                    Button(
                        onClick = { viewModel.downloadLocalQwenModel() },
                        colors = ButtonDefaults.buttonColors(containerColor = NeonGreen, contentColor = CyberObsidian),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Default.Download, contentDescription = "আবার শুরু করুন")
                        Spacer(Modifier.width(4.dp))
                        Text("আবার ডাউনলোড করুন")
                    }
                }
                LocalModelDownloadState.READY -> {
                    if (engineTelemetry.engineState == OfflineEngineState.READY ||
                        engineTelemetry.engineState == OfflineEngineState.LOADING
                    ) {
                        FilledTonalButton(
                            onClick = { viewModel.unloadLocalQwenModel() },
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(Icons.Default.Memory, contentDescription = "আনলোড")
                            Spacer(Modifier.width(4.dp))
                            Text("র‍্যাম খালি করুন")
                        }
                    } else {
                        Button(
                            onClick = { viewModel.loadLocalQwenModel() },
                            colors = ButtonDefaults.buttonColors(containerColor = NeonGreen, contentColor = CyberObsidian),
                            modifier = Modifier.height(48.dp).testTag("load_local_qwen_button")
                        ) {
                            Icon(Icons.Default.Memory, contentDescription = "মডেল লোড করুন")
                            Spacer(Modifier.width(4.dp))
                            Text("র‍্যামে লোড করুন")
                        }
                    }
                    OutlinedButton(
                        onClick = { confirmDeleteModelDialog = true },
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = "মডেল মুছুন", tint = CyberRed)
                        Spacer(Modifier.width(4.dp))
                        Text("ফাইল মুছুন", color = CyberRed)
                    }
                }
                else -> {
                    Button(
                        onClick = { viewModel.downloadLocalQwenModel() },
                        colors = ButtonDefaults.buttonColors(containerColor = NeonGreen, contentColor = CyberObsidian),
                        modifier = Modifier.height(48.dp).testTag("download_local_qwen_button")
                    ) {
                        Icon(Icons.Default.Download, contentDescription = "মডেল ডাউনলোড")
                        Spacer(Modifier.width(4.dp))
                        Text("Qwen3 ডাউনলোড (~১.১ GB)")
                    }
                }
            }

            OutlinedButton(
                onClick = { ggufPickerLauncher.launch(arrayOf("*/*")) },
                modifier = Modifier.height(48.dp).testTag("import_gguf_button")
            ) {
                Icon(Icons.Default.FolderOpen, contentDescription = "GGUF ফাইল নির্বাচন")
                Spacer(Modifier.width(4.dp))
                Text("ফোন থেকে .gguf নিন")
            }
        }

        Spacer(Modifier.height(10.dp))
        Text("CPU থ্রেড সংখ্যা: ${threadsSlider.roundToInt()}", style = MaterialTheme.typography.labelSmall)
        Slider(
            value = threadsSlider,
            onValueChange = { threadsSlider = it },
            valueRange = 1f..modelStatus.cpuCores.coerceIn(2, 8).toFloat(),
            onValueChangeFinished = {
                viewModel.setLocalInferenceTuning(threadsSlider.roundToInt(), contextSizeState, tempSlider)
            }
        )

        Text("কনটেক্সট সাইজ (Context Window):", style = MaterialTheme.typography.labelSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(1024, 2048, 4096).forEach { ctx ->
                FilterChip(
                    selected = contextSizeState == ctx,
                    onClick = {
                        contextSizeState = ctx
                        viewModel.setLocalInferenceTuning(threadsSlider.roundToInt(), ctx, tempSlider)
                    },
                    label = { Text("$ctx টোকেন") }
                )
            }
        }

        Spacer(Modifier.height(4.dp))
        Text("তাপমাত্রা (সৃজনশীলতা): ${String.format(Locale.US, "%.2f", tempSlider)}", style = MaterialTheme.typography.labelSmall)
        Slider(
            value = tempSlider,
            onValueChange = { tempSlider = it },
            valueRange = 0.10f..1.20f,
            onValueChangeFinished = {
                viewModel.setLocalInferenceTuning(threadsSlider.roundToInt(), contextSizeState, tempSlider)
            }
        )
    }
}
