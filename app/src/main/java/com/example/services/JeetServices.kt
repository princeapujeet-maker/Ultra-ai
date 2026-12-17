package com.example.services

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Outline
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.telephony.PhoneStateListener
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import android.util.DisplayMetrics
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.ai.JeetAiBrain
import com.example.ai.MayaAiRouter
import com.example.ai.local.LocalModelManager
import com.example.ai.local.LocalQwenEngine
import com.example.ai.providers.ProviderHealthTracker
import com.example.automation.PendingConfirmationAction
import com.example.automation.PersonalTaskRouter
import com.example.automation.PhoneAutomationEngine
import com.example.automation.TaskRouteResult
import com.example.core.NetworkMonitor
import com.example.data.local.AppDatabase
import com.example.data.local.LocalAppSettings
import com.example.data.local.LocalChatEntity
import com.example.data.local.PreferencesManager
import com.example.security.EncryptedKeyVault
import com.example.voice.BengaliVoiceEngine
import com.example.voice.VoiceEmotion
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicReference

private const val TAG = "JeetServices"

data class CapturedNotification(
    val key: String,
    val appName: String,
    val packageName: String,
    val title: String,
    val text: String,
    val timestampMillis: Long,
    val priority: String
)

data class IncomingCallAnnouncement(
    val callerLabel: String,
    val sourceApp: String,
    val timestampMillis: Long
)

object CompanionServiceBus {
    private val _notifications = MutableStateFlow<List<CapturedNotification>>(emptyList())
    val notifications: StateFlow<List<CapturedNotification>> = _notifications.asStateFlow()

    private val _lastIncomingCall = MutableStateFlow<IncomingCallAnnouncement?>(null)
    val lastIncomingCall: StateFlow<IncomingCallAnnouncement?> = _lastIncomingCall.asStateFlow()

    private val _accessibilityActive = MutableStateFlow(false)
    val accessibilityActive: StateFlow<Boolean> = _accessibilityActive.asStateFlow()

    private val _activeWindowPackage = MutableStateFlow("কোনোটিই নয়")
    val activeWindowPackage: StateFlow<String> = _activeWindowPackage.asStateFlow()

    private val _floatingOverlayRunning = MutableStateFlow(false)
    val floatingOverlayRunning: StateFlow<Boolean> = _floatingOverlayRunning.asStateFlow()

    private val _voiceServiceRunning = MutableStateFlow(false)
    val voiceServiceRunning: StateFlow<Boolean> = _voiceServiceRunning.asStateFlow()

    private val _wakeWordListening = MutableStateFlow(false)
    val wakeWordListening: StateFlow<Boolean> = _wakeWordListening.asStateFlow()

    private val _foregroundVoiceActive = MutableStateFlow(false)
    val foregroundVoiceActive: StateFlow<Boolean> = _foregroundVoiceActive.asStateFlow()

    private val _screenSharingActive = MutableStateFlow(false)
    val screenSharingActive: StateFlow<Boolean> = _screenSharingActive.asStateFlow()

    private val _screenCaptureError = MutableStateFlow<String?>(null)
    val screenCaptureError: StateFlow<String?> = _screenCaptureError.asStateFlow()

    private val latestScreenBitmapRef = AtomicReference<Bitmap?>(null)

    var accessibilityServiceInstance: JeetAccessibilityService? = null

    fun pushNotification(item: CapturedNotification) {
        val updated = (listOf(item) + _notifications.value.filterNot { it.key == item.key }).take(40)
        _notifications.value = updated
    }

    fun removeNotification(key: String) {
        _notifications.value = _notifications.value.filterNot { it.key == key }
    }

    fun clearNotifications() {
        _notifications.value = emptyList()
    }

    fun setLastIncomingCall(announcement: IncomingCallAnnouncement?) {
        _lastIncomingCall.value = announcement
    }

    fun setAccessibilityState(active: Boolean, pkg: String? = null) {
        _accessibilityActive.value = active
        if (pkg != null) _activeWindowPackage.value = pkg
    }

    fun setFloatingRunning(running: Boolean) {
        _floatingOverlayRunning.value = running
    }

    fun setVoiceServiceRunning(running: Boolean) {
        _voiceServiceRunning.value = running
    }

    fun setWakeWordListening(listening: Boolean) {
        _wakeWordListening.value = listening
    }

    fun setForegroundVoiceActive(active: Boolean) {
        _foregroundVoiceActive.value = active
    }

    fun setScreenSharingActive(active: Boolean, error: String? = null) {
        _screenSharingActive.value = active
        _screenCaptureError.value = error
        if (!active) {
            latestScreenBitmapRef.set(null)
        }
    }

    fun updateLatestScreenFrame(bitmap: Bitmap) {
        latestScreenBitmapRef.set(bitmap)
    }

    fun getLatestScreenFrameCopy(): Bitmap? {
        val current = latestScreenBitmapRef.get() ?: return null
        return try {
            if (!current.isRecycled) current.copy(Bitmap.Config.ARGB_8888, false) else null
        } catch (_: Exception) {
            null
        }
    }
}

/**
 * Shared application-level companion bridge so MainActivity, FloatingCompanionService,
 * VoiceCompanionService, and incoming-call announcements all share one permanent Maya voice
 * and online/offline brain without leaking Activity contexts.
 */
object MayaCompanionBridge {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    @Volatile
    private var initialized = false

    @Volatile
    private var voiceEngineInstance: BengaliVoiceEngine? = null

    @Volatile
    private var aiBrainInstance: JeetAiBrain? = null

    @Volatile
    private var networkMonitorInstance: NetworkMonitor? = null

    @Volatile
    private var preferencesManagerInstance: PreferencesManager? = null

    @Volatile
    private var localDbInstance: AppDatabase? = null

    @Volatile
    private var keyVaultInstance: EncryptedKeyVault? = null

    @Volatile
    private var healthTrackerInstance: ProviderHealthTracker? = null

