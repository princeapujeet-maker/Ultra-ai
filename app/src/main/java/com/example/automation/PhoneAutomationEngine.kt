package com.example.automation

import android.Manifest
import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.services.CompanionServiceBus
import java.io.File
import java.io.FileOutputStream

data class PermissionStatusItem(
    val key: String,
    val title: String,
    val rationale: String,
    val granted: Boolean,
    val isSpecialSettings: Boolean
)

data class InstalledAppItem(
    val appName: String,
    val packageName: String
)

data class ContactEntry(
    val name: String,
    val phone: String
)

object PhoneAutomationEngine {

    fun inspectPermissions(context: Context): List<PermissionStatusItem> {
        val micGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val camGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        val notifGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else true
        val contactsGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
        val locGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val overlayGranted = Settings.canDrawOverlays(context)
        val notifListenerGranted = NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
        val accessibilityGranted = CompanionServiceBus.accessibilityActive.value
        val exactAlarmGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager)?.canScheduleExactAlarms() == true
        } else true

        return listOf(
            PermissionStatusItem("mic", "Microphone (RECORD_AUDIO)", "Required for Bengali/English/Hindi voice recognition.", micGranted, false),
            PermissionStatusItem("camera", "Camera (CAMERA)", "Required for live CameraX vision, OCR, and document scan.", camGranted, false),
            PermissionStatusItem("notifications", "Post Notifications", "Required for reminders and foreground voice/overlay status.", notifGranted, false),
            PermissionStatusItem("contacts", "Read Contacts", "Optional: lets Jeet match contact names for SMS/call drafts.", contactsGranted, false),
            PermissionStatusItem("location", "Coarse Location", "Optional: enables city/area-aware context and reminders.", locGranted, false),
            PermissionStatusItem("overlay", "Display Over Other Apps", "Required for movable Floating AI Orb. Does not grant phone control.", overlayGranted, true),
            PermissionStatusItem("notif_listener", "Notification Access", "Optional: allows reading/summarizing incoming notifications when enabled.", notifListenerGranted, true),
            PermissionStatusItem("accessibility", "Accessibility Service", "Optional: enables screen navigation & user-approved automation.", accessibilityGranted, true),
            PermissionStatusItem("exact_alarm", "Alarms & Reminders", "Allows setting exact time alarms via Android AlarmClock.", exactAlarmGranted, true)
        )
    }

    fun listInstalledApps(context: Context): List<InstalledAppItem> {
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) }
        val resolved = pm.queryIntentActivities(mainIntent, 0)
        return resolved.mapNotNull { info ->
            val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
            if (pkg == context.packageName) return@mapNotNull null
            val label = info.loadLabel(pm)?.toString().orEmpty().ifBlank { pkg }
            InstalledAppItem(label, pkg)
        }.distinctBy { it.packageName }.sortedBy { it.appName.lowercase() }
    }

    fun launchApp(context: Context, packageName: String): Boolean {
        val intent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun openSystemSetting(context: Context, action: String): Boolean {
        return try {
            val intent = Intent(action).apply {
                if (action == Settings.ACTION_MANAGE_OVERLAY_PERMISSION ||
                    action == Settings.ACTION_APPLICATION_DETAILS_SETTINGS
                ) {
                    data = Uri.parse("package:${context.packageName}")
                }
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun openUrl(context: Context, rawUrl: String): Boolean {
        val normalized = if (rawUrl.startsWith("http://") || rawUrl.startsWith("https://")) rawUrl else "https://$rawUrl"
        return try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(normalized)).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun createAlarm(context: Context, hour: Int, minute: Int, message: String): Boolean {
        return try {
            val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                putExtra(AlarmClock.EXTRA_HOUR, hour.coerceIn(0, 23))
                putExtra(AlarmClock.EXTRA_MINUTES, minute.coerceIn(0, 59))
                putExtra(AlarmClock.EXTRA_MESSAGE, message.ifBlank { "Jeet AI Reminder" })
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun openSmsComposer(context: Context, phone: String, body: String): Boolean {
        return try {
            val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(phone)}")).apply {
                putExtra("sms_body", body)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun openDialer(context: Context, phone: String): Boolean {
        return try {
            val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${Uri.encode(phone)}")).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun openEmailComposer(context: Context, to: String, subject: String, body: String): Boolean {
        return try {
            val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${Uri.encode(to)}")).apply {
                putExtra(Intent.EXTRA_SUBJECT, subject)
                putExtra(Intent.EXTRA_TEXT, body)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun searchContacts(context: Context, query: String): List<ContactEntry> {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            return emptyList()
        }
        val list = mutableListOf<ContactEntry>()
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        )
        val selection = if (query.isNotBlank()) "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?" else null
        val args = if (query.isNotBlank()) arrayOf("%$query%") else null
        try {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                selection,
                args,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC"
            )?.use { cursor ->
                val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                while (cursor.moveToNext() && list.size < 30) {
                    val n = cursor.getString(nameIdx).orEmpty()
                    val p = cursor.getString(numIdx).orEmpty()
                    if (n.isNotBlank() && p.isNotBlank()) list.add(ContactEntry(n, p))
                }
            }
        } catch (_: Exception) {
        }
        return list.distinctBy { it.name + it.phone }
    }

    fun saveBitmapToAppStorage(context: Context, bitmap: Bitmap, filenamePrefix: String): File {
        val dir = File(context.filesDir, "jeet_assets").apply { mkdirs() }
        val file = File(dir, "${filenamePrefix}_${System.currentTimeMillis()}.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        return file
    }

    fun shareFile(
        context: Context,
        file: File,
        mimeType: String,
        targetPackage: String? = null,
        caption: String = ""
    ): Result<String> {
        return try {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                if (caption.isNotBlank()) putExtra(Intent.EXTRA_TEXT, caption)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (!targetPackage.isNullOrBlank()) {
                    setPackage(targetPackage)
                }
            }
            val chooser = if (targetPackage.isNullOrBlank()) {
                Intent.createChooser(sendIntent, "Share via Jeet AI Ultra").apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            } else {
                sendIntent.apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            }
            context.startActivity(chooser)
            val targetLabel = targetPackage ?: "Android Sharesheet"
            Result.success("Opened $targetLabel with preview URI. Final sending is completed by the destination app.")
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
