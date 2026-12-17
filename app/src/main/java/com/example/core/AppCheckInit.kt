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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import java.util.concurrent.atomic.AtomicBoolean

private const val TAG = "AppCheckInit"
private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val META_PREFS = "maya_appcheck_meta"
private const val KEY_EXPLICIT_DEBUG_SET = "explicit_debug_token_configured"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

private const val MIN_FORCE_REFRESH_COOLDOWN_MS = 30_000L
private const val RATE_LIMIT_BACKOFF_MS = 300_000L

enum class AppCheckHealth {
    INITIALIZING,
    VERIFIED,
    REFRESHING,
    INVALID_OR_UNREGISTERED,
    ERROR
}

data class AppCheckStatus(
    val providerLabel: String = "App Check প্রস্তুত হচ্ছে",
    val health: AppCheckHealth = AppCheckHealth.INITIALIZING,
    val statusDetail: String = "Firebase App Check প্রস্তুত হচ্ছে...",
    val lastCheckedMillis: Long = 0L
)

object AppCheckCoordinator {
    private val providerInstalled = AtomicBoolean(false)
    private val refreshMutex = Mutex()
    private val _status = MutableStateFlow(AppCheckStatus())
    val status: StateFlow<AppCheckStatus> = _status.asStateFlow()

    @Volatile
    private var lastForceRefreshMillis = 0L

    @Volatile
    private var rateLimitBackoffUntilMillis = 0L

