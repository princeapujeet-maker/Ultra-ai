package com.example.security

import android.app.KeyguardManager
import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import com.example.BuildConfig

data class SecurityScanReport(
    val riskLevel: String, // "SAFE", "CAUTION", "HIGH RISK"
    val score: Int,        // 0..100 safety score
    val findings: List<String>,
    val recommendation: String
)

data class DeviceSecurityPosture(
    val deviceLockEnabled: Boolean,
    val buildModeLabel: String,
    val dangerousAppAuditCount: Int,
    val topFlaggedApps: List<String>
)

object CybersecurityAnalyzer {

    private val suspiciousUrlTokens = listOf(
        "login", "verify", "bank", "update-account", "free-gift", "prize", "otp",
        "claim", "wallet", "kyc", "bKash-verify", "nagad-bonus", "bit.ly", "tinyurl"
    )

    private val scamMessageKeywords = listOf(
        "otp", "pin", "cvv", "lottery", "winner", "urgent", "account suspended",
        "verify immediately", "bkash", "nagad", "bank", "click link", "password",
        "লটারি", "পিন", "ওটিপি", "একাউন্ট বন্ধ", "পুরস্কার"
    )

    fun analyzeUrl(rawInput: String): SecurityScanReport {
        val trimmed = rawInput.trim()
        if (trimmed.isBlank()) {
            return SecurityScanReport("CAUTION", 50, listOf("Empty URL provided."), "Enter a valid URL to scan.")
        }
        val normalized = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) trimmed else "https://$trimmed"
        val uri = try { Uri.parse(normalized) } catch (_: Exception) { null }
        val host = uri?.host.orEmpty().lowercase()

        val findings = mutableListOf<String>()
        var penalty = 0

        if (normalized.startsWith("http://")) {
            findings.add("Unencrypted HTTP connection (no TLS/HTTPS).")
            penalty += 30
        } else {
            findings.add("Uses encrypted HTTPS scheme.")
        }

        if (host.contains("xn--")) {
            findings.add("Internationalized Punycode domain detected (potential homograph spoofing).")
            penalty += 35
        }
        if (host.matches(Regex("^\\d+\\.\\d+\\.\\d+\\.\\d+$"))) {
            findings.add("Raw IPv4 host instead of verified domain name.")
            penalty += 35
        }
        if ("@" in normalized) {
            findings.add("Contains '@' credential/authority obfuscation character.")
            penalty += 35
        }
        val matchedTokens = suspiciousUrlTokens.filter { it in normalized.lowercase() }
        if (matchedTokens.isNotEmpty()) {
            findings.add("Phishing-associated keywords detected: ${matchedTokens.joinToString(", ")}.")
            penalty += (matchedTokens.size * 15).coerceAtMost(40)
        }
        if (host.count { it == '.' } >= 4) {
            findings.add("Excessive subdomain depth (${host.count { it == '.' }} dots).")
            penalty += 15
        }

        val score = (100 - penalty).coerceIn(0, 100)
        val level = when {
            score >= 80 -> "SAFE"
            score >= 50 -> "CAUTION"
            else -> "HIGH RISK"
        }
        val rec = when (level) {
            "SAFE" -> "No obvious structural phishing indicators found. Still verify the domain before entering credentials."
            "CAUTION" -> "Proceed carefully. Avoid entering passwords, OTPs, or payment details on this link."
            else -> "Do NOT open or submit sensitive data. Multiple phishing/obfuscation indicators triggered."
        }
        return SecurityScanReport(level, score, findings, rec)
    }

    fun analyzeScamMessage(messageText: String): SecurityScanReport {
        val lower = messageText.lowercase()
        val hits = scamMessageKeywords.filter { it in lower }
        val hasUrl = lower.contains("http://") || lower.contains("https://") || lower.contains(".xyz") || lower.contains(".top")
        val findings = mutableListOf<String>()
        var penalty = 0

        if (hits.isNotEmpty()) {
            findings.add("Social-engineering / credential triggers found: ${hits.joinToString(", ")}.")
            penalty += (hits.size * 18).coerceAtMost(55)
        }
        if (hasUrl) {
            findings.add("Embedded link detected inside message text.")
            penalty += 25
        }
        if (lower.contains("share") && (lower.contains("otp") || lower.contains("pin") || lower.contains("code"))) {
            findings.add("Critical Warning: Never share OTP or PIN codes with anyone.")
            penalty += 30
        }
        if (findings.isEmpty()) {
            findings.add("No common scam keywords or suspicious links matched local heuristics.")
        }

        val score = (100 - penalty).coerceIn(0, 100)
        val level = when {
            score >= 80 -> "SAFE"
            score >= 50 -> "CAUTION"
            else -> "HIGH RISK"
        }
        val rec = if (level == "HIGH RISK") {
            "Likely phishing or scam message. Do not click links or share OTP/PIN/bKash/Nagad credentials."
        } else {
            "Verify sender identity independently before taking any financial or account action."
        }
        return SecurityScanReport(level, score, findings, rec)
    }

    fun inspectDevicePosture(context: Context): DeviceSecurityPosture {
        val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        val lockEnabled = km?.isDeviceSecure == true

        val pm = context.packageManager
        val mainIntent = android.content.Intent(android.content.Intent.ACTION_MAIN).apply {
            addCategory(android.content.Intent.CATEGORY_LAUNCHER)
        }
        val launcherApps = pm.queryIntentActivities(mainIntent, 0)
        val flagged = mutableListOf<String>()
        for (info in launcherApps.take(25)) {
            val pkg = info.activityInfo?.packageName ?: continue
            try {
                val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong()))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageInfo(pkg, PackageManager.GET_PERMISSIONS)
                }
                val perms = pkgInfo.requestedPermissions ?: emptyArray()
                val flags = pkgInfo.requestedPermissionsFlags ?: IntArray(0)
                val grantedSensitive = perms.indices.count { i ->
                    (flags.getOrNull(i) ?: 0) and PackageInfo.REQUESTED_PERMISSION_GRANTED != 0 &&
                        (perms[i].contains("CAMERA") || perms[i].contains("RECORD_AUDIO") || perms[i].contains("FINE_LOCATION"))
                }
                if (grantedSensitive >= 2) {
                    val label = info.loadLabel(pm).toString()
                    flagged.add("$label ($grantedSensitive sensitive perms)")
                }
            } catch (_: Exception) {
            }
        }

        return DeviceSecurityPosture(
            deviceLockEnabled = lockEnabled,
            buildModeLabel = if (BuildConfig.DEBUG) "Debug / Dev Build" else "Release Hardened Build",
            dangerousAppAuditCount = flagged.size,
            topFlaggedApps = flagged.take(6)
        )
    }
}
