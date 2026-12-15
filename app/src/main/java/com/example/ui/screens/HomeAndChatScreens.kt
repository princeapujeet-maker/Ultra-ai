package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ScreenShare
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.StopScreenShare
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.AppCheckHealth
import com.example.services.VoiceCompanionService
import com.example.studio.ImageBitmapProcessor
import com.example.ui.components.CyberGlassCard
import com.example.ui.components.EmptyCyberState
import com.example.ui.components.JeetAnimeAvatarOrb
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.CyberAmber
import com.example.ui.theme.CyberObsidian
import com.example.ui.theme.CyberPurple
import com.example.ui.theme.CyberRed
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonGreen
import com.example.viewmodel.ActionUiState
import com.example.viewmodel.JeetMainViewModel
import com.example.viewmodel.StreamUiState
import com.example.voice.BengaliVoiceEngine
import com.example.voice.MicLifecycleState
import com.example.voice.VoiceEmotion
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun languageDisplayBadge(code: String): String = when (code) {
    "en" -> "EN"
    "hi" -> "हिन्दी"
    else -> "বাংলা (BD)"
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeDashboardScreen(
    viewModel: JeetMainViewModel,
    userDisplayName: String,
    onNavigate: (String) -> Unit
) {
    val orbState by viewModel.orbState.collectAsStateWithLifecycle()
    val rms by viewModel.voiceEngine.rmsLevel.collectAsStateWithLifecycle()
    val isSpeaking by viewModel.voiceEngine.isSpeaking.collectAsStateWithLifecycle()
    val emotion by viewModel.currentEmotion.collectAsStateWithLifecycle()
    val appCheck by viewModel.appCheckStatus.collectAsStateWithLifecycle()
    val screenSharing by viewModel.screenSharingActive.collectAsStateWithLifecycle()
    val tasksState by viewModel.tasksState.collectAsStateWithLifecycle()
    val logsState by viewModel.activityLogsState.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val hardware by viewModel.hardwareSnapshot.collectAsStateWithLifecycle()
    val ttsBackend by viewModel.activeTtsBackend.collectAsStateWithLifecycle()

    val dateStr = remember {
        SimpleDateFormat("EEE, dd MMM yyyy • hh:mm a", Locale.getDefault()).format(Date())
    }

    val context = LocalContext.current
    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.startVoiceTurn { onNavigate("voice") }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Hero Banner + Anime Avatar + Bengali Welcome
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.large)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_cyber_hero_banner_1797350341429),
                contentDescription = "Cyberpunk Neural Command Backdrop",
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                CyberObsidian.copy(alpha = 0.65f),
                                CyberObsidian.copy(alpha = 0.92f)
                            )
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "JEET AI ULTRA",
                            style = MaterialTheme.typography.headlineLarge,
                            color = NeonCyan
                        )
                        Text(
                            text = dateStr,
                            style = MaterialTheme.typography.labelSmall,
                            color = NeonGreen
                        )
                    }
                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        StatusPill(text = languageDisplayBadge(settings.languageCode), color = NeonCyan)
                        StatusPill(text = ttsBackend.take(26), color = CyberPurple)
                        StatusPill(
                            text = when (appCheck.health) {
                                AppCheckHealth.VERIFIED -> "APP CHECK OK"
                                AppCheckHealth.INVALID_OR_UNREGISTERED, AppCheckHealth.ERROR -> "APP CHECK ERR"
                                else -> hardware.networkType.uppercase()
                            },
                            color = when (appCheck.health) {
                                AppCheckHealth.VERIFIED -> NeonGreen
                                AppCheckHealth.INVALID_OR_UNREGISTERED, AppCheckHealth.ERROR -> CyberRed
                                else -> CyberAmber
                            }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                JeetAnimeAvatarOrb(
                    orbState = orbState,
                    rmsLevel = rms,
                    size = 116.dp,
                    emotion = emotion
                )
                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = "নমস্কার $userDisplayName! আমি জিত — আজ আপনাকে কীভাবে সাহায্য করতে পারি?",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White
                )
                Spacer(modifier = Modifier.height(12.dp))

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            val granted = ContextCompat.checkSelfPermission(
                                context, Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                            if (granted) {
                                onNavigate("voice")
                                viewModel.startVoiceTurn()
                            } else {
                                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = CyberObsidian),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("home_voice_activate_button")
                    ) {
                        Icon(Icons.Default.Mic, contentDescription = "Activate Voice")
                        Spacer(Modifier.width(6.dp))
                        Text("কথা বলুন (Voice)")
                    }

                    FilledTonalButton(
                        onClick = { onNavigate("ai_chat") },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("home_open_chat_button")
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = "Open AI Chat")
                        Spacer(Modifier.width(6.dp))
                        Text("AI Chat")
                    }

                    if (isSpeaking) {
                        Button(
                            onClick = { viewModel.stopAiSpeakingImmediately() },
                            colors = ButtonDefaults.buttonColors(containerColor = CyberRed, contentColor = Color.White),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(Icons.Default.Stop, contentDescription = "Stop AI Speaking")
                            Spacer(Modifier.width(4.dp))
                            Text("থামুন")
                        }
                    }
                }
            }
        }

        // Quick Actions & Content Creation Shortcuts
        SectionHeader("Command Shortcuts", "One-tap launch for core neural modules")
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            QuickShortcutButton(
                label = if (screenSharing) "Screen Active" else "Screen Share",
                icon = if (screenSharing) Icons.Default.StopScreenShare else Icons.Default.ScreenShare,
                color = if (screenSharing) NeonGreen else NeonCyan
            ) { onNavigate("screen_share") }
            QuickShortcutButton("Voice Chat", Icons.Default.Mic, NeonGreen) { onNavigate("voice") }
            QuickShortcutButton("Image Studio", Icons.Default.Image, NeonCyan) { onNavigate("image_studio") }
            QuickShortcutButton("YouTube Studio", Icons.Default.PlayCircle, Color(0xFFFF4D6D)) { onNavigate("youtube_studio") }
            QuickShortcutButton("Phone Control", Icons.Default.PhoneAndroid, NeonGreen) { onNavigate("phone_control") }
            QuickShortcutButton("AI Agents", Icons.Default.SmartToy, CyberPurple) { onNavigate("agents") }
            QuickShortcutButton("Planner", Icons.Default.CalendarMonth, NeonCyan) { onNavigate("planner") }
            QuickShortcutButton("Cybersecurity", Icons.Default.Security, NeonGreen) { onNavigate("cybersecurity") }
        }

        // Today's Tasks & Upcoming Reminders
        CyberGlassCard(accentColor = NeonCyan) {
            SectionHeader(
                title = "Today's Tasks & Reminders",
                badge = when (val s = tasksState) {
                    is StreamUiState.Success -> "${s.data.count { !it.completed }} PENDING"
                    else -> "SYNC"
                }
            )
            Spacer(Modifier.height(8.dp))
            when (val state = tasksState) {
                is StreamUiState.Loading -> CircularProgressIndicator(modifier = Modifier.size(24.dp))
                is StreamUiState.Error -> Text(state.message, color = MaterialTheme.colorScheme.error)
                is StreamUiState.Success -> {
                    val active = state.data.filter { !it.completed }.take(4)
                    if (active.isEmpty()) {
                        EmptyCyberState(
                            "No pending tasks",
                            "জিত-কে বাংলায় বলুন বা Planner খুলে আপনার কাজ যোগ করুন।"
                        )
                    } else {
                        active.forEach { task ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onNavigate("planner") }
                                    .padding(vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(task.title, style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        "${task.category.uppercase()} • ${task.dueTimeLabel}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                StatusPill(text = task.priority.uppercase(), color = NeonGreen)
                            }
                        }
                    }
                }
            }
        }

        // YouTube Channel & Hardware Telemetry Card
        CyberGlassCard(accentColor = CyberPurple) {
            SectionHeader(
                title = "YouTube & Device Status",
                badge = if (settings.youtubeAccessTokenPresent) "YT CONNECTED" else "YT NOT LINKED",
                badgeColor = if (settings.youtubeAccessTokenPresent) NeonGreen else CyberAmber
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = if (settings.youtubeAccessTokenPresent) {
                    "Connected Channel: ${settings.youtubeChannelName}"
                } else {
                    "Connect your YouTube OAuth token in YouTube Studio for live channel stats & thumbnail uploads."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Runtime Hardware: ${hardware.manufacturer} ${hardware.model} • ${hardware.androidVersion} • " +
                    "RAM ${String.format(Locale.US, "%.1f", hardware.totalRamGb)} GB • " +
                    "Free Storage ${String.format(Locale.US, "%.1f", hardware.freeStorageGb)} GB",
                style = MaterialTheme.typography.labelSmall,
                color = NeonCyan
            )
        }

        // Recent Activity
        CyberGlassCard(accentColor = NeonGreen) {
            SectionHeader("Recent Activity", "Verified audit trail")
            Spacer(Modifier.height(6.dp))
            when (val state = logsState) {
                is StreamUiState.Success -> {
                    val logs = state.data.take(4)
                    if (logs.isEmpty()) {
                        Text(
                            "No activity events recorded yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        logs.forEach { log ->
                            Text(
                                text = "[${log.module}] ${log.action} — ${log.status.uppercase()}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(vertical = 3.dp)
                            )
                        }
                    }
                }
                is StreamUiState.Error -> Text(state.message, color = MaterialTheme.colorScheme.error)
                is StreamUiState.Loading -> CircularProgressIndicator(modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
private fun QuickShortcutButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    color: Color,
    onClick: () -> Unit
) {
    FilledTonalButton(
        onClick = onClick,
        modifier = Modifier.height(48.dp)
    ) {
        Icon(icon, contentDescription = label, tint = color, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.labelLarge)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiChatScreen(viewModel: JeetMainViewModel) {
    val chatsState by viewModel.chatsState.collectAsStateWithLifecycle()
    val streamState by viewModel.chatStreamingState.collectAsStateWithLifecycle()
    val orbState by viewModel.orbState.collectAsStateWithLifecycle()
    val isListening by viewModel.voiceEngine.isListening.collectAsStateWithLifecycle()
    val isSpeaking by viewModel.voiceEngine.isSpeaking.collectAsStateWithLifecycle()
    val micState by viewModel.micState.collectAsStateWithLifecycle()
    val voiceError by viewModel.voiceError.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val appCheck by viewModel.appCheckStatus.collectAsStateWithLifecycle()
    val screenSharing by viewModel.screenSharingActive.collectAsStateWithLifecycle()
    val screenConsent by viewModel.screenUploadConsent.collectAsStateWithLifecycle()

    var inputText by remember { mutableStateOf("") }
    var attachedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var confirmClearDialog by remember { mutableStateOf(false) }
    var showScreenConsentDialog by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val listState = rememberLazyListState()

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri?.let { attachedBitmap = ImageBitmapProcessor.decodeUriSafely(context, it, 1280) }
    }

    val micLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) viewModel.startVoiceTurn()
    }

    val screenProjectionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        viewModel.onScreenCapturePermissionResult(result.resultCode, result.data)
    }

    if (confirmClearDialog) {
        AlertDialog(
            onDismissRequest = { confirmClearDialog = false },
            title = { Text("চ্যাট হিস্ট্রি মুছবেন?") },
            text = { Text("আপনার এই চ্যাটের সব বার্তা মুছে ফেলা হবে। নিশ্চিত করতে চাইলে Delete চাপুন।") },
            confirmButton = {
                Button(
                    onClick = {
                        confirmClearDialog = false
                        viewModel.clearChatHistory()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CyberRed, contentColor = Color.White)
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showScreenConsentDialog) {
        ScreenConsentDialog(
            onDismiss = { showScreenConsentDialog = false },
            onProceed = {
                showScreenConsentDialog = false
                val mgr = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                screenProjectionLauncher.launch(mgr.createScreenCaptureIntent())
            }
        )
    }

    val messages = (chatsState as? StreamUiState.Success)?.data.orEmpty()
    LaunchedEffect(messages.size, streamState) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem((messages.size - 1).coerceAtLeast(0))
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            SectionHeader(
                title = "JEET AI Chat",
                subtitle = "${languageDisplayBadge(settings.languageCode)} • স্বয়ংক্রিয় কণ্ঠ ও টেক্সট",
                badge = orbState.name
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { viewModel.setVoiceMuted(!settings.voiceMuted) },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        if (settings.voiceMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = if (settings.voiceMuted) "Unmute Voice" else "Mute Voice",
                        tint = if (settings.voiceMuted) CyberAmber else NeonCyan
                    )
                }
                IconButton(
                    onClick = { confirmClearDialog = true },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Default.DeleteSweep, contentDescription = "Clear chat history")
                }
            }
        }

        // Control & Connection Status Strip
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(vertical = 4.dp)
        ) {
            StatusPill(text = languageDisplayBadge(settings.languageCode), color = NeonCyan)
            FilterChip(
                selected = settings.onlineSearchEnabled,
                onClick = { viewModel.setOnlineSearchEnabled(!settings.onlineSearchEnabled) },
                leadingIcon = { Icon(Icons.Default.Public, contentDescription = null, modifier = Modifier.size(16.dp)) },
                label = { Text(if (settings.onlineSearchEnabled) "Online Search ON" else "Online Search OFF", style = MaterialTheme.typography.labelSmall) }
            )
            FilterChip(
                selected = screenSharing,
                onClick = {
                    if (screenSharing) viewModel.stopScreenSharing()
                    else showScreenConsentDialog = true
                },
                leadingIcon = {
                    Icon(
                        if (screenSharing) Icons.Default.StopScreenShare else Icons.Default.ScreenShare,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                label = { Text(if (screenSharing) "Stop Screen" else "Share Screen", style = MaterialTheme.typography.labelSmall) }
            )
            if (isSpeaking) {
                Button(
                    onClick = { viewModel.stopAiSpeakingImmediately() },
                    colors = ButtonDefaults.buttonColors(containerColor = CyberRed, contentColor = Color.White),
                    modifier = Modifier.height(34.dp)
                ) {
                    Icon(Icons.Default.Stop, contentDescription = "Stop AI Speaking", modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("থামুন (Stop)", style = MaterialTheme.typography.labelSmall)
                }
            }
        }

        // Connection / App Check / Mic Error Status Banner
        if (appCheck.health == AppCheckHealth.INVALID_OR_UNREGISTERED || appCheck.health == AppCheckHealth.ERROR) {
            CyberGlassCard(accentColor = CyberRed, modifier = Modifier.padding(vertical = 4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(appCheck.statusDetail, style = MaterialTheme.typography.bodySmall, color = CyberRed, modifier = Modifier.weight(1f))
                    TextButton(onClick = { viewModel.refreshAppCheck() }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh App Check", modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Refresh")
                    }
                }
            }
        }

        if (micState != MicLifecycleState.IDLE) {
            StatusPill(
                text = if (isListening) "শুনছি... (${micState.labelBn})" else micState.labelBn,
                color = if (micState == MicLifecycleState.ERROR) CyberRed else NeonGreen,
                modifier = Modifier.padding(vertical = 2.dp)
            )
        }
        if (!voiceError.isNullOrBlank()) {
            Text(voiceError!!, style = MaterialTheme.typography.labelSmall, color = CyberAmber, modifier = Modifier.padding(bottom = 4.dp))
        }

        // Quick Bengali prompts
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(vertical = 2.dp)
        ) {
            listOf(
                "আজকের দিনের পরিকল্পনা সাজিয়ে দাও",
                "বাংলায় সহজ করে কোয়ান্টাম কম্পিউটিং বোঝাও",
                "একটি সুন্দর বাংলা গল্প বলো"
            ).forEach { chip ->
                AssistChip(
                    onClick = { viewModel.sendChatMessage(chip, includeSharedScreenIfConsented = screenSharing && screenConsent) },
                    label = { Text(chip, style = MaterialTheme.typography.labelSmall) }
                )
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (messages.isEmpty() && streamState !is ActionUiState.Streaming) {
                item {
                    EmptyCyberState(
                        title = "নমস্কার! আমি জিত (JEET AI)",
                        description = "বাংলায় কথা বলুন বা লিখুন — আমি মিষ্টি কণ্ঠে উত্তর দেব এবং স্ক্রিনেও দেখাব। প্রয়োজনে ইংরেজি বা হিন্দিতেও বলতে পারেন।"
                    )
                }
            }
            items(messages, key = { it.id }) { msg ->
                val isUser = msg.role == "user"
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
                ) {
                    CyberGlassCard(
                        modifier = Modifier.fillMaxWidth(0.88f),
                        accentColor = if (isUser) NeonGreen else NeonCyan
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isUser) "আপনি (YOU)" else "জিত (JEET AI) • ${msg.agentTag.uppercase()}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isUser) NeonGreen else NeonCyan
                            )
                            if (!isUser) {
                                IconButton(
                                    onClick = {
                                        if (isSpeaking) viewModel.stopAiSpeakingImmediately()
                                        else viewModel.voiceEngine.speak(msg.content)
                                    },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        if (isSpeaking) Icons.Default.Stop else Icons.AutoMirrored.Filled.VolumeUp,
                                        contentDescription = "Speak or stop reply",
                                        modifier = Modifier.size(18.dp),
                                        tint = if (isSpeaking) CyberRed else NeonCyan
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(msg.content, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            if (streamState is ActionUiState.Streaming) {
                val partial = (streamState as ActionUiState.Streaming).partial
                item {
                    CyberGlassCard(accentColor = CyberPurple) {
                        Text("জিত লিখছে... (Streaming)", style = MaterialTheme.typography.labelSmall, color = CyberPurple)
                        Spacer(Modifier.height(4.dp))
                        Text(partial, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            } else if (streamState is ActionUiState.Loading) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(8.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("জিত চিন্তা করছে... (Thinking...)", style = MaterialTheme.typography.bodySmall)
                    }
                }
            } else if (streamState is ActionUiState.Error) {
                item {
                    CyberGlassCard(accentColor = CyberRed) {
                        Text(
                            text = (streamState as ActionUiState.Error).message,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }

        if (attachedBitmap != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(vertical = 4.dp)
            ) {
                Image(
                    bitmap = attachedBitmap!!.asImageBitmap(),
                    contentDescription = "Attached image",
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(8.dp))
                )
                Spacer(Modifier.width(8.dp))
                Text("ছবি যুক্ত করা হয়েছে", style = MaterialTheme.typography.labelSmall)
                Spacer(Modifier.weight(1f))
                OutlinedButton(onClick = { attachedBitmap = null }) { Text("Remove") }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = {
                    photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(Icons.Default.AddPhotoAlternate, contentDescription = "Attach Image")
            }
            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                placeholder = { Text("বাংলায় লিখুন (বা ইংরেজি/হিন্দি)...") },
                modifier = Modifier
                    .weight(1f)
                    .testTag("chat_input_field"),
                maxLines = 3
            )
            IconButton(
                onClick = {
                    if (isListening) {
                        viewModel.voiceEngine.stopListening()
                    } else {
                        val granted = ContextCompat.checkSelfPermission(
                            context, Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                        if (granted) viewModel.startVoiceTurn()
                        else micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    if (isListening) Icons.Default.Stop else Icons.Default.Mic,
                    contentDescription = "Voice Input",
                    tint = if (isListening) CyberRed else NeonGreen
                )
            }
            IconButton(
                onClick = {
                    val img = attachedBitmap
                    viewModel.sendChatMessage(
                        prompt = inputText,
                        attachedImage = img,
                        includeSharedScreenIfConsented = screenSharing && screenConsent
                    )
                    inputText = ""
                    attachedBitmap = null
                },
                modifier = Modifier
                    .size(48.dp)
                    .testTag("chat_send_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send Message", tint = NeonCyan)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VoiceAssistantScreen(viewModel: JeetMainViewModel) {
    val context = LocalContext.current
    val orbState by viewModel.orbState.collectAsStateWithLifecycle()
    val rms by viewModel.voiceEngine.rmsLevel.collectAsStateWithLifecycle()
    val isListening by viewModel.voiceEngine.isListening.collectAsStateWithLifecycle()
    val isSpeaking by viewModel.voiceEngine.isSpeaking.collectAsStateWithLifecycle()
    val micState by viewModel.micState.collectAsStateWithLifecycle()
    val voiceError by viewModel.voiceError.collectAsStateWithLifecycle()
    val emotion by viewModel.currentEmotion.collectAsStateWithLifecycle()
    val availableVoices by viewModel.availableFemaleVoices.collectAsStateWithLifecycle()
    val activeVoiceLabel by viewModel.activeVoiceLabel.collectAsStateWithLifecycle()
    val transcript by viewModel.voiceEngine.partialTranscript.collectAsStateWithLifecycle()
    val ttsLocale by viewModel.voiceEngine.ttsAvailableLanguage.collectAsStateWithLifecycle()
    val voiceServiceActive by viewModel.voiceServiceRunning.collectAsStateWithLifecycle()
    val twoWayActive by viewModel.twoWayVoiceActive.collectAsStateWithLifecycle()
    val chatsState by viewModel.chatsState.collectAsStateWithLifecycle()
    val streamState by viewModel.chatStreamingState.collectAsStateWithLifecycle()
    val screenSharing by viewModel.screenSharingActive.collectAsStateWithLifecycle()
    val appCheck by viewModel.appCheckStatus.collectAsStateWithLifecycle()
    val ttsBackend by viewModel.activeTtsBackend.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val macros by viewModel.customVoiceCommands.collectAsStateWithLifecycle()

    var intensity by remember(settings.emotionIntensity) { mutableFloatStateOf(settings.emotionIntensity) }
    var speed by remember(settings.voiceSpeed) { mutableFloatStateOf(settings.voiceSpeed) }
    var pitch by remember(settings.voicePitch) { mutableFloatStateOf(settings.voicePitch) }
    var volume by remember(settings.voiceVolume) { mutableFloatStateOf(settings.voiceVolume) }
    var phraseInput by remember { mutableStateOf("") }
    var payloadInput by remember { mutableStateOf("") }
    var showScreenConsentDialog by remember { mutableStateOf(false) }

    val micLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) viewModel.startVoiceTurn()
    }

    val fgMicLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        if (perms[Manifest.permission.RECORD_AUDIO] == true) {
            ContextCompat.startForegroundService(context, Intent(context, VoiceCompanionService::class.java))
        }
    }

    val screenProjectionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        viewModel.onScreenCapturePermissionResult(result.resultCode, result.data)
    }

    if (showScreenConsentDialog) {
        ScreenConsentDialog(
            onDismiss = { showScreenConsentDialog = false },
            onProceed = {
                showScreenConsentDialog = false
                val mgr = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                screenProjectionLauncher.launch(mgr.createScreenCaptureIntent())
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        SectionHeader(
            title = "Bengali Voice Conversation",
            subtitle = "মিষ্টি ১৮ বছর বয়সী বাংলা নারী কণ্ঠ ও আবেগনির্ভর কথোপকথন",
            badge = languageDisplayBadge(settings.languageCode)
        )

        // Status Badges: Mic, Emotion, Connection
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            StatusPill(
                text = micState.labelBn,
                color = when (micState) {
                    MicLifecycleState.LISTENING -> NeonGreen
                    MicLifecycleState.ERROR -> CyberRed
                    MicLifecycleState.PREPARING, MicLifecycleState.RECOVERING -> CyberAmber
                    else -> NeonCyan
                }
            )
            StatusPill(text = "আবেগ: ${emotion.labelBn}", color = CyberPurple)
            StatusPill(
                text = if (appCheck.health == AppCheckHealth.ERROR || appCheck.health == AppCheckHealth.INVALID_OR_UNREGISTERED) {
                    "App Check Error"
                } else "AI Connected",
                color = if (appCheck.health == AppCheckHealth.ERROR || appCheck.health == AppCheckHealth.INVALID_OR_UNREGISTERED) {
                    CyberRed
                } else NeonGreen
            )
        }

        JeetAnimeAvatarOrb(
            orbState = orbState,
            rmsLevel = rms,
            size = 142.dp,
            emotion = emotion
        )

        if (!voiceError.isNullOrBlank()) {
            CyberGlassCard(accentColor = CyberAmber) {
                Text(voiceError!!, style = MaterialTheme.typography.bodySmall, color = CyberAmber)
            }
        }

        if (transcript.isNotBlank()) {
            CyberGlassCard(accentColor = NeonGreen) {
                Text("আপনার কথা (Transcript):", style = MaterialTheme.typography.labelSmall, color = NeonGreen)
                Text(transcript, style = MaterialTheme.typography.bodyMedium)
            }
        }

        // Primary Voice Controls: Speak/Interrupt, Stop AI Speaking, Mute, Speaker, Screen Share
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = {
                    if (isListening) {
                        viewModel.voiceEngine.stopListening()
                    } else {
                        val granted = ContextCompat.checkSelfPermission(
                            context, Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                        if (granted) viewModel.startVoiceTurn()
                        else micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isListening) CyberRed else NeonCyan,
                    contentColor = if (isListening) Color.White else CyberObsidian
                ),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("voice_listen_toggle")
            ) {
                Icon(
                    if (isListening) Icons.Default.MicOff else Icons.Default.Mic,
                    contentDescription = "Microphone Toggle"
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    when {
                        isListening -> "Stop Mic"
                        isSpeaking -> "Interrupt & Speak"
                        else -> "কথা বলুন (Speak)"
                    }
                )
            }

            Button(
                onClick = { viewModel.stopAiSpeakingImmediately() },
                enabled = isSpeaking || twoWayActive,
                colors = ButtonDefaults.buttonColors(
                    containerColor = CyberRed,
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("stop_ai_speaking_button")
            ) {
                Icon(Icons.Default.Stop, contentDescription = "Stop AI Speaking")
                Spacer(Modifier.width(4.dp))
                Text("Stop AI")
            }

            FilledTonalButton(
                onClick = { viewModel.setVoiceMuted(!settings.voiceMuted) },
                modifier = Modifier.height(48.dp)
            ) {
                Icon(
                    if (settings.voiceMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                    contentDescription = "Mute Toggle"
                )
                Spacer(Modifier.width(4.dp))
                Text(if (settings.voiceMuted) "Muted" else "Speaker ON")
            }

            FilledTonalButton(
                onClick = {
                    if (screenSharing) viewModel.stopScreenSharing()
                    else showScreenConsentDialog = true
                },
                modifier = Modifier.height(48.dp)
            ) {
                Icon(if (screenSharing) Icons.Default.StopScreenShare else Icons.Default.ScreenShare, contentDescription = "Screen Share")
                Spacer(Modifier.width(4.dp))
                Text(if (screenSharing) "Stop Screen" else "Share Screen")
            }
        }

        // Latest Spoken & Readable Bengali Reply
        val recentMsgs = (chatsState as? StreamUiState.Success)?.data.orEmpty().takeLast(3)
        if (recentMsgs.isNotEmpty() || streamState is ActionUiState.Streaming || streamState is ActionUiState.Loading) {
            CyberGlassCard(accentColor = NeonCyan) {
                SectionHeader("কথোপকথন (Readable Bengali Replies)", badge = emotion.labelBn)
                Spacer(Modifier.height(6.dp))
                recentMsgs.forEach { msg ->
                    val isUser = msg.role == "user"
                    Text(
                        text = if (isUser) "আপনি: ${msg.content}" else "জিত: ${msg.content}",
                        style = if (isUser) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium,
                        color = if (isUser) NeonGreen else Color.White,
                        modifier = Modifier.padding(vertical = 3.dp)
                    )
                }
                if (streamState is ActionUiState.Streaming) {
                    Text(
                        text = "জিত: ${(streamState as ActionUiState.Streaming).partial}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = CyberPurple
                    )
                } else if (streamState is ActionUiState.Loading) {
                    Text("জিত চিন্তা করছে...", style = MaterialTheme.typography.bodySmall, color = CyberPurple)
                }
            }
        }

        // Voice Language, Permanent Female Identity, 11 Emotions & Speed/Pitch/Volume/Intensity Controls
        CyberGlassCard(accentColor = NeonCyan) {
            Text("স্থায়ী নারী কণ্ঠস্বর ও আবেগ ইঞ্জিন (Permanent Female Voice)", style = MaterialTheme.typography.titleMedium)
            Text("TTS Engine: $ttsBackend", style = MaterialTheme.typography.labelSmall, color = NeonGreen)
            Text("Voice Status: $ttsLocale", style = MaterialTheme.typography.labelSmall, color = NeonCyan)
            Text("Locked Identity: $activeVoiceLabel", style = MaterialTheme.typography.labelSmall, color = CyberPurple)
            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Two-Way Real-Time Conversation", style = MaterialTheme.typography.bodyMedium)
                    Text("উত্তর শেষে জিত স্বয়ংক্রিয়ভাবে আবার শুনবে", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(
                    checked = twoWayActive,
                    onCheckedChange = { enable ->
                        val granted = ContextCompat.checkSelfPermission(
                            context, Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                        if (enable && !granted) micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        else viewModel.toggleTwoWayVoiceConversation(enable)
                    }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Expressive Cloud Female Voice (Gemini)", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = settings.useCloudEmotionalTts, onCheckedChange = { viewModel.setUseCloudEmotionalTts(it) })
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Auto-Greet on App Open (প্রবেশেই কথা বলবে)", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = settings.autoGreetOnLaunch, onCheckedChange = { viewModel.setAutoGreetOnLaunch(it) })
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Auto-Speak Replies (সর্বদা বাংলায় বলবে)", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = settings.autoSpeakReplies, onCheckedChange = { viewModel.setAutoSpeak(it) })
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Online Search Grounding", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = settings.onlineSearchEnabled, onCheckedChange = { viewModel.setOnlineSearchEnabled(it) })
            }

            Spacer(Modifier.height(8.dp))
            Text("Permanent Female Voice Identity (লকড কণ্ঠস্বর):", style = MaterialTheme.typography.labelMedium, color = NeonCyan)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                BengaliVoiceEngine.PERMANENT_FEMALE_IDENTITIES.forEach { opt ->
                    FilterChip(
                        selected = settings.permanentVoiceIdentity == opt.id,
                        onClick = { viewModel.setPermanentVoiceIdentity(opt.id) },
                        label = { Text(opt.labelBn, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            Text("Language (Default: বাংলাদেশি বাংলা):", style = MaterialTheme.typography.labelSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("bn" to "বাংলা (BD)", "en" to "English", "hi" to "हिन्दी").forEach { (code, label) ->
                    FilledTonalButton(
                        onClick = { viewModel.setLanguage(code) },
                        colors = if (settings.languageCode == code)
                            ButtonDefaults.filledTonalButtonColors(containerColor = NeonCyan.copy(alpha = 0.28f))
                        else ButtonDefaults.filledTonalButtonColors()
                    ) { Text(label) }
                }
            }

            Spacer(Modifier.height(10.dp))
            Text("Emotion Mode (${settings.emotionMode} — ট্যাপ করে শুনুন):", style = MaterialTheme.typography.labelMedium, color = CyberPurple)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(
                    selected = settings.emotionMode == "AUTO",
                    onClick = { viewModel.setEmotionMode("AUTO") },
                    label = { Text("AUTO (Context)", style = MaterialTheme.typography.labelSmall) }
                )
                VoiceEmotion.entries.forEach { emo ->
                    FilterChip(
                        selected = settings.emotionMode == emo.name,
                        onClick = {
                            viewModel.setEmotionMode(emo.name)
                            viewModel.testEmotionVoice(emo)
                        },
                        label = { Text("${emo.labelEn} (${emo.labelBn.substringBefore(" ")})", style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            Text("Emotion Intensity: ${String.format(Locale.US, "%.2fx", intensity)}", style = MaterialTheme.typography.labelSmall)
            Slider(
                value = intensity,
                onValueChange = { intensity = it },
                onValueChangeFinished = { viewModel.setEmotionIntensity(intensity) },
                valueRange = 0.5f..1.5f
            )
            Text("Voice Speed: ${String.format(Locale.US, "%.2fx", speed)}", style = MaterialTheme.typography.labelSmall)
            Slider(
                value = speed,
                onValueChange = { speed = it },
                onValueChangeFinished = { viewModel.setVoiceParams(speed, pitch) },
                valueRange = 0.65f..1.65f
            )
            Text("Voice Pitch (18yo Sweet Tone): ${String.format(Locale.US, "%.2f", pitch)}", style = MaterialTheme.typography.labelSmall)
            Slider(
                value = pitch,
                onValueChange = { pitch = it },
                onValueChangeFinished = { viewModel.setVoiceParams(speed, pitch) },
                valueRange = 0.80f..1.40f
            )
            Text("Voice Volume: ${(volume * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
            Slider(
                value = volume,
                onValueChange = { volume = it },
                onValueChangeFinished = { viewModel.setVoiceVolume(volume) },
                valueRange = 0.0f..1.0f
            )

            if (availableVoices.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Text("Offline Backup Android TTS Female Voice:", style = MaterialTheme.typography.labelMedium, color = NeonCyan)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = settings.selectedTtsVoiceName.isBlank(),
                        onClick = { viewModel.setSelectedTtsVoiceName("") },
                        label = { Text("Auto Best Female (bn-BD)", style = MaterialTheme.typography.labelSmall) }
                    )
                    availableVoices.take(8).forEach { v ->
                        FilterChip(
                            selected = settings.selectedTtsVoiceName == v.name,
                            onClick = { viewModel.setSelectedTtsVoiceName(v.name) },
                            label = { Text(v.displayLabel.take(32), style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Foreground Voice Service", style = MaterialTheme.typography.bodySmall)
                Switch(
                    checked = voiceServiceActive,
                    onCheckedChange = { enable ->
                        if (enable) {
                            val req = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                arrayOf(Manifest.permission.RECORD_AUDIO)
                            }
                            fgMicLauncher.launch(req)
                        } else {
                            context.stopService(Intent(context, VoiceCompanionService::class.java))
                        }
                    }
                )
            }

            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        val previewEmotion = if (settings.emotionMode == "AUTO") VoiceEmotion.HAPPINESS
                        else VoiceEmotion.entries.firstOrNull { it.name == settings.emotionMode } ?: VoiceEmotion.NORMAL
                        viewModel.testEmotionVoice(previewEmotion)
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Test Selected Emotion")
                }
                OutlinedButton(
                    onClick = {
                        try {
                            context.startActivity(Intent("com.android.settings.TTS_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        } catch (_: Exception) {
                            try {
                                context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            } catch (_: Exception) {
                            }
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("TTS Settings")
                }
            }
        }

        // Custom Voice Commands
        CyberGlassCard(accentColor = CyberPurple) {
            SectionHeader("Custom Voice Commands", "Train phrase triggers for quick AI prompts")
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = phraseInput,
                onValueChange = { phraseInput = it },
                label = { Text("Voice Trigger Phrase (e.g., সকালের রুটিন)") },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = payloadInput,
                onValueChange = { payloadInput = it },
                label = { Text("AI Prompt to Execute") },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = {
                    viewModel.addCustomVoiceCommand(phraseInput, "ai_prompt", payloadInput)
                    phraseInput = ""
                    payloadInput = ""
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Save Custom Voice Command") }

            Spacer(Modifier.height(8.dp))
            macros.forEach { cmd ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("\"${cmd.triggerPhrase}\"", style = MaterialTheme.typography.labelLarge, color = NeonCyan)
                        Text(cmd.actionPayload, style = MaterialTheme.typography.bodySmall)
                    }
                    OutlinedButton(onClick = { viewModel.deleteCustomVoiceCommand(cmd.id) }) {
                        Text("Delete")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScreenUnderstandingScreen(viewModel: JeetMainViewModel) {
    val context = LocalContext.current
    val screenSharing by viewModel.screenSharingActive.collectAsStateWithLifecycle()
    val screenConsent by viewModel.screenUploadConsent.collectAsStateWithLifecycle()
    val captureError by viewModel.screenCaptureError.collectAsStateWithLifecycle()
    val previewBitmap by viewModel.lastScreenPreview.collectAsStateWithLifecycle()
    val analysisState by viewModel.screenAnalysisState.collectAsStateWithLifecycle()
    val isSpeaking by viewModel.voiceEngine.isSpeaking.collectAsStateWithLifecycle()

    var question by remember { mutableStateOf("") }
    var showConsentDialog by remember { mutableStateOf(false) }

    val screenLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        viewModel.onScreenCapturePermissionResult(result.resultCode, result.data)
    }

    if (showConsentDialog) {
        ScreenConsentDialog(
            onDismiss = { showConsentDialog = false },
            onProceed = {
                showConsentDialog = false
                val mgr = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                screenLauncher.launch(mgr.createScreenCaptureIntent())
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
        SectionHeader(
            title = "Screen Understanding",
            subtitle = "অফিসিয়াল Android স্ক্রিন-ক্যাপচার অনুমতিসহ ধাপে ধাপে বাংলা নির্দেশনা",
            badge = if (screenSharing) "SHARING ACTIVE" else "STOPPED",
            badgeColor = if (screenSharing) NeonGreen else CyberAmber
        )

        CyberGlassCard(accentColor = if (screenSharing) NeonGreen else NeonCyan) {
            Text(
                text = "নিরাপত্তা নীতি: জিত কখনো গোপনে আপনার স্ক্রিন রেকর্ড করে না। আপনি অনুমতি দিলে এবং প্রশ্নে সম্মতি দিলেই কেবল বর্তমান স্ক্রিন বিশ্লেষণ করা হয়।",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))

            if (!captureError.isNullOrBlank()) {
                Text(captureError!!, style = MaterialTheme.typography.bodySmall, color = CyberRed)
                Spacer(Modifier.height(6.dp))
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { showConsentDialog = true },
                    enabled = !screenSharing,
                    colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = CyberObsidian),
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Icon(Icons.Default.ScreenShare, contentDescription = "Start Screen Sharing")
                    Spacer(Modifier.width(6.dp))
                    Text("Share Screen")
                }

                Button(
                    onClick = { viewModel.stopScreenSharing() },
                    enabled = screenSharing,
                    colors = ButtonDefaults.buttonColors(containerColor = CyberRed, contentColor = Color.White),
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Icon(Icons.Default.StopScreenShare, contentDescription = "Stop Screen Sharing")
                    Spacer(Modifier.width(6.dp))
                    Text("Stop Sharing")
                }
            }

            if (screenSharing) {
                Spacer(Modifier.height(10.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Checkbox(
                        checked = screenConsent,
                        onCheckedChange = { viewModel.setScreenUploadConsent(it) }
                    )
                    Text(
                        "আমার প্রশ্নের উত্তর দিতে এই স্ক্রিনের কনটেন্ট AI-তে বিশ্লেষণের জন্য পাঠাতে সম্মতি দিচ্ছি",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedButton(
                    onClick = { viewModel.refreshScreenPreviewSnapshot() },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Capture Current Frame Preview") }
            }
        }

        previewBitmap?.let { bmp ->
            CyberGlassCard(accentColor = CyberPurple) {
                SectionHeader("Captured Screen Frame")
                Spacer(Modifier.height(6.dp))
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "Shared Android Screen Preview",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp)
                        .clip(RoundedCornerShape(10.dp))
                )
            }
        }

        CyberGlassCard(accentColor = NeonCyan) {
            SectionHeader("Ask About Your Screen")
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                    "এই স্ক্রিনে কী লেখা আছে?",
                    "কোন বাটনে চাপ দিলে কাজ হবে?",
                    "ধাপে ধাপে বাংলায় বুঝিয়ে বলো"
                ).forEach { chip ->
                    AssistChip(onClick = { question = chip }, label = { Text(chip, style = MaterialTheme.typography.labelSmall) })
                }
            }
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = question,
                onValueChange = { question = it },
                label = { Text("স্ক্রিন সম্পর্কে আপনার প্রশ্ন লিখুন...") },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { viewModel.analyzeSharedScreen(question) },
                    enabled = screenSharing && screenConsent && analysisState !is ActionUiState.Loading,
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Text("Analyze Screen in Bengali")
                }
                if (isSpeaking) {
                    OutlinedButton(
                        onClick = { viewModel.stopAiSpeakingImmediately() },
                        modifier = Modifier.height(48.dp)
                    ) { Text("Stop Voice") }
                }
            }

            when (val st = analysisState) {
                is ActionUiState.Loading -> CircularProgressIndicator(modifier = Modifier.padding(10.dp))
                is ActionUiState.Error -> Text(st.message, color = CyberRed, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
                is ActionUiState.Success -> {
                    Spacer(Modifier.height(10.dp))
                    Text(st.data, style = MaterialTheme.typography.bodyMedium)
                }
                else -> {}
            }
        }
    }
}

@Composable
fun ScreenConsentDialog(
    onDismiss: () -> Unit,
    onProceed: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("স্ক্রিন শেয়ারিং অনুমতি ও সম্মতি") },
        text = {
            Text(
                "আপনি Android-এর অফিসিয়াল স্ক্রিন-ক্যাপচার সিস্টেমের মাধ্যমে স্ক্রিন শেয়ার করতে যাচ্ছেন।\n\n" +
                    "• গোপনে কোনো স্ক্রিন ক্যাপচার বা আপলোড করা হবে না।\n" +
                    "• আপনি চাইলে যেকোনো মুহূর্তে Stop Sharing চাপলেই স্ক্রিন শেয়ারিং বন্ধ হয়ে যাবে।"
            )
        },
        confirmButton = {
            Button(onClick = onProceed) { Text("Continue to Android Permission") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