    @Volatile
    private var localModelManagerInstance: LocalModelManager? = null

    @Volatile
    private var localQwenEngineInstance: LocalQwenEngine? = null

    @Volatile
    private var aiRouterInstance: MayaAiRouter? = null

    private val _currentSettings = MutableStateFlow(LocalAppSettings())
    val currentSettings: StateFlow<LocalAppSettings> = _currentSettings.asStateFlow()

    private val _isOnline = MutableStateFlow(true)
    val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    @Volatile
    private var lastCallSignature = ""

    @Volatile
    private var lastCallAnnounceTime = 0L

    @Volatile
    private var lastNotificationCallHandledAt = 0L

    @Synchronized
    fun ensureInitialized(context: Context) {
        if (initialized) return
        val appCtx = context.applicationContext
        val prefs = PreferencesManager(appCtx)
        val voice = BengaliVoiceEngine(appCtx)
        val brain = JeetAiBrain()
        val net = NetworkMonitor(appCtx).also { it.start() }
        val db = AppDatabase.getInstance(appCtx)
        val vault = EncryptedKeyVault(appCtx).apply {
            runCatching { setActiveUser(Firebase.auth.currentUser?.uid ?: "anonymous") }
        }
        val tracker = ProviderHealthTracker(db.providerUsageDao())
        val modelMgr = LocalModelManager(appCtx)
        val qwenEngine = LocalQwenEngine(modelMgr)
        val router = MayaAiRouter(
            firebaseDelegate = brain,
            keyVault = vault,
            healthTracker = tracker,
            localQwenEngine = qwenEngine,
            isOnlineCheck = { _isOnline.value },
            settingsProvider = { _currentSettings.value }
        )

        preferencesManagerInstance = prefs
        voiceEngineInstance = voice
        aiBrainInstance = brain
        networkMonitorInstance = net
        localDbInstance = db
        keyVaultInstance = vault
        healthTrackerInstance = tracker
        localModelManagerInstance = modelMgr
        localQwenEngineInstance = qwenEngine
        aiRouterInstance = router
        initialized = true

        scope.launch {
            net.isOnline.collect { online ->
                _isOnline.value = online
                voice.setOnlineMode(online)
            }
        }
        scope.launch {
            prefs.settingsFlow.collect { s ->
                _currentSettings.value = s
                voice.configureVoice(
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
                router.refreshConfigurationHealth()
            }
        }
    }

    fun voiceEngine(context: Context): BengaliVoiceEngine {
        ensureInitialized(context)
        return voiceEngineInstance!!
    }

    fun aiBrain(context: Context): JeetAiBrain {
        ensureInitialized(context)
        return aiBrainInstance!!
    }

    fun networkMonitor(context: Context): NetworkMonitor {
        ensureInitialized(context)
        return networkMonitorInstance!!
    }

    fun keyVault(context: Context): EncryptedKeyVault {
        ensureInitialized(context)
        return keyVaultInstance!!
    }

    fun healthTracker(context: Context): ProviderHealthTracker {
        ensureInitialized(context)
        return healthTrackerInstance!!
    }

    fun localModelManager(context: Context): LocalModelManager {
        ensureInitialized(context)
        return localModelManagerInstance!!
    }

    fun localQwenEngine(context: Context): LocalQwenEngine {
        ensureInitialized(context)
        return localQwenEngineInstance!!
    }

    fun aiRouter(context: Context): MayaAiRouter {
        ensureInitialized(context)
        return aiRouterInstance!!
    }

    fun announceIncomingCallFromNotification(context: Context, callerName: String?, sourceAppLabel: String?) {
        ensureInitialized(context)
        lastNotificationCallHandledAt = System.currentTimeMillis()
        announceIncomingCallInternal(context, callerName, sourceAppLabel)
    }

    fun maybeAnnounceGenericCallFallback(context: Context) {
        ensureInitialized(context)
        scope.launch {
            delay(2_200L)
            val now = System.currentTimeMillis()
            if (now - lastNotificationCallHandledAt < 10_000L) return@launch
            announceIncomingCallInternal(context, callerName = null, sourceAppLabel = "ফোন")
        }
    }

    private fun announceIncomingCallInternal(context: Context, callerName: String?, sourceAppLabel: String?) {
        val s = _currentSettings.value
        if (!s.callAnnouncementEnabled || s.callAnnouncementMuted || s.privacyMode || s.quietHoursEnabled || s.voiceMuted) {
            return
        }
        val cleanCaller = callerName?.trim().orEmpty()
        val sig = "$cleanCaller|${sourceAppLabel.orEmpty()}"
        val now = System.currentTimeMillis()
        if (sig == lastCallSignature && (now - lastCallAnnounceTime) < 12_000L) {
            return
        }
        lastCallSignature = sig
        lastCallAnnounceTime = now

        val displayCaller = cleanCaller.ifBlank { "অজানা নম্বর" }
        CompanionServiceBus.setLastIncomingCall(
            IncomingCallAnnouncement(
                callerLabel = displayCaller,
                sourceApp = sourceAppLabel ?: "ফোন",
                timestampMillis = now
            )
        )

        val announcement = when {
            cleanCaller.isNotBlank() && !sourceAppLabel.isNullOrBlank() &&
                (sourceAppLabel.contains("WhatsApp", true) || sourceAppLabel.contains("Messenger", true)) ->
                "বেবি, তোমার $sourceAppLabel-এ $cleanCaller কল করছে।"
            cleanCaller.isNotBlank() ->
                "বেবি, তোমার ফোনে $cleanCaller কল করছে।"
            else ->
                "বেবি, তোমার ফোনে একটি কল আসছে।"
        }
        voiceEngine(context).speak(announcement, emotionOverride = VoiceEmotion.CARING)
    }

    fun executeConfirmedAction(context: Context, action: PendingConfirmationAction): String {
        return when (action) {
            is PendingConfirmationAction.SmsDraft -> {
                val ok = PhoneAutomationEngine.openSmsComposer(context, action.phoneOrBlank, action.messageBody)
                if (ok) "বেবি, মেসেজ অ্যাপ খুলে দিয়েছি। সেন্ড বাটনে চাপলেই চলে যাবে!" else "মেসেজ অ্যাপ খোলা যায়নি বেবি।"
            }
            is PendingConfirmationAction.SocialPostDraft -> {
                val ok = PhoneAutomationEngine.shareTextDraft(context, action.contentText, action.targetPackage)
                if (ok) "বেবি, ${action.platformLabel}-এর ড্রাফট খুলে দিয়েছি!" else "শেয়ার অ্যাপ খোলা যায়নি বেবি।"
            }
            is PendingConfirmationAction.EmailDraft -> {
                val ok = PhoneAutomationEngine.openEmailComposer(context, action.toEmail, action.subject, action.body)
                if (ok) "বেবি, ইমেইল অ্যাপ খুলে দিয়েছি!" else "ইমেইল অ্যাপ পাওয়া যায়নি বেবি।"
            }
            is PendingConfirmationAction.DialCallDraft -> {
                val ok = PhoneAutomationEngine.openDialer(context, action.phoneNumber)
                if (ok) "বেবি, ডায়ালার খুলে দিয়েছি।" else "ডায়ালার খোলা যায়নি বেবি।"
            }
            is PendingConfirmationAction.SetAlarmDraft -> {
                val ok = PhoneAutomationEngine.createAlarm(context, action.hour, action.minute, action.label)
                if (ok) "বেবি, তোমার জন্য অ্যালার্ম সেট করে দিয়েছি!" else "অ্যালার্ম অ্যাপ খোলা যায়নি বেবি।"
            }
        }
    }

    fun runOverlayQuery(
        context: Context,
        prompt: String,
        onReplyUpdate: (String) -> Unit,
        onConfirmationRequested: (PendingConfirmationAction) -> Unit
    ): Job {
        ensureInitialized(context)
        val voice = voiceEngineInstance!!
        val router = aiRouterInstance!!
        val qwenEngine = localQwenEngineInstance!!
        val db = localDbInstance!!
        val settings = _currentSettings.value
        val activeUid = runCatching { Firebase.auth.currentUser?.uid }.getOrNull() ?: "anonymous"
        keyVaultInstance?.setActiveUser(activeUid)

        return scope.launch {
            runCatching {
                db.localChatDao().insert(
                    LocalChatEntity(
                        userId = activeUid,
                        role = "user",
                        content = prompt.trim(),
                        agentTag = "overlay",
                        language = settings.languageCode,
                        providerId = "user"
                    )
                )
            }
            val allowOfflineAi = settings.hybridMode != "ONLINE_ONLY" && qwenEngine.isModelReadyToInfer()
            val routed = PersonalTaskRouter.routeUserCommand(
                context = context,
                rawInput = prompt,
                isOnline = _isOnline.value,
                allowOfflineAiFallback = allowOfflineAi
            )
            when (routed) {
                is TaskRouteResult.HandledImmediately -> {
                    onReplyUpdate(routed.replyBn)
                    runCatching {
                        db.localChatDao().insert(
                            LocalChatEntity(
                                userId = activeUid,
                                role = "model",
                                content = routed.replyBn,
                                agentTag = routed.agentTag,
                                language = settings.languageCode,
                                providerId = "local_task_router"
                            )
                        )
                    }
                    if (settings.autoSpeakReplies && !settings.voiceMuted && !settings.quietHoursEnabled) {
                        voice.speak(routed.replyBn, emotionOverride = routed.emotion)
                    }
                }
                is TaskRouteResult.NeedsConfirmation -> {
                    onReplyUpdate(routed.replyBn)
                    onConfirmationRequested(routed.action)
                    if (settings.autoSpeakReplies && !settings.voiceMuted && !settings.quietHoursEnabled) {
                        voice.speak(routed.replyBn, emotionOverride = routed.emotion)
                    }
                }
                is TaskRouteResult.PassToCloudAi -> {
                    onReplyUpdate("মায়াবতী ভাবছে...")
                    try {
                        var rawLatest = ""
                        var usedProviderId = ""
                        router.streamChat(
                            userMessage = routed.originalPrompt,
                            historyMessages = emptyList(),
                            memoryContext = emptyList(),
                            languageCode = settings.languageCode,
                            onlineSearchEnabled = settings.onlineSearchEnabled && _isOnline.value,
                            onProviderUsed = { usedProviderId = it.id }
                        ).collect { acc ->
                            rawLatest = acc
                            val visible = BengaliVoiceEngine.stripStreamingEmotionPrefix(acc)
                            if (visible.isNotEmpty()) {
                                onReplyUpdate(visible)
                            }
                        }
                        val parsed = BengaliVoiceEngine.parseEmotionAndCleanText(rawLatest)
                        val reply = parsed.cleanText.ifBlank { "বেবি, উত্তর পাওয়া যায়নি—আবার বলবে?" }
                        onReplyUpdate(reply)
                        runCatching {
                            db.localChatDao().insert(
                                LocalChatEntity(
                                    userId = activeUid,
                                    role = "model",
                                    content = reply,
                                    agentTag = "overlay",
                                    language = settings.languageCode,
                                    providerId = usedProviderId
                                )
                            )
                        }
                        if (settings.autoSpeakReplies && !settings.voiceMuted && !settings.quietHoursEnabled) {
                            voice.speak(reply, emotionOverride = parsed.emotion)
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        val errMsg = "বেবি, এই মুহূর্তে উত্তর আনতে সমস্যা হচ্ছে: ${e.localizedMessage ?: "API বা অফলাইন মডেল যাচাই করো"}"
                        onReplyUpdate(errMsg)
                    }
                }
            }
        }
    }
}

class JeetNotificationListenerService : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        if (sbn.packageName == packageName) return
        val notif = sbn.notification ?: return
        val extras = notif.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        if (title.isBlank() && text.isBlank()) return

        val appLabel = try {
            val info = packageManager.getApplicationInfo(sbn.packageName, 0)
            packageManager.getApplicationLabel(info).toString()
        } catch (_: Exception) {
            sbn.packageName
        }

        val isCallCategory = notif.category == Notification.CATEGORY_CALL
        val lowerText = "$title $text".lowercase()
        val isIncomingCall = (isCallCategory ||
            sbn.packageName.contains("dialer", true) ||
            sbn.packageName.contains("telecom", true) ||
            sbn.packageName == "com.whatsapp" ||
            sbn.packageName == "com.facebook.orca") &&
            listOf("incoming", "calling", "কল", "রিন", "call", "voice call", "video call").any { it in lowerText } &&
            listOf("ongoing call", "in progress", "missed", "মিসড").none { it in lowerText }

        if (isIncomingCall) {
            val callerGuess = title.ifBlank { text }.take(60)
            MayaCompanionBridge.announceIncomingCallFromNotification(
                context = applicationContext,
                callerName = callerGuess,
                sourceAppLabel = appLabel
            )
        }

        val priority = when {
            notif.category == Notification.CATEGORY_MESSAGE || isCallCategory -> "High"
            notif.flags and Notification.FLAG_ONGOING_EVENT != 0 -> "Low"
            else -> "Normal"
        }

        CompanionServiceBus.pushNotification(
            CapturedNotification(
                key = sbn.key,
                appName = appLabel,
                packageName = sbn.packageName,
                title = title,
                text = text,
                timestampMillis = sbn.postTime,
                priority = priority
            )
        )
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        sbn?.let { CompanionServiceBus.removeNotification(it.key) }
    }
}

