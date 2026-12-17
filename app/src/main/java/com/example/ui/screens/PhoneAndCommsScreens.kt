package com.example.ui.screens

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Launch
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.auth.signOut
import com.example.automation.PhoneAutomationEngine
import com.example.services.CompanionServiceBus
import com.example.services.FloatingCompanionService
import com.example.ui.components.CyberGlassCard
import com.example.ui.components.EmptyCyberState
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.CyberAmber
import com.example.ui.theme.CyberObsidian
import com.example.ui.theme.CyberPurple
import com.example.ui.theme.CyberRed
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonGreen
import com.example.viewmodel.JeetMainViewModel
import com.example.viewmodel.StreamUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PhoneControlScreen(viewModel: JeetMainViewModel) {
    val context = LocalContext.current
    val permissions by viewModel.permissions.collectAsStateWithLifecycle()
    val apps by viewModel.installedApps.collectAsStateWithLifecycle()
    val accessibilityActive by viewModel.accessibilityActive.collectAsStateWithLifecycle()
    val activeWindow by viewModel.activeWindowPackage.collectAsStateWithLifecycle()
    val logsState by viewModel.activityLogsState.collectAsStateWithLifecycle()

    var appSearch by remember { mutableStateOf("") }
    var webUrl by remember { mutableStateOf("https://") }
    var actionFeedback by remember { mutableStateOf<String?>(null) }
    var batteryOptIgnored by remember {
        mutableStateOf(PhoneAutomationEngine.isBatteryOptimizationIgnored(context))
    }

    LaunchedEffect(Unit) {
        viewModel.refreshDeviceState()
        batteryOptIgnored = PhoneAutomationEngine.isBatteryOptimizationIgnored(context)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            SectionHeader("ফোন কন্ট্রোল সেন্টার", "অ্যাপ চালু, সেটিংস, ব্যাটারি ও অ্যাক্সেসিবিলিটি")
            Button(
                onClick = { viewModel.emergencyStop() },
                colors = ButtonDefaults.buttonColors(containerColor = CyberRed, contentColor = Color.White),
                modifier = Modifier.testTag("phone_emergency_stop")
            ) {
                Icon(Icons.Default.StopCircle, contentDescription = "জরুরি স্টপ")
                Spacer(Modifier.width(4.dp))
                Text("থামান")
            }
        }

        if (!actionFeedback.isNullOrBlank()) {
            StatusPill(text = actionFeedback!!, color = NeonCyan)
        }

        // ২৪ ঘণ্টা ব্যাকগ্রাউন্ড ও ব্যাটারি অপটিমাইজেশন অবস্থা
        CyberGlassCard(accentColor = if (batteryOptIgnored) NeonGreen else CyberAmber) {
            SectionHeader(
                title = "২৪ ঘণ্টা ব্যাকগ্রাউন্ড ও ব্যাটারি অপটিমাইজেশন",
                subtitle = "কিছু ফোনে সিস্টেম ব্যাটারি সেভার ব্যাকগ্রাউন্ড সার্ভিস থামিয়ে দিতে পারে",
                badge = if (batteryOptIgnored) "সীমামুক্ত" else "সীমাবদ্ধ হতে পারে",
                badgeColor = if (batteryOptIgnored) NeonGreen else CyberAmber
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "মায়াবতীকে অন্য অ্যাপের মধ্যেও নিরবচ্ছিন্ন রাখতে চাইলে ব্যাটারি অপটিমাইজেশন থেকে ‘সীমাহীন (Unrestricted)’ করে রাখুন।",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        val reqIntent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                            data = Uri.parse("package:${context.packageName}")
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        runCatching { context.startActivity(reqIntent) }.onFailure {
                            PhoneAutomationEngine.openSystemSetting(context, Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) { Text("ব্যাটারি সেটিংস খুলুন") }
                OutlinedButton(
                    onClick = {
                        batteryOptIgnored = PhoneAutomationEngine.isBatteryOptimizationIgnored(context)
                        viewModel.refreshDeviceState()
                    }
                ) { Text("রিফ্রেশ") }
            }
        }

        // অনুমতির তালিকা
        CyberGlassCard(accentColor = NeonGreen) {
            val grantedCount = permissions.count { it.granted }
            SectionHeader("অনুমতি যাচাই", "$grantedCount / ${permissions.size}টি সক্রিয়", badge = "সরাসরি অবস্থা")
            Spacer(Modifier.height(6.dp))
            permissions.forEach { p ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(p.title, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    StatusPill(
                        text = if (p.granted) "সক্রিয়" else "অনুমতি নেই",
                        color = if (p.granted) NeonGreen else CyberAmber
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = { viewModel.refreshDeviceState() }, modifier = Modifier.fillMaxWidth()) {
                Text("সব অনুমতি আবার যাচাই করুন")
            }
        }

        // অ্যাক্সেসিবিলিটি অটোমেশন
        CyberGlassCard(accentColor = CyberPurple) {
            SectionHeader(
                title = "অ্যাক্সেসিবিলিটি অটোমেশন",
                subtitle = "সক্রিয় অ্যাপ: $activeWindow",
                badge = if (accessibilityActive) "সক্রিয়" else "বন্ধ",
                badgeColor = if (accessibilityActive) NeonGreen else CyberAmber
            )
            Spacer(Modifier.height(8.dp))
            if (!accessibilityActive) {
                Text(
                    "নিরাপদ গ্লোবাল নেভিগেশন (পিছনে, হোম, রিসেন্ট অ্যাপ) ব্যবহারের জন্য Android Accessibility সেটিংস থেকে ‘মায়াবতী ফোন অটোমেশন’ চালু করুন।",
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = { PhoneAutomationEngine.openSystemSetting(context, Settings.ACTION_ACCESSIBILITY_SETTINGS) },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("অ্যাক্সেসিবিলিটি সেটিংস খুলুন") }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = {
                        CompanionServiceBus.accessibilityServiceInstance?.triggerGlobalActionSafe(AccessibilityService.GLOBAL_ACTION_BACK)
                    }) { Text("পিছনে") }
                    FilledTonalButton(onClick = {
                        CompanionServiceBus.accessibilityServiceInstance?.triggerGlobalActionSafe(AccessibilityService.GLOBAL_ACTION_HOME)
                    }) { Text("হোম") }
                    FilledTonalButton(onClick = {
                        CompanionServiceBus.accessibilityServiceInstance?.triggerGlobalActionSafe(AccessibilityService.GLOBAL_ACTION_RECENTS)
                    }) { Text("রিসেন্ট") }
                }
            }
        }

        // সিস্টেম সেটিংস ও ওয়েব ব্রাউজার
        CyberGlassCard(accentColor = NeonCyan) {
            SectionHeader("সিস্টেম সেটিংস ও ওয়েবসাইট")
            Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = { PhoneAutomationEngine.openSystemSetting(context, Settings.ACTION_WIFI_SETTINGS) }) {
                    Icon(Icons.Default.Settings, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("ওয়াই-ফাই")
                }
                FilledTonalButton(onClick = { PhoneAutomationEngine.openSystemSetting(context, Settings.ACTION_BLUETOOTH_SETTINGS) }) {
                    Text("ব্লুটুথ")
                }
                FilledTonalButton(onClick = { PhoneAutomationEngine.openSystemSetting(context, Settings.ACTION_DISPLAY_SETTINGS) }) {
                    Text("ডিসপ্লে")
                }
                FilledTonalButton(onClick = { PhoneAutomationEngine.openSystemSetting(context, Settings.ACTION_SETTINGS) }) {
                    Text("সব সেটিংস")
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = webUrl,
                    onValueChange = { webUrl = it },
                    label = { Text("ওয়েবসাইটের ঠিকানা (URL)") },
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Button(onClick = {
                    val ok = PhoneAutomationEngine.openUrl(context, webUrl)
                    actionFeedback = if (ok) "ব্রাউজারে $webUrl খোলা হয়েছে" else "ওয়েবসাইট খোলা যায়নি।"
                }) { Text("খুলুন") }
            }
        }

        // ইনস্টল করা অ্যাপসমূহ
        CyberGlassCard(accentColor = NeonCyan) {
            SectionHeader("ফোনের অ্যাপসমূহ (${apps.size})")
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = appSearch,
                onValueChange = { appSearch = it },
                label = { Text("অ্যাপ খুঁজুন (যেমন: Messenger, Facebook)...") },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            val filtered = apps.filter { it.appName.contains(appSearch, ignoreCase = true) }.take(15)
            if (filtered.isEmpty()) {
                Text("মিলে যাওয়া কোনো অ্যাপ পাওয়া যায়নি।", style = MaterialTheme.typography.bodySmall)
            } else {
                filtered.forEach { app ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(app.appName, style = MaterialTheme.typography.bodyMedium)
                            Text(app.packageName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        FilledTonalButton(onClick = {
                            val ok = PhoneAutomationEngine.launchApp(context, app.packageName)
                            actionFeedback = if (ok) "${app.appName} ওপেন হয়েছে" else "${app.appName} ওপেন করা যায়নি"
                        }) {
                            Icon(Icons.Default.Launch, contentDescription = "${app.appName} খুলুন")
                            Spacer(Modifier.width(4.dp))
                            Text("খুলুন")
                        }
                    }
                }
            }
        }

        // অটোমেশন লগ
        CyberGlassCard(accentColor = NeonGreen) {
            SectionHeader("কার্যক্রম লগ")
            val logs = (logsState as? StreamUiState.Success)?.data.orEmpty().take(8)
            if (logs.isEmpty()) {
                Text("এখনো কোনো লগ নেই।", style = MaterialTheme.typography.bodySmall)
            } else {
                logs.forEach { l ->
                    Text("[${l.module}] ${l.action} (${l.status})", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
fun FloatingAssistantScreen(viewModel: JeetMainViewModel) {
    val context = LocalContext.current
    val overlayRunning by viewModel.floatingOverlayRunning.collectAsStateWithLifecycle()
    var canOverlay by remember { mutableStateOf(Settings.canDrawOverlays(context)) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SectionHeader("ভাসমান মায়াবতী বাবল ও ওভারলে", "ফেসবুক, মেসেঞ্জার, ইউটিউব বা যেকোনো অ্যাপের উপর মায়াবতীর সাথে কথা বলো")

        CyberGlassCard(accentColor = NeonCyan) {
            StatusPill(
                text = if (canOverlay) "ওভারলে অনুমতি সক্রিয় আছে" else "ওভারলে অনুমতি প্রয়োজন",
                color = if (canOverlay) NeonGreen else CyberAmber
            )
            Spacer(Modifier.height(10.dp))
            Text(
                "সুবিধা ও নিরাপত্তা: 'Display Over Other Apps' অনুমতি দিলে ফোনের পর্দায় মায়াবতীর একটি সুন্দর গোল বাবল ভাসবে। ফেসবুক, মেসেঞ্জার, ইউটিউব, ক্রোম বা হোয়াটসঅ্যাপ ব্যবহার করার সময়ও বাবলে ট্যাপ করে বড় চ্যাট প্যানেল খুলে বাংলায় কথা বা টেক্সট করতে পারবে। ওভারলে অনুমতি কখনোই গোপনে অন্য অ্যাপ নিয়ন্ত্রণ করে না।",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(12.dp))
            if (!canOverlay) {
                Button(
                    onClick = {
                        PhoneAutomationEngine.openSystemSetting(context, Settings.ACTION_MANAGE_OVERLAY_PERMISSION)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("সেটিংস থেকে ওভারলে অনুমতি দিন") }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { canOverlay = Settings.canDrawOverlays(context) },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("অনুমতির অবস্থা রিফ্রেশ করুন") }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            ContextCompat.startForegroundService(context, Intent(context, FloatingCompanionService::class.java))
                        },
                        enabled = !overlayRunning,
                        colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = CyberObsidian),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) { Text("ভাসমান বাবল চালু করুন") }

                    OutlinedButton(
                        onClick = {
                            context.stopService(Intent(context, FloatingCompanionService::class.java))
                        },
                        enabled = overlayRunning,
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) { Text("বাবল বন্ধ করুন") }
                }
            }
        }
    }
}

@Composable
fun SmsAndCommsScreen(viewModel: JeetMainViewModel) {
    val context = LocalContext.current
    val contacts by viewModel.contacts.collectAsStateWithLifecycle()

    var contactQuery by remember { mutableStateOf("") }
    var phoneTarget by remember { mutableStateOf("") }
    var smsBody by remember { mutableStateOf("") }
    var emailTo by remember { mutableStateOf("") }
    var emailSubject by remember { mutableStateOf("") }
    var showConfirmSms by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    val contactsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) viewModel.searchContacts(contactQuery)
        else statusMessage = "কন্টাক্ট অনুমতি দেওয়া হয়নি। নিচে ফোন নম্বর নিজে লিখুন।"
    }

    if (showConfirmSms) {
        AlertDialog(
            onDismissRequest = { showConfirmSms = false },
            title = { Text("এসএমএস পাঠানোর আগে যাচাই") },
            text = {
                Text("প্রাপক: $phoneTarget\n\nবার্তা:\n$smsBody\n\nমায়াবতী তোমার ফোনের এসএমএস অ্যাপ খুলে দেবে যাতে তুমি দেখে নিজে পাঠাতে পারো। মায়াবতী কখনো গোপনে এসএমএস পাঠায় না।")
            },
            confirmButton = {
                Button(onClick = {
                    showConfirmSms = false
                    val ok = PhoneAutomationEngine.openSmsComposer(context, phoneTarget, smsBody)
                    statusMessage = if (ok) {
                        "$phoneTarget নম্বরে খসড়া বার্তাসহ এসএমএস অ্যাপ খোলা হয়েছে।"
                    } else {
                        "ফোনে কোনো এসএমএস অ্যাপ পাওয়া যায়নি।"
                    }
                }) { Text("এসএমএস অ্যাপ খুলুন") }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmSms = false }) { Text("বাতিল") }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SectionHeader("এসএমএস ও যোগাযোগ কেন্দ্র", "কন্টাক্ট খোঁজা, কল ডায়ালার, এসএমএস ও ইমেইল খসড়া")

        if (!statusMessage.isNullOrBlank()) {
            StatusPill(text = statusMessage!!, color = NeonCyan)
        }

        // কন্টাক্ট অনুসন্ধান
        CyberGlassCard(accentColor = NeonGreen) {
            SectionHeader("কন্টাক্ট খুঁজুন")
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = contactQuery,
                    onValueChange = { contactQuery = it },
                    label = { Text("নাম লিখুন...") },
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Button(onClick = {
                    val granted = ContextCompat.checkSelfPermission(
                        context, Manifest.permission.READ_CONTACTS
                    ) == PackageManager.PERMISSION_GRANTED
                    if (granted) viewModel.searchContacts(contactQuery)
                    else contactsLauncher.launch(Manifest.permission.READ_CONTACTS)
                }) { Text("খুঁজুন") }
            }
            contacts.take(5).forEach { c ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(c.name, style = MaterialTheme.typography.bodyMedium)
                        Text(c.phone, style = MaterialTheme.typography.labelSmall, color = NeonCyan)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilledTonalButton(onClick = { phoneTarget = c.phone }) { Text("ব্যবহার") }
                        FilledTonalButton(onClick = { PhoneAutomationEngine.openDialer(context, c.phone) }) {
                            Icon(Icons.Default.Call, contentDescription = "${c.name}-কে কল করুন")
                        }
                    }
                }
            }
        }

        // এসএমএস খসড়া
        CyberGlassCard(accentColor = NeonCyan) {
            SectionHeader("স্মার্ট এসএমএস খসড়া", "পাঠানোর আগে প্রিভিউ ও ভয়েস চেক করুন")
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = phoneTarget,
                onValueChange = { phoneTarget = it },
                label = { Text("প্রাপকের ফোন নম্বর") },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = smsBody,
                onValueChange = { smsBody = it },
                label = { Text("বার্তা লিখুন (বাংলা / ইংরেজি)") },
                minLines = 3,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { viewModel.voiceEngine.speak(smsBody.ifBlank { "মেসেজটি এখনো খালি আছে বেবি।" }) },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.VolumeUp, contentDescription = "পড়ে শোনান")
                    Spacer(Modifier.width(4.dp))
                    Text("পড়ে শোনাও")
                }
                Button(
                    onClick = {
                        if (phoneTarget.isBlank() || smsBody.isBlank()) {
                            statusMessage = "ফোন নম্বর এবং বার্তা দুটিই লিখুন।"
                        } else {
                            showConfirmSms = true
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Sms, contentDescription = "এসএমএস যাচাই")
                    Spacer(Modifier.width(4.dp))
                    Text("যাচাই ও পাঠান")
                }
            }
        }

        // ইমেইল খসড়া
        CyberGlassCard(accentColor = CyberPurple) {
            SectionHeader("ইমেইল খসড়া তৈরি")
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = emailTo,
                onValueChange = { emailTo = it },
                label = { Text("প্রাপকের ইমেইল") },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = emailSubject,
                onValueChange = { emailSubject = it },
                label = { Text("বিষয় (Subject)") },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = {
                    val ok = PhoneAutomationEngine.openEmailComposer(context, emailTo, emailSubject, smsBody)
                    statusMessage = if (ok) "খসড়াসহ ইমেইল অ্যাপ খোলা হয়েছে।" else "কোনো ইমেইল অ্যাপ পাওয়া যায়নি।"
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Email, contentDescription = "ইমেইল অ্যাপ খুলুন")
                Spacer(Modifier.width(6.dp))
                Text("ইমেইল খসড়া খুলুন")
            }
        }
    }
}

