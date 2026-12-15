package com.example.viewmodel

import android.app.Application
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.ai.AgentStepPlan
import com.example.ai.JeetAiBrain
import com.example.ai.YouTubeMetadataPackage
import com.example.automation.ContactEntry
import com.example.automation.InstalledAppItem
import com.example.automation.PermissionStatusItem
import com.example.automation.PhoneAutomationEngine
import com.example.core.DeviceHardwareSnapshot
import com.example.core.HardwareDetector
import com.example.data.local.AppDatabase
import com.example.data.local.CustomVoiceCommandEntity
import com.example.data.local.GeneratedAssetEntity
import com.example.data.local.LocalAppSettings
import com.example.data.local.PreferencesManager
import com.example.data.local.SmartClipboardEntity
import com.example.data.remote.ActivityLog
import com.example.data.remote.ChatMessage
import com.example.data.remote.FinanceTransaction
import com.example.data.remote.MemoryItem
import com.example.data.remote.PlannerTask
import com.example.data.remote.UserProfile
import com.example.data.remote.JeetRepository
import com.example.security.CybersecurityAnalyzer
import com.example.security.DeviceSecurityPosture
import com.example.security.SecurityScanReport
import com.example.services.CapturedNotification
import com.example.services.CompanionServiceBus
import com.example.services.FloatingCompanionService
import com.example.services.VoiceCompanionService
import com.example.studio.ImageBitmapProcessor
import com.example.studio.ImageEditParams
import com.example.studio.UnconfiguredVideoProvider
import com.example.studio.VideoInspectionResult
import com.example.studio.YouTubeAndVideoEngine
import com.example.studio.YouTubeChannelStats
import com.example.studio.YouTubeVideoSummary
import com.example.voice.BengaliVoiceEngine
import com.example.voice.CompanionOrbState
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

private const val TAG = "JeetMainVM"

sealed interface StreamUiState<out T> {
    data object Loading : StreamUiState<Nothing>
    data class Success<T>(val data: T) : StreamUiState<T>
    data class Error(val message: String) : StreamUiState<Nothing>
}

sealed interface ActionUiState<out T> {
    data object Idle : ActionUiState<Nothing>
    data object Loading : ActionUiState<Nothing>
    data class Streaming(val partial: String) : ActionUiState<Nothing>
    data class Success<T>(val data: T) : ActionUiState<T>
    data class Error(val message: String) : ActionUiState<Nothing>
}