class JeetAccessibilityService : AccessibilityService() {
    override fun onServiceConnected() {
        super.onServiceConnected()
        CompanionServiceBus.accessibilityServiceInstance = this
        CompanionServiceBus.setAccessibilityState(true)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pkg = event?.packageName?.toString()
        if (!pkg.isNullOrBlank()) {
            CompanionServiceBus.setAccessibilityState(true, pkg)
        }
    }

    override fun onInterrupt() {
        CompanionServiceBus.setAccessibilityState(false)
    }

    override fun onDestroy() {
        super.onDestroy()
        CompanionServiceBus.accessibilityServiceInstance = null
        CompanionServiceBus.setAccessibilityState(false)
    }

    fun triggerGlobalActionSafe(action: Int): Boolean = performGlobalAction(action)
}

/**
 * Floating All-App Overlay Assistant (works over Facebook, Messenger, YouTube, Chrome, WhatsApp, etc.).
 * Features a movable circular Maya bubble AND an expandable in-overlay chat + Bengali voice panel
 * usable without leaving the foreground app.
 */
class FloatingCompanionService : Service() {
    private var windowManager: WindowManager? = null
    private var rootView: View? = null
    private var windowParams: WindowManager.LayoutParams? = null
    private var collapsedBar: LinearLayout? = null
    private var expandedPanel: LinearLayout? = null
    private var replyView: TextView? = null
    private var statusBadge: TextView? = null
    private var inputField: EditText? = null
    private var micButton: Button? = null
    private var confirmBox: LinearLayout? = null
    private var confirmText: TextView? = null

