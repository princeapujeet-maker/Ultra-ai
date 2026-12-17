package com.example.automation

import android.Manifest
import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.MediaStore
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

    fun isBatteryOptimizationIgnored(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return true
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    fun inspectPermissions(context: Context): List<PermissionStatusItem> {
        val micGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val camGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        val notifGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else true
        val contactsGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
        val phoneStateGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED
        val locGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val overlayGranted = Settings.canDrawOverlays(context)
        val notifListenerGranted = NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
        val accessibilityGranted = CompanionServiceBus.accessibilityActive.value
        val exactAlarmGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager)?.canScheduleExactAlarms() == true
        } else true
        val batteryIgnored = isBatteryOptimizationIgnored(context)

        return listOf(
            PermissionStatusItem("mic", "মাইক্রোফোন (RECORD_AUDIO)", "বাংলা, ইংরেজি ও হিন্দি ভয়েস শোনার জন্য প্রয়োজন।", micGranted, false),
            PermissionStatusItem("camera", "ক্যামেরা (CAMERA)", "ছবি স্ক্যান, OCR লেখা পড়া ও লাইভ ভিশনের জন্য প্রয়োজন।", camGranted, false),
            PermissionStatusItem("notifications", "নোটিফিকেশন পাঠানো (POST_NOTIFICATIONS)", "২৪ ঘণ্টার সঙ্গী সার্ভিস, রিমাইন্ডার ও ওভারলে চালু রাখতে প্রয়োজন।", notifGranted, false),
            PermissionStatusItem("phone_state", "ইনকামিং কল স্টেট (READ_PHONE_STATE)", "ঐচ্ছিক: কে কল করছে তা বাংলায় ঘোষণা দেওয়ার সহায়ক হিসেবে ব্যবহৃত হয়।", phoneStateGranted, false),
            PermissionStatusItem("contacts", "কনট্যাক্ট দেখা (READ_CONTACTS)", "ঐচ্ছিক: পরিচিতদের নাম খুঁজে SMS বা কলের খসড়া তৈরি করতে সাহায্য করে।", contactsGranted, false),
            PermissionStatusItem("location", "লোকেশন (Coarse Location)", "ঐচ্ছিক: এলাকা অনুযায়ী আবহাওয়া ও রিমাইন্ডার সহায়তা দেয়।", locGranted, false),
            PermissionStatusItem("overlay", "অন্যান্য অ্যাপের উপরে প্রদর্শন (Overlay)", "ফেসবুক, মেসেঞ্জার, ইউটিউব বা ব্রাউজারের উপরে ফ্লোটিং মায়াবতী আইকন ও চ্যাট দেখানোর জন্য প্রয়োজন।", overlayGranted, true),
            PermissionStatusItem("notif_listener", "নোটিফিকেশন অ্যাক্সেস", "ফোন কল, মেসেঞ্জার ও হোয়াটসঅ্যাপ কল ও জরুরি বার্তা বাংলায় শোনানোর জন্য।", notifListenerGranted, true),
            PermissionStatusItem("accessibility", "অ্যাক্সেসিবিলিটি সার্ভিস", "ঐচ্ছিক: ব্যবহারকারীর অনুমোদনে ব্যাক/হোম/রিসেন্টস ন্যাভিগেশনে সাহায্য করে।", accessibilityGranted, true),
            PermissionStatusItem("battery_opt", "ব্যাটারি অপটিমাইজেশন (24h Service)", "২৪ ঘণ্টা ব্যাকগ্রাউন্ড সার্ভিস স্থির রাখতে ফোনের ব্যাটারি সেটিংসে 'Unrestricted' নির্বাচন করা ভালো।", batteryIgnored, true),
            PermissionStatusItem("exact_alarm", "অ্যালার্ম ও রিমাইন্ডার", "Android AlarmClock-এর মাধ্যমে সঠিক সময়ে অ্যালার্ম সেট করার অনুমতি।", exactAlarmGranted, true)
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

    fun openCameraApp(context: Context): Boolean {
        return try {
            val intent = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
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
                putExtra(AlarmClock.EXTRA_MESSAGE, message.ifBlank { "মায়াবতী এআই রিমাইন্ডার" })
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
            val uri = if (phone.isBlank()) Uri.parse("tel:") else Uri.parse("tel:${Uri.encode(phone)}")
            val intent = Intent(Intent.ACTION_DIAL, uri).apply {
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

    fun shareTextDraft(context: Context, text: String, targetPackage: String? = null): Boolean {
        return try {
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, text)
                if (!targetPackage.isNullOrBlank()) setPackage(targetPackage)
            }
            val intent = if (targetPackage.isNullOrBlank()) {
                Intent.createChooser(sendIntent, "মায়াবতী এআই শেয়ার").apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            } else {
                sendIntent.apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            if (!targetPackage.isNullOrBlank()) {
                shareTextDraft(context, text, null)
            } else {
                false
            }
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
                Intent.createChooser(sendIntent, "মায়াবতী এআই দিয়ে শেয়ার করুন").apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            } else {
                sendIntent.apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            }
            context.startActivity(chooser)
            val targetLabel = targetPackage ?: "Android শেয়ার শিট"
            Result.success("$targetLabel খোলা হয়েছে। চূড়ান্ত পাঠানোর কাজটি সংশ্লিষ্ট অ্যাপ থেকেই সম্পন্ন হবে।")
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
