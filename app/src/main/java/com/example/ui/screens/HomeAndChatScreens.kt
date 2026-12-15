package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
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
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import com.example.services.VoiceCompanionService
import com.example.studio.ImageBitmapProcessor
import com.example.ui.components.CyberGlassCard
import com.example.ui.components.EmptyCyberState
import com.example.ui.components.JeetAnimeAvatarOrb
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.CyberObsidian
import com.example.ui.theme.CyberPurple
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonGreen
import com.example.viewmodel.ActionUiState
import com.example.viewmodel.JeetMainViewModel
import com.example.viewmodel.StreamUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeDashboardScreen(
    viewModel: JeetMainViewModel,
    userDisplayName: String,
    onNavigate: (String) -> Unit
) {
    val orbState by viewModel.orbState.collectAsStateWithLifecycle()
    val rms by viewModel.voiceEngine.rmsLevel.collectAsStateWithLifecycle()
    val tasksState by viewModel.tasksState.collectAsStateWithLifecycle()
    val logsState by viewModel.activityLogsState.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val hardware by viewModel.hardwareSnapshot.collectAsStateWithLifecycle()

    val dateStr = remember {
        SimpleDateFormat("EEE, dd MMM yyyy • hh:mm a", Locale.getDefault()).format(Date())
    }

    val context = LocalContext.current
    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.startVoiceTurn { onNavigate("ai_chat") }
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
                modifier = Modifier
                    .matchParentSize()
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
                    StatusPill(text = hardware.networkType.uppercase(), color = NeonGreen)
                }

                Spacer(modifier = Modifier.height(12.dp))
                JeetAnimeAvatarOrb(orbState = orbState, rmsLevel = rms, size = 112.dp)
                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = "নমস্কার $userDisplayName! আমি জিত — আজ আপনাকে কীভাবে সাহায্য করতে পারি?",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White
                )
                Spacer(modifier = Modifier.height(12.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            val granted = ContextCompat.checkSelfPermission(
                                context, Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                            if (granted) {
                                viewModel.startVoiceTurn { onNavigate("ai_chat") }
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
                }
            }
        }

        // Quick Actions & Content Creation Shortcuts
        SectionHeader("Command Shortcuts", "One-tap launch for core neural modules")
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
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
                            "Ask Jeet in Bengali or tap Planner to schedule your day."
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
                badgeColor = if (settings.youtubeAccessTokenPresent) NeonGreen else Color(0xFFFFB020)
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

    var inputText by remember { mutableStateOf("") }
    var attachedBitmap by remember { mutableStateOf<Bitmap?>(null) }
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
            SectionHeader("JEET AI Chat", "Bengali • English • Hindi • Multimodal", badge = orbState.name)
            IconButton(onClick = { viewModel.clearChatHistory() }) {
                Icon(Icons.Default.DeleteSweep, contentDescription = "Clear chat history")
            }
        }

        // Quick Bengali/English prompts
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(vertical = 4.dp)
        ) {
            listOf(
                "আজকের দিনের পরিকল্পনা সাজিয়ে দাও",
                "একটি ইউটিউব ভিডিও আইডিয়া দাও",
                "বাংলায় আমাকে মোটিভেট করো"
            ).forEach { chip ->
                AssistChip(
                    onClick = { viewModel.sendChatMessage(chip) },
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
                        title = "নমস্কার! আমি জিত (JEET)",
                        description = "Ask me anything in Bengali, English, or Hindi, attach an image for analysis, or tap the mic to speak."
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
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = if (isUser) "YOU" else "JEET AI • ${msg.agentTag.uppercase()}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isUser) NeonGreen else NeonCyan
                            )
                            if (!isUser) {
                                IconButton(
                                    onClick = { viewModel.voiceEngine.speak(msg.content) },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        Icons.Default.VolumeUp,
                                        contentDescription = "Speak reply",
                                        modifier = Modifier.size(16.dp)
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
                        Text("JEET AI (Streaming...)", style = MaterialTheme.typography.labelSmall, color = CyberPurple)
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
                    Text(
                        text = (streamState as ActionUiState.Error).message,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(8.dp)
                    )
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
                Text("Image attached for multimodal AI", style = MaterialTheme.typography.labelSmall)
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
                placeholder = { Text("বাংলা বা ইংরেজিতে লিখুন...") },
                modifier = Modifier
                    .weight(1f)
                    .testTag("chat_input_field"),
                maxLines = 3
            )
            IconButton(
                onClick = {
                    val granted = ContextCompat.checkSelfPermission(
                        context, Manifest.permission.RECORD_AUDIO
                    ) == PackageManager.PERMISSION_GRANTED
                    if (granted) viewModel.startVoiceTurn()
                    else micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(Icons.Default.Mic, contentDescription = "Voice Input", tint = NeonGreen)
            }
            IconButton(
                onClick = {
                    val img = attachedBitmap
                    viewModel.sendChatMessage(inputText, attachedImage = img)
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

@Composable
fun VoiceAssistantScreen(viewModel: JeetMainViewModel) {
    val context = LocalContext.current
    val orbState by viewModel.orbState.collectAsStateWithLifecycle()
    val rms by viewModel.voiceEngine.rmsLevel.collectAsStateWithLifecycle()
    val isListening by viewModel.voiceEngine.isListening.collectAsStateWithLifecycle()
    val isSpeaking by viewModel.voiceEngine.isSpeaking.collectAsStateWithLifecycle()
    val transcript by viewModel.voiceEngine.partialTranscript.collectAsStateWithLifecycle()
    val ttsLocale by viewModel.voiceEngine.ttsAvailableLanguage.collectAsStateWithLifecycle()
    val voiceServiceActive by viewModel.voiceServiceRunning.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val macros by viewModel.customVoiceCommands.collectAsStateWithLifecycle()

    var speed by remember(settings.voiceSpeed) { mutableFloatStateOf(settings.voiceSpeed) }
    var pitch by remember(settings.voicePitch) { mutableFloatStateOf(settings.voicePitch) }
    var phraseInput by remember { mutableStateOf("") }
    var payloadInput by remember { mutableStateOf("") }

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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        SectionHeader("Bengali Voice Companion", "Audio-reactive neural orb & female TTS")
        JeetAnimeAvatarOrb(orbState = orbState, rmsLevel = rms, size = 136.dp)

        if (transcript.isNotBlank()) {
            CyberGlassCard(accentColor = NeonGreen) {
                Text("Transcript:", style = MaterialTheme.typography.labelSmall, color = NeonGreen)
                Text(transcript, style = MaterialTheme.typography.bodyMedium)
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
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
                    containerColor = if (isListening) Color(0xFFFF4D6D) else NeonCyan,
                    contentColor = CyberObsidian
                ),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("voice_listen_toggle")
            ) {
                Icon(if (isListening) Icons.Default.Stop else Icons.Default.Mic, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text(if (isListening) "Stop Listening" else "Speak Now")
            }

            if (isSpeaking) {
                OutlinedButton(
                    onClick = { viewModel.voiceEngine.stopSpeaking() },
                    modifier = Modifier.height(48.dp)
                ) {
                    Icon(Icons.Default.Stop, contentDescription = "Interrupt Voice")
                    Spacer(Modifier.width(4.dp))
                    Text("Interrupt")
                }
            }
        }

        CyberGlassCard(accentColor = NeonCyan) {
            Text("Voice Language & Tuning", style = MaterialTheme.typography.titleMedium)
            Text("Active TTS Engine: $ttsLocale", style = MaterialTheme.typography.labelSmall, color = NeonGreen)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("bn" to "বাংলা (BN)", "en" to "English", "hi" to "हिन्दी").forEach { (code, label) ->
                    FilledTonalButton(
                        onClick = { viewModel.setLanguage(code) },
                        colors = if (settings.languageCode == code)
                            ButtonDefaults.filledTonalButtonColors(containerColor = NeonCyan.copy(alpha = 0.25f))
                        else ButtonDefaults.filledTonalButtonColors()
                    ) { Text(label) }
                }
            }
            Spacer(Modifier.height(8.dp))
            Text("Voice Speed: ${String.format(Locale.US, "%.2fx", speed)}", style = MaterialTheme.typography.labelSmall)
            Slider(
                value = speed,
                onValueChange = { speed = it },
                onValueChangeFinished = { viewModel.setVoiceParams(speed, pitch) },
                valueRange = 0.6f..1.8f
            )
            Text("Voice Pitch (Female Tone): ${String.format(Locale.US, "%.2f", pitch)}", style = MaterialTheme.typography.labelSmall)
            Slider(
                value = pitch,
                onValueChange = { pitch = it },
                onValueChangeFinished = { viewModel.setVoiceParams(speed, pitch) },
                valueRange = 0.7f..1.5f
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Auto-Speak AI Replies", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = settings.autoSpeakReplies, onCheckedChange = { viewModel.setAutoSpeak(it) })
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Foreground Voice Service (Android Compliant)", style = MaterialTheme.typography.bodySmall)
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
            Spacer(Modifier.height(6.dp))
            OutlinedButton(
                onClick = {
                    viewModel.voiceEngine.speak("নমস্কার! আমি জিত এআই আল্ট্রা। আপনার দিনটি সুন্দর হোক।")
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Test Bengali Female Voice")
            }
        }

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
