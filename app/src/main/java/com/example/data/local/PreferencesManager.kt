package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "jeet_ai_ultra_prefs")

data class LocalAppSettings(
    val darkTheme: Boolean = true,
    val languageCode: String = "bn",
    val voiceSpeed: Float = 1.0f,
    val voicePitch: Float = 1.05f,
    val continuousVoice: Boolean = false,
    val autoSpeakReplies: Boolean = true,
    val backgroundVoiceService: Boolean = false,
    val quietHoursEnabled: Boolean = false,
    val privacyMode: Boolean = false,
    val autoReadNotifications: Boolean = false,
    val adaptivePerformanceMode: String = "balanced", // balanced, ultra, battery_saver
    val youtubeChannelName: String = "",
    val youtubeAccessTokenPresent: Boolean = false
)

class PreferencesManager(private val context: Context) {
    private object Keys {
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val LANGUAGE = stringPreferencesKey("language_code")
        val VOICE_SPEED = floatPreferencesKey("voice_speed")
        val VOICE_PITCH = floatPreferencesKey("voice_pitch")
        val CONTINUOUS_VOICE = booleanPreferencesKey("continuous_voice")
        val AUTO_SPEAK = booleanPreferencesKey("auto_speak")
        val BG_VOICE_SERVICE = booleanPreferencesKey("bg_voice_service")
        val QUIET_HOURS = booleanPreferencesKey("quiet_hours")
        val PRIVACY_MODE = booleanPreferencesKey("privacy_mode")
        val AUTO_READ_NOTIF = booleanPreferencesKey("auto_read_notif")
        val PERF_MODE = stringPreferencesKey("perf_mode")
        val YT_CHANNEL_NAME = stringPreferencesKey("yt_channel_name")
        val YT_CONNECTED = booleanPreferencesKey("yt_connected")
    }

    val settingsFlow: Flow<LocalAppSettings> = context.dataStore.data.map { prefs ->
        LocalAppSettings(
            darkTheme = prefs[Keys.DARK_THEME] ?: true,
            languageCode = prefs[Keys.LANGUAGE] ?: "bn",
            voiceSpeed = prefs[Keys.VOICE_SPEED] ?: 1.0f,
            voicePitch = prefs[Keys.VOICE_PITCH] ?: 1.05f,
            continuousVoice = prefs[Keys.CONTINUOUS_VOICE] ?: false,
            autoSpeakReplies = prefs[Keys.AUTO_SPEAK] ?: true,
            backgroundVoiceService = prefs[Keys.BG_VOICE_SERVICE] ?: false,
            quietHoursEnabled = prefs[Keys.QUIET_HOURS] ?: false,
            privacyMode = prefs[Keys.PRIVACY_MODE] ?: false,
            autoReadNotifications = prefs[Keys.AUTO_READ_NOTIF] ?: false,
            adaptivePerformanceMode = prefs[Keys.PERF_MODE] ?: "balanced",
            youtubeChannelName = prefs[Keys.YT_CHANNEL_NAME] ?: "",
            youtubeAccessTokenPresent = prefs[Keys.YT_CONNECTED] ?: false
        )
    }

    suspend fun setDarkTheme(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DARK_THEME] = enabled }
    }

    suspend fun setLanguage(code: String) {
        context.dataStore.edit { it[Keys.LANGUAGE] = code }
    }

    suspend fun setVoiceParams(speed: Float, pitch: Float) {
        context.dataStore.edit {
            it[Keys.VOICE_SPEED] = speed.coerceIn(0.5f, 2.2f)
            it[Keys.VOICE_PITCH] = pitch.coerceIn(0.6f, 1.8f)
        }
    }

    suspend fun setContinuousVoice(enabled: Boolean) {
        context.dataStore.edit { it[Keys.CONTINUOUS_VOICE] = enabled }
    }

    suspend fun setAutoSpeak(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_SPEAK] = enabled }
    }

    suspend fun setBackgroundVoice(enabled: Boolean) {
        context.dataStore.edit { it[Keys.BG_VOICE_SERVICE] = enabled }
    }

    suspend fun setQuietHours(enabled: Boolean) {
        context.dataStore.edit { it[Keys.QUIET_HOURS] = enabled }
    }

    suspend fun setPrivacyMode(enabled: Boolean) {
        context.dataStore.edit { it[Keys.PRIVACY_MODE] = enabled }
    }

    suspend fun setAutoReadNotifications(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_READ_NOTIF] = enabled }
    }

    suspend fun setPerformanceMode(mode: String) {
        context.dataStore.edit { it[Keys.PERF_MODE] = mode }
    }

    suspend fun setYouTubeConnection(channelName: String, connected: Boolean) {
        context.dataStore.edit {
            it[Keys.YT_CHANNEL_NAME] = channelName
            it[Keys.YT_CONNECTED] = connected
        }
    }
}
