package com.example.automation

import android.content.Context
import android.provider.Settings
import com.example.core.HardwareDetector
import com.example.voice.VoiceEmotion
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

sealed interface PendingConfirmationAction {
    val titleBn: String
    val summaryBn: String

    data class SmsDraft(
        val recipientQuery: String,
        val phoneOrBlank: String,
        val messageBody: String
    ) : PendingConfirmationAction {
        override val titleBn: String = "এসএমএস পাঠানোর আগে নিশ্চিত করুন"
        override val summaryBn: String =
            "প্রাপক: ${phoneOrBlank.ifBlank { recipientQuery }}\nবার্তা: \"$messageBody\"\n\nমায়াবতী সরাসরি মেসেজ পাঠাবে না—নিশ্চিত করলে আপনার মেসেজ অ্যাপ খুলে দেবে।"
    }

    data class SocialPostDraft(
        val platformLabel: String,
        val targetPackage: String?,
        val contentText: String
    ) : PendingConfirmationAction {
        override val titleBn: String = "$platformLabel ড্রাফট নিশ্চিত করুন"
        override val summaryBn: String =
            "প্ল্যাটফর্ম: $platformLabel\nলেখা:\n\"$contentText\"\n\nনিশ্চিত করলে শেয়ার শিট বা অ্যাপ খুলে দেওয়া হবে।"
    }

    data class EmailDraft(
        val toEmail: String,
        val subject: String,
        val body: String
    ) : PendingConfirmationAction {
        override val titleBn: String = "ইমেইল ড্রাফট নিশ্চিত করুন"
        override val summaryBn: String =
            "প্রাপক: ${toEmail.ifBlank { "(আপনি অ্যাপে লিখবেন)" }}\nবিষয়: $subject\nবার্তা: \"$body\""
    }

    data class DialCallDraft(
        val recipientNameOrNumber: String,
        val phoneNumber: String
    ) : PendingConfirmationAction {
        override val titleBn: String = "কল করার আগে নিশ্চিত করুন"
        override val summaryBn: String =
            "নম্বর: $phoneNumber ($recipientNameOrNumber)\nনিশ্চিত করলে ফোনের ডায়ালার খুলে দেওয়া হবে।"
    }

    data class SetAlarmDraft(
        val hour: Int,
        val minute: Int,
        val label: String
    ) : PendingConfirmationAction {
        override val titleBn: String = "অ্যালার্ম সেট নিশ্চিত করুন"
        override val summaryBn: String =
            String.format(Locale.US, "সময়: %02d:%02d\nনাম: %s", hour, minute, label)
    }
}

sealed interface TaskRouteResult {
    data class HandledImmediately(
        val replyBn: String,
        val emotion: VoiceEmotion = VoiceEmotion.HAPPINESS,
        val agentTag: String = "maya_local"
    ) : TaskRouteResult

    data class NeedsConfirmation(
        val action: PendingConfirmationAction,
        val replyBn: String,
        val emotion: VoiceEmotion = VoiceEmotion.CARING
    ) : TaskRouteResult

    data class PassToCloudAi(
        val originalPrompt: String
    ) : TaskRouteResult
}

object PersonalTaskRouter {

    private data class KnownAppAlias(
        val keywords: List<String>,
        val packageName: String,
        val displayBn: String
    )

    private val KNOWN_APPS = listOf(
        KnownAppAlias(listOf("মেসেঞ্জার", "messenger", "massenger"), "com.facebook.orca", "মেসেঞ্জার (Messenger)"),
        KnownAppAlias(listOf("ফেসবুক", "facebook", "fb"), "com.facebook.katana", "ফেসবুক (Facebook)"),
        KnownAppAlias(listOf("হোয়াটসঅ্যাপ", "হোয়াটসঅ্যাপ", "whatsapp", "whats app"), "com.whatsapp", "হোয়াটসঅ্যাপ (WhatsApp)"),
        KnownAppAlias(listOf("ইউটিউব", "youtube"), "com.google.android.youtube", "ইউটিউব (YouTube)"),
        KnownAppAlias(listOf("ক্রোম", "chrome", "ব্রাউজার", "browser"), "com.android.chrome", "গুগল ক্রোম (Chrome)"),
        KnownAppAlias(listOf("টেলিগ্রাম", "telegram"), "org.telegram.messenger", "টেলিগ্রাম (Telegram)"),
        KnownAppAlias(listOf("ইনস্টাগ্রাম", "instagram", "insta"), "com.instagram.android", "ইনস্টাগ্রাম (Instagram)"),
        KnownAppAlias(listOf("জিমেইল", "gmail", "ইমেইল অ্যাপ"), "com.google.android.gm", "জিমেইল (Gmail)"),
        KnownAppAlias(listOf("ক্যামেরা", "camera"), "android.media.action.STILL_IMAGE_CAMERA", "ক্যামেরা"),
        KnownAppAlias(listOf("ফোন অ্যাপ", "ডায়ালার", "ডায়ালার", "dialer"), "ACTION_DIAL", "ফোন ডায়ালার")
    )

