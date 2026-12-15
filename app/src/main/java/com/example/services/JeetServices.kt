package com.example.services

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class CapturedNotification(
    val key: String,
    val appName: String,
    val packageName: String,
    val title: String,
    val text: String,
    val timestampMillis: Long,
    val priority: String
)

object CompanionServiceBus {
    private val _notifications = MutableStateFlow<List<CapturedNotification>>(emptyList())
    val notifications: StateFlow<List<CapturedNotification>> = _notifications.asStateFlow()

    private val _accessibilityActive = MutableStateFlow(false)
    val accessibilityActive: StateFlow<Boolean> = _accessibilityActive.asStateFlow()

    private val _activeWindowPackage = MutableStateFlow("None")
    val activeWindowPackage: StateFlow<String> = _activeWindowPackage.asStateFlow()

    private val _floatingOverlayRunning = MutableStateFlow(false)
    val floatingOverlayRunning: StateFlow<Boolean> = _floatingOverlayRunning.asStateFlow()

    private val _voiceServiceRunning = MutableStateFlow(false)
    val voiceServiceRunning: StateFlow<Boolean> = _voiceServiceRunning.asStateFlow()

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
}

class JeetNotificationListenerService : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        if (sbn.packageName == packageName) return
        val extras = sbn.notification?.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        if (title.isBlank() && text.isBlank()) return

        val appLabel = try {
            val info = packageManager.getApplicationInfo(sbn.packageName, 0)
            packageManager.getApplicationLabel(info).toString()
        } catch (_: Exception) {
            sbn.packageName
        }

        val priority = when {
            sbn.notification.category == Notification.CATEGORY_MESSAGE ||
                sbn.notification.category == Notification.CATEGORY_CALL -> "High"
            sbn.notification.flags and Notification.FLAG_ONGOING_EVENT != 0 -> "Low"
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

class FloatingCompanionService : Service() {
    private var windowManager: WindowManager? = null
    private var floatingView: View? = null

    override fun onBind(intent: Intent?): IBinder? = null

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreate() {
        super.onCreate()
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
            y = 240
        }

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(18, 12, 18, 12)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 60f
                setColor(Color.parseColor("#E60A1120"))
                setStroke(3, Color.parseColor("#00F0FF"))
            }
        }

        val avatarIcon = ImageView(this).apply {
            setImageResource(R.mipmap.ic_launcher_round)
            layoutParams = LinearLayout.LayoutParams(84, 84)
        }

        val label = TextView(this).apply {
            text = " JEET"
            setTextColor(Color.parseColor("#00F0FF"))
            textSize = 13f
        }

        val closeBtn = TextView(this).apply {
            text = "  ✕"
            setTextColor(Color.parseColor("#FF4D6D"))
            textSize = 14f
            setPadding(12, 4, 4, 4)
            setOnClickListener { stopSelf() }
        }

        container.addView(avatarIcon)
        container.addView(label)
        container.addView(closeBtn)

        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f

        container.setOnTouchListener { _, event ->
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
                    windowManager?.updateViewLayout(container, params)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    val moved = kotlin.math.abs(event.rawX - initialTouchX) +
                        kotlin.math.abs(event.rawY - initialTouchY)
                    if (moved < 15f) {
                        val launchIntent = Intent(this, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                        }
                        startActivity(launchIntent)
                    }
                    true
                }
                else -> false
            }
        }

        floatingView = container
        try {
            windowManager?.addView(container, params)
            CompanionServiceBus.setFloatingRunning(true)
        } catch (_: Exception) {
            stopSelf()
        }
    }

    private fun startForegroundWithNotification() {
        val channelId = "jeet_floating_channel"
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(
                NotificationChannel(channelId, "Floating AI Companion", NotificationManager.IMPORTANCE_LOW)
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
            .setContentTitle("Jeet AI Floating Orb Active")
            .setContentText("Tap orb to open Jeet AI Ultra")
            .setContentIntent(openPending)
            .addAction(0, "Close Orb", stopPending)
            .setOngoing(true)
            .build()
        startForeground(101, notification)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        floatingView?.let {
            try {
                windowManager?.removeView(it)
            } catch (_: Exception) {
            }
        }
        floatingView = null
        CompanionServiceBus.setFloatingRunning(false)
    }

    companion object {
        const val ACTION_STOP = "com.example.services.ACTION_STOP_FLOATING"
    }
}

class VoiceCompanionService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val channelId = "jeet_voice_channel"
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(
                NotificationChannel(channelId, "Voice Companion Active", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val stopIntent = Intent(this, VoiceCompanionService::class.java).apply { action = ACTION_STOP }
        val stopPending = PendingIntent.getService(
            this, 20, stopIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.mipmap.ic_launcher_round)
            .setContentTitle("Jeet AI Voice Companion")
            .setContentText("Foreground microphone session active per user request")
            .addAction(0, "Stop Voice", stopPending)
            .setOngoing(true)
            .build()
        startForeground(102, notification)
        CompanionServiceBus.setVoiceServiceRunning(true)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        CompanionServiceBus.setVoiceServiceRunning(false)
    }

    companion object {
        const val ACTION_STOP = "com.example.services.ACTION_STOP_VOICE"
    }
}
