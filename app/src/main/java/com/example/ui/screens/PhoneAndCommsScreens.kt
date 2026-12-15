package com.example.ui.screens

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.content.pm.PackageManager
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

    LaunchedEffect(Unit) {
        viewModel.refreshDeviceState()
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
            SectionHeader("Phone Control Center", "Android intents, apps & accessibility")
            Button(
                onClick = { viewModel.emergencyStop() },
                colors = ButtonDefaults.buttonColors(containerColor = CyberRed, contentColor = Color.White),
                modifier = Modifier.testTag("phone_emergency_stop")
            ) {
                Icon(Icons.Default.StopCircle, contentDescription = "Emergency Stop")
                Spacer(Modifier.width(4.dp))
                Text("STOP")
            }
        }

        if (!actionFeedback.isNullOrBlank()) {
            StatusPill(text = actionFeedback!!, color = NeonCyan)
        }

        // Granted vs Missing Permissions Summary
        CyberGlassCard(accentColor = NeonGreen) {
            val grantedCount = permissions.count { it.granted }
            SectionHeader("Permission Audit", "$grantedCount / ${permissions.size} granted", badge = "LIVE CHECK")
            Spacer(Modifier.height(6.dp))
            permissions.forEach { p ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(p.title, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    StatusPill(
                        text = if (p.granted) "GRANTED" else "MISSING",
                        color = if (p.granted) NeonGreen else CyberAmber
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = { viewModel.refreshDeviceState() }, modifier = Modifier.fillMaxWidth()) {
                Text("Re-verify Android Permissions")
            }
        }

        // Accessibility Service Status & Safe Actions
        CyberGlassCard(accentColor = CyberPurple) {
            SectionHeader(
                title = "Accessibility Automation",
                subtitle = "Active Window: $activeWindow",
                badge = if (accessibilityActive) "ENABLED" else "DISABLED",
                badgeColor = if (accessibilityActive) NeonGreen else CyberAmber
            )
            Spacer(Modifier.height(8.dp))
            if (!accessibilityActive) {
                Text(
                    "Enable Jeet AI Phone Automation in Android Accessibility Settings to unlock safe global navigation (Back, Home, Recents).",
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = { PhoneAutomationEngine.openSystemSetting(context, Settings.ACTION_ACCESSIBILITY_SETTINGS) },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Open Accessibility Settings") }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = {
                        CompanionServiceBus.accessibilityServiceInstance?.triggerGlobalActionSafe(AccessibilityService.GLOBAL_ACTION_BACK)
                    }) { Text("Back") }
                    FilledTonalButton(onClick = {
                        CompanionServiceBus.accessibilityServiceInstance?.triggerGlobalActionSafe(AccessibilityService.GLOBAL_ACTION_HOME)
                    }) { Text("Home") }
                    FilledTonalButton(onClick = {
                        CompanionServiceBus.accessibilityServiceInstance?.triggerGlobalActionSafe(AccessibilityService.GLOBAL_ACTION_RECENTS)
                    }) { Text("Recents") }
                }
            }
        }

        // System Settings & Website Launcher
        CyberGlassCard(accentColor = NeonCyan) {
            SectionHeader("System Settings & Web Launcher")
            Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = { PhoneAutomationEngine.openSystemSetting(context, Settings.ACTION_WIFI_SETTINGS) }) {
                    Icon(Icons.Default.Settings, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Wi-Fi")
                }
                FilledTonalButton(onClick = { PhoneAutomationEngine.openSystemSetting(context, Settings.ACTION_BLUETOOTH_SETTINGS) }) {
                    Text("Bluetooth")
                }
                FilledTonalButton(onClick = { PhoneAutomationEngine.openSystemSetting(context, Settings.ACTION_DISPLAY_SETTINGS) }) {
                    Text("Display")
                }
                FilledTonalButton(onClick = { PhoneAutomationEngine.openSystemSetting(context, Settings.ACTION_SETTINGS) }) {
                    Text("All Settings")
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = webUrl,
                    onValueChange = { webUrl = it },
                    label = { Text("Open Website URL") },
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Button(onClick = {
                    val ok = PhoneAutomationEngine.openUrl(context, webUrl)
                    actionFeedback = if (ok) "Opened browser for $webUrl" else "Could not open URL."
                }) { Text("Go") }
            }
        }

        // Installed Applications Search & Launch
        CyberGlassCard(accentColor = NeonCyan) {
            SectionHeader("Installed Apps (${apps.size})")
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = appSearch,
                onValueChange = { appSearch = it },
                label = { Text("Search installed apps...") },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            val filtered = apps.filter { it.appName.contains(appSearch, ignoreCase = true) }.take(15)
            if (filtered.isEmpty()) {
                Text("No matching apps found via launcher query.", style = MaterialTheme.typography.bodySmall)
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
                            actionFeedback = if (ok) "Launched ${app.appName}" else "Unable to launch ${app.appName}"
                        }) {
                            Icon(Icons.Default.Launch, contentDescription = "Launch ${app.appName}")
                            Spacer(Modifier.width(4.dp))
                            Text("Open")
                        }
                    }
                }
            }
        }

        // Automation Logs
        CyberGlassCard(accentColor = NeonGreen) {
            SectionHeader("Automation Activity Logs")
            val logs = (logsState as? StreamUiState.Success)?.data.orEmpty().take(8)
            if (logs.isEmpty()) {
                Text("No logs yet.", style = MaterialTheme.typography.bodySmall)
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
        SectionHeader("Floating AI Companion", "Movable Cyberpunk Orb & Quick Overlay")

        CyberGlassCard(accentColor = NeonCyan) {
            StatusPill(
                text = if (canOverlay) "OVERLAY PERMISSION GRANTED" else "OVERLAY PERMISSION REQUIRED",
                color = if (canOverlay) NeonGreen else CyberAmber
            )
            Spacer(Modifier.height(10.dp))
            Text(
                "Important Disclosure: Granting 'Display Over Other Apps' (SYSTEM_ALERT_WINDOW) lets Jeet show a movable floating orb on your screen for fast voice/chat access. Overlay permission alone does NOT grant control over other apps.",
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
                ) { Text("Grant Overlay Permission in Android Settings") }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { canOverlay = Settings.canDrawOverlays(context) },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Refresh Overlay Status") }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            ContextCompat.startForegroundService(context, Intent(context, FloatingCompanionService::class.java))
                        },
                        enabled = !overlayRunning,
                        colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = CyberObsidian),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) { Text("Activate Floating Orb") }

                    OutlinedButton(
                        onClick = {
                            context.stopService(Intent(context, FloatingCompanionService::class.java))
                        },
                        enabled = overlayRunning,
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) { Text("Close Orb") }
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
        else statusMessage = "Contacts permission denied. Enter phone number manually."
    }

    if (showConfirmSms) {
        AlertDialog(
            onDismissRequest = { showConfirmSms = false },
            title = { Text("Confirm SMS Draft") },
            text = {
                Text("Recipient: $phoneTarget\n\nMessage:\n$smsBody\n\nJeet will open your default SMS app so you can verify and tap Send. Jeet never sends SMS silently.")
            },
            confirmButton = {
                Button(onClick = {
                    showConfirmSms = false
                    val ok = PhoneAutomationEngine.openSmsComposer(context, phoneTarget, smsBody)
                    statusMessage = if (ok) {
                        "Opened SMS app with pre-filled message to $phoneTarget. Final send occurs in your SMS app."
                    } else {
                        "No SMS app available on this device."
                    }
                }) { Text("Open SMS Composer") }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmSms = false }) { Text("Cancel") }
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
        SectionHeader("SMS & Communication Hub", "Bengali voice drafting, contacts, calls & email")

        if (!statusMessage.isNullOrBlank()) {
            StatusPill(text = statusMessage!!, color = NeonCyan)
        }

        // Contact Lookup
        CyberGlassCard(accentColor = NeonGreen) {
            SectionHeader("Contact Search")
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = contactQuery,
                    onValueChange = { contactQuery = it },
                    label = { Text("Search name...") },
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Button(onClick = {
                    val granted = ContextCompat.checkSelfPermission(
                        context, Manifest.permission.READ_CONTACTS
                    ) == PackageManager.PERMISSION_GRANTED
                    if (granted) viewModel.searchContacts(contactQuery)
                    else contactsLauncher.launch(Manifest.permission.READ_CONTACTS)
                }) { Text("Find") }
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
                        FilledTonalButton(onClick = { phoneTarget = c.phone }) { Text("Use") }
                        FilledTonalButton(onClick = { PhoneAutomationEngine.openDialer(context, c.phone) }) {
                            Icon(Icons.Default.Call, contentDescription = "Call ${c.name}")
                        }
                    }
                }
            }
        }

        // Outgoing SMS with Preview & Read Aloud
        CyberGlassCard(accentColor = NeonCyan) {
            SectionHeader("Smart SMS Composer", "Preview & confirm before sending")
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = phoneTarget,
                onValueChange = { phoneTarget = it },
                label = { Text("Recipient Phone Number") },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = smsBody,
                onValueChange = { smsBody = it },
                label = { Text("Message (বাংলা / English)") },
                minLines = 3,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { viewModel.voiceEngine.speak(smsBody.ifBlank { "মেসেজটি খালি আছে।" }) },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.VolumeUp, contentDescription = "Read SMS aloud")
                    Spacer(Modifier.width(4.dp))
                    Text("Read Aloud")
                }
                Button(
                    onClick = {
                        if (phoneTarget.isBlank() || smsBody.isBlank()) {
                            statusMessage = "Enter both recipient phone number and message."
                        } else {
                            showConfirmSms = true
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Sms, contentDescription = "Confirm SMS")
                    Spacer(Modifier.width(4.dp))
                    Text("Review & Send")
                }
            }
        }

        // Email Composer
        CyberGlassCard(accentColor = CyberPurple) {
            SectionHeader("Email Composer")
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = emailTo,
                onValueChange = { emailTo = it },
                label = { Text("To Email") },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = emailSubject,
                onValueChange = { emailSubject = it },
                label = { Text("Subject") },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = {
                    val ok = PhoneAutomationEngine.openEmailComposer(context, emailTo, emailSubject, smsBody)
                    statusMessage = if (ok) "Opened email client with draft." else "No email app found."
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Email, contentDescription = "Open Email App")
                Spacer(Modifier.width(6.dp))
                Text("Open Email Draft")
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
    val listenerGranted = permissions.firstOrNull { it.key == "notif_listener" }?.granted == true

    LaunchedEffect(Unit) { viewModel.refreshDeviceState() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SectionHeader(
            title = "Smart Notification Manager",
            subtitle = "Authorized in-memory reader with Bengali voice readout",
            badge = if (listenerGranted) "ACTIVE" else "PERMISSION NEEDED",
            badgeColor = if (listenerGranted) NeonGreen else CyberAmber
        )

        CyberGlassCard(accentColor = NeonCyan) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Quiet Hours (Mute Voice Alerts)", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = settings.quietHoursEnabled, onCheckedChange = { viewModel.setQuietHours(it) })
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Privacy Mode (Hide/Mute Content)", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = settings.privacyMode, onCheckedChange = { viewModel.setPrivacyMode(it) })
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { PhoneAutomationEngine.openSystemSetting(context, Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS) },
                    modifier = Modifier.weight(1f)
                ) { Text(if (listenerGranted) "Manage Access" else "Enable Notification Access") }
                OutlinedButton(
                    onClick = { viewModel.clearNotificationsBuffer() },
                    modifier = Modifier.weight(1f)
                ) { Text("Clear Feed") }
            }
        }

        if (notifications.isEmpty()) {
            EmptyCyberState(
                title = "No captured notifications",
                description = "When Notification Access is enabled, authorized alerts appear here for priority triage and Bengali readout."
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
                        StatusPill(text = n.priority.uppercase(), color = NeonCyan)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (settings.privacyMode) "[Hidden by Privacy Mode]" else n.text,
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(Modifier.height(8.dp))
                    FilledTonalButton(onClick = { viewModel.readNotificationAloud(n) }) {
                        Icon(Icons.Default.NotificationsActive, contentDescription = "Read aloud")
                        Spacer(Modifier.width(6.dp))
                        Text("Read Aloud in Bengali")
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
        SectionHeader("Permission & Privacy Center", "Transparent Android permission control")

        permissions.forEach { item ->
            CyberGlassCard(accentColor = if (item.granted) NeonGreen else CyberAmber) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(item.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    StatusPill(
                        text = if (item.granted) "GRANTED" else "NOT GRANTED",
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
                            "location" -> runtimePermLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                            "overlay" -> PhoneAutomationEngine.openSystemSetting(context, Settings.ACTION_MANAGE_OVERLAY_PERMISSION)
                            "notif_listener" -> PhoneAutomationEngine.openSystemSetting(context, Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                            "accessibility" -> PhoneAutomationEngine.openSystemSetting(context, Settings.ACTION_ACCESSIBILITY_SETTINGS)
                            "exact_alarm" -> PhoneAutomationEngine.openSystemSetting(context, Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                        }
                    }) { Text("Request / Configure") }
                } else {
                    OutlinedButton(onClick = {
                        PhoneAutomationEngine.openSystemSetting(context, Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                    }) { Text("Manage / Revoke in App Settings") }
                }
            }
        }

        CyberGlassCard(accentColor = CyberRed) {
            SectionHeader("Emergency & Account Controls")
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = { viewModel.emergencyStop() },
                colors = ButtonDefaults.buttonColors(containerColor = CyberRed, contentColor = Color.White),
                modifier = Modifier.fillMaxWidth()
            ) { Text("Emergency Stop All Automation & Services") }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = { signOut(credentialManager, scope) },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Sign Out of Google Account") }
        }
    }
}