@Composable
fun NotificationsScreen(viewModel: JeetMainViewModel) {
    val context = LocalContext.current
    val notifications by viewModel.notifications.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val permissions by viewModel.permissions.collectAsStateWithLifecycle()
    val lastCall by viewModel.lastIncomingCall.collectAsStateWithLifecycle()
    val listenerGranted = permissions.firstOrNull { it.key == "notif_listener" }?.granted == true
    val phoneStateGranted = permissions.firstOrNull { it.key == "phone_state" }?.granted == true

    val phoneStateLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { viewModel.refreshDeviceState() }

    LaunchedEffect(Unit) { viewModel.refreshDeviceState() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SectionHeader(
            title = "নোটিফিকেশন ও ইনকামিং কল ঘোষণা",
            subtitle = "অনুমোদিত নোটিফিকেশন ও ইনকামিং কল বাংলায় কলারের নাম বলে শোনাবে",
            badge = if (listenerGranted) "সক্রিয়" else "অনুমতি প্রয়োজন",
            badgeColor = if (listenerGranted) NeonGreen else CyberAmber
        )

        // ইনকামিং কল ঘোষণা কার্ড
        CyberGlassCard(accentColor = NeonGreen) {
            SectionHeader(
                title = "ইনকামিং কল বাংলা ঘোষণা",
                subtitle = "মায়াবতী কখনো কল রেকর্ড করে না এবং অনুমতি ছাড়া কল ধরে না বা কাটে না",
                badge = if (settings.callAnnouncementEnabled && !settings.callAnnouncementMuted) "চালু" else "বন্ধ",
                badgeColor = if (settings.callAnnouncementEnabled && !settings.callAnnouncementMuted) NeonGreen else CyberAmber
            )
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("ইনকামিং কল হলে মায়াবতী কলারের নাম বলবে", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Switch(checked = settings.callAnnouncementEnabled, onCheckedChange = { viewModel.setCallAnnouncementEnabled(it) })
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("শুধু কল ঘোষণা মিউট রাখুন", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Switch(checked = settings.callAnnouncementMuted, onCheckedChange = { viewModel.setCallAnnouncementMuted(it) })
            }
            lastCall?.let { call ->
                Spacer(Modifier.height(6.dp))
                Text("সর্বশেষ কল (${call.sourceApp}): ${call.callerLabel}", style = MaterialTheme.typography.bodySmall, color = NeonCyan)
            }
            if (!phoneStateGranted) {
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { phoneStateLauncher.launch(Manifest.permission.READ_PHONE_STATE) },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("কল স্টেট অনুমতি দিন (ঐচ্ছিক ব্যাকআপ)") }
            }
        }

        CyberGlassCard(accentColor = NeonCyan) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("নীরব সময় (ভয়েস ঘোষণা বন্ধ)", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Switch(checked = settings.quietHoursEnabled, onCheckedChange = { viewModel.setQuietHours(it) })
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("প্রাইভেসি মোড (বার্তা লুকিয়ে রাখুন)", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Switch(checked = settings.privacyMode, onCheckedChange = { viewModel.setPrivacyMode(it) })
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { PhoneAutomationEngine.openSystemSetting(context, Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS) },
                    modifier = Modifier.weight(1f)
                ) { Text(if (listenerGranted) "অ্যাক্সেস পরিচালনা" else "নোটিফিকেশন অ্যাক্সেস দিন") }
                OutlinedButton(
                    onClick = { viewModel.clearNotificationsBuffer() },
                    modifier = Modifier.weight(1f)
                ) { Text("তালিকা পরিষ্কার করুন") }
            }
        }

        if (notifications.isEmpty()) {
            EmptyCyberState(
                title = "কোনো নতুন নোটিফিকেশন নেই",
                description = "নোটিফিকেশন অ্যাক্সেস চালু থাকলে গুরুত্বপূর্ণ বার্তা ও কল এখান থেকে বাংলায় পড়ে শোনানো হবে।"
            )
        } else {
            notifications.forEach { n ->
                CyberGlassCard(accentColor = if (n.priority == "High") NeonGreen else NeonCyan) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("${n.appName} • ${n.title}", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        StatusPill(text = n.priority, color = NeonCyan)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (settings.privacyMode) "[প্রাইভেসি মোডের কারণে গোপন রাখা হয়েছে]" else n.text,
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(Modifier.height(8.dp))
                    FilledTonalButton(onClick = { viewModel.readNotificationAloud(n) }) {
                        Icon(Icons.Default.NotificationsActive, contentDescription = "বাংলায় পড়ে শোনান")
                        Spacer(Modifier.width(6.dp))
                        Text("মায়াবতীর কণ্ঠে শুনুন")
                    }
                }
            }
        }
    }
}