    private var isExpanded = false
    private var pendingConfirmAction: PendingConfirmationAction? = null
    private var activeOverlayJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreate() {
        super.onCreate()
        MayaCompanionBridge.ensureInitialized(this)
        startForegroundWithNotification()
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }

        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = 24
            y = 220
        }
        windowParams = params

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        // --- Collapsed Floating Bubble ---
        val bubble = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(16, 10, 16, 10)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 64f
                setColor(Color.parseColor("#EB0A1120"))
                setStroke(3, Color.parseColor("#00F0FF"))
            }
        }

        val avatarIcon = ImageView(this).apply {
            setImageResource(R.drawable.img_maya_avatar)
            scaleType = ImageView.ScaleType.CENTER_CROP
            layoutParams = LinearLayout.LayoutParams(86, 86)
            clipToOutline = true
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    outline.setOval(0, 0, view.width, view.height)
                }
            }
        }

        val label = TextView(this).apply {
            text = " মায়াবতী"
            setTextColor(Color.parseColor("#00F0FF"))
            textSize = 14f
        }

        val quickMicBtn = TextView(this).apply {
            text = "  🎙"
            textSize = 16f
            setPadding(12, 6, 8, 6)
            setOnClickListener {
                setExpandedMode(true)
                triggerOverlayVoice()
            }
        }

        val closeBtn = TextView(this).apply {
            text = " ✕"
            setTextColor(Color.parseColor("#FF4D6D"))
            textSize = 15f
            setPadding(10, 6, 6, 6)
            setOnClickListener { stopSelf() }
        }

        bubble.addView(avatarIcon)
        bubble.addView(label)
        bubble.addView(quickMicBtn)
        bubble.addView(closeBtn)

        // --- Expanded In-Overlay Chat & Voice Assistant Panel ---
        val widthPx = (resources.displayMetrics.widthPixels * 0.88f).toInt().coerceAtMost(980)
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(24, 20, 24, 20)
            layoutParams = LinearLayout.LayoutParams(widthPx, ViewGroup.LayoutParams.WRAP_CONTENT)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 36f
                setColor(Color.parseColor("#F4090F1D"))
                setStroke(3, Color.parseColor("#00F0FF"))
            }
        }

        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val titleTv = TextView(this).apply {
            text = "মায়াবতী • কুইক অ্যাসিস্ট্যান্ট"
            setTextColor(Color.parseColor("#00F0FF"))
            textSize = 15f
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val statusTv = TextView(this).apply {
            text = if (MayaCompanionBridge.isOnline.value) "অনলাইন" else "অফলাইন"
            setTextColor(Color.parseColor("#00FF9C"))
            textSize = 11f
            setPadding(10, 4, 14, 4)
        }
        statusBadge = statusTv
        val minBtn = TextView(this).apply {
            text = " — "
            setTextColor(Color.WHITE)
            textSize = 18f
            setPadding(12, 4, 12, 4)
            setOnClickListener { setExpandedMode(false) }
        }
        val closePanelBtn = TextView(this).apply {
            text = " ✕"
            setTextColor(Color.parseColor("#FF4D6D"))
            textSize = 16f
            setPadding(10, 4, 4, 4)
            setOnClickListener { stopSelf() }
        }
        headerRow.addView(titleTv)
        headerRow.addView(statusTv)
        headerRow.addView(minBtn)
        headerRow.addView(closePanelBtn)
        panel.addView(headerRow)

        val replyScroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 240).apply {
                topMargin = 12
                bottomMargin = 12
            }
        }
        val replyTv = TextView(this).apply {
            text = "বেবি, মায়াবতী তোমার কথা শুনছে! অন্য অ্যাপ ব্যবহার করতে করতেই এখানে কথা বলো বা মেসেজ লেখো।"
            setTextColor(Color.WHITE)
            textSize = 13.5f
        }
        replyView = replyTv
        replyScroll.addView(replyTv)
        panel.addView(replyScroll)

        // Inline Confirmation Box for SMS/Social/Alarm drafts
        val cBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(14, 12, 14, 12)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 20f
                setColor(Color.parseColor("#2400F0FF"))
                setStroke(2, Color.parseColor("#FFB703"))
            }
        }
        val cText = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 12f
        }
        confirmText = cText
        val cBtnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 8, 0, 0)
        }
        val cApproveBtn = Button(this).apply {
            text = "নিশ্চিত করুন"
            textSize = 11f
            setOnClickListener {
                pendingConfirmAction?.let { act ->
                    val outcome = MayaCompanionBridge.executeConfirmedAction(this@FloatingCompanionService, act)
                    replyView?.text = outcome
                }
                pendingConfirmAction = null
                confirmBox?.visibility = View.GONE
            }
        }
        val cCancelBtn = Button(this).apply {
            text = "বাতিল"
            textSize = 11f
            setOnClickListener {
                pendingConfirmAction = null
                confirmBox?.visibility = View.GONE
                replyView?.text = "বেবি, কাজটি বাতিল করা হয়েছে।"
            }
        }
        cBtnRow.addView(cApproveBtn)
        cBtnRow.addView(cCancelBtn)
        cBox.addView(cText)
        cBox.addView(cBtnRow)
        confirmBox = cBox
        panel.addView(cBox)

        // Input Field + Send
        val inputRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val edit = EditText(this).apply {
            hint = "বেবি, বাংলা বা ইংরেজিতে লেখো..."
            setHintTextColor(Color.parseColor("#88A2C4"))
            setTextColor(Color.WHITE)
            textSize = 13f
            imeOptions = EditorInfo.IME_ACTION_SEND
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 18f
                setColor(Color.parseColor("#18233C"))
                setStroke(2, Color.parseColor("#00FF9C"))
            }
            setPadding(20, 14, 20, 14)
        }
        inputField = edit
        val sendBtn = Button(this).apply {
            text = "পাঠাও"
            textSize = 12f
            setOnClickListener {
                val txt = edit.text.toString().trim()
                if (txt.isNotBlank()) {
                    edit.setText("")
                    dispatchOverlayPrompt(txt)
                }
            }
        }
        inputRow.addView(edit)
        inputRow.addView(sendBtn)
        panel.addView(inputRow)

        // Action Buttons Row (Mic, Stop Voice, Open Full App)
        val actionsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 10, 0, 0)
        }
        val vMicBtn = Button(this).apply {
            text = "🎙 বলুন"
            textSize = 11f
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener { triggerOverlayVoice() }
        }
        micButton = vMicBtn
        val stopVoiceBtn = Button(this).apply {
            text = "⏹ থামুন"
            textSize = 11f
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener {
                activeOverlayJob?.cancel()
                MayaCompanionBridge.voiceEngine(this@FloatingCompanionService).stopListening()
                MayaCompanionBridge.voiceEngine(this@FloatingCompanionService).stopSpeaking()
                statusBadge?.text = "থামানো হয়েছে"
            }
        }
        val fullAppBtn = Button(this).apply {
            text = "মূল অ্যাপ"
            textSize = 11f
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener {
                setExpandedMode(false)
                val launchIntent = Intent(this@FloatingCompanionService, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                }
                startActivity(launchIntent)
            }
        }
        actionsRow.addView(vMicBtn)
        actionsRow.addView(stopVoiceBtn)
        actionsRow.addView(fullAppBtn)
        panel.addView(actionsRow)

        collapsedBar = bubble
        expandedPanel = panel
        root.addView(bubble)
        root.addView(panel)

        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f

        bubble.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = initialX - (event.rawX - initialTouchX).toInt()
                    params.y = initialY + (event.rawY - initialTouchY).toInt()
                    windowManager?.updateViewLayout(root, params)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    val moved = kotlin.math.abs(event.rawX - initialTouchX) +
                        kotlin.math.abs(event.rawY - initialTouchY)
                    if (moved < 15f) {
                        setExpandedMode(true)
                    }
                    true
                }
                else -> false
            }
        }

        rootView = root
        try {
            windowManager?.addView(root, params)
            CompanionServiceBus.setFloatingRunning(true)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to attach floating overlay", e)
            stopSelf()
        }
    }

    private fun setExpandedMode(expand: Boolean) {
        isExpanded = expand
        val params = windowParams ?: return
        val root = rootView ?: return
        if (expand) {
            collapsedBar?.visibility = View.GONE
            expandedPanel?.visibility = View.VISIBLE
            statusBadge?.text = if (MayaCompanionBridge.isOnline.value) "অনলাইন" else "অফলাইন"
            params.flags = params.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv()
        } else {
            expandedPanel?.visibility = View.GONE
            collapsedBar?.visibility = View.VISIBLE
            params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        }
        try {
            windowManager?.updateViewLayout(root, params)
        } catch (_: Exception) {
        }
    }

    private fun triggerOverlayVoice() {
        val voice = MayaCompanionBridge.voiceEngine(this)
        if (voice.isListening.value) {
            voice.stopListening()
            micButton?.text = "🎙 বলুন"
            statusBadge?.text = "প্রস্তুত"
            return
        }
        statusBadge?.text = "শুনছি..."
        micButton?.text = "⏹ শুনছি"
        val lang = MayaCompanionBridge.currentSettings.value.languageCode
        voice.startListening(
            languageCode = lang,
            onResult = { spoken ->
                micButton?.text = "🎙 বলুন"
                statusBadge?.text = if (MayaCompanionBridge.isOnline.value) "অনলাইন" else "অফলাইন"
                replyView?.text = "তুমি: $spoken\n\nমায়াবতী ভাবছে..."
                dispatchOverlayPrompt(spoken)
            },
            onError = { err ->
                micButton?.text = "🎙 বলুন"
                statusBadge?.text = "মাইক ত্রুটি"
                replyView?.text = err
            }
        )
    }

    private fun dispatchOverlayPrompt(prompt: String) {
        activeOverlayJob?.cancel()
        confirmBox?.visibility = View.GONE
        pendingConfirmAction = null
        statusBadge?.text = if (MayaCompanionBridge.isOnline.value) "অনলাইন" else "অফলাইন"
        activeOverlayJob = MayaCompanionBridge.runOverlayQuery(
            context = applicationContext,
            prompt = prompt,
            onReplyUpdate = { reply ->
                replyView?.text = reply
            },
            onConfirmationRequested = { action ->
                pendingConfirmAction = action
                confirmText?.text = "${action.titleBn}\n${action.summaryBn}"
                confirmBox?.visibility = View.VISIBLE
            }
        )
    }

    private fun startForegroundWithNotification() {
        val channelId = "jeet_floating_channel"
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(
                NotificationChannel(channelId, "মায়াবতী ফ্লোটিং অ্যাসিস্ট্যান্ট", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val stopIntent = Intent(this, FloatingCompanionService::class.java).apply { action = ACTION_STOP }
        val stopPending = PendingIntent.getService(
            this, 10, stopIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val openPending = PendingIntent.getActivity(
            this, 11, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.mipmap.ic_launcher_round)
            .setContentTitle("মায়াবতী এআই • ফ্লোটিং অ্যাসিস্ট্যান্ট চালু")
            .setContentText("যেকোনো অ্যাপের উপরে ট্যাপ করে কথা বলুন বা চ্যাট করুন")
            .setContentIntent(openPending)
            .addAction(0, "বন্ধ করুন", stopPending)
            .setOngoing(true)
            .build()
        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else 0
        ServiceCompat.startForeground(this, 101, notification, fgsType)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        activeOverlayJob?.cancel()
        rootView?.let {
            try {
                windowManager?.removeView(it)
            } catch (_: Exception) {
            }
        }
        rootView = null
        CompanionServiceBus.setFloatingRunning(false)
    }

    companion object {
        const val ACTION_STOP = "com.example.services.ACTION_STOP_FLOATING"
    }
}

/**
 * 24-Hour Persistent Companion Foreground Service:
 * - Shows visible active notification with Quick Stop & Open Maya actions
 * - Supports opt-in Wake-Word ("মায়া" / "বেবি") when explicitly enabled by user and Privacy Mode is off
 * - Hooks optional READ_PHONE_STATE incoming call fallback announcement when granted
 */
class VoiceCompanionService : Service() {
    private val serviceHandler = Handler(Looper.getMainLooper())
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var telephonyManager: TelephonyManager? = null
    private var telephonyCallback: Any? = null

    @Suppress("DEPRECATION")
    private var legacyPhoneListener: PhoneStateListener? = null
    private var wakeWordJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        MayaCompanionBridge.ensureInitialized(this)
        startForegroundNotification(wakeWordOn = MayaCompanionBridge.currentSettings.value.wakeWordEnabled)
        CompanionServiceBus.setVoiceServiceRunning(true)
        registerCallStateListenerIfPermitted()
        observeWakeWordPreference()
    }

    private fun startForegroundNotification(wakeWordOn: Boolean) {
        val channelId = "jeet_voice_channel"
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(
                NotificationChannel(channelId, "মায়াবতী ২৪ ঘণ্টা সঙ্গী সার্ভিস", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val stopIntent = Intent(this, VoiceCompanionService::class.java).apply { action = ACTION_STOP }
        val stopPending = PendingIntent.getService(
            this, 20, stopIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val openPending = PendingIntent.getActivity(
            this, 21, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val statusText = if (wakeWordOn) {
            "২৪ ঘণ্টা সক্রিয় • \"মায়াবতী\" বা \"বেবি\" ওয়েক-ওয়ার্ড চালু আছে"
        } else {
            "২৪ ঘণ্টা সঙ্গী ও কল অ্যানাউন্সার সক্রিয় আছে"
        }
        val notification = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.mipmap.ic_launcher_round)
            .setContentTitle("মায়াবতী AI • ২৪ ঘণ্টা সক্রিয়")
            .setContentText(statusText)
            .setContentIntent(openPending)
            .addAction(0, "সার্ভিস বন্ধ করুন", stopPending)
            .setOngoing(true)
            .build()
        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        } else 0
        ServiceCompat.startForeground(this, 102, notification, fgsType)
    }

    private fun registerCallStateListenerIfPermitted() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) {
            return
        }
        try {
            val tm = getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager ?: return
            telephonyManager = tm
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val cb = object : TelephonyCallback(), TelephonyCallback.CallStateListener {
                    override fun onCallStateChanged(state: Int) {
                        if (state == TelephonyManager.CALL_STATE_RINGING) {
                            MayaCompanionBridge.maybeAnnounceGenericCallFallback(applicationContext)
                        }
                    }
                }
                telephonyCallback = cb
                tm.registerTelephonyCallback(mainExecutor, cb)
            } else {
                @Suppress("DEPRECATION")
                val listener = object : PhoneStateListener() {
                    @Deprecated("Deprecated in Java")
                    override fun onCallStateChanged(state: Int, phoneNumber: String?) {
                        if (state == TelephonyManager.CALL_STATE_RINGING) {
                            MayaCompanionBridge.maybeAnnounceGenericCallFallback(applicationContext)
                        }
                    }
                }
                legacyPhoneListener = listener
                @Suppress("DEPRECATION")
                tm.listen(listener, PhoneStateListener.LISTEN_CALL_STATE)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Call state listener registration skipped", e)
        }
    }

    private fun observeWakeWordPreference() {
        serviceScope.launch {
            MayaCompanionBridge.currentSettings.collect { s ->
                startForegroundNotification(wakeWordOn = s.wakeWordEnabled && !s.privacyMode)
                val shouldRunWakeLoop = s.wakeWordEnabled &&
                    !s.privacyMode &&
                    !s.voiceMuted &&
                    ContextCompat.checkSelfPermission(
                        this@VoiceCompanionService,
                        Manifest.permission.RECORD_AUDIO
                    ) == PackageManager.PERMISSION_GRANTED

                if (shouldRunWakeLoop) {
                    startWakeWordLoopIfIdle()
                } else {
                    stopWakeWordLoop()
                }
            }
        }
    }

    private fun startWakeWordLoopIfIdle() {
        if (wakeWordJob?.isActive == true) return
        wakeWordJob = serviceScope.launch {
            CompanionServiceBus.setWakeWordListening(true)
            val voice = MayaCompanionBridge.voiceEngine(this@VoiceCompanionService)
            while (CompanionServiceBus.voiceServiceRunning.value) {
                val s = MayaCompanionBridge.currentSettings.value
                if (!s.wakeWordEnabled || s.privacyMode || s.voiceMuted) break
                if (!CompanionServiceBus.foregroundVoiceActive.value && !voice.isListening.value && !voice.isSpeaking.value) {
                    var completed = false
                    voice.startListening(
                        languageCode = s.languageCode,
                        onResult = { heard ->
                            completed = true
                            val lower = heard.lowercase()
                            val triggered = listOf(
                                "মায়াবতী", "মায়াবতী", "mayaboti",
                                "বেবি", "baby",
                                "মায়া", "মায়া", "maya"
                            ).any { it in lower }
                            if (triggered) {
                                val cleanedCommand = heard
                                    .replace(Regex("(?i)(mayaboti|maya|baby|মায়াবতী|মায়াবতী|মায়া|মায়া|বেবি)[,।\\s]*"), "")
                                    .trim()
                                if (cleanedCommand.length >= 3) {
                                    MayaCompanionBridge.runOverlayQuery(
                                        context = applicationContext,
                                        prompt = cleanedCommand,
                                        onReplyUpdate = {},
                                        onConfirmationRequested = {}
                                    )
                                } else {
                                    voice.speak("বেবি, মায়াবতী তোমার কথা শুনছে! বলো কী করবো?", VoiceEmotion.HAPPINESS)
                                }
                            }
                        },
                        onError = {
                            completed = true
                        }
                    )
                    var waited = 0L
                    while (!completed && waited < 9_000L) {
                        delay(350L)
                        waited += 350L
                    }
                }
                delay(1_800L)
            }
            CompanionServiceBus.setWakeWordListening(false)
        }
    }

    private fun stopWakeWordLoop() {
        wakeWordJob?.cancel()
        wakeWordJob = null
        CompanionServiceBus.setWakeWordListening(false)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        stopWakeWordLoop()
        serviceHandler.removeCallbacksAndMessages(null)
        try {
            val tm = telephonyManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (telephonyCallback as? TelephonyCallback)?.let { tm?.unregisterTelephonyCallback(it) }
            } else {
                @Suppress("DEPRECATION")
                legacyPhoneListener?.let { tm?.listen(it, PhoneStateListener.LISTEN_NONE) }
            }
        } catch (_: Exception) {
        }
        CompanionServiceBus.setVoiceServiceRunning(false)
    }

    companion object {
        const val ACTION_STOP = "com.example.services.ACTION_STOP_VOICE"
    }
}

