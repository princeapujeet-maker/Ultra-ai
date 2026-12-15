package com.example.services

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
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.Color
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
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.DisplayMetrics
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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
            .setContentText("বাংলা ভয়েস মোড চালু আছে")
            .addAction(0, "Stop Voice", stopPending)
            .setOngoing(true)
            .build()
        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        } else 0
        ServiceCompat.startForeground(this, 102, notification, fgsType)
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
                NotificationChannel(channelId, "Screen Understanding", NotificationManager.IMPORTANCE_LOW)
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
            .setContentTitle("Jeet AI Screen Sharing Active")
            .setContentText("শুধুমাত্র আপনার প্রশ্নের সময় স্ক্রিন বিশ্লেষণ করা হবে")
            .setContentIntent(openPending)
            .addAction(0, "Stop Sharing", stopPending)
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
                "স্ক্রিন শেয়ারিং ব্যর্থ হয়েছে: ${e.localizedMessage ?: "Permission denied"}"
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