    fun markInstalled(
        providerLabel: String,
        detail: String,
        health: AppCheckHealth = AppCheckHealth.INITIALIZING
    ) {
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

    fun canAttemptAutoRefreshNow(): Boolean {
        val now = System.currentTimeMillis()
        return now >= rateLimitBackoffUntilMillis && (now - lastForceRefreshMillis) >= MIN_FORCE_REFRESH_COOLDOWN_MS
    }

    suspend fun refreshToken(forceRefresh: Boolean = false): Result<Unit> = refreshMutex.withLock {
        val now = System.currentTimeMillis()
        if (now < rateLimitBackoffUntilMillis) {
            val waitSec = ((rateLimitBackoffUntilMillis - now) / 1000L).coerceAtLeast(1L)
            return Result.failure(
                IllegalStateException("App Check রেট লিমিট চলছে — অনুগ্রহ করে $waitSec সেকেন্ড পর চেষ্টা করুন।")
            )
        }
        if (forceRefresh && (now - lastForceRefreshMillis) < MIN_FORCE_REFRESH_COOLDOWN_MS) {
            return if (_status.value.health == AppCheckHealth.VERIFIED) {
                Result.success(Unit)
            } else {
                Result.failure(IllegalStateException("App Check টোকেন রিফ্রেশ কুলডাউন চলছে।"))
            }
        }

        return try {
            _status.value = _status.value.copy(
                health = AppCheckHealth.REFRESHING,
                statusDetail = "App Check টোকেন যাচাই করা হচ্ছে..."
            )
            if (forceRefresh) {
                lastForceRefreshMillis = now
            }
            val appCheck = FirebaseAppCheck.getInstance()
            val tokenResult = appCheck.getAppCheckToken(forceRefresh).await()
            val valid = tokenResult.token.isNotBlank()
            if (valid) {
                rateLimitBackoffUntilMillis = 0L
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
                Result.failure(IllegalStateException("খালি App Check টোকেন পাওয়া গেছে।"))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "App Check token refresh failed", e)
            val msg = e.localizedMessage.orEmpty()
            val lower = msg.lowercase()
            if ("too many attempts" in lower || "429" in lower || "quota" in lower) {
                rateLimitBackoffUntilMillis = System.currentTimeMillis() + RATE_LIMIT_BACKOFF_MS
            }
            val isInvalid = "403" in lower || "invalid" in lower || "app check" in lower || "attestation" in lower
            val detail = when {
                "too many attempts" in lower ->
                    "App Check সার্ভারে সাময়িক রেট-লিমিট হয়েছে (৫ মিনিট বিরতি)। তবে চিন্তার কিছু নেই—অন্য API বা অফলাইন Qwen3 চালু থাকবে।"
                isInvalid ->
                    "Firebase App Check যাচাই হয়নি। ফোনের ইন্টারনেট, Google Play Services এবং অ্যাপ সাইন-ইন যাচাই করুন।"
                else ->
                    "App Check ত্রুটি: ${msg.ifBlank { "নেটওয়ার্ক বা প্রোভাইডার যাচাই ব্যর্থ হয়েছে।" }}"
            }
            _status.value = _status.value.copy(
                health = if (isInvalid) AppCheckHealth.INVALID_OR_UNREGISTERED else AppCheckHealth.ERROR,
                statusDetail = detail,
                lastCheckedMillis = System.currentTimeMillis()
            )
            Result.failure(e)
        }
    }

    fun reportServerAppCheckRejection(rawMessage: String) {
        val lower = rawMessage.lowercase()
        if ("too many attempts" in lower || "429" in lower) {
            rateLimitBackoffUntilMillis = System.currentTimeMillis() + RATE_LIMIT_BACKOFF_MS
        }
        _status.value = _status.value.copy(
            health = AppCheckHealth.INVALID_OR_UNREGISTERED,
            statusDetail = "Firebase App Check টোকেন যাচাই ব্যর্থ হয়েছে। ইন্টারনেট ও Play Services যাচাই করে Refresh চাপুন।",
            lastCheckedMillis = System.currentTimeMillis()
        )
    }

    fun saveCustomDebugTokenAndReinstall(context: Context, rawToken: String): Boolean {
        val token = rawToken.trim()
        if (token.isBlank()) return false
        return try {
            if (FirebaseApp.getApps(context).isEmpty()) {
                FirebaseApp.initializeApp(context)
            }
            val persistenceKey = FirebaseApp.getInstance().persistenceKey
            context.getSharedPreferences("$DEBUG_STORE_PREFIX$persistenceKey", Context.MODE_PRIVATE)
                .edit()
                .putString(DEBUG_SECRET_KEY, token)
                .commit()
            context.getSharedPreferences(META_PREFS, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_EXPLICIT_DEBUG_SET, true)
                .commit()

            FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance()
            )
            providerInstalled.set(true)
            rateLimitBackoffUntilMillis = 0L
            lastForceRefreshMillis = 0L
            markInstalled(
                providerLabel = "Debug Provider (কাস্টম টোকেন)",
                detail = "নিবন্ধিত ডিবাগ টোকেন সংরক্ষণ করা হয়েছে",
                health = AppCheckHealth.INITIALIZING
            )
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to install custom debug token", e)
            false
        }
    }

    fun switchToRecaptchaProvider(context: Context): Boolean {
        return try {
            if (FirebaseApp.getApps(context).isEmpty()) {
                FirebaseApp.initializeApp(context)
            }
            context.getSharedPreferences(META_PREFS, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_EXPLICIT_DEBUG_SET, false)
                .commit()
            val resId = context.resources.getIdentifier(RECAPTCHA_SITE_KEY_RES, "string", context.packageName)
            if (resId == 0) return false
            val siteKey = context.getString(resId)
            if (siteKey.isBlank()) return false
            FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                RecaptchaAppCheckProviderFactory.getInstance(siteKey)
            )
            providerInstalled.set(true)
            rateLimitBackoffUntilMillis = 0L
            lastForceRefreshMillis = 0L
            markInstalled(
                providerLabel = "reCAPTCHA Enterprise (নিরাপদ মোড)",
                detail = "reCAPTCHA Enterprise App Check সক্রিয়",
                health = AppCheckHealth.INITIALIZING
            )
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to switch to reCAPTCHA", e)
            false
        }
    }
}

fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }
        val appCheck = FirebaseAppCheck.getInstance()
        appCheck.setTokenAutoRefreshEnabled(true)

        val metaPrefs = context.getSharedPreferences(META_PREFS, Context.MODE_PRIVATE)
        val intentDebugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)
        var wroteNewSecret = false

        if (BuildConfig.DEBUG && !intentDebugToken.isNullOrBlank()) {
            val persistenceKey = FirebaseApp.getInstance().persistenceKey
            val debugPrefs = context.getSharedPreferences(
                "$DEBUG_STORE_PREFIX$persistenceKey",
                Context.MODE_PRIVATE
            )
            val existingSecret = debugPrefs.getString(DEBUG_SECRET_KEY, null)
            if (existingSecret != intentDebugToken) {
                // Synchronous commit() avoids race conditions before DebugAppCheckProviderFactory reads it.
                debugPrefs.edit()
                    .putString(DEBUG_SECRET_KEY, intentDebugToken)
                    .commit()
                wroteNewSecret = true
            }
            metaPrefs.edit().putBoolean(KEY_EXPLICIT_DEBUG_SET, true).commit()
            Log.d(TAG, "App Check explicit debug secret persisted synchronously.")
        }

        val hasExplicitDebugToken = BuildConfig.DEBUG &&
            (!intentDebugToken.isNullOrBlank() || metaPrefs.getBoolean(KEY_EXPLICIT_DEBUG_SET, false))

        if (hasExplicitDebugToken) {
            if (!AppCheckCoordinator.isInstalled() || wroteNewSecret) {
                appCheck.installAppCheckProviderFactory(
                    DebugAppCheckProviderFactory.getInstance()
                )
                AppCheckCoordinator.setInstalled()
                AppCheckCoordinator.markInstalled(
                    providerLabel = "Debug Provider (Dev Harness)",
                    detail = "নিবন্ধিত ডিবাগ প্রোভাইডার সক্রিয়"
                )
                Log.d(TAG, "DebugAppCheckProviderFactory installed with explicit token.")
            }
        } else {
            // Sideloaded real-device APK or Release APK: use reCAPTCHA Enterprise instead of generating
            // an unregistered random Debug UUID that triggers "token is invalid / Too many attempts".
            if (!AppCheckCoordinator.isInstalled()) {
                val resId = context.resources.getIdentifier(
                    RECAPTCHA_SITE_KEY_RES,
                    "string",
                    context.packageName
                )
                val siteKey = if (resId != 0) context.getString(resId) else ""
                if (siteKey.isNotBlank()) {
                    appCheck.installAppCheckProviderFactory(
                        RecaptchaAppCheckProviderFactory.getInstance(siteKey)
                    )
                    AppCheckCoordinator.setInstalled()
                    AppCheckCoordinator.markInstalled(
                        providerLabel = "reCAPTCHA Enterprise",
                        detail = "reCAPTCHA Enterprise App Check সক্রিয়"
                    )
                    Log.d(TAG, "RecaptchaAppCheckProviderFactory installed.")
                } else if (BuildConfig.DEBUG) {
                    appCheck.installAppCheckProviderFactory(
                        DebugAppCheckProviderFactory.getInstance()
                    )
                    AppCheckCoordinator.setInstalled()
                    AppCheckCoordinator.markInstalled(
                        providerLabel = "Debug Provider (Local)",
                        detail = "ডিবাগ প্রোভাইডার চালু — reCAPTCHA কী পাওয়া যায়নি",
                        health = AppCheckHealth.INVALID_OR_UNREGISTERED
                    )
                } else {
                    Log.e(TAG, "recaptcha_site_key string resource not found or blank.")
                    AppCheckCoordinator.markInstalled(
                        providerLabel = "reCAPTCHA Enterprise",
                        detail = "recaptcha_site_key কনফিগার করা হয়নি।",
                        health = AppCheckHealth.ERROR
                    )
                }
            }
        }
    } catch (e: Exception) {
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
        AppCheckCoordinator.markInstalled(
            providerLabel = "App Check ত্রুটি",
            detail = "App Check শুরু করতে সমস্যা হয়েছে: ${e.localizedMessage ?: "অজানা ত্রুটি"}",
            health = AppCheckHealth.ERROR
        )
    }
}