/**
 * Official Android MediaProjection Foreground Service for user-approved Screen Understanding.
 * Never captures secretly, registers MediaProjection.Callback on Android 14+, and stops immediately on request.
 */
class ScreenCaptureService : Service() {
    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var captureThread: HandlerThread? = null
    private var captureHandler: Handler? = null

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            Log.d(TAG, "MediaProjection stopped by system or user")
            cleanupCaptureResources()
            CompanionServiceBus.setScreenSharingActive(false)
            stopSelf()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startForegroundMediaProjectionNotification()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null || intent.action == ACTION_STOP) {
            cleanupCaptureResources()
            CompanionServiceBus.setScreenSharingActive(false)
            stopSelf()
            return START_NOT_STICKY
        }

        if (intent.action == ACTION_START) {
            startForegroundMediaProjectionNotification()
            val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
            @Suppress("DEPRECATION")
            val projectionData = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(EXTRA_PROJECTION_DATA, Intent::class.java)
            } else {
                intent.getParcelableExtra(EXTRA_PROJECTION_DATA)
            }

            if (resultCode != Activity.RESULT_OK || projectionData == null) {
                CompanionServiceBus.setScreenSharingActive(false, "স্ক্রিন শেয়ারিং অনুমতি পাওয়া যায়নি।")
                stopSelf()
                return START_NOT_STICKY
            }

            startProjection(resultCode, projectionData)
        }
        return START_NOT_STICKY
    }

    private fun startForegroundMediaProjectionNotification() {
        val channelId = "jeet_screen_capture_channel"
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(
                NotificationChannel(channelId, "মায়াবতী স্ক্রিন শেয়ারিং", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val stopIntent = Intent(this, ScreenCaptureService::class.java).apply { action = ACTION_STOP }
        val stopPending = PendingIntent.getService(
            this, 30, stopIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val openPending = PendingIntent.getActivity(
            this, 31, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.mipmap.ic_launcher_round)
            .setContentTitle("মায়াবতী এআই স্ক্রিন শেয়ারিং সক্রিয়")
            .setContentText("শুধুমাত্র তোমার প্রশ্নের সময়ই স্ক্রিন বিশ্লেষণ করা হবে")
            .setContentIntent(openPending)
            .addAction(0, "শেয়ারিং বন্ধ করো", stopPending)
            .setOngoing(true)
            .build()

        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
        } else 0
        ServiceCompat.startForeground(this, 103, notification, fgsType)
    }

    private fun startProjection(resultCode: Int, data: Intent) {
        cleanupCaptureResources()
        try {
            val mgr = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            val projection = mgr.getMediaProjection(resultCode, data)
            if (projection == null) {
                CompanionServiceBus.setScreenSharingActive(false, "MediaProjection সেশন শুরু করা যায়নি।")
                stopSelf()
                return
            }

            val thread = HandlerThread("JeetScreenCaptureThread").apply { start() }
            val handler = Handler(thread.looper)
            captureThread = thread
            captureHandler = handler
            mediaProjection = projection
            projection.registerCallback(projectionCallback, handler)

            val (captureWidth, captureHeight, densityDpi) = resolveCaptureMetrics()
            val reader = ImageReader.newInstance(captureWidth, captureHeight, PixelFormat.RGBA_8888, 2)
            imageReader = reader

            reader.setOnImageAvailableListener({ r ->
                val img = try {
                    r.acquireLatestImage()
                } catch (_: Exception) {
                    null
                } ?: return@setOnImageAvailableListener

                try {
                    val planes = img.planes
                    if (planes.isNotEmpty()) {
                        val buffer = planes[0].buffer
                        val pixelStride = planes[0].pixelStride
                        val rowStride = planes[0].rowStride
                        val rowPadding = rowStride - pixelStride * captureWidth
                        val rawBmp = Bitmap.createBitmap(
                            captureWidth + rowPadding / pixelStride,
                            captureHeight,
                            Bitmap.Config.ARGB_8888
                        )
                        rawBmp.copyPixelsFromBuffer(buffer)
                        val cropped = if (rawBmp.width != captureWidth) {
                            Bitmap.createBitmap(rawBmp, 0, 0, captureWidth, captureHeight).also {
                                rawBmp.recycle()
                            }
                        } else {
                            rawBmp
                        }
                        CompanionServiceBus.updateLatestScreenFrame(cropped)
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Frame capture conversion warning", e)
                } finally {
                    img.close()
                }
            }, handler)

            virtualDisplay = projection.createVirtualDisplay(
                "JeetScreenUnderstand",
                captureWidth,
                captureHeight,
                densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                reader.surface,
                null,
                handler
            )
            CompanionServiceBus.setScreenSharingActive(true, null)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start MediaProjection", e)
            cleanupCaptureResources()
            CompanionServiceBus.setScreenSharingActive(
                false,
                "স্ক্রিন শেয়ারিং ব্যর্থ হয়েছে: ${e.localizedMessage ?: "অনুমতি পাওয়া যায়নি"}"
            )
            stopSelf()
        }
    }

    private fun resolveCaptureMetrics(): Triple<Int, Int, Int> {
        val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val densityDpi = resources.displayMetrics.densityDpi
        val (rawW, rawH) = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = wm.maximumWindowMetrics.bounds
            bounds.width().coerceAtLeast(360) to bounds.height().coerceAtLeast(640)
        } else {
            val dm = DisplayMetrics()
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getMetrics(dm)
            dm.widthPixels.coerceAtLeast(360) to dm.heightPixels.coerceAtLeast(640)
        }
        val maxDim = 1080f
        val scale = if (rawW > maxDim || rawH > maxDim) {
            minOf(maxDim / rawW.toFloat(), maxDim / rawH.toFloat())
        } else 1f
        val w = (rawW * scale).toInt().coerceAtLeast(320)
        val h = (rawH * scale).toInt().coerceAtLeast(320)
        return Triple(w, h, densityDpi)
    }

    private fun cleanupCaptureResources() {
        try {
            virtualDisplay?.release()
        } catch (_: Exception) {
        }
        virtualDisplay = null

        try {
            imageReader?.setOnImageAvailableListener(null, null)
            imageReader?.close()
        } catch (_: Exception) {
        }
        imageReader = null

        try {
            mediaProjection?.unregisterCallback(projectionCallback)
            mediaProjection?.stop()
        } catch (_: Exception) {
        }
        mediaProjection = null

        try {
            captureThread?.quitSafely()
        } catch (_: Exception) {
        }
        captureThread = null
        captureHandler = null
    }

    override fun onDestroy() {
        super.onDestroy()
        cleanupCaptureResources()
        CompanionServiceBus.setScreenSharingActive(false)
    }

    companion object {
        const val ACTION_START = "com.example.services.ACTION_START_SCREEN_CAPTURE"
        const val ACTION_STOP = "com.example.services.ACTION_STOP_SCREEN_CAPTURE"
        const val EXTRA_RESULT_CODE = "extra_result_code"
        const val EXTRA_PROJECTION_DATA = "extra_projection_data"
    }
}
