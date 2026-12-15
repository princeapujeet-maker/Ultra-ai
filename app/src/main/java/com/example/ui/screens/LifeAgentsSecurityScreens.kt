package com.example.ui.screens

import android.graphics.Bitmap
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
import androidx.compose.material.icons.filled.AlarmAdd
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SmartToy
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.auth.signOut
import com.example.automation.PhoneAutomationEngine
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
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DailyPlannerScreen(viewModel: JeetMainViewModel) {
    val context = LocalContext.current
    val tasksState by viewModel.tasksState.collectAsStateWithLifecycle()

    var title by remember { mutableStateOf("") }
    var dueTime by remember { mutableStateOf("Today 9:00 AM") }
    var category by remember { mutableStateOf("task") }
    var priority by remember { mutableStateOf("medium") }
    var alarmHour by remember { mutableIntStateOf(7) }
    var alarmMinute by remember { mutableIntStateOf(30) }
    var filterCat by remember { mutableStateOf("all") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SectionHeader("Daily Planner, Goals & Alarms", "Tasks, reminders, habits & Daily Intelligence Report")

        CyberGlassCard(accentColor = NeonCyan) {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Task / Reminder / Goal / Habit") },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = dueTime,
                onValueChange = { dueTime = it },
                label = { Text("Time Block / Date") },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("task", "reminder", "goal", "habit").forEach { c ->
                    FilterChip(selected = category == c, onClick = { category = c }, label = { Text(c.uppercase()) })
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("low", "medium", "high").forEach { p ->
                    FilterChip(selected = priority == p, onClick = { priority = p }, label = { Text("P: ${p.uppercase()}") })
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
            ) { Text("Save to Planner") }
        }

        // System Alarm Creator
        CyberGlassCard(accentColor = CyberPurple) {
            SectionHeader("Alarm Manager", "Uses official Android AlarmClock intent")
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Alarm Time: ${String.format(Locale.US, "%02d:%02d", alarmHour, alarmMinute)}",
                    style = MaterialTheme.typography.titleMedium,
                    color = NeonCyan
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = { alarmHour = (alarmHour + 1) % 24 }) { Text("+1 Hr") }
                    OutlinedButton(onClick = { alarmMinute = (alarmMinute + 15) % 60 }) { Text("+15m") }
                }
            }
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = { PhoneAutomationEngine.createAlarm(context, alarmHour, alarmMinute, "Jeet AI Alarm") },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.AlarmAdd, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Set System Alarm")
            }
        }

        // Daily Intelligence Summary & Task List
        when (val state = tasksState) {
            is StreamUiState.Loading -> CircularProgressIndicator()
            is StreamUiState.Error -> Text(state.message, color = MaterialTheme.colorScheme.error)
            is StreamUiState.Success -> {
                val all = state.data
                val doneCount = all.count { it.completed }
                val totalCount = all.size.coerceAtLeast(1)
                CyberGlassCard(accentColor = NeonGreen) {
                    SectionHeader("Daily Intelligence Report", "$doneCount completed • ${all.size - doneCount} pending")
                    Spacer(Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { doneCount.toFloat() / totalCount.toFloat() },
                        modifier = Modifier.fillMaxWidth().height(8.dp),
                        color = NeonGreen
                    )
                }

                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("all", "task", "reminder", "goal", "habit").forEach { f ->
                        FilterChip(selected = filterCat == f, onClick = { filterCat = f }, label = { Text(f.uppercase()) })
                    }
                }

                val list = if (filterCat == "all") all else all.filter { it.category == filterCat }
                if (list.isEmpty()) {
                    EmptyCyberState("No planner items", "Add tasks, goals, or habits above.")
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
                                        "${item.category.uppercase()} • ${item.dueTimeLabel} • ${item.priority.uppercase()}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = { viewModel.deleteTask(item.id) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete task")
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
        "Personal Assistant", "Research", "Phone Automation", "Communication",
        "Calendar", "Image Generation", "Video Creation", "YouTube Manager",
        "File Management", "Cybersecurity", "Productivity", "Verification"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SectionHeader("Autonomous Multi-Agent System", "12 specialized agents with explicit user approval")

        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            agentsRoster.forEach { agent ->
                StatusPill(text = agent, color = NeonCyan)
            }
        }

        CyberGlassCard(accentColor = CyberPurple) {
            OutlinedTextField(
                value = instruction,
                onValueChange = { instruction = it },
                label = { Text("e.g., Tomorrow, organize my entire day & YouTube upload") },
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
                Text("Orchestrate Multi-Agent Plan")
            }
        }

        when (val state = planState) {
            is ActionUiState.Loading -> CircularProgressIndicator()
            is ActionUiState.Error -> Text(state.message, color = MaterialTheme.colorScheme.error)
            is ActionUiState.Success -> {
                val plan = state.data
                CyberGlassCard(accentColor = NeonGreen) {
                    SectionHeader("Proposed Execution Plan", badge = if (plan.requiresApproval) "APPROVAL REQUIRED" else "READY")
                    Spacer(Modifier.height(6.dp))
                    Text(plan.bengaliSummary, style = MaterialTheme.typography.bodyMedium, color = NeonCyan)
                    Spacer(Modifier.height(8.dp))
                    Text("Assigned Agents: ${plan.assignedAgents.joinToString(", ")}", style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.height(6.dp))
                    plan.steps.forEachIndexed { i, step ->
                        Text("${i + 1}. $step", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 2.dp))
                    }
                    if (plan.requiredPermissions.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        Text("Required Permissions: ${plan.requiredPermissions.joinToString(", ")}", style = MaterialTheme.typography.labelSmall, color = CyberAmber)
                    }
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = { viewModel.approveAgentPlanToTasks(plan) },
                        colors = ButtonDefaults.buttonColors(containerColor = NeonGreen, contentColor = CyberObsidian),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Approve & Add Steps to Daily Planner") }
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SectionHeader("Memory, Files & Vision Hub", "Long-term memory, OCR scanner & smart clipboard")

        // Camera / Document Vision OCR
        CyberGlassCard(accentColor = NeonCyan) {
            SectionHeader("Camera & Document Vision (OCR / Q&A)")
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    modifier = Modifier.weight(1f)
                ) { Text("Pick Screenshot/Doc") }
                OutlinedButton(
                    onClick = { cameraLauncher.launch(null) },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.CameraAlt, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Camera Scan")
                }
            }
            scanBitmap?.let { bmp ->
                Spacer(Modifier.height(8.dp))
                Image(bitmap = bmp.asImageBitmap(), contentDescription = "Scan preview", modifier = Modifier.fillMaxWidth().height(160.dp))
                OutlinedTextField(
                    value = visionQuestion,
                    onValueChange = { visionQuestion = it },
                    label = { Text("Ask about image or leave blank for OCR...") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(6.dp))
                Button(
                    onClick = { viewModel.analyzeBitmapVision(bmp, visionQuestion) },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Analyze with Gemini Vision") }
            }
            when (val v = visionState) {
                is ActionUiState.Loading -> CircularProgressIndicator(modifier = Modifier.padding(8.dp))
                is ActionUiState.Error -> Text(v.message, color = MaterialTheme.colorScheme.error)
                is ActionUiState.Success -> Text(v.data, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
                else -> {}
            }
        }

        // Long-term Memory CRUD
        CyberGlassCard(accentColor = CyberPurple) {
            SectionHeader("Personal Memory & Knowledge")
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Memory Title") }, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(value = content, onValueChange = { content = it }, label = { Text("Details / Preference / Note") }, minLines = 2, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("preference", "note", "knowledge", "routine").forEach { c ->
                    FilterChip(selected = category == c, onClick = { category = c }, label = { Text(c.uppercase()) })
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
            ) { Text("Save to Personal Memory") }
        }

        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            label = { Text("Search Memories...") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            modifier = Modifier.fillMaxWidth()
        )

        when (val state = memoriesState) {
            is StreamUiState.Success -> {
                val filtered = state.data.filter {
                    it.title.contains(search, ignoreCase = true) || it.content.contains(search, ignoreCase = true)
                }
                if (filtered.isEmpty()) {
                    EmptyCyberState("No memories saved yet", "Pinned preferences automatically personalize Jeet's replies.")
                } else {
                    filtered.forEach { m ->
                        CyberGlassCard(accentColor = if (m.pinned) NeonGreen else NeonCyan) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(m.title, style = MaterialTheme.typography.titleMedium)
                                    Text(m.content, style = MaterialTheme.typography.bodySmall)
                                    Text(m.category.uppercase(), style = MaterialTheme.typography.labelSmall, color = NeonCyan)
                                }
                                IconButton(onClick = { viewModel.toggleMemoryPin(m.id, !m.pinned) }) {
                                    Icon(Icons.Default.PushPin, contentDescription = "Pin memory", tint = if (m.pinned) NeonGreen else Color.Gray)
                                }
                                IconButton(onClick = { viewModel.deleteMemory(m.id) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete memory")
                                }
                            }
                        }
                    }
                }
            }
            is StreamUiState.Error -> Text(state.message, color = MaterialTheme.colorScheme.error)
            is StreamUiState.Loading -> CircularProgressIndicator()
        }

        // Smart Clipboard
        CyberGlassCard(accentColor = NeonGreen) {
            SectionHeader("Smart Clipboard Vault")
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = clipInput,
                    onValueChange = { clipInput = it },
                    label = { Text("Save text snippet...") },
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Button(onClick = {
                    viewModel.saveClipboardSnippet(clipInput, "Clip")
                    clipInput = ""
                }) { Text("Save") }
            }
            clipboardItems.take(6).forEach { clip ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(clip.text, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    IconButton(onClick = { viewModel.deleteClipboardSnippet(clip.id) }) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete clip")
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
        SectionHeader("Cybersecurity Command Center", "Defensive link, scam & device posture checks")

        posture?.let { p ->
            CyberGlassCard(accentColor = if (p.deviceLockEnabled) NeonGreen else CyberRed) {
                SectionHeader("Device Security Posture", badge = if (p.deviceLockEnabled) "PROTECTED" else "AT RISK")
                Spacer(Modifier.height(6.dp))
                Text("Screen Lock / Biometric Guard: ${if (p.deviceLockEnabled) "Active" else "Not Set"}", style = MaterialTheme.typography.bodyMedium)
                Text("Runtime Mode: ${p.buildModeLabel}", style = MaterialTheme.typography.bodySmall)
                Text("Apps with >=2 sensitive permissions: ${p.dangerousAppAuditCount}", style = MaterialTheme.typography.bodySmall)
                p.topFlaggedApps.forEach { app ->
                    Text("• $app", style = MaterialTheme.typography.labelSmall, color = CyberAmber)
                }
            }
        }

        CyberGlassCard(accentColor = NeonCyan) {
            SectionHeader("Suspicious Link / Phishing Checker")
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = urlInput,
                onValueChange = { urlInput = it },
                label = { Text("Paste URL to verify (e.g. https://...)") },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Button(onClick = { viewModel.scanUrlSecurity(urlInput) }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Shield, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Scan Link")
            }
        }

        CyberGlassCard(accentColor = CyberPurple) {
            SectionHeader("Scam / Fraud SMS Analyzer")
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = messageInput,
                onValueChange = { messageInput = it },
                label = { Text("Paste suspicious SMS or chat text...") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Button(onClick = { viewModel.scanMessageSecurity(messageInput) }, modifier = Modifier.fillMaxWidth()) {
                Text("Analyze Scam Risk")
            }
        }

        scanReport?.let { rep ->
            val col = when (rep.riskLevel) {
                "SAFE" -> NeonGreen
                "CAUTION" -> CyberAmber
                else -> CyberRed
            }
            CyberGlassCard(accentColor = col) {
                SectionHeader("Security Report", badge = "${rep.riskLevel} (${rep.score}/100)", badgeColor = col)
                Spacer(Modifier.height(6.dp))
                rep.findings.forEach { f ->
                    Text("• $f", style = MaterialTheme.typography.bodySmall)
                }
                Spacer(Modifier.height(6.dp))
                Text("Recommendation: ${rep.recommendation}", style = MaterialTheme.typography.labelMedium, color = col)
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
    var category by remember { mutableStateOf("Food") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SectionHeader("Personal Finance Manager", "Income, expenses, subscriptions & savings")

        CyberGlassCard(accentColor = NeonCyan) {
            OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Description") }, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(value = amountStr, onValueChange = { amountStr = it }, label = { Text("Amount (৳ / $)") }, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("income", "expense", "subscription", "savings").forEach { t ->
                    FilterChip(selected = txType == t, onClick = { txType = t }, label = { Text(t.uppercase()) })
                }
            }
            OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("Category") }, modifier = Modifier.fillMaxWidth())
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
            ) { Text("Record Entry") }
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
                    SectionHeader("Monthly Financial Summary")
                    Text("Income: ${String.format(Locale.US, "%.2f", income)} • Expense: ${String.format(Locale.US, "%.2f", expense)} • Savings: ${String.format(Locale.US, "%.2f", savings)}", style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(10.dp))
                    // Interactive Canvas Bar Visualization
                    Canvas(modifier = Modifier.fillMaxWidth().height(90.dp)) {
                        val barW = size.width / 5f
                        val bars = listOf(
                            Triple("Income", (income.toFloat() / maxVal), NeonGreen),
                            Triple("Expense", (expense.toFloat() / maxVal), CyberRed),
                            Triple("Savings", (savings.toFloat() / maxVal), NeonCyan)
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
                    EmptyCyberState("No financial records", "Add your income, expenses, or subscriptions above.")
                } else {
                    list.forEach { tx ->
                        CyberGlassCard(accentColor = if (tx.txType == "income") NeonGreen else CyberPurple) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(tx.title, style = MaterialTheme.typography.titleMedium)
                                    Text("${tx.txType.uppercase()} • ${tx.category}", style = MaterialTheme.typography.labelSmall)
                                }
                                Text(String.format(Locale.US, "%.2f", tx.amount), style = MaterialTheme.typography.titleMedium, color = NeonCyan)
                                IconButton(onClick = { viewModel.deleteTransaction(tx.id) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete entry")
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
    val context = LocalContext.current

    var query by remember { mutableStateOf("") }
    var utilityMode by remember { mutableStateOf("Research & Fact Check") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SectionHeader("Research & AI Command Utilities", "Fact-check, translate, code, write emails & inspect hardware")

        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Research & Fact Check", "Translate (BN/EN/HI)", "AI Coding Assistant", "Social Captions & Hashtags").forEach { m ->
                FilterChip(selected = utilityMode == m, onClick = { utilityMode = m }, label = { Text(m, style = MaterialTheme.typography.labelSmall) })
            }
        }

        CyberGlassCard(accentColor = NeonCyan) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("Enter topic, code, or text for $utilityMode...") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { viewModel.runResearchQuery("[$utilityMode] $query") },
                    enabled = researchState !is ActionUiState.Loading && query.isNotBlank(),
                    modifier = Modifier.weight(1f)
                ) { Text("Run AI Utility") }
                OutlinedButton(
                    onClick = {
                        PhoneAutomationEngine.openUrl(context, "https://www.google.com/search?q=${android.net.Uri.encode(query)}")
                    },
                    enabled = query.isNotBlank(),
                    modifier = Modifier.weight(1f)
                ) { Text("Open Web Search") }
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

        // Runtime Hardware Detection vs User Target Profile
        CyberGlassCard(accentColor = ElectricBlue) {
            SectionHeader("Runtime Device Telemetry", "Actual detected hardware vs target profile")
            Spacer(Modifier.height(6.dp))
            Text("Detected Device: ${hardware.manufacturer} ${hardware.model}", style = MaterialTheme.typography.bodyMedium, color = NeonCyan)
            Text("OS: ${hardware.androidVersion} (API ${hardware.sdkInt})", style = MaterialTheme.typography.bodySmall)
            Text("SoC / Hardware: ${hardware.socInfo} (${hardware.hardwareBoard})", style = MaterialTheme.typography.bodySmall)
            Text("RAM: ${String.format(Locale.US, "%.2f", hardware.availableRamGb)} GB free / ${String.format(Locale.US, "%.2f", hardware.totalRamGb)} GB total", style = MaterialTheme.typography.bodySmall)
            Text("Storage: ${String.format(Locale.US, "%.2f", hardware.freeStorageGb)} GB free / ${String.format(Locale.US, "%.2f", hardware.totalStorageGb)} GB total", style = MaterialTheme.typography.bodySmall)
            Text("Battery: ${hardware.batteryPercent}% (${if (hardware.isCharging) "Charging" else "Discharging"}) • Net: ${hardware.networkType}", style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(6.dp))
            Text(
                "Optimization Target Profile: Symphony HELIO 90 (Android 14 • MediaTek Helio G99 • Mali-G57 MC2 • 8GB RAM / 128GB). Cloud AI offloads heavy inference for smooth thermal & battery efficiency.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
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
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SectionHeader("Settings & Personalization", "Theme, language, performance & Google account")

        CyberGlassCard(accentColor = NeonCyan) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Cyberpunk Dark Theme", style = MaterialTheme.typography.titleMedium)
                    Text("Default futuristic obsidian & neon cyan", style = MaterialTheme.typography.bodySmall)
                }
                Switch(checked = settings.darkTheme, onCheckedChange = { viewModel.setDarkTheme(it) })
            }
            Spacer(Modifier.height(10.dp))
            Text("Preferred Assistant Language", style = MaterialTheme.typography.labelMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("bn" to "বাংলা", "en" to "English", "hi" to "हिन्दी").forEach { (code, label) ->
                    FilterChip(selected = settings.languageCode == code, onClick = { viewModel.setLanguage(code) }, label = { Text(label) })
                }
            }
            Spacer(Modifier.height(10.dp))
            Text("Adaptive Performance Mode", style = MaterialTheme.typography.labelMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("ultra", "balanced", "battery_saver").forEach { mode ->
                    FilterChip(
                        selected = settings.adaptivePerformanceMode == mode,
                        onClick = { viewModel.setPerformanceMode(mode) },
                        label = { Text(mode.uppercase()) }
                    )
                }
            }
        }

        CyberGlassCard(accentColor = CyberPurple) {
            SectionHeader("Account")
            Text("Signed in as: $userEmail", style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = { signOut(credentialManager, scope) },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Sign Out") }
        }
    }
}