    fun routeUserCommand(
        context: Context,
        rawInput: String,
        isOnline: Boolean,
        savedMemoriesSummary: List<String> = emptyList(),
        allowOfflineAiFallback: Boolean = false
    ): TaskRouteResult {
        val text = rawInput.trim()
        val lower = text.lowercase()

        // 1. Open app / system settings commands (work both online & offline)
        if (isOpenCommand(lower)) {
            resolveSettingsShortcut(lower)?.let { (action, labelBn) ->
                val ok = PhoneAutomationEngine.openSystemSetting(context, action)
                val reply = if (ok) {
                    "বেবি, মায়াবতী তোমার জন্য $labelBn খুলে দিয়েছে!"
                } else {
                    "বেবি, এই ফোনে $labelBn সরাসরি খোলা যায়নি।"
                }
                return TaskRouteResult.HandledImmediately(reply, VoiceEmotion.HAPPINESS, "phone_control")
            }

            KNOWN_APPS.firstOrNull { alias -> alias.keywords.any { kw -> kw in lower } }?.let { match ->
                val launched = when (match.packageName) {
                    "ACTION_DIAL" -> PhoneAutomationEngine.openDialer(context, "")
                    "android.media.action.STILL_IMAGE_CAMERA" -> PhoneAutomationEngine.openCameraApp(context)
                    else -> PhoneAutomationEngine.launchApp(context, match.packageName)
                }
                val reply = if (launched) {
                    "জি বেবি! মায়াবতী তোমার জন্য ${match.displayBn} ওপেন করে দিয়েছে।"
                } else {
                    "বেবি, তোমার ফোনে ${match.displayBn} ইনস্টল করা পাওয়া যায়নি বা সরাসরি ওপেন করা যায়নি।"
                }
                return TaskRouteResult.HandledImmediately(
                    reply,
                    if (launched) VoiceEmotion.HAPPINESS else VoiceEmotion.CARING,
                    "phone_control"
                )
            }

            // Dynamic match against installed launcher apps
            val installed = PhoneAutomationEngine.listInstalledApps(context)
            val matchedInstalled = installed.firstOrNull { app ->
                app.appName.length >= 3 && lower.contains(app.appName.lowercase())
            }
            if (matchedInstalled != null) {
                val launched = PhoneAutomationEngine.launchApp(context, matchedInstalled.packageName)
                val reply = if (launched) {
                    "বেবি, তোমার ফোনের ${matchedInstalled.appName} অ্যাপটি খুলে দিয়েছি!"
                } else {
                    "বেবি, ${matchedInstalled.appName} ওপেন করতে সমস্যা হয়েছে।"
                }
                return TaskRouteResult.HandledImmediately(reply, VoiceEmotion.HAPPINESS, "phone_control")
            }
        }

        // 2. Local Time & Date in Bengali
        if (isTimeOrDateQuery(lower)) {
            val now = Date()
            val timeStr = SimpleDateFormat("hh:mm a", Locale("bn", "BD")).format(now)
            val dateStr = SimpleDateFormat("EEEE, dd MMMM yyyy", Locale("bn", "BD")).format(now)
            return TaskRouteResult.HandledImmediately(
                replyBn = "বেবি, এখন সময় $timeStr এবং আজ $dateStr।",
                emotion = VoiceEmotion.CARING,
                agentTag = "offline_clock"
            )
        }

        // 3. Battery & Hardware Status (offline safe)
        if (isHardwareQuery(lower)) {
            val hw = HardwareDetector.inspect(context)
            val chargeLabel = if (hw.isCharging) "চার্জে লাগানো আছে" else "ব্যাটারিতে চলছে"
            return TaskRouteResult.HandledImmediately(
                replyBn = "বেবি, তোমার ${hw.manufacturer} ${hw.model} ফোনের ব্যাটারি এখন ${hw.batteryPercent}% ($chargeLabel)। " +
                    "র‍্যাম খালি আছে ${String.format(Locale.US, "%.1f", hw.availableRamGb)} জিবি এবং স্টোরেজ খালি আছে ${String.format(Locale.US, "%.1f", hw.freeStorageGb)} জিবি।",
                emotion = VoiceEmotion.CARING,
                agentTag = "offline_device"
            )
        }

        // 4. Math expression evaluation (offline safe)
        evaluateSimpleMath(text)?.let { resultStr ->
            return TaskRouteResult.HandledImmediately(
                replyBn = "বেবি, হিসাব করে দেখলাম এর উত্তর হলো: $resultStr",
                emotion = VoiceEmotion.HAPPINESS,
                agentTag = "offline_calc"
            )
        }

        // 5. Confirmation-gated SMS / Social Post / Email / Alarm / Dialer drafts
        detectConfirmationAction(context, text, lower)?.let { action ->
            return TaskRouteResult.NeedsConfirmation(
                action = action,
                replyBn = "বেবি, মায়াবতী খসড়াটি প্রস্তুত করেছে। তোমার অনুমতি ছাড়া কিছুই পাঠানো হবে না—অনুগ্রহ করে স্ক্রিনে নিশ্চিত করো।",
                emotion = VoiceEmotion.CARING
            )
        }

        // 6. If offline, handle saved memory queries, pass to offline Qwen3 when ready, or explain offline tools
        if (!isOnline) {
            if (listOf("মেমোরি", "নোট", "স্মৃতি", "memory", "note").any { it in lower } && savedMemoriesSummary.isNotEmpty()) {
                val snippet = savedMemoriesSummary.take(4).joinToString("\n• ", prefix = "• ")
                return TaskRouteResult.HandledImmediately(
                    replyBn = "বেবি, এখন ইন্টারনেট নেই তবে তোমার সেভ করা স্মৃতিগুলো আমার মনে আছে:\n$snippet",
                    emotion = VoiceEmotion.AFFECTION,
                    agentTag = "offline_memory"
                )
            }
            if (allowOfflineAiFallback) {
                return TaskRouteResult.PassToCloudAi(text)
            }
            return TaskRouteResult.HandledImmediately(
                replyBn = "বেবি, এখন তোমার ফোনে ইন্টারনেট সংযোগ নেই, তাই মায়াবতী অফলাইন মোডে কাজ করছে। " +
                    "অফলাইনে আমি অ্যাপ ওপেন করতে পারি (যেমন: মেসেঞ্জার ওপেন করো), সময়-তারিখ, ব্যাটারি-স্টোরেজ, সাধারণ হিসাব আর সেভ করা স্মৃতি দেখতে পারি। " +
                    "বিস্তারিত AI উত্তর বা ওয়েব সার্চের জন্য ওয়াই-ফাই বা মোবাইল ডেটা চালু করো, সোনা!",
                emotion = VoiceEmotion.COMFORTING,
                agentTag = "offline_assistant"
            )
        }

        return TaskRouteResult.PassToCloudAi(text)
    }

