package com.example.viewmodel

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.core.content.ContextCompat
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
import com.example.automation.PendingConfirmationAction
import com.example.automation.PermissionStatusItem
import com.example.automation.PersonalTaskRouter
import com.example.automation.PhoneAutomationEngine
import com.example.automation.TaskRouteResult
import com.example.core.AppCheckCoordinator
import com.example.core.AppCheckStatus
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
import com.example.data.remote.JeetRepository
import com.example.data.remote.MemoryItem
import com.example.data.remote.PlannerTask
import com.example.data.remote.UserProfile
import com.example.security.CybersecurityAnalyzer
import com.example.security.DeviceSecurityPosture
import com.example.security.SecurityScanReport
import com.example.services.CapturedNotification
import com.example.services.CompanionServiceBus
import com.example.services.FloatingCompanionService
import com.example.services.IncomingCallAnnouncement
import com.example.services.MayaCompanionBridge
import com.example.services.ScreenCaptureService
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
import com.example.voice.MicLifecycleState
import com.example.voice.TtsVoiceOption
import com.example.voice.VoiceEmotion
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

    val appCheckStatus: StateFlow<AppCheckStatus> = AppCheckCoordinator.status
    val micState: StateFlow<MicLifecycleState> = voiceEngine.micState
    val currentEmotion: StateFlow<VoiceEmotion> = voiceEngine.currentEmotion
    val availableFemaleVoices: StateFlow<List<TtsVoiceOption>> = voiceEngine.availableFemaleVoices
    val activeVoiceLabel: StateFlow<String> = voiceEngine.activeVoiceLabel
    val activeTtsBackend: StateFlow<String> = voiceEngine.activeTtsBackend
    val voiceError: StateFlow<String?> = voiceEngine.voiceError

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
    val lastIncomingCall: StateFlow<IncomingCallAnnouncement?> = CompanionServiceBus.lastIncomingCall
    val accessibilityActive: StateFlow<Boolean> = CompanionServiceBus.accessibilityActive
    val activeWindowPackage: StateFlow<String> = CompanionServiceBus.activeWindowPackage
    val floatingOverlayRunning: StateFlow<Boolean> = CompanionServiceBus.floatingOverlayRunning
    val voiceServiceRunning: StateFlow<Boolean> = CompanionServiceBus.voiceServiceRunning
    val wakeWordListening: StateFlow<Boolean> = CompanionServiceBus.wakeWordListening
    val screenSharingActive: StateFlow<Boolean> = CompanionServiceBus.screenSharingActive
    val screenCaptureError: StateFlow<String?> = CompanionServiceBus.screenCaptureError
    val isOnline: StateFlow<Boolean> = MayaCompanionBridge.isOnline

    private val _pendingConfirmationAction = MutableStateFlow<PendingConfirmationAction?>(null)
    val pendingConfirmationAction: StateFlow<PendingConfirmationAction?> = _pendingConfirmationAction.asStateFlow()

    private val _twoWayVoiceActive = MutableStateFlow(false)
    val twoWayVoiceActive: StateFlow<Boolean> = _twoWayVoiceActive.asStateFlow()

    private val _screenUploadConsent = MutableStateFlow(false)
    val screenUploadConsent: StateFlow<Boolean> = _screenUploadConsent.asStateFlow()

    private val _screenAnalysisState = MutableStateFlow<ActionUiState<String>>(ActionUiState.Idle)
    val screenAnalysisState: StateFlow<ActionUiState<String>> = _screenAnalysisState.asStateFlow()

    private val _lastScreenPreview = MutableStateFlow<Bitmap?>(null)
    val lastScreenPreview: StateFlow<Bitmap?> = _lastScreenPreview.asStateFlow()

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
    private var startupGreetingTriggered = false

    init {
        MayaCompanionBridge.ensureInitialized(appContext)
        viewModelScope.launch {
            repository.ensureUserProfile(userDisplayName)
        }
        viewModelScope.launch {
            if (isOnline.value) {
                AppCheckCoordinator.refreshToken(forceRefresh = false)
            }
        }
        viewModelScope.launch {
            settings.collect { s ->
                voiceEngine.configureVoice(
                    languageCode = s.languageCode,
                    speed = s.voiceSpeed,
                    pitch = s.voicePitch,
                    volume = s.voiceVolume,
                    muted = s.voiceMuted,
                    selectedVoiceName = s.selectedTtsVoiceName,
                    emotionMode = s.emotionMode,
                    permanentVoiceIdentity = s.permanentVoiceIdentity,
                    emotionIntensityValue = s.emotionIntensity,
                    cloudEmotionalTtsEnabled = s.useCloudEmotionalTts
                )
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
        viewModelScope.launch {
            screenSharingActive.collect { active ->
                if (!active) {
                    _screenUploadConsent.value = false
                    _lastScreenPreview.value = null
                }
            }
        }
        refreshDeviceState()
        triggerStartupGreetingIfNeeded()
    }

    fun triggerStartupGreetingIfNeeded() {
        if (startupGreetingTriggered) return
        startupGreetingTriggered = true
        viewModelScope.launch {
            kotlinx.coroutines.delay(550L)
            val s = settings.value
            if (s.autoGreetOnLaunch && !s.voiceMuted && !s.quietHoursEnabled) {
                val greeting = "হ্যালো বেবি! মায়া চলে এসেছে, তোমার কথাই শুনছিলাম। কেমন আছো আজ? বলো মায়া তোমাকে কীভাবে সাহায্য করবে?"
                val emotion = if (s.emotionMode == "AUTO") VoiceEmotion.HAPPINESS
                else VoiceEmotion.entries.firstOrNull { it.name == s.emotionMode } ?: VoiceEmotion.HAPPINESS
                voiceEngine.speak(greeting, emotionOverride = emotion)
            }
        }
    }

    fun testEmotionVoice(emotion: VoiceEmotion) {
        val sample = BengaliVoiceEngine.sampleBengaliForEmotion(emotion)
        voiceEngine.speak(sample, emotionOverride = emotion)
    }

    fun clearBanner() {
        _toastBanner.value = null
    }

    fun refreshAppCheck() {
        viewModelScope.launch {
            val res = AppCheckCoordinator.refreshToken(forceRefresh = true)
            _toastBanner.value = res.fold(
                onSuccess = { "Firebase App Check টোকেন সফলভাবে রিফ্রেশ হয়েছে।" },
                onFailure = { AppCheckCoordinator.status.value.statusDetail }
            )
        }
    }

    fun saveManualAppCheckDebugToken(rawToken: String) {
        val ok = AppCheckCoordinator.saveCustomDebugTokenAndReinstall(appContext, rawToken)
        if (ok) {
            refreshAppCheck()
        } else {
            _toastBanner.value = "সঠিক ডিবাগ টোকেন UUID দিন।"
        }
    }

    fun resetAppCheckToRecaptcha() {
        val ok = AppCheckCoordinator.switchToRecaptchaProvider(appContext)
        if (ok) {
            refreshAppCheck()
        } else {
            _toastBanner.value = "reCAPTCHA Enterprise প্রোভাইডার চালু করা যায়নি।"
        }
    }

    fun confirmPendingAction() {
        val action = _pendingConfirmationAction.value ?: return
        _pendingConfirmationAction.value = null
        val outcome = MayaCompanionBridge.executeConfirmedAction(appContext, action)
        _toastBanner.value = outcome
        viewModelScope.launch {
            repository.addChatMessage("model", outcome, "action", settings.value.languageCode)
            repository.logActivity("Assistant", action.titleBn, "success", outcome)
        }
        val s = settings.value
        if (s.autoSpeakReplies && !s.quietHoursEnabled && !s.voiceMuted) {
            voiceEngine.speak(outcome, VoiceEmotion.HAPPINESS)
        }
    }

    fun cancelPendingAction() {
        _pendingConfirmationAction.value = null
        val msg = "বেবি, তোমার নির্দেশমতো কাজটি বাতিল করা হয়েছে।"
        _toastBanner.value = msg
        if (settings.value.autoSpeakReplies && !settings.value.voiceMuted) {
            voiceEngine.speak(msg, VoiceEmotion.CARING)
        }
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
        _twoWayVoiceActive.value = false
        activeAiJob?.cancel()
        voiceEngine.stopListening()
        voiceEngine.stopSpeaking()
        stopScreenSharing()
        appContext.stopService(Intent(appContext, FloatingCompanionService::class.java))
        appContext.stopService(Intent(appContext, VoiceCompanionService::class.java))
        _orbState.value = CompanionOrbState.WARNING
        _chatStreamingState.value = ActionUiState.Idle
        _toastBanner.value = "সব অটোমেশন, ভয়েস এবং স্ক্রিন শেয়ারিং বন্ধ করা হয়েছে।"
        viewModelScope.launch {
            repository.logActivity("System", "Emergency Stop", "warning", "All active automation, screen sharing & voice tasks halted.")
        }
    }

    fun stopAiSpeakingImmediately() {
        _twoWayVoiceActive.value = false
        voiceEngine.stopSpeaking()
        if (_orbState.value == CompanionOrbState.SPEAKING) {
            _orbState.value = CompanionOrbState.IDLE
        }
    }

    // --- Chat & Two-Way Voice ---
    fun sendChatMessage(
        prompt: String,
        attachedImage: Bitmap? = null,
        agentTag: String = "companion",
        includeSharedScreenIfConsented: Boolean = false,
        continueVoiceTurn: Boolean = false
    ) {
        val clean = prompt.trim()
        if (clean.isBlank()) return

        activeAiJob?.cancel()
        activeAiJob = viewModelScope.launch {
            _orbState.value = CompanionOrbState.THINKING
            _chatStreamingState.value = ActionUiState.Loading

            val s = settings.value
            val lang = s.languageCode
            repository.addChatMessage("user", clean, agentTag, lang)

            val memories = (memoriesState.value as? StreamUiState.Success)?.data
                ?.filter { it.pinned || it.category == "preference" }
                ?.map { "${it.title}: ${it.content}" }
                .orEmpty()

            // First check Local/Offline Assistant & App Launcher & Confirmation-Gated Tasks
            if (attachedImage == null && !includeSharedScreenIfConsented) {
                when (val routed = PersonalTaskRouter.routeUserCommand(appContext, clean, isOnline.value, memories)) {
                    is TaskRouteResult.HandledImmediately -> {
                        repository.addChatMessage("model", routed.replyBn, routed.agentTag, lang)
                        _chatStreamingState.value = ActionUiState.Success(routed.replyBn)
                        _orbState.value = CompanionOrbState.IDLE
                        val shouldSpeak = s.autoSpeakReplies && !s.quietHoursEnabled && !s.voiceMuted
                        if (shouldSpeak) {
                            voiceEngine.speak(routed.replyBn, emotionOverride = routed.emotion) {
                                if (continueVoiceTurn && _twoWayVoiceActive.value && !settings.value.voiceMuted) {
                                    startVoiceTurn(fromTwoWayLoop = true)
                                }
                            }
                        } else if (continueVoiceTurn && _twoWayVoiceActive.value) {
                            startVoiceTurn(fromTwoWayLoop = true)
                        }
                        return@launch
                    }
                    is TaskRouteResult.NeedsConfirmation -> {
                        _pendingConfirmationAction.value = routed.action
                        repository.addChatMessage("model", routed.replyBn, "confirmation", lang)
                        _chatStreamingState.value = ActionUiState.Success(routed.replyBn)
                        _orbState.value = CompanionOrbState.IDLE
                        if (s.autoSpeakReplies && !s.quietHoursEnabled && !s.voiceMuted) {
                            voiceEngine.speak(routed.replyBn, emotionOverride = routed.emotion)
                        }
                        return@launch
                    }
                    is TaskRouteResult.PassToCloudAi -> { /* Continue to Gemini */ }
                }
            }

            val history = (chatsState.value as? StreamUiState.Success)?.data
                ?.takeLast(12)
                ?.map { it.role to it.content }
                .orEmpty()

            val screenFrame = if (includeSharedScreenIfConsented && screenSharingActive.value && _screenUploadConsent.value) {
                CompanionServiceBus.getLatestScreenFrameCopy()?.also { _lastScreenPreview.value = it }
            } else null

            try {
                var rawLatest = ""
                aiBrain.streamChatReply(
                    userMessage = clean,
                    historyPairs = history,
                    memoryContext = memories,
                    languageCode = lang,
                    onlineSearchEnabled = s.onlineSearchEnabled && isOnline.value,
                    attachedImage = attachedImage,
                    screenBitmap = screenFrame
                ).collect { accumulated ->
                    rawLatest = accumulated
                    val visiblePartial = BengaliVoiceEngine.stripStreamingEmotionPrefix(accumulated)
                    if (visiblePartial.isNotEmpty()) {
                        _chatStreamingState.value = ActionUiState.Streaming(visiblePartial)
                    }
                }

                if (rawLatest.isNotBlank()) {
                    val parsed = BengaliVoiceEngine.parseEmotionAndCleanText(rawLatest)
                    val displayReply = parsed.cleanText.ifBlank { rawLatest }
                    repository.addChatMessage("model", displayReply, agentTag, lang)
                    _chatStreamingState.value = ActionUiState.Success(displayReply)
                    _orbState.value = CompanionOrbState.IDLE

                    val shouldSpeak = s.autoSpeakReplies && !s.quietHoursEnabled && !s.voiceMuted
                    if (shouldSpeak) {
                        val emotionToUse = if (s.emotionMode == "AUTO") parsed.emotion else null
                        voiceEngine.speak(displayReply, emotionOverride = emotionToUse) {
                            if (continueVoiceTurn && _twoWayVoiceActive.value && !settings.value.voiceMuted) {
                                startVoiceTurn(fromTwoWayLoop = true)
                            }
                        }
                    } else if (continueVoiceTurn && _twoWayVoiceActive.value) {
                        startVoiceTurn(fromTwoWayLoop = true)
                    }
                } else {
                    _orbState.value = CompanionOrbState.ERROR
                    _chatStreamingState.value = ActionUiState.Error("মায়ার কাছ থেকে কোনো উত্তর পাওয়া যায়নি।")
                    _twoWayVoiceActive.value = false
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Chat generation failed", e)
                _orbState.value = CompanionOrbState.ERROR
                val errMsg = formatFriendlyAiError(e)
                _chatStreamingState.value = ActionUiState.Error(errMsg)
                if (continueVoiceTurn) {
                    _toastBanner.value = errMsg
                }
            }
        }
    }

    private fun formatFriendlyAiError(e: Throwable): String {
        val raw = e.localizedMessage.orEmpty()
        val lower = raw.lowercase()
        return when {
            "app check" in lower || ("403" in lower && "token" in lower) ->
                "Firebase App Check যাচাই ব্যর্থ (403): সেটিংস থেকে টোকেন রিফ্রেশ করুন অথবা ইন্টারনেট ও Play Services যাচাই করুন।"
            "timeout" in lower || "deadline" in lower ->
                "উত্তর আসতে সময় বেশি লেগেছে (Timeout)। ইন্টারনেট সংযোগ দেখে আবার চেষ্টা করুন।"
            "network" in lower || "unable to resolve host" in lower ->
                "ইন্টারনেট সংযোগ পাওয়া যাচ্ছে না। এখন অফলাইন টুল ব্যবহার করুন অথবা ইন্টারনেট চালু করুন।"
            else -> raw.ifBlank { "AI অনুরোধ সম্পন্ন করা যায়নি।" }
        }
    }

    fun clearChatHistory() {
        viewModelScope.launch {
            repository.clearChatHistory()
            _chatStreamingState.value = ActionUiState.Idle
        }
    }

    fun startVoiceTurn(
        fromTwoWayLoop: Boolean = false,
        onTranscriptRouted: (String) -> Unit = {}
    ) {
        if (!fromTwoWayLoop && settings.value.continuousVoice) {
            _twoWayVoiceActive.value = true
        }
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
                        val useScreen = screenSharingActive.value && _screenUploadConsent.value
                        sendChatMessage(
                            prompt = spoken,
                            agentTag = "voice",
                            includeSharedScreenIfConsented = useScreen,
                            continueVoiceTurn = _twoWayVoiceActive.value
                        )
                    }
                    onTranscriptRouted(spoken)
                }
            },
            onError = { err ->
                _toastBanner.value = err
                _orbState.value = CompanionOrbState.WARNING
                if (fromTwoWayLoop && _twoWayVoiceActive.value) {
                    _twoWayVoiceActive.value = false
                }
            }
        )
    }

    fun toggleTwoWayVoiceConversation(enable: Boolean) {
        _twoWayVoiceActive.value = enable
        viewModelScope.launch { preferencesManager.setContinuousVoice(enable) }
        if (enable) {
            startVoiceTurn(fromTwoWayLoop = false)
        } else {
            voiceEngine.stopListening()
            voiceEngine.stopSpeaking()
        }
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

    // --- Screen Understanding (Official Android MediaProjection) ---
    fun setScreenUploadConsent(consented: Boolean) {
        _screenUploadConsent.value = consented
    }

    fun onScreenCapturePermissionResult(resultCode: Int, data: Intent?) {
        if (resultCode != Activity.RESULT_OK || data == null) {
            _toastBanner.value = "স্ক্রিন শেয়ারিং অনুমতি বাতিল করা হয়েছে।"
            _screenUploadConsent.value = false
            return
        }
        val startIntent = Intent(appContext, ScreenCaptureService::class.java).apply {
            action = ScreenCaptureService.ACTION_START
            putExtra(ScreenCaptureService.EXTRA_RESULT_CODE, resultCode)
            putExtra(ScreenCaptureService.EXTRA_PROJECTION_DATA, data)
        }
        ContextCompat.startForegroundService(appContext, startIntent)
        _screenUploadConsent.value = true
        _toastBanner.value = "স্ক্রিন শেয়ারিং চালু হয়েছে। শুধুমাত্র আপনার প্রশ্নেই স্ক্রিন বিশ্লেষণ হবে।"
        viewModelScope.launch {
            repository.logActivity("Screen", "Started Screen Sharing", "success", "MediaProjection foreground session active")
        }
    }

    fun stopScreenSharing() {
        _screenUploadConsent.value = false
        _lastScreenPreview.value = null
        _screenAnalysisState.value = ActionUiState.Idle
        appContext.stopService(Intent(appContext, ScreenCaptureService::class.java))
        CompanionServiceBus.setScreenSharingActive(false)
        _toastBanner.value = "স্ক্রিন শেয়ারিং তাৎক্ষণিকভাবে বন্ধ করা হয়েছে।"
    }

    fun refreshScreenPreviewSnapshot() {
        val frame = CompanionServiceBus.getLatestScreenFrameCopy()
        _lastScreenPreview.value = frame
        if (frame == null) {
            _toastBanner.value = "স্ক্রিন ফ্রেম এখনো প্রস্তুত হয়নি—কয়েক সেকেন্ড অপেক্ষা করুন।"
        }
    }

    fun analyzeSharedScreen(question: String) {
        if (!screenSharingActive.value) {
            _screenAnalysisState.value = ActionUiState.Error("আগে অফিসিয়াল Android অনুমতি দিয়ে Screen Sharing চালু করুন।")
            return
        }
        if (!_screenUploadConsent.value) {
            _screenAnalysisState.value = ActionUiState.Error("স্ক্রিন পাঠানোর আগে আপনার সম্মতি (Consent) প্রয়োজন।")
            return
        }
        val frame = CompanionServiceBus.getLatestScreenFrameCopy()
        if (frame == null) {
            _screenAnalysisState.value = ActionUiState.Error("কোনো স্ক্রিন ফ্রেম পাওয়া যায়নি। আবার চেষ্টা করুন।")
            return
        }
        _lastScreenPreview.value = frame
        viewModelScope.launch {
            _orbState.value = CompanionOrbState.THINKING
            _screenAnalysisState.value = ActionUiState.Loading
            try {
                val raw = aiBrain.analyzeScreenContent(frame, question, settings.value.languageCode)
                val parsed = BengaliVoiceEngine.parseEmotionAndCleanText(raw)
                val reply = parsed.cleanText.ifBlank { raw }
                _screenAnalysisState.value = ActionUiState.Success(reply)
                _orbState.value = CompanionOrbState.IDLE
                repository.logActivity("Screen", "Analyzed Shared Screen", "success", question.ifBlank { "Screen guidance" }.take(120))
                if (settings.value.autoSpeakReplies && !settings.value.quietHoursEnabled && !settings.value.voiceMuted) {
                    voiceEngine.speak(reply, parsed.emotion)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _orbState.value = CompanionOrbState.ERROR
                _screenAnalysisState.value = ActionUiState.Error(formatFriendlyAiError(e))
            }
        }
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
                _agentPlanState.value = ActionUiState.Error(formatFriendlyAiError(e))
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
                _imageGenState.value = ActionUiState.Error(formatFriendlyAiError(e))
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
                _editorAiState.value = ActionUiState.Error(formatFriendlyAiError(e))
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
                _videoNarrationScript.value = ActionUiState.Error(formatFriendlyAiError(e))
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
                _youtubeGenState.value = ActionUiState.Error(formatFriendlyAiError(e))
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
                val q = question.ifBlank { "এই ছবির সমস্ত লেখা (OCR) বের করো এবং ছবিতে কী আছে তা সহজ বাংলায় বুঝিয়ে বলো।" }
                val res = aiBrain.analyzeImageMultimodal(bitmap, q)
                _visionState.value = ActionUiState.Success(res)
                _orbState.value = CompanionOrbState.IDLE
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _orbState.value = CompanionOrbState.ERROR
                _visionState.value = ActionUiState.Error(formatFriendlyAiError(e))
            }
        }
    }

    fun runResearchQuery(query: String) {
        if (query.isBlank()) return
        viewModelScope.launch {
            _orbState.value = CompanionOrbState.THINKING
            _researchState.value = ActionUiState.Loading
            try {
                val searchOn = settings.value.onlineSearchEnabled
                val answer = aiBrain.generateQuickText(
                    prompt = """
                    Provide a clear, structured brief for: "$query".
                    Language: ${settings.value.languageCode} (default natural Bangladeshi Bengali).
                    Explain complex ideas in simple Bengali and separate verified facts from assumptions.
                    """.trimIndent(),
                    useSearch = searchOn
                )
                _researchState.value = ActionUiState.Success(answer)
                _orbState.value = CompanionOrbState.IDLE
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _orbState.value = CompanionOrbState.ERROR
                _researchState.value = ActionUiState.Error(formatFriendlyAiError(e))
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

    fun setVoiceVolume(volume: Float) {
        viewModelScope.launch { preferencesManager.setVoiceVolume(volume) }
    }

    fun setVoiceMuted(muted: Boolean) {
        viewModelScope.launch {
            preferencesManager.setVoiceMuted(muted)
            if (muted) voiceEngine.stopSpeaking()
        }
    }

    fun setSelectedTtsVoiceName(voiceName: String) {
        viewModelScope.launch { preferencesManager.setSelectedTtsVoiceName(voiceName) }
    }

    fun setPermanentVoiceIdentity(identity: String) {
        viewModelScope.launch { preferencesManager.setPermanentVoiceIdentity(identity) }
    }

    fun setEmotionIntensity(intensity: Float) {
        viewModelScope.launch { preferencesManager.setEmotionIntensity(intensity) }
    }

    fun setUseCloudEmotionalTts(enabled: Boolean) {
        viewModelScope.launch { preferencesManager.setUseCloudEmotionalTts(enabled) }
    }

    fun setAutoGreetOnLaunch(enabled: Boolean) {
        viewModelScope.launch { preferencesManager.setAutoGreetOnLaunch(enabled) }
    }

    fun setEmotionMode(mode: String) {
        viewModelScope.launch { preferencesManager.setEmotionMode(mode) }
    }

    fun setOnlineSearchEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesManager.setOnlineSearchEnabled(enabled) }
    }

    fun setContinuousVoice(enabled: Boolean) {
        _twoWayVoiceActive.value = enabled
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

    fun setWakeWordEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesManager.setWakeWordEnabled(enabled) }
    }

    fun setCallAnnouncementEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesManager.setCallAnnouncementEnabled(enabled) }
    }

    fun setCallAnnouncementMuted(muted: Boolean) {
        viewModelScope.launch { preferencesManager.setCallAnnouncementMuted(muted) }
    }

    fun setPerformanceMode(mode: String) {
        viewModelScope.launch { preferencesManager.setPerformanceMode(mode) }
    }

    fun clearNotificationsBuffer() {
        CompanionServiceBus.clearNotifications()
    }

    fun readNotificationAloud(n: CapturedNotification) {
        if (settings.value.privacyMode) {
            _toastBanner.value = "প্রাইভেসি মোড চালু আছে: নোটিফিকেশন পড়া বন্ধ রাখা হয়েছে।"
            return
        }
        voiceEngine.speak("${n.appName} থেকে ${n.title} বলেছেন: ${n.text}", VoiceEmotion.NORMAL)
    }

    override fun onCleared() {
        super.onCleared()
        // Do not tear down shared MayaCompanionBridge voiceEngine so background/floating services stay alive
        voiceEngine.stopListening()
    }

    companion object {
        fun provideFactory(
            application: Application,
            databaseId: String,
            currentUserId: String,
            userDisplayName: String
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                MayaCompanionBridge.ensureInitialized(application)
                val db = FirebaseFirestore.getInstance(databaseId)
                JeetMainViewModel(
                    appContext = application.applicationContext,
                    currentUserId = currentUserId,
                    userDisplayName = userDisplayName,
                    repository = JeetRepository(db),
                    localDb = AppDatabase.getInstance(application),
                    preferencesManager = PreferencesManager(application),
                    voiceEngine = MayaCompanionBridge.voiceEngine(application),
                    aiBrain = MayaCompanionBridge.aiBrain(application)
                )
            }
        }
    }
}
