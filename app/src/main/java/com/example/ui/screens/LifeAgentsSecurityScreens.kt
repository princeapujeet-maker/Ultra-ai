package com.example.ui.screens

import android.content.Intent
import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AlarmAdd
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.StopScreenShare
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.auth.signOut
import com.example.automation.PhoneAutomationEngine
import com.example.core.AppCheckHealth
import com.example.studio.ImageBitmapProcessor
import com.example.ui.components.CyberGlassCard
import com.example.ui.components.EmptyCyberState
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.CyberAmber
import com.example.ui.theme.CyberObsidian
import com.example.ui.theme.CyberPurple
import com.example.ui.theme.CyberRed
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonGreen
import com.example.viewmodel.ActionUiState
import com.example.viewmodel.JeetMainViewModel
import com.example.viewmodel.StreamUiState
import com.example.voice.BengaliVoiceEngine
import com.example.voice.VoiceEmotion
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DailyPlannerScreen(viewModel: JeetMainViewModel) {
    val context = LocalContext.current
    val tasksState by viewModel.tasksState.collectAsStateWithLifecycle()

    var title by remember { mutableStateOf("") }
    var dueTime by remember { mutableStateOf("আজ সকাল ৯:০০টা") }
    var category by remember { mutableStateOf("task") }
    var priority by remember { mutableStateOf("medium") }
    var alarmHour by remember { mutableIntStateOf(7) }
    var alarmMinute by remember { mutableIntStateOf(30) }
    var filterCat by remember { mutableStateOf("all") }
    var taskToDelete by remember { mutableStateOf<Pair<String, String>?>(null) }

    taskToDelete?.let { (id, taskTitle) ->
        AlertDialog(
            onDismissRequest = { taskToDelete = null },
            title = { Text("কাজটি মুছে ফেলবেন?") },
            text = { Text("বেবি, \"$taskTitle\" তালিকা থেকে ডিলিট করতে চাও?") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteTask(id)
                        taskToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CyberRed, contentColor = Color.White)
                ) { Text("হ্যাঁ, মুছুন") }
            },
            dismissButton = {
                TextButton(onClick = { taskToDelete = null }) { Text("বাতিল") }
            }
        )
    }

    val categoryLabels = mapOf(
        "all" to "সব",
        "task" to "কাজ",
        "reminder" to "রিমাইন্ডার",
        "goal" to "লক্ষ্য",
        "habit" to "অভ্যাস"
    )
    val priorityLabels = mapOf(
        "low" to "কম গুরুত্ব",
        "medium" to "মাঝারি",
        "high" to "জরুরি"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SectionHeader("দৈনিক প্ল্যানার, লক্ষ্য ও অ্যালার্ম", "কাজ, রিমাইন্ডার, অভ্যাস এবং দৈনিক রিপোর্ট")

        CyberGlassCard(accentColor = NeonCyan) {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("কাজ / রিমাইন্ডার / লক্ষ্য / অভ্যাস লিখুন") },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = dueTime,
                onValueChange = { dueTime = it },
                label = { Text("সময় ও তারিখ") },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("task", "reminder", "goal", "habit").forEach { c ->
                    FilterChip(selected = category == c, onClick = { category = c }, label = { Text(categoryLabels[c] ?: c) })
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("low", "medium", "high").forEach { p ->
                    FilterChip(selected = priority == p, onClick = { priority = p }, label = { Text(priorityLabels[p] ?: p) })
                }
            }
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = {
                    viewModel.addPlannerTask(title, "", dueTime, priority, category, category == "reminder")
                    title = ""
                },
                enabled = title.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            ) { Text("প্ল্যানারে সেভ করুন") }
        }

        // অ্যালার্ম ম্যানেজার
        CyberGlassCard(accentColor = CyberPurple) {
            SectionHeader("অ্যালার্ম সেট করুন", "অফিসিয়াল Android ঘড়ি অ্যাপে অ্যালার্ম যোগ করবে")
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "অ্যালার্ম সময়: ${String.format(Locale.US, "%02d:%02d", alarmHour, alarmMinute)}",
                    style = MaterialTheme.typography.titleMedium,
                    color = NeonCyan
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = { alarmHour = (alarmHour + 1) % 24 }) { Text("+১ ঘণ্টা") }
                    OutlinedButton(onClick = { alarmMinute = (alarmMinute + 15) % 60 }) { Text("+১৫ মি.") }
                }
            }
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = { PhoneAutomationEngine.createAlarm(context, alarmHour, alarmMinute, "মায়াবতী এআই অ্যালার্ম") },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.AlarmAdd, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("ফোনে অ্যালার্ম সেট করুন")
            }
        }

        when (val state = tasksState) {
            is StreamUiState.Loading -> CircularProgressIndicator()
            is StreamUiState.Error -> Text(state.message, color = MaterialTheme.colorScheme.error)
            is StreamUiState.Success -> {
                val all = state.data
                val doneCount = all.count { it.completed }
                val totalCount = all.size.coerceAtLeast(1)
                CyberGlassCard(accentColor = NeonGreen) {
                    SectionHeader("দৈনিক অগ্রগতি রিপোর্ট", "${doneCount}টি সম্পন্ন • ${all.size - doneCount}টি বাকি")
                    Spacer(Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { doneCount.toFloat() / totalCount.toFloat() },
                        modifier = Modifier.fillMaxWidth().height(8.dp),
                        color = NeonGreen
                    )
                }

                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("all", "task", "reminder", "goal", "habit").forEach { f ->
                        FilterChip(selected = filterCat == f, onClick = { filterCat = f }, label = { Text(categoryLabels[f] ?: f) })
                    }
                }

                val list = if (filterCat == "all") all else all.filter { it.category == filterCat }
                if (list.isEmpty()) {
                    EmptyCyberState("কোনো আইটেম নেই", "উপরে নতুন কাজ, রিমাইন্ডার বা অভ্যাস যোগ করো বেবি।")
                } else {
                    list.forEach { item ->
                        CyberGlassCard(accentColor = if (item.completed) NeonGreen else NeonCyan) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(
                                    checked = item.completed,
                                    onCheckedChange = { viewModel.toggleTaskCompleted(item.id, it) }
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.title, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "${categoryLabels[item.category] ?: item.category} • ${item.dueTimeLabel} • ${priorityLabels[item.priority] ?: item.priority}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = { taskToDelete = item.id to item.title }) {
                                    Icon(Icons.Default.Delete, contentDescription = "কাজ মুছুন")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AutonomousAgentsScreen(viewModel: JeetMainViewModel) {
    val planState by viewModel.agentPlanState.collectAsStateWithLifecycle()
    var instruction by remember { mutableStateOf("") }

    val agentsRoster = listOf(
        "ব্যক্তিগত সঙ্গী", "গবেষণা এজেন্ট", "ফোন অটোমেশন", "যোগাযোগ এজেন্ট",
        "ক্যালেন্ডার", "ছবি তৈরি", "ভিডিও তৈরি", "ইউটিউব ম্যানেজার",
        "ফাইল ব্যবস্থাপনা", "সাইবার নিরাপত্তা", "প্রোডাক্টিভিটি", "যাচাইকরণ"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SectionHeader("স্বয়ংক্রিয় মাল্টি-এজেন্ট সিস্টেম", "তোমার অনুমোদনে ১২টি বিশেষায়িত এআই এজেন্ট কাজ করবে")

        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            agentsRoster.forEach { agent ->
                StatusPill(text = agent, color = NeonCyan)
            }
        }

        CyberGlassCard(accentColor = CyberPurple) {
            OutlinedTextField(
                value = instruction,
                onValueChange = { instruction = it },
                label = { Text("যেমন: আগামীকাল আমার পুরো দিনের রুটিন ও ইউটিউব আপলোড সাজিয়ে দাও") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = { viewModel.runAutonomousAgentPlan(instruction) },
                enabled = planState !is ActionUiState.Loading && instruction.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = CyberObsidian),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Icon(Icons.Default.SmartToy, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("মাল্টি-এজেন্ট পরিকল্পনা তৈরি করুন")
            }
        }

        when (val state = planState) {
            is ActionUiState.Loading -> CircularProgressIndicator()
            is ActionUiState.Error -> Text(state.message, color = MaterialTheme.colorScheme.error)
            is ActionUiState.Success -> {
                val plan = state.data
                CyberGlassCard(accentColor = NeonGreen) {
                    SectionHeader("প্রস্তাবিত কাজের পরিকল্পনা", badge = if (plan.requiresApproval) "অনুমোদন প্রয়োজন" else "প্রস্তুত")
                    Spacer(Modifier.height(6.dp))
                    Text(plan.bengaliSummary, style = MaterialTheme.typography.bodyMedium, color = NeonCyan)
                    Spacer(Modifier.height(8.dp))
                    Text("দায়িত্বপ্রাপ্ত এজেন্ট: ${plan.assignedAgents.joinToString(", ")}", style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.height(6.dp))
                    plan.steps.forEachIndexed { i, step ->
                        Text("${i + 1}. $step", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 2.dp))
                    }
                    if (plan.requiredPermissions.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        Text("প্রয়োজনীয় অনুমতি: ${plan.requiredPermissions.joinToString(", ")}", style = MaterialTheme.typography.labelSmall, color = CyberAmber)
                    }
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = { viewModel.approveAgentPlanToTasks(plan) },
                        colors = ButtonDefaults.buttonColors(containerColor = NeonGreen, contentColor = CyberObsidian),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("অনুমোদন দিন এবং প্ল্যানারে যোগ করুন") }
                }
            }
            else -> {}
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MemoryAndFilesScreen(viewModel: JeetMainViewModel) {
    val context = LocalContext.current
    val memoriesState by viewModel.memoriesState.collectAsStateWithLifecycle()
    val visionState by viewModel.visionState.collectAsStateWithLifecycle()
    val clipboardItems by viewModel.clipboardItems.collectAsStateWithLifecycle()

    var title by remember { mutableStateOf("") }
    var content by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("note") }
    var search by remember { mutableStateOf("") }

    var scanBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var visionQuestion by remember { mutableStateOf("") }
    var clipInput by remember { mutableStateOf("") }
    var memoryToDelete by remember { mutableStateOf<Pair<String, String>?>(null) }
    var clipToDelete by remember { mutableStateOf<Long?>(null) }

    memoryToDelete?.let { (id, memTitle) ->
        AlertDialog(
            onDismissRequest = { memoryToDelete = null },
            title = { Text("মেমোরি মুছে ফেলবেন?") },
            text = { Text("বেবি, \"$memTitle\" মেমোরি থেকে স্থায়ীভাবে মুছে ফেলতে চাও?") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteMemory(id)
                        memoryToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CyberRed, contentColor = Color.White)
                ) { Text("হ্যাঁ, মুছুন") }
            },
            dismissButton = {
                TextButton(onClick = { memoryToDelete = null }) { Text("বাতিল") }
            }
        )
    }

    clipToDelete?.let { clipId ->
        AlertDialog(
            onDismissRequest = { clipToDelete = null },
            title = { Text("ক্লিপবোর্ড নোট মুছবেন?") },
            text = { Text("সেভ করা এই টেক্সটটি ডিলিট করতে চাও?") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteClipboardSnippet(clipId)
                        clipToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CyberRed, contentColor = Color.White)
                ) { Text("মুছুন") }
            },
            dismissButton = {
                TextButton(onClick = { clipToDelete = null }) { Text("বাতিল") }
            }
        )
    }

    val imagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri?.let { scanBitmap = ImageBitmapProcessor.decodeUriSafely(context, it, 1280) }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicturePreview()
    ) { bmp ->
        bmp?.let { scanBitmap = it }
    }

    val memCatLabels = mapOf(
        "preference" to "পছন্দ",
        "note" to "নোট",
        "knowledge" to "তথ্য",
        "routine" to "রুটিন"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SectionHeader("মেমোরি, ফাইল ও ভিশন কেন্দ্র", "মায়াবতীর দীর্ঘমেয়াদী স্মৃতি, লেখা পড়া (OCR) এবং স্মার্ট ক্লিপবোর্ড")

        CyberGlassCard(accentColor = NeonCyan) {
            SectionHeader("ক্যামেরা ও ডকুমেন্ট ভিশন (OCR)")
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    modifier = Modifier.weight(1f)
                ) { Text("ছবি/স্ক্রিনশট বাছুন") }
                OutlinedButton(
                    onClick = { cameraLauncher.launch(null) },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.CameraAlt, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("ক্যামেরা স্ক্যান")
                }
            }
            scanBitmap?.let { bmp ->
                Spacer(Modifier.height(8.dp))
                Image(bitmap = bmp.asImageBitmap(), contentDescription = "স্ক্যান প্রিভিউ", modifier = Modifier.fillMaxWidth().height(160.dp))
                OutlinedTextField(
                    value = visionQuestion,
                    onValueChange = { visionQuestion = it },
                    label = { Text("ছবি নিয়ে প্রশ্ন লিখুন বা খালি রাখুন (সব লেখা পড়বে)...") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(6.dp))
                Button(
                    onClick = { viewModel.analyzeBitmapVision(bmp, visionQuestion) },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("মায়াবতী ভিশন দিয়ে বিশ্লেষণ করুন") }
            }
            when (val v = visionState) {
                is ActionUiState.Loading -> CircularProgressIndicator(modifier = Modifier.padding(8.dp))
                is ActionUiState.Error -> Text(v.message, color = MaterialTheme.colorScheme.error)
                is ActionUiState.Success -> Text(v.data, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
                else -> {}
            }
        }

        // দীর্ঘমেয়াদী স্মৃতি
        CyberGlassCard(accentColor = CyberPurple) {
            SectionHeader("ব্যক্তিগত স্মৃতি ও নোট (অফলাইনেও মনে থাকে)")
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("স্মৃতির শিরোনাম") }, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(value = content, onValueChange = { content = it }, label = { Text("বিস্তারিত / পছন্দ / নোট") }, minLines = 2, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("preference", "note", "knowledge", "routine").forEach { c ->
                    FilterChip(selected = category == c, onClick = { category = c }, label = { Text(memCatLabels[c] ?: c) })
                }
            }
            Button(
                onClick = {
                    viewModel.addMemory(title, content, category, pinned = true)
                    title = ""
                    content = ""
                },
                enabled = title.isNotBlank() && content.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            ) { Text("স্মৃতিতে সেভ করুন") }
        }

        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            label = { Text("সেভ করা স্মৃতি খুঁজুন...") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            modifier = Modifier.fillMaxWidth()
        )

        when (val state = memoriesState) {
            is StreamUiState.Success -> {
                val filtered = state.data.filter {
                    it.title.contains(search, ignoreCase = true) || it.content.contains(search, ignoreCase = true)
                }
                if (filtered.isEmpty()) {
                    EmptyCyberState("এখনো কোনো স্মৃতি সেভ নেই", "পিন করা স্মৃতি মায়াবতী সবসময় মনে রাখবে — অফলাইনেও দেখতে পারবে।")
                } else {
                    filtered.forEach { m ->
                        CyberGlassCard(accentColor = if (m.pinned) NeonGreen else NeonCyan) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(m.title, style = MaterialTheme.typography.titleMedium)
                                    Text(m.content, style = MaterialTheme.typography.bodySmall)
                                    Text(memCatLabels[m.category] ?: m.category, style = MaterialTheme.typography.labelSmall, color = NeonCyan)
                                }
                                IconButton(onClick = { viewModel.toggleMemoryPin(m.id, !m.pinned) }) {
                                    Icon(Icons.Default.PushPin, contentDescription = "পিন করুন", tint = if (m.pinned) NeonGreen else Color.Gray)
                                }
                                IconButton(onClick = { memoryToDelete = m.id to m.title }) {
                                    Icon(Icons.Default.Delete, contentDescription = "মুছুন")
                                }
                            }
                        }
                    }
                }
            }
            is StreamUiState.Error -> Text(state.message, color = MaterialTheme.colorScheme.error)
            is StreamUiState.Loading -> CircularProgressIndicator()
        }

        CyberGlassCard(accentColor = NeonGreen) {
            SectionHeader("স্মার্ট ক্লিপবোর্ড ভল্ট")
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = clipInput,
                    onValueChange = { clipInput = it },
                    label = { Text("দরকারি লেখা সেভ করুন...") },
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Button(onClick = {
                    viewModel.saveClipboardSnippet(clipInput, "ক্লিপ")
                    clipInput = ""
                }) { Text("সেভ") }
            }
            clipboardItems.take(6).forEach { clip ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(clip.text, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    IconButton(onClick = { clipToDelete = clip.id }) {
                        Icon(Icons.Default.Delete, contentDescription = "ক্লিপ মুছুন")
                    }
                }
            }
        }
    }
}