class JeetMainViewModel(
    private val appContext: Context,
    private val currentUserId: String,
    private val userDisplayName: String,
    private val repository: JeetRepository,
    private val localDb: AppDatabase,
    private val preferencesManager: PreferencesManager,
    val voiceEngine: BengaliVoiceEngine,
    private val aiBrain: JeetAiBrain
) : ViewModel() {

    private fun <T> Flow<T>.toStreamUiState(errorLabel: String): StateFlow<StreamUiState<T>> =
        this.map<T, StreamUiState<T>> { StreamUiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                Log.w(TAG, errorLabel, root)
                emit(StreamUiState.Error(root.message ?: errorLabel))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), StreamUiState.Loading)

    val settings: StateFlow<LocalAppSettings> = preferencesManager.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), LocalAppSettings())

    val profileState: StateFlow<StreamUiState<UserProfile?>> =
        repository.observeProfile(currentUserId).toStreamUiState("Failed to load profile")

    val memoriesState: StateFlow<StreamUiState<List<MemoryItem>>> =
        repository.observeMemories(currentUserId).toStreamUiState("Failed to load memories")

    val tasksState: StateFlow<StreamUiState<List<PlannerTask>>> =
        repository.observeTasks(currentUserId).toStreamUiState("Failed to load planner tasks")

    val transactionsState: StateFlow<StreamUiState<List<FinanceTransaction>>> =
        repository.observeTransactions(currentUserId).toStreamUiState("Failed to load transactions")

    val chatsState: StateFlow<StreamUiState<List<ChatMessage>>> =
        repository.observeChats(currentUserId).toStreamUiState("Failed to load chat history")

    val activityLogsState: StateFlow<StreamUiState<List<ActivityLog>>> =
        repository.observeActivityLogs(currentUserId).toStreamUiState("Failed to load activity logs")

    val generatedAssets: StateFlow<List<GeneratedAssetEntity>> =
        localDb.generatedAssetDao().observeAll()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val customVoiceCommands: StateFlow<List<CustomVoiceCommandEntity>> =
        localDb.customVoiceCommandDao().observeAll()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val clipboardItems: StateFlow<List<SmartClipboardEntity>> =
        localDb.smartClipboardDao().observeAll()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val notifications: StateFlow<List<CapturedNotification>> = CompanionServiceBus.notifications
    val accessibilityActive: StateFlow<Boolean> = CompanionServiceBus.accessibilityActive
    val activeWindowPackage: StateFlow<String> = CompanionServiceBus.activeWindowPackage
    val floatingOverlayRunning: StateFlow<Boolean> = CompanionServiceBus.floatingOverlayRunning
    val voiceServiceRunning: StateFlow<Boolean> = CompanionServiceBus.voiceServiceRunning

    private val _orbState = MutableStateFlow(CompanionOrbState.IDLE)
    val orbState: StateFlow<CompanionOrbState> = _orbState.asStateFlow()

    private val _chatStreamingState = MutableStateFlow<ActionUiState<String>>(ActionUiState.Idle)
    val chatStreamingState: StateFlow<ActionUiState<String>> = _chatStreamingState.asStateFlow()

    private val _imageGenState = MutableStateFlow<ActionUiState<Bitmap>>(ActionUiState.Idle)
    val imageGenState: StateFlow<ActionUiState<Bitmap>> = _imageGenState.asStateFlow()

    private val _imageVariations = MutableStateFlow<List<Bitmap>>(emptyList())
    val imageVariations: StateFlow<List<Bitmap>> = _imageVariations.asStateFlow()

    private val _lastSavedImageFile = MutableStateFlow<File?>(null)
    val lastSavedImageFile: StateFlow<File?> = _lastSavedImageFile.asStateFlow()

    private val _editorBitmap = MutableStateFlow<Bitmap?>(null)
    val editorBitmap: StateFlow<Bitmap?> = _editorBitmap.asStateFlow()

    private val _editorAiState = MutableStateFlow<ActionUiState<Bitmap>>(ActionUiState.Idle)
    val editorAiState: StateFlow<ActionUiState<Bitmap>> = _editorAiState.asStateFlow()

    private val _agentPlanState = MutableStateFlow<ActionUiState<AgentStepPlan>>(ActionUiState.Idle)
    val agentPlanState: StateFlow<ActionUiState<AgentStepPlan>> = _agentPlanState.asStateFlow()

    private val _youtubeGenState = MutableStateFlow<ActionUiState<YouTubeMetadataPackage>>(ActionUiState.Idle)
    val youtubeGenState: StateFlow<ActionUiState<YouTubeMetadataPackage>> = _youtubeGenState.asStateFlow()

    private val _youtubeChannelState = MutableStateFlow<ActionUiState<YouTubeChannelStats>>(ActionUiState.Idle)
    val youtubeChannelState: StateFlow<ActionUiState<YouTubeChannelStats>> = _youtubeChannelState.asStateFlow()

    private val _youtubeVideos = MutableStateFlow<List<YouTubeVideoSummary>>(emptyList())
    val youtubeVideos: StateFlow<List<YouTubeVideoSummary>> = _youtubeVideos.asStateFlow()

    private val _youtubeActionStatus = MutableStateFlow<String?>(null)
    val youtubeActionStatus: StateFlow<String?> = _youtubeActionStatus.asStateFlow()

    private val _researchState = MutableStateFlow<ActionUiState<String>>(ActionUiState.Idle)
    val researchState: StateFlow<ActionUiState<String>> = _researchState.asStateFlow()

    private val _visionState = MutableStateFlow<ActionUiState<String>>(ActionUiState.Idle)
    val visionState: StateFlow<ActionUiState<String>> = _visionState.asStateFlow()

    private val _permissions = MutableStateFlow<List<PermissionStatusItem>>(emptyList())
    val permissions: StateFlow<List<PermissionStatusItem>> = _permissions.asStateFlow()

    private val _installedApps = MutableStateFlow<List<InstalledAppItem>>(emptyList())
    val installedApps: StateFlow<List<InstalledAppItem>> = _installedApps.asStateFlow()

    private val _contacts = MutableStateFlow<List<ContactEntry>>(emptyList())
    val contacts: StateFlow<List<ContactEntry>> = _contacts.asStateFlow()

    private val _hardwareSnapshot = MutableStateFlow(HardwareDetector.inspect(appContext))
    val hardwareSnapshot: StateFlow<DeviceHardwareSnapshot> = _hardwareSnapshot.asStateFlow()

    private val _securityPosture = MutableStateFlow<DeviceSecurityPosture?>(null)
    val securityPosture: StateFlow<DeviceSecurityPosture?> = _securityPosture.asStateFlow()

    private val _scanReport = MutableStateFlow<SecurityScanReport?>(null)
    val scanReport: StateFlow<SecurityScanReport?> = _scanReport.asStateFlow()

    private val _videoInspection = MutableStateFlow<VideoInspectionResult?>(null)
    val videoInspection: StateFlow<VideoInspectionResult?> = _videoInspection.asStateFlow()

    private val _videoNarrationScript = MutableStateFlow<ActionUiState<String>>(ActionUiState.Idle)
    val videoNarrationScript: StateFlow<ActionUiState<String>> = _videoNarrationScript.asStateFlow()

    val videoProvider = UnconfiguredVideoProvider()

    private val _toastBanner = MutableStateFlow<String?>(null)
    val toastBanner: StateFlow<String?> = _toastBanner.asStateFlow()

    private var activeAiJob: Job? = null

    init {
        viewModelScope.launch {
            repository.ensureUserProfile(userDisplayName)
        }
        viewModelScope.launch {
            settings.collect { s ->
                voiceEngine.configureVoice(s.languageCode, s.voiceSpeed, s.voicePitch)
            }
        }
        viewModelScope.launch {
            voiceEngine.isListening.collect { listening ->
                if (listening) _orbState.value = CompanionOrbState.LISTENING
                else if (_orbState.value == CompanionOrbState.LISTENING) _orbState.value = CompanionOrbState.IDLE
            }
        }
        viewModelScope.launch {
            voiceEngine.isSpeaking.collect { speaking ->
                if (speaking) _orbState.value = CompanionOrbState.SPEAKING
                else if (_orbState.value == CompanionOrbState.SPEAKING) _orbState.value = CompanionOrbState.IDLE
            }
        }
        refreshDeviceState()
    }

    fun clearBanner() {
        _toastBanner.value = null
    }

    fun refreshDeviceState() {
        viewModelScope.launch(Dispatchers.IO) {
            val perms = PhoneAutomationEngine.inspectPermissions(appContext)
            val apps = PhoneAutomationEngine.listInstalledApps(appContext)
            val hw = HardwareDetector.inspect(appContext)
            val posture = CybersecurityAnalyzer.inspectDevicePosture(appContext)
            _permissions.value = perms
            _installedApps.value = apps
            _hardwareSnapshot.value = hw
            _securityPosture.value = posture
        }
    }

    fun emergencyStop() {
        activeAiJob?.cancel()
        voiceEngine.stopListening()
        voiceEngine.stopSpeaking()
        appContext.stopService(Intent(appContext, FloatingCompanionService::class.java))
        appContext.stopService(Intent(appContext, VoiceCompanionService::class.java))
        _orbState.value = CompanionOrbState.WARNING
        _chatStreamingState.value = ActionUiState.Idle
        _toastBanner.value = "Emergency Stop activated: AI tasks, voice, and floating services halted."
        viewModelScope.launch {
            repository.logActivity("System", "Emergency Stop", "warning", "All active automation & voice tasks halted by user.")
        }
    }

    // --- Chat & Voice ---
    fun sendChatMessage(prompt: String, attachedImage: Bitmap? = null, agentTag: String = "companion") {
        val clean = prompt.trim()
        if (clean.isBlank()) return

        activeAiJob?.cancel()
        activeAiJob = viewModelScope.launch {
            _orbState.value = CompanionOrbState.THINKING
            _chatStreamingState.value = ActionUiState.Loading

            val lang = settings.value.languageCode
            repository.addChatMessage("user", clean, agentTag, lang)

            val memories = (memoriesState.value as? StreamUiState.Success)?.data
                ?.filter { it.pinned || it.category == "preference" }
                ?.map { "${it.title}: ${it.content}" }
                .orEmpty()

            val history = (chatsState.value as? StreamUiState.Success)?.data
                ?.takeLast(10)
                ?.map { it.role to it.content }
                .orEmpty()

            try {
                var latestText = ""
                aiBrain.streamChatReply(clean, history, memories, lang, attachedImage).collect { accumulated ->
                    latestText = accumulated
                    _chatStreamingState.value = ActionUiState.Streaming(accumulated)
                }
                if (latestText.isNotBlank()) {
                    repository.addChatMessage("model", latestText, agentTag, lang)
                    _chatStreamingState.value = ActionUiState.Success(latestText)
                    _orbState.value = CompanionOrbState.IDLE
                    if (settings.value.autoSpeakReplies && !settings.value.quietHoursEnabled) {
                        voiceEngine.speak(latestText)
                    }
                } else {
                    _orbState.value = CompanionOrbState.ERROR
                    _chatStreamingState.value = ActionUiState.Error("Empty response received from Gemini.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Chat generation failed", e)
                _orbState.value = CompanionOrbState.ERROR
                _chatStreamingState.value = ActionUiState.Error(e.localizedMessage ?: "AI request failed.")
            }
        }
    }

    fun clearChatHistory() {
        viewModelScope.launch {
            repository.clearChatHistory()
            _chatStreamingState.value = ActionUiState.Idle
        }
    }

    fun startVoiceTurn(onTranscriptRouted: (String) -> Unit = {}) {
        val lang = settings.value.languageCode
        voiceEngine.startListening(
            languageCode = lang,
            onResult = { spoken ->
                viewModelScope.launch {
                    val custom = customVoiceCommands.value.firstOrNull {
                        spoken.contains(it.triggerPhrase, ignoreCase = true)
                    }
                    if (custom != null) {
                        executeCustomVoiceCommand(custom)
                    } else {
                        sendChatMessage(spoken, agentTag = "voice")
                    }
                    onTranscriptRouted(spoken)
                }
            },
            onError = { err ->
                _toastBanner.value = err
                _orbState.value = CompanionOrbState.WARNING
            }
        )
    }

    private fun executeCustomVoiceCommand(cmd: CustomVoiceCommandEntity) {
        when (cmd.actionType) {
            "open_app" -> {
                val ok = PhoneAutomationEngine.launchApp(appContext, cmd.actionPayload)
                _toastBanner.value = if (ok) "Launched ${cmd.actionPayload}" else "App not found: ${cmd.actionPayload}"
            }
            "web_search" -> {
                PhoneAutomationEngine.openUrl(appContext, "https://www.google.com/search?q=${Uri.encode(cmd.actionPayload)}")
            }
            else -> sendChatMessage(cmd.actionPayload, agentTag = "voice_macro")
        }
    }

    fun addCustomVoiceCommand(phrase: String, actionType: String, payload: String) {
        if (phrase.isBlank() || payload.isBlank()) return
        viewModelScope.launch {
            localDb.customVoiceCommandDao().insert(
                CustomVoiceCommandEntity(triggerPhrase = phrase.trim(), actionType = actionType, actionPayload = payload.trim())
            )
            _toastBanner.value = "Saved voice macro: \"$phrase\""
        }
    }

    fun deleteCustomVoiceCommand(id: Long) {
        viewModelScope.launch { localDb.customVoiceCommandDao().deleteById(id) }
    }

    // --- Memory & Clipboard ---
    fun addMemory(title: String, content: String, category: String, pinned: Boolean) {
        viewModelScope.launch {
            val res = repository.addMemory(title, content, category, pinned)
            if (res.isFailure) _toastBanner.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to save memory"
        }
    }

    fun toggleMemoryPin(id: String, pinned: Boolean) {
        viewModelScope.launch { repository.toggleMemoryPin(id, pinned) }
    }

    fun deleteMemory(id: String) {
        viewModelScope.launch { repository.deleteMemory(id) }
    }

    fun saveClipboardSnippet(text: String, tag: String) {
        if (text.isBlank()) return
        viewModelScope.launch {
            localDb.smartClipboardDao().insert(SmartClipboardEntity(text = text.trim(), tag = tag.ifBlank { "General" }))
        }
    }

    fun deleteClipboardSnippet(id: Long) {
        viewModelScope.launch { localDb.smartClipboardDao().deleteById(id) }
    }

    // --- Planner, Tasks, Alarms ---
    fun addPlannerTask(title: String, notes: String, dueLabel: String, priority: String, category: String, reminder: Boolean) {
        viewModelScope.launch {
            val res = repository.addTask(title, notes, dueLabel, priority, category, reminder)
            if (res.isFailure) _toastBanner.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to add task"
            else repository.logActivity("Planner", "Created $category", "success", title)
        }
    }

    fun toggleTaskCompleted(id: String, completed: Boolean) {
        viewModelScope.launch { repository.toggleTaskCompleted(id, completed) }
    }

    fun deleteTask(id: String) {
        viewModelScope.launch { repository.deleteTask(id) }
    }

    // --- Autonomous Multi-Agent System ---
    fun runAutonomousAgentPlan(instruction: String) {
        if (instruction.isBlank()) return
        viewModelScope.launch {
            _orbState.value = CompanionOrbState.WORKING
            _agentPlanState.value = ActionUiState.Loading
            try {
                val plan = aiBrain.planAutonomousWorkflow(instruction)
                _agentPlanState.value = ActionUiState.Success(plan)
                _orbState.value = CompanionOrbState.IDLE
                repository.logActivity("Agents", "Planned workflow", "pending", plan.objective)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Agent planning failed", e)
                _orbState.value = CompanionOrbState.ERROR
                _agentPlanState.value = ActionUiState.Error(e.localizedMessage ?: "Agent planning failed.")
            }
        }
    }

    fun approveAgentPlanToTasks(plan: AgentStepPlan) {
        viewModelScope.launch {
            plan.steps.take(5).forEach { step ->
                repository.addTask(
                    title = step.take(150),
                    notes = "Agent Plan: ${plan.objective}",
                    dueTimeLabel = "Scheduled",
                    priority = "medium",
                    category = "task",
                    reminderEnabled = true
                )
            }
            repository.logActivity("Agents", "Approved Plan", "success", "Added ${plan.steps.take(5).size} tasks from ${plan.objective}")
            _toastBanner.value = "Approved & added ${plan.steps.take(5).size} steps to your Daily Planner!"
        }
    }

    // --- Image Generation Studio & Image Editor ---
    fun generateAiImage(prompt: String, aspectRatio: String, style: String, variationsCount: Int = 1) {
        if (prompt.isBlank()) return
        viewModelScope.launch {
            _orbState.value = CompanionOrbState.GENERATING_IMAGE
            _imageGenState.value = ActionUiState.Loading
            try {
                val results = mutableListOf<Bitmap>()
                val count = variationsCount.coerceIn(1, 2)
                for (i in 1..count) {
                    val variationPrompt = if (i == 1) prompt else "$prompt (creative variation $i)"
                    val bmp = aiBrain.generateImage(variationPrompt, aspectRatio, style)
                    results.add(bmp)
                    val file = withContext(Dispatchers.IO) {
                        PhoneAutomationEngine.saveBitmapToAppStorage(appContext, bmp, "jeet_gen")
                    }
                    _lastSavedImageFile.value = file
                    localDb.generatedAssetDao().insert(
                        GeneratedAssetEntity(
                            prompt = prompt,
                            style = style,
                            aspectRatio = aspectRatio,
                            filePath = file.absolutePath,
                            assetType = if (style == "YouTube thumbnail") "thumbnail" else "image"
                        )
                    )
                }
                _imageVariations.value = results
                _imageGenState.value = ActionUiState.Success(results.first())
                _editorBitmap.value = results.first()
                _orbState.value = CompanionOrbState.IDLE
                repository.logActivity("Image Studio", "Generated $count image(s)", "success", prompt.take(100))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Image generation failed", e)
                _orbState.value = CompanionOrbState.ERROR
                _imageGenState.value = ActionUiState.Error(e.localizedMessage ?: "Image generation failed.")
            }
        }
    }

    fun selectEditorImageFromUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val bmp = ImageBitmapProcessor.decodeUriSafely(appContext, uri)
            if (bmp != null) {
                _editorBitmap.value = bmp
                _editorAiState.value = ActionUiState.Idle
            } else {
                _toastBanner.value = "Could not decode selected image."
            }
        }
    }

    fun selectEditorBitmap(bitmap: Bitmap) {
        _editorBitmap.value = bitmap
        _editorAiState.value = ActionUiState.Idle
    }

    fun saveEditedLocalBitmap(params: ImageEditParams): File? {
        val src = _editorBitmap.value ?: return null
        val edited = ImageBitmapProcessor.applyEdits(src, params)
        val file = PhoneAutomationEngine.saveBitmapToAppStorage(appContext, edited, "jeet_edited")
        _lastSavedImageFile.value = file
        _editorBitmap.value = edited
        viewModelScope.launch {
            localDb.generatedAssetDao().insert(
                GeneratedAssetEntity(
                    prompt = params.overlayHeadline.ifBlank { "Local Image Edit" },
                    style = params.targetAspect,
                    aspectRatio = params.targetAspect,
                    filePath = file.absolutePath,
                    assetType = if (params.targetAspect.contains("1280x720")) "thumbnail" else "edited"
                )
            )
            _toastBanner.value = "Saved new edited version: ${file.name} (original preserved)"
        }
        return file
    }

    fun applyAiImageEdit(instruction: String) {
        val src = _editorBitmap.value ?: return
        if (instruction.isBlank()) return
        viewModelScope.launch {
            _orbState.value = CompanionOrbState.GENERATING_IMAGE
            _editorAiState.value = ActionUiState.Loading
            try {
                val edited = aiBrain.editImage(src, instruction)
                val file = withContext(Dispatchers.IO) {
                    PhoneAutomationEngine.saveBitmapToAppStorage(appContext, edited, "jeet_ai_edit")
                }
                _lastSavedImageFile.value = file
                _editorBitmap.value = edited
                _editorAiState.value = ActionUiState.Success(edited)
                localDb.generatedAssetDao().insert(
                    GeneratedAssetEntity(
                        prompt = instruction,
                        style = "AI Edit",
                        aspectRatio = "Custom",
                        filePath = file.absolutePath,
                        assetType = "edited"
                    )
                )
                _orbState.value = CompanionOrbState.IDLE
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI image edit failed", e)
                _orbState.value = CompanionOrbState.ERROR
                _editorAiState.value = ActionUiState.Error(e.localizedMessage ?: "AI image edit failed.")
            }
        }
    }

    fun shareFileToTarget(file: File, mimeType: String, targetPackage: String?, caption: String) {
        val res = PhoneAutomationEngine.shareFile(appContext, file, mimeType, targetPackage, caption)
        _toastBanner.value = res.fold(
            onSuccess = { it },
            onFailure = { "Could not open target app (${targetPackage ?: "Sharesheet"}): ${it.localizedMessage}" }
        )
    }

    // --- Video Studio & YouTube Studio ---
    fun inspectVideoUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            _videoInspection.value = YouTubeAndVideoEngine.inspectLocalVideo(appContext, uri)
        }
    }

    fun generateVideoNarrationScript(topic: String, format: String) {
        if (topic.isBlank()) return
        viewModelScope.launch {
            _orbState.value = CompanionOrbState.THINKING
            _videoNarrationScript.value = ActionUiState.Loading
            try {
                val lang = settings.value.languageCode
                val script = aiBrain.generateQuickText(
                    "Write a crisp $format video script with scene-by-scene visual cues and voiceover narration in $lang for topic: \"$topic\"."
                )
                _videoNarrationScript.value = ActionUiState.Success(script)
                _orbState.value = CompanionOrbState.IDLE
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _orbState.value = CompanionOrbState.ERROR
                _videoNarrationScript.value = ActionUiState.Error(e.localizedMessage ?: "Script generation failed.")
            }
        }
    }

    fun generateYouTubeCreatorPackage(topic: String) {
        if (topic.isBlank()) return
        viewModelScope.launch {
            _orbState.value = CompanionOrbState.WORKING
            _youtubeGenState.value = ActionUiState.Loading
            try {
                val pkg = aiBrain.generateYouTubePackage(topic, settings.value.languageCode)
                _youtubeGenState.value = ActionUiState.Success(pkg)
                _orbState.value = CompanionOrbState.IDLE
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "YouTube metadata gen failed", e)
                _orbState.value = CompanionOrbState.ERROR
                _youtubeGenState.value = ActionUiState.Error(e.localizedMessage ?: "Metadata generation failed.")
            }
        }
    }

    fun connectYouTubeWithToken(accessToken: String) {
        if (accessToken.isBlank()) {
            _youtubeChannelState.value = ActionUiState.Error("OAuth 2.0 Bearer token required.")
            return
        }
        viewModelScope.launch {
            _youtubeChannelState.value = ActionUiState.Loading
            try {
                val chResp = YouTubeAndVideoEngine.youtubeApi.getMyChannel("Bearer ${accessToken.trim()}")
                if (chResp.isSuccessful) {
                    val bodyStr = chResp.body()?.string().orEmpty()
                    val root = JSONObject(bodyStr)
                    val items = root.optJSONArray("items")
                    val first = items?.optJSONObject(0)
                    if (first == null) {
                        _youtubeChannelState.value = ActionUiState.Error("No YouTube channel found for this OAuth token.")
                        return@launch
                    }
                    val snippet = first.getJSONObject("snippet")
                    val stats = first.getJSONObject("statistics")
                    val channelStats = YouTubeChannelStats(
                        channelId = first.getString("id"),
                        title = snippet.getString("title"),
                        subscriberCount = stats.optString("subscriberCount", "Hidden"),
                        viewCount = stats.optString("viewCount", "0"),
                        videoCount = stats.optString("videoCount", "0")
                    )
                    _youtubeChannelState.value = ActionUiState.Success(channelStats)
                    preferencesManager.setYouTubeConnection(channelStats.title, true)

                    // Fetch recent videos
                    val vidResp = YouTubeAndVideoEngine.youtubeApi.listMyVideos("Bearer ${accessToken.trim()}")
                    if (vidResp.isSuccessful) {
                        val vidRoot = JSONObject(vidResp.body()?.string().orEmpty())
                        val vidArr = vidRoot.optJSONArray("items")
                        val list = mutableListOf<YouTubeVideoSummary>()
                        if (vidArr != null) {
                            for (i in 0 until vidArr.length()) {
                                val obj = vidArr.getJSONObject(i)
                                val vidId = obj.optJSONObject("id")?.optString("videoId").orEmpty()
                                val vSnip = obj.optJSONObject("snippet")
                                if (vidId.isNotBlank() && vSnip != null) {
                                    list.add(
                                        YouTubeVideoSummary(
                                            videoId = vidId,
                                            title = vSnip.optString("title", "Untitled"),
                                            publishedAt = vSnip.optString("publishedAt", "")
                                        )
                                    )
                                }
                            }
                        }
                        _youtubeVideos.value = list
                    }
                    repository.logActivity("YouTube Studio", "Connected channel", "success", channelStats.title)
                } else {
                    _youtubeChannelState.value = ActionUiState.Error(
                        "YouTube Data API returned HTTP ${chResp.code()}. Verify OAuth 2.0 scope (youtube.readonly)."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _youtubeChannelState.value = ActionUiState.Error(e.localizedMessage ?: "Failed to query YouTube Data API.")
            }
        }
    }

    fun publishThumbnailToYouTube(accessToken: String, videoId: String) {
        val file = _lastSavedImageFile.value
        if (file == null || !file.exists()) {
            _youtubeActionStatus.value = "Generate or save a thumbnail image first."
            return
        }
        viewModelScope.launch {
            _orbState.value = CompanionOrbState.UPLOADING
            _youtubeActionStatus.value = "Uploading thumbnail via thumbnails.set..."
            val res = YouTubeAndVideoEngine.uploadThumbnailToYouTube(accessToken.trim(), videoId.trim(), file)
            _orbState.value = CompanionOrbState.IDLE
            _youtubeActionStatus.value = res.fold(
                onSuccess = { it },
                onFailure = { "Thumbnail upload failed: ${it.localizedMessage}" }
            )
        }
    }

    // --- Vision / Camera / Research / Security / Finance ---
    fun analyzeBitmapVision(bitmap: Bitmap, question: String) {
        viewModelScope.launch {
            _orbState.value = CompanionOrbState.THINKING
            _visionState.value = ActionUiState.Loading
            try {
                val q = question.ifBlank { "Extract all text (OCR) and explain what is visible in this image in Bengali & English." }
                val res = aiBrain.analyzeImageMultimodal(bitmap, q)
                _visionState.value = ActionUiState.Success(res)
                _orbState.value = CompanionOrbState.IDLE
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _orbState.value = CompanionOrbState.ERROR
                _visionState.value = ActionUiState.Error(e.localizedMessage ?: "Vision analysis failed.")
            }
        }
    }

    fun runResearchQuery(query: String) {
        if (query.isBlank()) return
        viewModelScope.launch {
            _orbState.value = CompanionOrbState.THINKING
            _researchState.value = ActionUiState.Loading
            try {
                val answer = aiBrain.generateQuickText(
                    """
                    Provide a structured research & fact-check brief for: "$query".
                    Clearly separate verified knowledge from assumptions, and state clearly if real-time live web search API is not connected for breaking post-cutoff events.
                    Language: ${settings.value.languageCode}.
                    """.trimIndent()
                )
                _researchState.value = ActionUiState.Success(answer)
                _orbState.value = CompanionOrbState.IDLE
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _orbState.value = CompanionOrbState.ERROR
                _researchState.value = ActionUiState.Error(e.localizedMessage ?: "Research query failed.")
            }
        }
    }

    fun scanUrlSecurity(url: String) {
        val report = CybersecurityAnalyzer.analyzeUrl(url)
        _scanReport.value = report
        viewModelScope.launch {
            repository.logActivity("Cybersecurity", "URL Check: ${report.riskLevel}", "success", url.take(120))
        }
    }

    fun scanMessageSecurity(message: String) {
        val report = CybersecurityAnalyzer.analyzeScamMessage(message)
        _scanReport.value = report
        viewModelScope.launch {
            repository.logActivity("Cybersecurity", "Message Scan: ${report.riskLevel}", "success", "Score ${report.score}/100")
        }
    }

    fun addTransaction(title: String, amount: Double, txType: String, category: String, note: String) {
        viewModelScope.launch {
            val res = repository.addTransaction(title, amount, txType, category, note)
            if (res.isFailure) _toastBanner.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to save transaction"
        }
    }

    fun deleteTransaction(id: String) {
        viewModelScope.launch { repository.deleteTransaction(id) }
    }

    fun searchContacts(query: String) {
        viewModelScope.launch(Dispatchers.IO) {
            _contacts.value = PhoneAutomationEngine.searchContacts(appContext, query)
        }
    }

    // --- Settings ---
    fun setDarkTheme(enabled: Boolean) {
        viewModelScope.launch {
            preferencesManager.setDarkTheme(enabled)
            repository.updateUserPreferences(darkTheme = enabled)
        }
    }

    fun setLanguage(code: String) {
        viewModelScope.launch {
            preferencesManager.setLanguage(code)
            repository.updateUserPreferences(preferredLanguage = code)
        }
    }

    fun setVoiceParams(speed: Float, pitch: Float) {
        viewModelScope.launch {
            preferencesManager.setVoiceParams(speed, pitch)
            repository.updateUserPreferences(voiceSpeed = speed.toDouble(), voicePitch = pitch.toDouble())
        }
    }

    fun setContinuousVoice(enabled: Boolean) {
        viewModelScope.launch { preferencesManager.setContinuousVoice(enabled) }
    }

    fun setAutoSpeak(enabled: Boolean) {
        viewModelScope.launch { preferencesManager.setAutoSpeak(enabled) }
    }

    fun setQuietHours(enabled: Boolean) {
        viewModelScope.launch { preferencesManager.setQuietHours(enabled) }
    }

    fun setPrivacyMode(enabled: Boolean) {
        viewModelScope.launch { preferencesManager.setPrivacyMode(enabled) }
    }

    fun setAutoReadNotifications(enabled: Boolean) {
        viewModelScope.launch { preferencesManager.setAutoReadNotifications(enabled) }
    }

    fun setPerformanceMode(mode: String) {
        viewModelScope.launch { preferencesManager.setPerformanceMode(mode) }
    }

    fun clearNotificationsBuffer() {
        CompanionServiceBus.clearNotifications()
    }

    fun readNotificationAloud(n: CapturedNotification) {
        if (settings.value.privacyMode) {
            _toastBanner.value = "Privacy Mode is ON: automatic notification reading is muted."
            return
        }
        voiceEngine.speak("${n.appName} থেকে ${n.title} বলেছেন: ${n.text}")
    }

    override fun onCleared() {
        super.onCleared()
        voiceEngine.release()
    }

    companion object {
        fun provideFactory(
            application: Application,
            databaseId: String,
            currentUserId: String,
            userDisplayName: String
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val db = FirebaseFirestore.getInstance(databaseId)
                JeetMainViewModel(
                    appContext = application.applicationContext,
                    currentUserId = currentUserId,
                    userDisplayName = userDisplayName,
                    repository = JeetRepository(db),
                    localDb = AppDatabase.getInstance(application),
                    preferencesManager = PreferencesManager(application),
                    voiceEngine = BengaliVoiceEngine(application),
                    aiBrain = JeetAiBrain()
                )
            }
        }
    }
}
