package com.example.core

import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await
import java.util.concurrent.atomic.AtomicBoolean

private const val TAG = "AppCheckInit"
private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

enum class AppCheckHealth {
    INITIALIZING,
    VERIFIED,
    REFRESHING,
    INVALID_OR_UNREGISTERED,
    ERROR
}

data class AppCheckStatus(
    val providerLabel: String = if (BuildConfig.DEBUG) "Debug Provider (Dev)" else "reCAPTCHA Enterprise (Prod)",
    val health: AppCheckHealth = AppCheckHealth.INITIALIZING,
    val statusDetail: String = "Firebase App Check প্রস্তুত হচ্ছে...",
    val lastCheckedMillis: Long = 0L
)

object AppCheckCoordinator {
    private val providerInstalled = AtomicBoolean(false)
    private val _status = MutableStateFlow(AppCheckStatus())
    val status: StateFlow<AppCheckStatus> = _status.asStateFlow()

    fun markInstalled(providerLabel: String, detail: String, health: AppCheckHealth = AppCheckHealth.INITIALIZING) {
        _status.value = _status.value.copy(
            providerLabel = providerLabel,
            health = health,
            statusDetail = detail,
            lastCheckedMillis = System.currentTimeMillis()
        )
    }

    fun isInstalled(): Boolean = providerInstalled.get()
    fun setInstalled() {
        providerInstalled.set(true)
    }

    suspend fun refreshToken(forceRefresh: Boolean = true): Result<Unit> {
        return try {
            _status.value = _status.value.copy(
                health = AppCheckHealth.REFRESHING,
                statusDetail = "App Check টোকেন রিফ্রেশ হচ্ছে..."
            )
            val appCheck = FirebaseAppCheck.getInstance()
            val tokenResult = appCheck.getAppCheckToken(forceRefresh).await()
            val valid = tokenResult.token.isNotBlank()
            if (valid) {
                _status.value = _status.value.copy(
                    health = AppCheckHealth.VERIFIED,
                    statusDetail = "App Check যাচাইকৃত ও সক্রিয় (Verified)",
                    lastCheckedMillis = System.currentTimeMillis()
                )
                Result.success(Unit)
            } else {
                _status.value = _status.value.copy(
                    health = AppCheckHealth.INVALID_OR_UNREGISTERED,
                    statusDetail = "App Check টোকেন খালি পাওয়া গেছে।",
                    lastCheckedMillis = System.currentTimeMillis()
                )
                Result.failure(IllegalStateException("Empty App Check token returned."))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "App Check token refresh failed", e)
            val msg = e.localizedMessage.orEmpty()
            val isDebugUnregistered = BuildConfig.DEBUG && (
                "403" in msg || "invalid" in msg.lowercase() || "app check" in msg.lowercase() || "attestation" in msg.lowercase()
                )
            val detail = if (isDebugUnregistered) {
                "Debug App Check টোকেন সার্ভারের সাথে মেলেনি বা অনুমোদিত নয়। অনুগ্রহ করে ডিবাগ এনভায়রনমেন্টের রেজিস্টার্ড টোকেন দিয়ে চালু করুন অথবা নেটওয়ার্ক যাচাই করে Refresh চাপুন।"
            } else {
                "App Check ত্রুটি: ${msg.ifBlank { "নেটওয়ার্ক বা প্রোভাইডার যাচাই ব্যর্থ হয়েছে।" }}"
            }
            _status.value = _status.value.copy(
                health = if (isDebugUnregistered) AppCheckHealth.INVALID_OR_UNREGISTERED else AppCheckHealth.ERROR,
                statusDetail = detail,
                lastCheckedMillis = System.currentTimeMillis()
            )
            Result.failure(e)
        }
    }

    fun reportServerAppCheckRejection(rawMessage: String) {
        _status.value = _status.value.copy(
            health = AppCheckHealth.INVALID_OR_UNREGISTERED,
            statusDetail = if (BuildConfig.DEBUG) {
                "Firebase App Check টোকেন অবৈধ (Invalid Token)। ডিবাগ টোকেন Firebase-এ নিবন্ধিত কিনা নিশ্চিত করুন বা Refresh করুন।"
            } else {
                "reCAPTCHA App Check যাচাই ব্যর্থ হয়েছে: $rawMessage"
            },
            lastCheckedMillis = System.currentTimeMillis()
        )
    }
}

fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }
        val appCheck = FirebaseAppCheck.getInstance()
        appCheck.setTokenAutoRefreshEnabled(true)

        if (BuildConfig.DEBUG) {
            val debugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)
            var wroteNewSecret = false
            if (!debugToken.isNullOrBlank()) {
                val persistenceKey = FirebaseApp.getInstance().persistenceKey
                val prefs = context.getSharedPreferences(
                    "$DEBUG_STORE_PREFIX$persistenceKey",
                    Context.MODE_PRIVATE
                )
                val existingSecret = prefs.getString(DEBUG_SECRET_KEY, null)
                if (existingSecret != debugToken) {
                    // Synchronous commit() prevents race conditions with DebugAppCheckProviderFactory
                    prefs.edit()
                        .putString(DEBUG_SECRET_KEY, debugToken)
                        .commit()
                    wroteNewSecret = true
                    Log.d(TAG, "App Check debug secret persisted synchronously.")
                }
            } else {
                Log.w(TAG, "No debug token extra provided in launch Intent.")
            }

            if (!AppCheckCoordinator.isInstalled() || wroteNewSecret) {
                appCheck.installAppCheckProviderFactory(
                    DebugAppCheckProviderFactory.getInstance()
                )
                AppCheckCoordinator.setInstalled()
                AppCheckCoordinator.markInstalled(
                    providerLabel = "Debug Provider (Dev)",
                    detail = if (!debugToken.isNullOrBlank() || wroteNewSecret) {
                        "Debug Provider সক্রিয় (টোকেন কনফিগার করা হয়েছে)"
                    } else {
                        "Debug Provider সক্রিয় (সিস্টেম টোকেন যাচাই করা হচ্ছে...)"
                    }
                )
                Log.d(TAG, "DebugAppCheckProviderFactory installed.")
            }
        } else {
            if (!AppCheckCoordinator.isInstalled()) {
                val resId = context.resources.getIdentifier(
                    RECAPTCHA_SITE_KEY_RES,
                    "string",
                    context.packageName
                )
                if (resId != 0) {
                    val siteKey = context.getString(resId)
                    if (siteKey.isNotBlank()) {
                        appCheck.installAppCheckProviderFactory(
                            RecaptchaAppCheckProviderFactory.getInstance(siteKey)
                        )
                        AppCheckCoordinator.setInstalled()
                        AppCheckCoordinator.markInstalled(
                            providerLabel = "reCAPTCHA Enterprise (Prod)",
                            detail = "Production reCAPTCHA App Check সক্রিয়"
                        )
                        Log.d(TAG, "RecaptchaAppCheckProviderFactory installed.")
                    } else {
                        Log.e(TAG, "recaptcha_site_key resource string is blank.")
                        AppCheckCoordinator.markInstalled(
                            providerLabel = "reCAPTCHA Enterprise (Prod)",
                            detail = "recaptcha_site_key কনফিগার করা হয়নি।",
                            health = AppCheckHealth.ERROR
                        )
                    }
                } else {
                    Log.e(TAG, "recaptcha_site_key string resource not found in package.")
                    AppCheckCoordinator.markInstalled(
                        providerLabel = "reCAPTCHA Enterprise (Prod)",
                        detail = "recaptcha_site_key রিসোর্স পাওয়া যায়নি।",
                        health = AppCheckHealth.ERROR
                    )
                }
            }
        }
    } catch (e: Exception) {
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
        AppCheckCoordinator.markInstalled(
            providerLabel = if (BuildConfig.DEBUG) "Debug Provider (Dev)" else "reCAPTCHA Enterprise (Prod)",
            detail = "App Check শুরু করতে সমস্যা হয়েছে: ${e.localizedMessage ?: "Unknown error"}",
            health = AppCheckHealth.ERROR
        )
    }
}