@Composable
fun CybersecurityScreen(viewModel: JeetMainViewModel) {
    val posture by viewModel.securityPosture.collectAsStateWithLifecycle()
    val scanReport by viewModel.scanReport.collectAsStateWithLifecycle()

    var urlInput by remember { mutableStateOf("") }
    var messageInput by remember { mutableStateOf("") }

    LaunchedEffect(Unit) { viewModel.refreshDeviceState() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SectionHeader("সাইবার নিরাপত্তা কেন্দ্র", "সন্দেহজনক লিঙ্ক, প্রতারণা বার্তা ও ফোনের নিরাপত্তা পরীক্ষা")

        posture?.let { p ->
            CyberGlassCard(accentColor = if (p.deviceLockEnabled) NeonGreen else CyberRed) {
                SectionHeader("ফোনের নিরাপত্তা অবস্থা", badge = if (p.deviceLockEnabled) "সুরক্ষিত" else "ঝুঁকিপূর্ণ")
                Spacer(Modifier.height(6.dp))
                Text("স্ক্রিন লক / বায়োমেট্রিক গার্ড: ${if (p.deviceLockEnabled) "সক্রিয়" else "সেট করা নেই"}", style = MaterialTheme.typography.bodyMedium)
                Text("বিল্ড মোড: ${p.buildModeLabel}", style = MaterialTheme.typography.bodySmall)
                Text("অতিরিক্ত সংবেদনশীল অনুমতিসহ অ্যাপ: ${p.dangerousAppAuditCount}টি", style = MaterialTheme.typography.bodySmall)
                p.topFlaggedApps.forEach { app ->
                    Text("• $app", style = MaterialTheme.typography.labelSmall, color = CyberAmber)
                }
            }
        }

        CyberGlassCard(accentColor = NeonCyan) {
            SectionHeader("ফিশিং ও সন্দেহজনক লিঙ্ক যাচাই")
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = urlInput,
                onValueChange = { urlInput = it },
                label = { Text("লিঙ্ক পেস্ট করুন (যেমন: https://...)") },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Button(onClick = { viewModel.scanUrlSecurity(urlInput) }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Shield, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("লিঙ্ক স্ক্যান করুন")
            }
        }

        CyberGlassCard(accentColor = CyberPurple) {
            SectionHeader("প্রতারণা ও স্ক্যাম এসএমএস পরীক্ষক")
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = messageInput,
                onValueChange = { messageInput = it },
                label = { Text("সন্দেহজনক মেসেজ বা লিঙ্ক এখানে দিন...") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Button(onClick = { viewModel.scanMessageSecurity(messageInput) }, modifier = Modifier.fillMaxWidth()) {
                Text("ঝুঁকি বিশ্লেষণ করুন")
            }
        }

        scanReport?.let { rep ->
            val col = when (rep.riskLevel) {
                "SAFE" -> NeonGreen
                "CAUTION" -> CyberAmber
                else -> CyberRed
            }
            val riskLabel = when (rep.riskLevel) {
                "SAFE" -> "নিরাপদ"
                "CAUTION" -> "সতর্কতা"
                else -> "বিপজ্জনক"
            }
            CyberGlassCard(accentColor = col) {
                SectionHeader("নিরাপত্তা রিপোর্ট", badge = "$riskLabel (${rep.score}/100)", badgeColor = col)
                Spacer(Modifier.height(6.dp))
                rep.findings.forEach { f ->
                    Text("• $f", style = MaterialTheme.typography.bodySmall)
                }
                Spacer(Modifier.height(6.dp))
                Text("পরামর্শ: ${rep.recommendation}", style = MaterialTheme.typography.labelMedium, color = col)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FinanceScreen(viewModel: JeetMainViewModel) {
    val txState by viewModel.transactionsState.collectAsStateWithLifecycle()

    var title by remember { mutableStateOf("") }
    var amountStr by remember { mutableStateOf("") }
    var txType by remember { mutableStateOf("expense") }
    var category by remember { mutableStateOf("খাবার") }
    var txToDelete by remember { mutableStateOf<Pair<String, String>?>(null) }

    val txLabels = mapOf(
        "income" to "আয়",
        "expense" to "ব্যয়",
        "subscription" to "সাবস্ক্রিপশন",
        "savings" to "সঞ্চয়"
    )

    txToDelete?.let { (id, txTitle) ->
        AlertDialog(
            onDismissRequest = { txToDelete = null },
            title = { Text("লেনদেন মুছে ফেলবেন?") },
            text = { Text("বেবি, \"$txTitle\" হিসাব থেকে মুছে ফেলতে চাও?") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteTransaction(id)
                        txToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CyberRed, contentColor = Color.White)
                ) { Text("হ্যাঁ, মুছুন") }
            },
            dismissButton = {
                TextButton(onClick = { txToDelete = null }) { Text("বাতিল") }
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
        SectionHeader("ব্যক্তিগত হিসাব ও বাজেট", "আয়, খরচ, সাবস্ক্রিপশন এবং সঞ্চয়ের হিসাব")

        CyberGlassCard(accentColor = NeonCyan) {
            OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("বিবরণ") }, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(value = amountStr, onValueChange = { amountStr = it }, label = { Text("টাকার পরিমাণ (৳)") }, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("income", "expense", "subscription", "savings").forEach { t ->
                    FilterChip(selected = txType == t, onClick = { txType = t }, label = { Text(txLabels[t] ?: t) })
                }
            }
            OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("ক্যাটাগরি") }, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = {
                    val amt = amountStr.toDoubleOrNull() ?: 0.0
                    if (title.isNotBlank() && amt > 0.0) {
                        viewModel.addTransaction(title, amt, txType, category, "")
                        title = ""
                        amountStr = ""
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("হিসাবে যোগ করুন") }
        }

        when (val state = txState) {
            is StreamUiState.Loading -> CircularProgressIndicator()
            is StreamUiState.Error -> Text(state.message, color = MaterialTheme.colorScheme.error)
            is StreamUiState.Success -> {
                val list = state.data
                val income = list.filter { it.txType == "income" }.sumOf { it.amount }
                val expense = list.filter { it.txType == "expense" || it.txType == "subscription" }.sumOf { it.amount }
                val savings = list.filter { it.txType == "savings" }.sumOf { it.amount }
                val maxVal = maxOf(income, expense, savings, 1.0).toFloat()

                CyberGlassCard(accentColor = NeonGreen) {
                    SectionHeader("মাসিক আর্থিক সারাংশ")
                    Text("আয়: ৳${String.format(Locale.US, "%.2f", income)} • ব্যয়: ৳${String.format(Locale.US, "%.2f", expense)} • সঞ্চয়: ৳${String.format(Locale.US, "%.2f", savings)}", style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(10.dp))
                    Canvas(modifier = Modifier.fillMaxWidth().height(90.dp)) {
                        val barW = size.width / 5f
                        val bars = listOf(
                            Triple("আয়", (income.toFloat() / maxVal), NeonGreen),
                            Triple("ব্যয়", (expense.toFloat() / maxVal), CyberRed),
                            Triple("সঞ্চয়", (savings.toFloat() / maxVal), NeonCyan)
                        )
                        bars.forEachIndexed { idx, (_, ratio, color) ->
                            val x = barW * (idx * 1.5f + 0.5f)
                            val h = (size.height * ratio).coerceAtLeast(8f)
                            drawRect(
                                color = color,
                                topLeft = Offset(x, size.height - h),
                                size = Size(barW, h)
                            )
                        }
                    }
                }

                if (list.isEmpty()) {
                    EmptyCyberState("এখনো কোনো হিসাব নেই", "উপরে তোমার আয়, খরচ বা সঞ্চয় যোগ করো।")
                } else {
                    list.forEach { tx ->
                        CyberGlassCard(accentColor = if (tx.txType == "income") NeonGreen else CyberPurple) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(tx.title, style = MaterialTheme.typography.titleMedium)
                                    Text("${txLabels[tx.txType] ?: tx.txType} • ${tx.category}", style = MaterialTheme.typography.labelSmall)
                                }
                                Text("৳${String.format(Locale.US, "%.2f", tx.amount)}", style = MaterialTheme.typography.titleMedium, color = NeonCyan)
                                IconButton(onClick = { txToDelete = tx.id to tx.title }) {
                                    Icon(Icons.Default.Delete, contentDescription = "মুছুন")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ResearchAndExtrasScreen(viewModel: JeetMainViewModel) {
    val researchState by viewModel.researchState.collectAsStateWithLifecycle()
    val hardware by viewModel.hardwareSnapshot.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var query by remember { mutableStateOf("") }
    var utilityMode by remember { mutableStateOf("গবেষণা ও তথ্য যাচাই") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SectionHeader("গবেষণা ও স্মার্ট ইউটিলিটি", "তথ্য যাচাই, অনুবাদ, কোডিং এবং ফোনের হার্ডওয়্যার তথ্য")

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(
                selected = settings.onlineSearchEnabled,
                onClick = { viewModel.setOnlineSearchEnabled(!settings.onlineSearchEnabled) },
                leadingIcon = { Icon(Icons.Default.Public, contentDescription = null, modifier = Modifier.size(16.dp)) },
                label = {
                    Text(
                        if (settings.onlineSearchEnabled) "অনলাইন গুগল সার্চ: চালু" else "অনলাইন গুগল সার্চ: বন্ধ",
                        style = MaterialTheme.typography.labelSmall
                    )
                },
                modifier = Modifier.testTag("research_online_search_toggle")
            )
            StatusPill(
                text = if (settings.languageCode == "bn") "বাংলা (BD)" else settings.languageCode.uppercase(),
                color = NeonCyan
            )
        }

        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("গবেষণা ও তথ্য যাচাই", "অনুবাদ (বাংলা/ইংরেজি/হিন্দি)", "কোডিং সহায়তা", "সোশ্যাল ক্যাপশন ও হ্যাশট্যাগ").forEach { m ->
                FilterChip(selected = utilityMode == m, onClick = { utilityMode = m }, label = { Text(m, style = MaterialTheme.typography.labelSmall) })
            }
        }

        CyberGlassCard(accentColor = NeonCyan) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("$utilityMode এর জন্য বিষয় বা প্রশ্ন লিখুন...") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { viewModel.runResearchQuery("[$utilityMode] $query") },
                    enabled = researchState !is ActionUiState.Loading && query.isNotBlank(),
                    modifier = Modifier.weight(1f)
                ) { Text("মায়াবতীকে জিজ্ঞাসা করুন") }
                OutlinedButton(
                    onClick = {
                        PhoneAutomationEngine.openUrl(context, "https://www.google.com/search?q=${android.net.Uri.encode(query)}")
                    },
                    enabled = query.isNotBlank(),
                    modifier = Modifier.weight(1f)
                ) { Text("ব্রাউজারে খুঁজুন") }
            }
            when (val r = researchState) {
                is ActionUiState.Loading -> CircularProgressIndicator(modifier = Modifier.padding(10.dp))
                is ActionUiState.Error -> Text(r.message, color = MaterialTheme.colorScheme.error)
                is ActionUiState.Success -> {
                    Spacer(Modifier.height(8.dp))
                    Text(r.data, style = MaterialTheme.typography.bodySmall)
                }
                else -> {}
            }
        }

        CyberGlassCard(accentColor = ElectricBlue) {
            SectionHeader("ফোনের হার্ডওয়্যার ও টেলিমেট্রি", "রিয়েল-টাইম ডিভাইস তথ্য")
            Spacer(Modifier.height(6.dp))
            Text("ডিভাইস: ${hardware.manufacturer} ${hardware.model}", style = MaterialTheme.typography.bodyMedium, color = NeonCyan)
            Text("অপারেটিং সিস্টেম: ${hardware.androidVersion} (API ${hardware.sdkInt})", style = MaterialTheme.typography.bodySmall)
            Text("প্রসেসর / বোর্ড: ${hardware.socInfo} (${hardware.hardwareBoard})", style = MaterialTheme.typography.bodySmall)
            Text("র‍্যাম: ${String.format(Locale.US, "%.2f", hardware.availableRamGb)} জিবি খালি / ${String.format(Locale.US, "%.2f", hardware.totalRamGb)} জিবি মোট", style = MaterialTheme.typography.bodySmall)
            Text("স্টোরেজ: ${String.format(Locale.US, "%.2f", hardware.freeStorageGb)} জিবি খালি / ${String.format(Locale.US, "%.2f", hardware.totalStorageGb)} জিবি মোট", style = MaterialTheme.typography.bodySmall)
            Text("ব্যাটারি: ${hardware.batteryPercent}% (${if (hardware.isCharging) "চার্জ হচ্ছে" else "ডিসচার্জিং"}) • নেটওয়ার্ক: ${hardware.networkType}", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    viewModel: JeetMainViewModel,
    userEmail: String
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val appCheckStatus by viewModel.appCheckStatus.collectAsStateWithLifecycle()
    val availableVoices by viewModel.availableFemaleVoices.collectAsStateWithLifecycle()
    val activeVoiceLabel by viewModel.activeVoiceLabel.collectAsStateWithLifecycle()
    val ttsBackend by viewModel.activeTtsBackend.collectAsStateWithLifecycle()
    val ttsAvailableLang by viewModel.voiceEngine.ttsAvailableLanguage.collectAsStateWithLifecycle()
    val currentEmotion by viewModel.currentEmotion.collectAsStateWithLifecycle()
    val isSpeaking by viewModel.voiceEngine.isSpeaking.collectAsStateWithLifecycle()
    val screenSharingActive by viewModel.screenSharingActive.collectAsStateWithLifecycle()

    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }

    var speedSlider by remember(settings.voiceSpeed) { mutableFloatStateOf(settings.voiceSpeed) }
    var pitchSlider by remember(settings.voicePitch) { mutableFloatStateOf(settings.voicePitch) }
    var volumeSlider by remember(settings.voiceVolume) { mutableFloatStateOf(settings.voiceVolume) }
    var intensitySlider by remember(settings.emotionIntensity) { mutableFloatStateOf(settings.emotionIntensity) }
    var showDebugTokenInput by remember { mutableStateOf(false) }
    var manualDebugToken by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SectionHeader("সেটিংস ও পার্সোনালাইজেশন", "মায়াবতীর সুরেলা বাংলা কণ্ঠ, ১৫টি আবেগ, ২৪ ঘণ্টা সঙ্গী ও App Check")

        CyberGlassCard(accentColor = NeonCyan) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("ডার্ক সাইবারপাঙ্ক থিম", style = MaterialTheme.typography.titleMedium)
                    Text("ডিফল্ট গভীর নীল ও নিওন সায়ান থিম", style = MaterialTheme.typography.bodySmall)
                }
                Switch(checked = settings.darkTheme, onCheckedChange = { viewModel.setDarkTheme(it) })
            }
            Spacer(Modifier.height(10.dp))
            Text("মায়াবতীর মূল ভাষা (বাংলাদেশি বাংলা ডিফল্ট)", style = MaterialTheme.typography.labelMedium)
            Spacer(Modifier.height(4.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("bn" to "বাংলা (BD)", "en" to "ইংরেজি", "hi" to "হিন্দি").forEach { (code, label) ->
                    FilterChip(
                        selected = settings.languageCode == code,
                        onClick = { viewModel.setLanguage(code) },
                        label = { Text(label) }
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text("পারফরম্যান্স মোড", style = MaterialTheme.typography.labelMedium)
            Spacer(Modifier.height(4.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("ultra" to "আল্ট্রা", "balanced" to "সুষম", "battery_saver" to "ব্যাটারি সাশ্রয়").forEach { (mode, label) ->
                    FilterChip(
                        selected = settings.adaptivePerformanceMode == mode,
                        onClick = { viewModel.setPerformanceMode(mode) },
                        label = { Text(label) }
                    )
                }
            }
        }

        // ২৪ ঘণ্টা সঙ্গী ও কল ঘোষণা সেটিংস
        CyberGlassCard(accentColor = CyberPurple) {
            SectionHeader("২৪ ঘণ্টা সঙ্গী ও কল ঘোষণা", "ব্যাকগ্রাউন্ড ওয়েক-ওয়ার্ড এবং ইনকামিং কল ঘোষণা")
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("ওয়েক-ওয়ার্ড শোনা (\"মায়াবতী\" / \"বেবি\")", style = MaterialTheme.typography.bodyMedium)
                    Text("অ্যাপ ব্যাকগ্রাউন্ডে থাকলে ডাকে সাড়া দেওয়ার চেষ্টা করবে", style = MaterialTheme.typography.labelSmall)
                }
                Switch(checked = settings.wakeWordEnabled, onCheckedChange = { viewModel.setWakeWordEnabled(it) })
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("ইনকামিং কল বাংলায় ঘোষণা", style = MaterialTheme.typography.bodyMedium)
                    Text("ফোনে কল এলে কলারের নাম বাংলায় বলে শোনাবে", style = MaterialTheme.typography.labelSmall)
                }
                Switch(checked = settings.callAnnouncementEnabled, onCheckedChange = { viewModel.setCallAnnouncementEnabled(it) })
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("কল ঘোষণা সাময়িক মিউট রাখুন", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Switch(checked = settings.callAnnouncementMuted, onCheckedChange = { viewModel.setCallAnnouncementMuted(it) })
            }
        }

        // স্থায়ী নারী কণ্ঠ ও ১৫টি আবেগ
        CyberGlassCard(accentColor = NeonGreen) {
            SectionHeader(
                title = "স্থায়ী বাংলা নারী কণ্ঠ ও ১৫টি আবেগ",
                subtitle = "$ttsBackend • বর্তমান আবেগ: ${currentEmotion.labelBn}",
                badge = activeVoiceLabel.take(18),
                badgeColor = NeonGreen
            )
            Spacer(Modifier.height(4.dp))
            Text(ttsAvailableLang, style = MaterialTheme.typography.labelSmall, color = NeonCyan)
            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("অ্যাপে প্রবেশেই মিষ্টি শুভেচ্ছা বলবে", style = MaterialTheme.typography.bodyMedium)
                    Text("অ্যাপ ওপেন করার সাথে সাথে মায়াবতী বাংলায় কথা বলবে", style = MaterialTheme.typography.labelSmall)
                }
                Switch(checked = settings.autoGreetOnLaunch, onCheckedChange = { viewModel.setAutoGreetOnLaunch(it) })
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("আবেগপূর্ণ ক্লাউড নারী কণ্ঠ (Gemini)", style = MaterialTheme.typography.bodyMedium)
                    Text("শিল্পী সাবিনা ইয়াসমিনের সুরেলা ধাঁচে ১৫টি জীবন্ত আবেগ (অফলাইনে লোকাল কণ্ঠ)", style = MaterialTheme.typography.labelSmall)
                }
                Switch(checked = settings.useCloudEmotionalTts, onCheckedChange = { viewModel.setUseCloudEmotionalTts(it) })
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("উত্তর সবসময় বাংলা কণ্ঠে শোনাবে", style = MaterialTheme.typography.bodyMedium)
                    Text("প্রতিটি উত্তর টেক্সট ও মিষ্টি কণ্ঠে শোনাবে", style = MaterialTheme.typography.labelSmall)
                }
                Switch(checked = settings.autoSpeakReplies, onCheckedChange = { viewModel.setAutoSpeak(it) })
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("মায়াবতীর কণ্ঠ মিউট রাখুন", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Switch(checked = settings.voiceMuted, onCheckedChange = { viewModel.setVoiceMuted(it) })
            }

            Spacer(Modifier.height(8.dp))
            Text("স্থায়ী নারী কণ্ঠের পরিচয়", style = MaterialTheme.typography.labelMedium, color = NeonCyan)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                BengaliVoiceEngine.PERMANENT_FEMALE_IDENTITIES.forEach { opt ->
                    FilterChip(
                        selected = settings.permanentVoiceIdentity == opt.id,
                        onClick = { viewModel.setPermanentVoiceIdentity(opt.id) },
                        label = { Text(opt.labelBn) }
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            Text("১৫টি আবেগ নির্বাচন (ট্যাপ করে শুনুন)", style = MaterialTheme.typography.labelMedium, color = NeonCyan)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(
                    selected = settings.emotionMode == "AUTO",
                    onClick = { viewModel.setEmotionMode("AUTO") },
                    label = { Text("স্বয়ংক্রিয় (প্রসঙ্গ বুঝে)") }
                )
                VoiceEmotion.entries.forEach { emotion ->
                    FilterChip(
                        selected = settings.emotionMode == emotion.name,
                        onClick = {
                            viewModel.setEmotionMode(emotion.name)
                            viewModel.testEmotionVoice(emotion)
                        },
                        label = { Text(emotion.labelBn) }
                    )
                }
            }

            if (availableVoices.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text("অফলাইন ব্যাকআপ নারী কণ্ঠ (Android TTS)", style = MaterialTheme.typography.labelMedium, color = NeonCyan)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = settings.selectedTtsVoiceName.isBlank(),
                        onClick = { viewModel.setSelectedTtsVoiceName("") },
                        label = { Text("সেরা মিষ্টি নারী কণ্ঠ") }
                    )
                    availableVoices.take(6).forEach { v ->
                        FilterChip(
                            selected = settings.selectedTtsVoiceName == v.name,
                            onClick = { viewModel.setSelectedTtsVoiceName(v.name) },
                            label = { Text(v.displayLabel) }
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            Text("আবেগের গভীরতা: ${String.format(Locale.US, "%.2fx", intensitySlider)}", style = MaterialTheme.typography.labelSmall)
            Slider(
                value = intensitySlider,
                onValueChange = { intensitySlider = it },
                valueRange = 0.50f..1.50f,
                onValueChangeFinished = { viewModel.setEmotionIntensity(intensitySlider) }
            )

            Text("কথা বলার গতি: ${String.format(Locale.US, "%.2fx", speedSlider)}", style = MaterialTheme.typography.labelSmall)
            Slider(
                value = speedSlider,
                onValueChange = { speedSlider = it },
                valueRange = 0.65f..1.65f,
                onValueChangeFinished = { viewModel.setVoiceParams(speedSlider, pitchSlider) }
            )

            Text("কণ্ঠের মিষ্টতা ও সুর: ${String.format(Locale.US, "%.2f", pitchSlider)}", style = MaterialTheme.typography.labelSmall)
            Slider(
                value = pitchSlider,
                onValueChange = { pitchSlider = it },
                valueRange = 0.80f..1.40f,
                onValueChangeFinished = { viewModel.setVoiceParams(speedSlider, pitchSlider) }
            )

            Text("ভলিউম: ${(volumeSlider * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
            Slider(
                value = volumeSlider,
                onValueChange = { volumeSlider = it },
                valueRange = 0.15f..1.00f,
                onValueChangeFinished = { viewModel.setVoiceVolume(volumeSlider) }
            )

            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        val emotion = VoiceEmotion.entries.firstOrNull { it.name == settings.emotionMode } ?: VoiceEmotion.HAPPINESS
                        viewModel.testEmotionVoice(emotion)
                    },
                    modifier = Modifier.weight(1f).testTag("settings_test_voice")
                ) {
                    Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("আবেগীয় কণ্ঠ পরীক্ষা করুন")
                }
                if (isSpeaking) {
                    Button(
                        onClick = { viewModel.stopAiSpeakingImmediately() },
                        colors = ButtonDefaults.buttonColors(containerColor = CyberRed, contentColor = Color.White),
                        modifier = Modifier.testTag("settings_stop_speaking")
                    ) {
                        Icon(Icons.Default.Stop, contentDescription = "কথা থামান")
                        Spacer(Modifier.width(4.dp))
                        Text("থামুন")
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            OutlinedButton(
                onClick = {
                    val intent = Intent("com.android.settings.TTS_SETTINGS")
                    runCatching { context.startActivity(intent) }.onFailure {
                        Toast.makeText(context, "Android TTS সেটিংস খোলা যায়নি", Toast.LENGTH_SHORT).show()
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Android Text-to-Speech সেটিংস (বাংলা ভয়েস প্যাক)") }
        }

        // অনলাইন সার্চ ও স্ক্রিন শেয়ারিং
        CyberGlassCard(accentColor = ElectricBlue) {
            SectionHeader("অনলাইন সার্চ ও স্ক্রিন শেয়ারিং")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("অনলাইন ইন্টারনেট সার্চ (Google Search)", style = MaterialTheme.typography.bodyMedium)
                    Text("সাম্প্রতিক তথ্যের জন্য গুগল সার্চ ব্যবহার করবে", style = MaterialTheme.typography.labelSmall)
                }
                Switch(checked = settings.onlineSearchEnabled, onCheckedChange = { viewModel.setOnlineSearchEnabled(it) })
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("স্ক্রিন শেয়ারিং অবস্থা", style = MaterialTheme.typography.bodyMedium)
                StatusPill(
                    text = if (screenSharingActive) "চালু আছে" else "বন্ধ আছে",
                    color = if (screenSharingActive) NeonGreen else NeonCyan
                )
            }
            if (screenSharingActive) {
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = { viewModel.stopScreenSharing() },
                    colors = ButtonDefaults.buttonColors(containerColor = CyberRed, contentColor = Color.White),
                    modifier = Modifier.fillMaxWidth().testTag("settings_stop_screen_share")
                ) {
                    Icon(Icons.Default.StopScreenShare, contentDescription = "স্ক্রিন শেয়ার বন্ধ")
                    Spacer(Modifier.width(6.dp))
                    Text("স্ক্রিন শেয়ারিং এখনই বন্ধ করুন")
                }
            }
        }

        // মাল্টি-API প্রোভাইডার, AES-256 ভল্ট ও অফলাইন Qwen3 ইঞ্জিন
        MultiApiAndOfflineSettingsSection(viewModel = viewModel)

        // Firebase App Check অবস্থা ও রিকভারি
        val appCheckColor = when (appCheckStatus.health) {
            AppCheckHealth.VERIFIED -> NeonGreen
            AppCheckHealth.INVALID_OR_UNREGISTERED, AppCheckHealth.ERROR -> CyberRed
            AppCheckHealth.INITIALIZING, AppCheckHealth.REFRESHING -> CyberAmber
        }
        val appCheckBadge = when (appCheckStatus.health) {
            AppCheckHealth.VERIFIED -> "সঠিক"
            AppCheckHealth.INVALID_OR_UNREGISTERED, AppCheckHealth.ERROR -> "ত্রুটি"
            AppCheckHealth.INITIALIZING -> "চালু হচ্ছে"
            AppCheckHealth.REFRESHING -> "রিফ্রেশ হচ্ছে"
        }
        CyberGlassCard(accentColor = appCheckColor) {
            SectionHeader(
                title = "Firebase ও App Check অবস্থা",
                subtitle = appCheckStatus.providerLabel,
                badge = appCheckBadge,
                badgeColor = appCheckColor
            )
            Spacer(Modifier.height(6.dp))
            Text(appCheckStatus.statusDetail, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(10.dp))
            FilledTonalButton(
                onClick = { viewModel.refreshAppCheck() },
                modifier = Modifier.fillMaxWidth().testTag("settings_refresh_app_check")
            ) {
                Icon(Icons.Default.Refresh, contentDescription = "টোকেন রিফ্রেশ")
                Spacer(Modifier.width(6.dp))
                Text("App Check টোকেন রিফ্রেশ করুন")
            }
            Spacer(Modifier.height(6.dp))
            OutlinedButton(
                onClick = { viewModel.resetAppCheckToRecaptcha() },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("রিসেট: reCAPTCHA Enterprise মোড")
            }
            Spacer(Modifier.height(6.dp))
            TextButton(onClick = { showDebugTokenInput = !showDebugTokenInput }) {
                Text(if (showDebugTokenInput) "ডেভেলপার ডিবাগ টোকেন লুকান" else "ঐচ্ছিক: নিবন্ধিত Firebase Debug Token দিন")
            }
            if (showDebugTokenInput) {
                OutlinedTextField(
                    value = manualDebugToken,
                    onValueChange = { manualDebugToken = it },
                    label = { Text("Firebase Console Debug Token UUID") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(6.dp))
                Button(
                    onClick = {
                        viewModel.saveManualAppCheckDebugToken(manualDebugToken)
                        manualDebugToken = ""
                        showDebugTokenInput = false
                    },
                    enabled = manualDebugToken.isNotBlank(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("ডিবাগ টোকেন সেভ ও যাচাই করুন")
                }
            }
        }

        CyberGlassCard(accentColor = CyberPurple) {
            SectionHeader("গুগল অ্যাকাউন্ট")
            Text("সাইন-ইন করা আছে: $userEmail", style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = { signOut(credentialManager, scope) },
                modifier = Modifier.fillMaxWidth()
            ) { Text("সাইন আউট করুন") }
        }
    }
}
