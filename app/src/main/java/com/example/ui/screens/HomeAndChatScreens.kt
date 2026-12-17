package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.projection.MediaProjectionManager
import android.os.Build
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
    "en" -> "ইংরেজি"
    "hi" -> "হিন্দি"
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
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val activeTextProvider by viewModel.activeTextProvider.collectAsStateWithLifecycle()
    val routingBanner by viewModel.lastRoutingBannerBn.collectAsStateWithLifecycle()
    val voiceServiceRunning by viewModel.voiceServiceRunning.collectAsStateWithLifecycle()
    val wakeWordListening by viewModel.wakeWordListening.collectAsStateWithLifecycle()
    val lastCall by viewModel.lastIncomingCall.collectAsStateWithLifecycle()

    val dateStr = remember {
        SimpleDateFormat("EEE, dd MMM yyyy • hh:mm a", Locale("bn", "BD")).format(Date())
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
        // হিরো ব্যানার ও মায়াবতী অবতার
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.large)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_cyber_hero_banner_1797350341429),
                contentDescription = "মায়াবতী এআই ব্যাকড্রপ",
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
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "মায়াবতী AI আল্ট্রা",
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
                        StatusPill(
                            text = if (isOnline) "অনলাইন মোড" else "অফলাইন মোড",
                            color = if (isOnline) NeonGreen else CyberAmber
                        )
                        StatusPill(
                            text = activeTextProvider.displayNameBn.take(24),
                            color = CyberPurple,
                            modifier = Modifier.testTag("home_active_provider_pill")
                        )
                        StatusPill(text = languageDisplayBadge(settings.languageCode), color = NeonCyan)
                        StatusPill(
                            text = when (appCheck.health) {
                                AppCheckHealth.VERIFIED -> "অ্যাপ চেক ঠিক আছে"
                                AppCheckHealth.INVALID_OR_UNREGISTERED, AppCheckHealth.ERROR -> "অ্যাপ চেক ত্রুটি"
                                else -> ttsBackend.take(22)
                            },
                            color = when (appCheck.health) {
                                AppCheckHealth.VERIFIED -> NeonGreen
                                AppCheckHealth.INVALID_OR_UNREGISTERED, AppCheckHealth.ERROR -> CyberRed
                                else -> CyberAmber
                            }
                        )
                    }
                }
                if (routingBanner.isNotBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = routingBanner,
                        style = MaterialTheme.typography.labelSmall,
                        color = CyberAmber
                    )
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
                    text = "হ্যালো বেবি ($userDisplayName)! মায়াবতী তোমার কথা শুনছে — বলো আজ কীভাবে সাহায্য করবো?",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White
                )
                if (voiceServiceRunning) {
                    Spacer(Modifier.height(6.dp))
                    StatusPill(
                        text = if (wakeWordListening) "২৪ ঘণ্টা সঙ্গী চালু • \"মায়াবতী / বেবি\" শুনছে" else "২৪ ঘণ্টা সঙ্গী সার্ভিস চালু",
                        color = NeonGreen
                    )
                }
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
                        Icon(Icons.Default.Mic, contentDescription = "ভয়েস চালু করুন")
                        Spacer(Modifier.width(6.dp))
                        Text("মায়াবতীর সাথে কথা বলুন")
                    }

                    FilledTonalButton(
                        onClick = { onNavigate("ai_chat") },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("home_open_chat_button")
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = "চ্যাট খুলুন")
                        Spacer(Modifier.width(6.dp))
                        Text("মায়াবতী চ্যাট")
                    }

                    if (isSpeaking) {
                        Button(
                            onClick = { viewModel.stopAiSpeakingImmediately() },
                            colors = ButtonDefaults.buttonColors(containerColor = CyberRed, contentColor = Color.White),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(Icons.Default.Stop, contentDescription = "কথা থামান")
                            Spacer(Modifier.width(4.dp))
                            Text("থামুন")
                        }
                    }
                }
            }
        }

        lastCall?.let { call ->
            CyberGlassCard(accentColor = NeonGreen) {
                SectionHeader(
                    "সর্বশেষ কল ঘোষণা",
                    "বেবি, তোমার ফোনে ${call.callerLabel} কল করেছে",
                    badge = call.sourceApp
                )
            }
        }

        // দ্রুত কমান্ড শর্টকাট
        SectionHeader("দ্রুত শর্টকাট", "এক ট্যাপে মায়াবতীর সব সুবিধা খুলুন")
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            QuickShortcutButton(
                label = if (screenSharing) "স্ক্রিন চালু" else "স্ক্রিন শেয়ার",
                icon = if (screenSharing) Icons.Default.StopScreenShare else Icons.Default.ScreenShare,
                color = if (screenSharing) NeonGreen else NeonCyan
            ) { onNavigate("screen_share") }
            QuickShortcutButton("ভয়েস চ্যাট", Icons.Default.Mic, NeonGreen) { onNavigate("voice") }
            QuickShortcutButton("ভাসমান বাবল", Icons.Default.AutoAwesome, CyberPurple) { onNavigate("floating") }
            QuickShortcutButton("ছবি স্টুডিও", Icons.Default.Image, NeonCyan) { onNavigate("image_studio") }
            QuickShortcutButton("ইউটিউব স্টুডিও", Icons.Default.PlayCircle, Color(0xFFFF4D6D)) { onNavigate("youtube_studio") }
            QuickShortcutButton("ফোন কন্ট্রোল", Icons.Default.PhoneAndroid, NeonGreen) { onNavigate("phone_control") }
            QuickShortcutButton("এআই এজেন্ট", Icons.Default.SmartToy, CyberPurple) { onNavigate("agents") }
            QuickShortcutButton("দৈনিক প্ল্যানার", Icons.Default.CalendarMonth, NeonCyan) { onNavigate("planner") }
            QuickShortcutButton("সাইবার নিরাপত্তা", Icons.Default.Security, NeonGreen) { onNavigate("cybersecurity") }
        }

        // আজকের কাজ ও রিমাইন্ডার
        CyberGlassCard(accentColor = NeonCyan) {
            SectionHeader(
                title = "আজকের কাজ ও রিমাইন্ডার",
                badge = when (val s = tasksState) {
                    is StreamUiState.Success -> "${s.data.count { !it.completed }}টি বাকি"
                    else -> "সিঙ্ক"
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
                            "কোনো বাকি কাজ নেই",
                            "বেবি, মায়াবতীকে বাংলায় বলো অথবা দৈনিক প্ল্যানারে গিয়ে নতুন কাজ যোগ করো।"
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

        // ইউটিউব ও ডিভাইস স্ট্যাটাস
        CyberGlassCard(accentColor = CyberPurple) {
            SectionHeader(
                title = "ইউটিউব ও ডিভাইস অবস্থা",
                badge = if (settings.youtubeAccessTokenPresent) "চ্যানেল যুক্ত" else "যুক্ত নেই",
                badgeColor = if (settings.youtubeAccessTokenPresent) NeonGreen else CyberAmber
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = if (settings.youtubeAccessTokenPresent) {
                    "যুক্ত চ্যানেল: ${settings.youtubeChannelName}"
                } else {
                    "লাইভ পরিসংখ্যান ও থাম্বনেইল আপলোডের জন্য ইউটিউব স্টুডিওতে টোকেন যুক্ত করো।"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "ডিভাইস: ${hardware.manufacturer} ${hardware.model} • ${hardware.androidVersion} • " +
                    "র‍্যাম ${String.format(Locale.US, "%.1f", hardware.totalRamGb)} জিবি • " +
                    "খালি জায়গা ${String.format(Locale.US, "%.1f", hardware.freeStorageGb)} জিবি",
                style = MaterialTheme.typography.labelSmall,
                color = NeonCyan
            )
        }

        // সাম্প্রতিক কার্যক্রম
        CyberGlassCard(accentColor = NeonGreen) {
            SectionHeader("সাম্প্রতিক কার্যক্রম", "সুরক্ষিত লগ তালিকা")
            Spacer(Modifier.height(6.dp))
            when (val state = logsState) {
                is StreamUiState.Success -> {
                    val logs = state.data.take(4)
                    if (logs.isEmpty()) {
                        Text(
                            "এখনো কোনো কার্যক্রম রেকর্ড হয়নি।",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        logs.forEach { log ->
                            Text(
                                text = "[${log.module}] ${log.action} — ${log.status}",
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
    val isListening by viewModel.voiceEngine.isListening.collectAsStateWithLifecycle()
    val isSpeaking by viewModel.voiceEngine.isSpeaking.collectAsStateWithLifecycle()
    val micState by viewModel.micState.collectAsStateWithLifecycle()
    val voiceError by viewModel.voiceError.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val appCheck by viewModel.appCheckStatus.collectAsStateWithLifecycle()
    val screenSharing by viewModel.screenSharingActive.collectAsStateWithLifecycle()
    val screenConsent by viewModel.screenUploadConsent.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val activeTextProvider by viewModel.activeTextProvider.collectAsStateWithLifecycle()
    val routingBanner by viewModel.lastRoutingBannerBn.collectAsStateWithLifecycle()
    val pendingAction by viewModel.pendingConfirmationAction.collectAsStateWithLifecycle()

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

    pendingAction?.let { action ->
        AlertDialog(
            onDismissRequest = { viewModel.cancelPendingAction() },
            title = { Text(action.titleBn) },
            text = { Text(action.summaryBn) },
            confirmButton = {
                Button(
                    onClick = { viewModel.confirmPendingAction() },
                    colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = CyberObsidian)
                ) { Text("নিশ্চিত করুন") }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.cancelPendingAction() }) { Text("বাতিল") }
            }
        )
    }

    if (confirmClearDialog) {
        AlertDialog(
            onDismissRequest = { confirmClearDialog = false },
            title = { Text("চ্যাট ইতিহাস মুছবেন?") },
            text = { Text("বেবি, তোমার এই চ্যাটের সব বার্তা মুছে ফেলা হবে। নিশ্চিত করতে চাইলে মুছুন চাপো।") },
            confirmButton = {
                Button(
                    onClick = {
                        confirmClearDialog = false
                        viewModel.clearChatHistory()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CyberRed, contentColor = Color.White)
                ) { Text("হ্যাঁ, মুছুন") }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearDialog = false }) { Text("বাতিল") }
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
            Column(modifier = Modifier.weight(1f)) {
                Text("মায়াবতী এআই চ্যাট", style = MaterialTheme.typography.headlineMedium)
                Text(
                    "${languageDisplayBadge(settings.languageCode)} • স্বয়ংক্রিয় নারী কণ্ঠ ও টেক্সট",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusPill(
                    text = if (isOnline) "অনলাইন" else "অফলাইন",
                    color = if (isOnline) NeonGreen else CyberAmber
                )
                IconButton(
                    onClick = { viewModel.setVoiceMuted(!settings.voiceMuted) },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        if (settings.voiceMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = if (settings.voiceMuted) "কণ্ঠ চালু করুন" else "কণ্ঠ মিউট করুন",
                        tint = if (settings.voiceMuted) CyberAmber else NeonCyan
                    )
                }
                IconButton(
                    onClick = { confirmClearDialog = true },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Default.DeleteSweep, contentDescription = "চ্যাট ইতিহাস মুছুন")
                }
            }
        }

        // কন্ট্রোল ও স্ট্যাটাস সারি
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(vertical = 4.dp)
        ) {
            StatusPill(
                text = activeTextProvider.displayNameBn,
                color = CyberPurple,
                modifier = Modifier.testTag("chat_active_provider_pill")
            )
            StatusPill(text = languageDisplayBadge(settings.languageCode), color = NeonCyan)
            FilterChip(
                selected = settings.onlineSearchEnabled,
                onClick = { viewModel.setOnlineSearchEnabled(!settings.onlineSearchEnabled) },
                leadingIcon = { Icon(Icons.Default.Public, contentDescription = null, modifier = Modifier.size(16.dp)) },
                label = { Text(if (settings.onlineSearchEnabled) "অনলাইন সার্চ চালু" else "অনলাইন সার্চ বন্ধ", style = MaterialTheme.typography.labelSmall) }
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
                label = { Text(if (screenSharing) "স্ক্রিন বন্ধ" else "স্ক্রিন শেয়ার", style = MaterialTheme.typography.labelSmall) }
            )
            if (isSpeaking) {
                Button(
                    onClick = { viewModel.stopAiSpeakingImmediately() },
                    colors = ButtonDefaults.buttonColors(containerColor = CyberRed, contentColor = Color.White),
                    modifier = Modifier.height(34.dp)
                ) {
                    Icon(Icons.Default.Stop, contentDescription = "মায়াবতীর কথা থামান", modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("থামুন", style = MaterialTheme.typography.labelSmall)
                }
            }
        }

        if (routingBanner.isNotBlank()) {
            StatusPill(
                text = routingBanner,
                color = CyberAmber,
                modifier = Modifier.padding(vertical = 2.dp)
            )
        }

        // অ্যাপ চেক ও মাইক্রোফোন ত্রুটি বার্তা
        if (isOnline && (appCheck.health == AppCheckHealth.INVALID_OR_UNREGISTERED || appCheck.health == AppCheckHealth.ERROR)) {
            CyberGlassCard(accentColor = CyberRed, modifier = Modifier.padding(vertical = 4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(appCheck.statusDetail, style = MaterialTheme.typography.bodySmall, color = CyberRed, modifier = Modifier.weight(1f))
                    TextButton(onClick = { viewModel.refreshAppCheck() }) {
                        Icon(Icons.Default.Refresh, contentDescription = "টোকেন রিফ্রেশ", modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("রিফ্রেশ")
                    }
                }
            }
        }

        if (micState != MicLifecycleState.IDLE) {
            StatusPill(
                text = if (isListening) "মায়াবতী শুনছে... (${micState.labelBn})" else micState.labelBn,
                color = if (micState == MicLifecycleState.ERROR) CyberRed else NeonGreen,
                modifier = Modifier.padding(vertical = 2.dp)
            )
        }
        if (!voiceError.isNullOrBlank()) {
            Text(voiceError!!, style = MaterialTheme.typography.labelSmall, color = CyberAmber, modifier = Modifier.padding(bottom = 4.dp))
        }

        // দ্রুত বাংলা প্রশ্ন ও লোকাল কমান্ড চিপস
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(vertical = 2.dp)
        ) {
            listOf(
                "মেসেঞ্জার ওপেন করো",
                "এখন কয়টা বাজে?",
                "আজকের দিনের পরিকল্পনা সাজিয়ে দাও",
                "বাংলায় সুন্দর একটা গল্প বলো"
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
                        title = "হ্যালো বেবি! মায়াবতী তোমার কথা শুনছে",
                        description = "বাংলায় কথা বলো বা লেখো — মায়াবতী সুরেলা নারী কণ্ঠে উত্তর দেবে এবং যেকোনো অ্যাপ বা কাজ অফলাইনেও সামলে নেবে।"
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
                                text = if (isUser) "তুমি (বেবি)" else "মায়াবতী AI",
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
                                        contentDescription = "কথা শোনা বা থামানো",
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
                        Text("মায়াবতী লিখছে...", style = MaterialTheme.typography.labelSmall, color = CyberPurple)
                        Spacer(Modifier.height(4.dp))
                        Text(partial, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            } else if (streamState is ActionUiState.Loading) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(8.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("মায়াবতী ভাবছে...", style = MaterialTheme.typography.bodySmall)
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
                    contentDescription = "সংযুক্ত ছবি",
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(8.dp))
                )
                Spacer(Modifier.width(8.dp))
                Text("ছবি যুক্ত করা হয়েছে", style = MaterialTheme.typography.labelSmall)
                Spacer(Modifier.weight(1f))
                OutlinedButton(onClick = { attachedBitmap = null }) { Text("সরিয়ে ফেলুন") }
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
                Icon(Icons.Default.AddPhotoAlternate, contentDescription = "ছবি যুক্ত করুন")
            }
            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                placeholder = { Text("মায়াবতীকে বাংলায় লিখো...") },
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
                    contentDescription = "ভয়েস ইনপুট",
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
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "বার্তা পাঠান", tint = NeonCyan)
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
    val wakeWordListening by viewModel.wakeWordListening.collectAsStateWithLifecycle()
    val twoWayActive by viewModel.twoWayVoiceActive.collectAsStateWithLifecycle()
    val chatsState by viewModel.chatsState.collectAsStateWithLifecycle()
    val streamState by viewModel.chatStreamingState.collectAsStateWithLifecycle()
    val screenSharing by viewModel.screenSharingActive.collectAsStateWithLifecycle()
    val appCheck by viewModel.appCheckStatus.collectAsStateWithLifecycle()
    val ttsBackend by viewModel.activeTtsBackend.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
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
            title = "মায়াবতী বাংলা ভয়েস কথোপকথন",
            subtitle = "শিল্পী সাবিনা ইয়াসমিনের সুরেলা ধাঁচে ১৫টি আবেগ ও চিরসবুজ নারী কণ্ঠ",
            badge = languageDisplayBadge(settings.languageCode)
        )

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
                text = if (isOnline) "অনলাইন কণ্ঠ" else "অফলাইন কণ্ঠ",
                color = if (isOnline) NeonGreen else CyberAmber
            )
            if (wakeWordListening) {
                StatusPill(text = "\"মায়াবতী / বেবি\" ওয়েক-ওয়ার্ড চালু", color = NeonGreen)
            }
            if (isOnline && (appCheck.health == AppCheckHealth.ERROR || appCheck.health == AppCheckHealth.INVALID_OR_UNREGISTERED)) {
                StatusPill(text = "অ্যাপ চেক সতর্কতা", color = CyberRed)
            }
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
                Text("তোমার কথা:", style = MaterialTheme.typography.labelSmall, color = NeonGreen)
                Text(transcript, style = MaterialTheme.typography.bodyMedium)
            }
        }

        // প্রধান ভয়েস বাটনসমূহ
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
                    contentDescription = "মাইক্রোফোন"
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    when {
                        isListening -> "মাইক থামান"
                        isSpeaking -> "থামিয়ে কথা বলুন"
                        else -> "কথা বলুন"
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
                Icon(Icons.Default.Stop, contentDescription = "মায়াবতীর কথা থামান")
                Spacer(Modifier.width(4.dp))
                Text("মায়াবতীকে থামান")
            }

            FilledTonalButton(
                onClick = { viewModel.setVoiceMuted(!settings.voiceMuted) },
                modifier = Modifier.height(48.dp)
            ) {
                Icon(
                    if (settings.voiceMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                    contentDescription = "স্পিকার"
                )
                Spacer(Modifier.width(4.dp))
                Text(if (settings.voiceMuted) "মিউট আছে" else "স্পিকার চালু")
            }

            FilledTonalButton(
                onClick = {
                    if (screenSharing) viewModel.stopScreenSharing()
                    else showScreenConsentDialog = true
                },
                modifier = Modifier.height(48.dp)
            ) {
                Icon(if (screenSharing) Icons.Default.StopScreenShare else Icons.Default.ScreenShare, contentDescription = "স্ক্রিন শেয়ার")
                Spacer(Modifier.width(4.dp))
                Text(if (screenSharing) "স্ক্রিন বন্ধ" else "স্ক্রিন শেয়ার")
            }
        }

        // সাম্প্রতিক বাংলা উত্তর
        val recentMsgs = (chatsState as? StreamUiState.Success)?.data.orEmpty().takeLast(3)
        if (recentMsgs.isNotEmpty() || streamState is ActionUiState.Streaming || streamState is ActionUiState.Loading) {
            CyberGlassCard(accentColor = NeonCyan) {
                SectionHeader("সাম্প্রতিক কথোপকথন", badge = emotion.labelBn)
                Spacer(Modifier.height(6.dp))
                recentMsgs.forEach { msg ->
                    val isUser = msg.role == "user"
                    Text(
                        text = if (isUser) "তুমি: ${msg.content}" else "মায়াবতী: ${msg.content}",
                        style = if (isUser) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium,
                        color = if (isUser) NeonGreen else Color.White,
                        modifier = Modifier.padding(vertical = 3.dp)
                    )
                }
                if (streamState is ActionUiState.Streaming) {
                    Text(
                        text = "মায়াবতী: ${(streamState as ActionUiState.Streaming).partial}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = CyberPurple
                    )
                } else if (streamState is ActionUiState.Loading) {
                    Text("মায়াবতী চিন্তা করছে...", style = MaterialTheme.typography.bodySmall, color = CyberPurple)
                }
            }
        }

        // স্থায়ী কণ্ঠস্বর ও ১৫টি আবেগ ইঞ্জিন
        CyberGlassCard(accentColor = NeonCyan) {
            Text("স্থায়ী নারী কণ্ঠস্বর ও ১৫টি আবেগ ইঞ্জিন", style = MaterialTheme.typography.titleMedium)
            Text("সক্রিয় ইঞ্জিন: $ttsBackend", style = MaterialTheme.typography.labelSmall, color = NeonGreen)
            Text("ভয়েস অবস্থা: $ttsLocale", style = MaterialTheme.typography.labelSmall, color = NeonCyan)
            Text("নির্ধারিত নারী কণ্ঠ: $activeVoiceLabel", style = MaterialTheme.typography.labelSmall, color = CyberPurple)
            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("দুই-তরফা সরাসরি কথোপকথন", style = MaterialTheme.typography.bodyMedium)
                    Text("উত্তর শেষে মায়াবতী স্বয়ংক্রিয়ভাবে আবার শুনবে", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                Column(modifier = Modifier.weight(1f)) {
                    Text("আবেগপূর্ণ ক্লাউড নারী কণ্ঠ (Gemini TTS)", style = MaterialTheme.typography.bodyMedium)
                    Text("অফলাইনে থাকলে স্বয়ংক্রিয়ভাবে ডিভাইস বাংলা কণ্ঠ চলবে", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = settings.useCloudEmotionalTts, onCheckedChange = { viewModel.setUseCloudEmotionalTts(it) })
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("অ্যাপ খুললেই মিষ্টি শুভেচ্ছা বলবে", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = settings.autoGreetOnLaunch, onCheckedChange = { viewModel.setAutoGreetOnLaunch(it) })
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("সব উত্তর বাংলা কণ্ঠে বলবে", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = settings.autoSpeakReplies, onCheckedChange = { viewModel.setAutoSpeak(it) })
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("অনলাইন গুগল সার্চ যুক্ত রাখুন", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = settings.onlineSearchEnabled, onCheckedChange = { viewModel.setOnlineSearchEnabled(it) })
            }

            Spacer(Modifier.height(8.dp))
            Text("স্থায়ী নারী কণ্ঠের পরিচয়:", style = MaterialTheme.typography.labelMedium, color = NeonCyan)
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
            Text("কথোপকথনের ভাষা (ডিফল্ট বাংলাদেশি বাংলা):", style = MaterialTheme.typography.labelSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("bn" to "বাংলা (BD)", "en" to "ইংরেজি", "hi" to "হিন্দি").forEach { (code, label) ->
                    FilledTonalButton(
                        onClick = { viewModel.setLanguage(code) },
                        colors = if (settings.languageCode == code)
                            ButtonDefaults.filledTonalButtonColors(containerColor = NeonCyan.copy(alpha = 0.28f))
                        else ButtonDefaults.filledTonalButtonColors()
                    ) { Text(label) }
                }
            }

            Spacer(Modifier.height(10.dp))
            Text("১৫টি আবেগ নির্বাচন (ট্যাপ করলে মায়াবতী ওই আবেগে কথা বলবে):", style = MaterialTheme.typography.labelMedium, color = CyberPurple)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(
                    selected = settings.emotionMode == "AUTO",
                    onClick = { viewModel.setEmotionMode("AUTO") },
                    label = { Text("স্বয়ংক্রিয় (প্রসঙ্গ বুঝে)", style = MaterialTheme.typography.labelSmall) }
                )
                VoiceEmotion.entries.forEach { emo ->
                    FilterChip(
                        selected = settings.emotionMode == emo.name,
                        onClick = {
                            viewModel.setEmotionMode(emo.name)
                            viewModel.testEmotionVoice(emo)
                        },
                        label = { Text(emo.labelBn, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            Text("আবেগের তীব্রতা: ${String.format(Locale.US, "%.2fx", intensity)}", style = MaterialTheme.typography.labelSmall)
            Slider(
                value = intensity,
                onValueChange = { intensity = it },
                onValueChangeFinished = { viewModel.setEmotionIntensity(intensity) },
                valueRange = 0.5f..1.5f
            )
            Text("কথা বলার গতি: ${String.format(Locale.US, "%.2fx", speed)}", style = MaterialTheme.typography.labelSmall)
            Slider(
                value = speed,
                onValueChange = { speed = it },
                onValueChangeFinished = { viewModel.setVoiceParams(speed, pitch) },
                valueRange = 0.65f..1.65f
            )
            Text("মিষ্টি নারী কণ্ঠের সুর (Pitch): ${String.format(Locale.US, "%.2f", pitch)}", style = MaterialTheme.typography.labelSmall)
            Slider(
                value = pitch,
                onValueChange = { pitch = it },
                onValueChangeFinished = { viewModel.setVoiceParams(speed, pitch) },
                valueRange = 0.80f..1.40f
            )
            Text("ভলিউম: ${(volume * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
            Slider(
                value = volume,
                onValueChange = { volume = it },
                onValueChangeFinished = { viewModel.setVoiceVolume(volume) },
                valueRange = 0.0f..1.0f
            )

            if (availableVoices.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Text("অফলাইন ব্যাকআপ নারী কণ্ঠ (Android TTS):", style = MaterialTheme.typography.labelMedium, color = NeonCyan)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = settings.selectedTtsVoiceName.isBlank(),
                        onClick = { viewModel.setSelectedTtsVoiceName("") },
                        label = { Text("সেরা স্বয়ংক্রিয় নারী কণ্ঠ", style = MaterialTheme.typography.labelSmall) }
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
                Column(modifier = Modifier.weight(1f)) {
                    Text("২৪ ঘণ্টা ব্যাকগ্রাউন্ড সঙ্গী সার্ভিস", style = MaterialTheme.typography.bodySmall)
                    Text("অন্য অ্যাপের মধ্যেও মায়াবতী সক্রিয় থাকবে", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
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

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("ওয়েক-ওয়ার্ড শোনা (\"মায়াবতী\" / \"বেবি\")", style = MaterialTheme.typography.bodySmall)
                    Text("অফলাইন ও অনলাইনে সম্মতি সাপেক্ষে কাজ করে", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(
                    checked = settings.wakeWordEnabled,
                    onCheckedChange = { viewModel.setWakeWordEnabled(it) }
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
                    Text("নির্বাচিত আবেগ শুনুন")
                }
                OutlinedButton(
                    onClick = {
                        try {
                            context.startActivity(Intent("com.android.settings.TTS_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        } catch (_: Exception) {
                            try {
                                context.startActivity(Intent(android.provider.Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            } catch (_: Exception) {
                            }
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("TTS সেটিংস")
                }
            }
        }

        // কাস্টম ভয়েস কমান্ড
        CyberGlassCard(accentColor = CyberPurple) {
            SectionHeader("কাস্টম ভয়েস কমান্ড", "মায়াবতীকে নির্দিষ্ট কথার শর্টকাট শেখাও")
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = phraseInput,
                onValueChange = { phraseInput = it },
                label = { Text("ভয়েস বাক্য (যেমন: সকালের রুটিন)") },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = payloadInput,
                onValueChange = { payloadInput = it },
                label = { Text("মায়াবতী কী করবে বা বলবে") },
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
            ) { Text("কমান্ড সেভ করুন") }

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
                        Text("মুছুন")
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
            title = "স্ক্রিন বোঝা ও সহায়তা",
            subtitle = "অফিসিয়াল Android স্ক্রিন-ক্যাপচার অনুমতির মাধ্যমে ধাপে ধাপে বাংলা নির্দেশনা",
            badge = if (screenSharing) "শেয়ারিং চালু" else "বন্ধ আছে",
            badgeColor = if (screenSharing) NeonGreen else CyberAmber
        )

        CyberGlassCard(accentColor = if (screenSharing) NeonGreen else NeonCyan) {
            Text(
                text = "নিরাপত্তা নীতি: মায়াবতী কখনো গোপনে তোমার স্ক্রিন রেকর্ড করে না। তুমি অনুমতি দিলে এবং সম্মতি দিলেই কেবল বর্তমান স্ক্রিন বিশ্লেষণ করা হয়।",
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
                    Icon(Icons.Default.ScreenShare, contentDescription = "স্ক্রিন শেয়ার শুরু")
                    Spacer(Modifier.width(6.dp))
                    Text("স্ক্রিন শেয়ার করুন")
                }

                Button(
                    onClick = { viewModel.stopScreenSharing() },
                    enabled = screenSharing,
                    colors = ButtonDefaults.buttonColors(containerColor = CyberRed, contentColor = Color.White),
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Icon(Icons.Default.StopScreenShare, contentDescription = "স্ক্রিন শেয়ার বন্ধ")
                    Spacer(Modifier.width(6.dp))
                    Text("বন্ধ করুন")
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
                        "আমার প্রশ্নের উত্তর দিতে এই স্ক্রিনের ছবি মায়াবতীকে বিশ্লেষণের জন্য পাঠাতে সম্মতি দিচ্ছি",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedButton(
                    onClick = { viewModel.refreshScreenPreviewSnapshot() },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("বর্তমান স্ক্রিনের প্রিভিউ দেখুন") }
            }
        }

        previewBitmap?.let { bmp ->
            CyberGlassCard(accentColor = CyberPurple) {
                SectionHeader("ক্যাপচার করা স্ক্রিন")
                Spacer(Modifier.height(6.dp))
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "শেয়ার করা স্ক্রিন প্রিভিউ",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp)
                        .clip(RoundedCornerShape(10.dp))
                )
            }
        }

        CyberGlassCard(accentColor = NeonCyan) {
            SectionHeader("স্ক্রিন সম্পর্কে মায়াবতীকে জিজ্ঞাসা করুন")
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
                label = { Text("স্ক্রিন সম্পর্কে প্রশ্ন লিখো...") },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { viewModel.analyzeSharedScreen(question) },
                    enabled = screenSharing && screenConsent && analysisState !is ActionUiState.Loading,
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Text("বাংলায় বিশ্লেষণ করুন")
                }
                if (isSpeaking) {
                    OutlinedButton(
                        onClick = { viewModel.stopAiSpeakingImmediately() },
                        modifier = Modifier.height(48.dp)
                    ) { Text("কণ্ঠ থামান") }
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
                "তুমি Android-এর অফিসিয়াল স্ক্রিন-ক্যাপচার সিস্টেমের মাধ্যমে স্ক্রিন শেয়ার করতে যাচ্ছ।\n\n" +
                    "• গোপনে কোনো স্ক্রিন ক্যাপচার বা আপলোড করা হবে না।\n" +
                    "• যেকোনো মুহূর্তে বন্ধ করুন চাপলেই স্ক্রিন শেয়ারিং বন্ধ হয়ে যাবে।"
            )
        },
        confirmButton = {
            Button(onClick = onProceed) { Text("অনুমতির স্ক্রিনে যান") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("বাতিল") }
        }
    )
}