@Composable
fun PermissionPrivacyCenterScreen(viewModel: JeetMainViewModel) {
    val context = LocalContext.current
    val permissions by viewModel.permissions.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }

    val runtimePermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { viewModel.refreshDeviceState() }

    LaunchedEffect(Unit) { viewModel.refreshDeviceState() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SectionHeader("প্রাইভেসি ও অনুমতি কেন্দ্র", "তোমার সম্পূর্ণ নিয়ন্ত্রণে ফোনের প্রতিটি অনুমতি")

        permissions.forEach { item ->
            CyberGlassCard(accentColor = if (item.granted) NeonGreen else CyberAmber) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(item.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    StatusPill(
                        text = if (item.granted) "সক্রিয়" else "অনুমতি নেই",
                        color = if (item.granted) NeonGreen else CyberAmber
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(item.rationale, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                if (!item.granted) {
                    Button(onClick = {
                        when (item.key) {
                            "mic" -> runtimePermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            "camera" -> runtimePermLauncher.launch(Manifest.permission.CAMERA)
                            "notifications" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                runtimePermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                            "contacts" -> runtimePermLauncher.launch(Manifest.permission.READ_CONTACTS)
                            "phone_state" -> runtimePermLauncher.launch(Manifest.permission.READ_PHONE_STATE)
                            "location" -> runtimePermLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                            "overlay" -> PhoneAutomationEngine.openSystemSetting(context, Settings.ACTION_MANAGE_OVERLAY_PERMISSION)
                            "notif_listener" -> PhoneAutomationEngine.openSystemSetting(context, Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                            "accessibility" -> PhoneAutomationEngine.openSystemSetting(context, Settings.ACTION_ACCESSIBILITY_SETTINGS)
                            "battery_opt" -> PhoneAutomationEngine.openSystemSetting(context, Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                            "exact_alarm" -> PhoneAutomationEngine.openSystemSetting(context, Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                        }
                    }) { Text("অনুমতি দিন / সেট করুন") }
                } else {
                    OutlinedButton(onClick = {
                        PhoneAutomationEngine.openSystemSetting(context, Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                    }) { Text("অ্যাপ সেটিংস থেকে পরিবর্তন করুন") }
                }
            }
        }

        CyberGlassCard(accentColor = CyberRed) {
            SectionHeader("জরুরি ও অ্যাকাউন্ট নিয়ন্ত্রণ")
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = { viewModel.emergencyStop() },
                colors = ButtonDefaults.buttonColors(containerColor = CyberRed, contentColor = Color.White),
                modifier = Modifier.fillMaxWidth()
            ) { Text("জরুরি স্টপ — সব সার্ভিস ও ভয়েস বন্ধ করুন") }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = { signOut(credentialManager, scope) },
                modifier = Modifier.fillMaxWidth()
            ) { Text("গুগল অ্যাকাউন্ট থেকে সাইন আউট করুন") }
        }
    }
}