    private fun isOpenCommand(lower: String): Boolean {
        val triggers = listOf("ওপেন", "খোলো", "খুলো", "চালাও", "চালু করো", "open ", "launch ", "start ")
        return triggers.any { it in lower }
    }

    private fun resolveSettingsShortcut(lower: String): Pair<String, String>? = when {
        "wifi" in lower || "ওয়াইফাই" in lower || "ওয়াইফাই" in lower ->
            Settings.ACTION_WIFI_SETTINGS to "ওয়াই-ফাই সেটিংস"
        "bluetooth" in lower || "ব্লুটুথ" in lower ->
            Settings.ACTION_BLUETOOTH_SETTINGS to "ব্লুটুথ সেটিংস"
        "battery" in lower || "ব্যাটারি" in lower ->
            Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS to "ব্যাটারি অপটিমাইজেশন সেটিংস"
        "display" in lower || "ডিসপ্লে" in lower ->
            Settings.ACTION_DISPLAY_SETTINGS to "ডিসপ্লে সেটিংস"
        "accessibility" in lower || "অ্যাক্সেসিবিলিটি" in lower ->
            Settings.ACTION_ACCESSIBILITY_SETTINGS to "অ্যাক্সেসিবিলিটি সেটিংস"
        "settings" in lower || "সেটিংস" in lower ->
            Settings.ACTION_SETTINGS to "ফোন সেটিংস"
        else -> null
    }

    private fun isTimeOrDateQuery(lower: String): Boolean {
        return listOf(
            "কয়টা বাজে", "কয়টা বাজে", "সময় কত", "সময় কত", "আজ কী বার", "আজ কি বার",
            "তারিখ কত", "আজকের তারিখ", "what time", "current time", "today's date"
        ).any { it in lower }
    }

    private fun isHardwareQuery(lower: String): Boolean {
        return listOf(
            "ব্যাটারি কত", "চার্জ কত", "ফোনের স্টোরেজ", "র‍্যাম কত", "স্টোরেজ কত",
            "battery level", "battery status", "storage free", "ram status"
        ).any { it in lower }
    }

    fun evaluateSimpleMath(raw: String): String? {
        val normalized = raw
            .replace("০", "0").replace("১", "1").replace("২", "2").replace("৩", "3").replace("৪", "4")
            .replace("৫", "5").replace("৬", "6").replace("৭", "7").replace("৮", "8").replace("৯", "9")
            .replace("×", "*").replace("÷", "/")
        val match = Regex("(-?\\d+(?:\\.\\d+)?)\\s*([+\\-*/])\\s*(-?\\d+(?:\\.\\d+)?)").find(normalized) ?: return null
        val a = match.groupValues[1].toDoubleOrNull() ?: return null
        val op = match.groupValues[2]
        val b = match.groupValues[3].toDoubleOrNull() ?: return null
        val res = when (op) {
            "+" -> a + b
            "-" -> a - b
            "*" -> a * b
            "/" -> if (b != 0.0) a / b else return "শূন্য দিয়ে ভাগ করা যায় না।"
            else -> return null
        }
        return if (res % 1.0 == 0.0) res.toLong().toString() else String.format(Locale.US, "%.2f", res)
    }

    private fun detectConfirmationAction(
        context: Context,
        text: String,
        lower: String
    ): PendingConfirmationAction? {
        // SMS intent: must explicitly ask to send SMS/message with body or number
        val phoneMatch = Regex("(?:\\+?88)?01[3-9]\\d{8}|\\+?\\d{7,14}").find(text)?.value.orEmpty()
        if ((listOf("এসএমএস পাঠাও", "মেসেজ পাঠাও", "মেসেজ লেখো", "send sms", "text ").any { it in lower }) &&
            ("হোয়াটসঅ্যাপ" !in lower && "whatsapp" !in lower && "ফেসবুক" !in lower && "facebook" !in lower)
        ) {
            val cleanedBody = text
                .replace(phoneMatch, "")
                .replace(Regex("^(এসএমএস পাঠাও|মেসেজ পাঠাও|মেসেজ লেখো|send sms to|text)"), "")
                .trim()
                .ifBlank { "হ্যালো, কেমন আছো?" }
            val resolvedPhone = if (phoneMatch.isNotBlank()) phoneMatch else {
                PhoneAutomationEngine.searchContacts(context, cleanedBody.substringBefore(" "))
                    .firstOrNull()?.phone.orEmpty()
            }
            return PendingConfirmationAction.SmsDraft(
                recipientQuery = if (resolvedPhone.isNotBlank()) resolvedPhone else "নির্বাচিত নম্বর",
                phoneOrBlank = resolvedPhone,
                messageBody = cleanedBody
            )
        }

        // Social post / WhatsApp / Messenger share draft
        if (listOf("ফেসবুক পোস্ট", "পোস্ট শেয়ার", "পোস্ট লেখো", "post on facebook", "share post").any { it in lower }) {
            val body = text.substringAfter(":", text).trim()
            return PendingConfirmationAction.SocialPostDraft(
                platformLabel = "ফেসবুক / সোশ্যাল শেয়ার",
                targetPackage = "com.facebook.katana",
                contentText = body
            )
        }

        // Dial call confirmation
        if ((listOf("কল করো", "ফোন করো", "call ").any { it in lower }) && phoneMatch.isNotBlank()) {
            return PendingConfirmationAction.DialCallDraft(
                recipientNameOrNumber = phoneMatch,
                phoneNumber = phoneMatch
            )
        }

        // Alarm creation confirmation
        if (listOf("অ্যালার্ম", "alarm").any { it in lower } &&
            listOf("দাও", "সেট", "লাগাও", "set").any { it in lower }
        ) {
            val timeRegex = Regex("(\\d{1,2})(?::(\\d{2}))?")
            val m = timeRegex.find(
                text.replace("০", "0").replace("১", "1").replace("২", "2").replace("৩", "3").replace("৪", "4")
                    .replace("৫", "5").replace("৬", "6").replace("৭", "7").replace("৮", "8").replace("৯", "9")
            )
            if (m != null) {
                var hr = m.groupValues[1].toIntOrNull()?.coerceIn(0, 23) ?: 7
                val min = m.groupValues[2].toIntOrNull()?.coerceIn(0, 59) ?: 0
                if (("বিকাল" in lower || "রাত" in lower || "সন্ধ্যা" in lower || "pm" in lower) && hr in 1..11) {
                    hr += 12
                }
                return PendingConfirmationAction.SetAlarmDraft(hr, min, "মায়াবতী এআই রিমাইন্ডার")
            }
        }

        return null
    }
}
