package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "jeet_ai_ultra_prefs")

data class LocalAppSettings(
    val darkTheme: Boolean = true,
    val languageCode: String = "bn", // Default: বাংলা (বাংলাদেশ)
    val permanentVoiceIdentity: String = "Aoede", // Locked sweet adult female voice
    val emotionIntensity: Float = 1.0f, // 0.5f to 1.5f
    val useCloudEmotionalTts: Boolean = true,
    val autoGreetOnLaunch: Boolean = true,
    val voiceSpeed: Float = 1.0f,
    val voicePitch: Float = 1.08f,
    val voiceVolume: Float = 1.0f,
    val voiceMuted: Boolean = false,
    val selectedTtsVoiceName: String = "",
    val emotionMode: String = "AUTO",
    val onlineSearchEnabled: Boolean = true,
    val continuousVoice: Boolean = false,
    val autoSpeakReplies: Boolean = true,
    val backgroundVoiceService: Boolean = false,
    val wakeWordEnabled: Boolean = false,
    val callAnnouncementEnabled: Boolean = true,
    val callAnnouncementMuted: Boolean = false,
    val quietHoursEnabled: Boolean = false,
    val privacyMode: Boolean = false,
    val autoReadNotifications: Boolean = false,
    val adaptivePerformanceMode: String = "balanced",
    val youtubeChannelName: String = "",
    val youtubeAccessTokenPresent: Boolean = false,
    // Multi-API & Offline Qwen3 Engine Preferences
    val hybridMode: String = "AUTO", // AUTO, ONLINE_ONLY, OFFLINE_ONLY
    val autoProviderSwitching: Boolean = true,
    val preferredTextProvider: String = "AUTO",
    val preferredImageProvider: String = "AUTO",
    val localThreads: Int = 4,
    val localContextSize: Int = 2048,
    val localTemperature: Float = 0.65f
)

class PreferencesManager(private val context: Context) {
    private object Keys {
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val LANGUAGE = stringPreferencesKey("language_code")
        val PERMANENT_VOICE_ID = stringPreferencesKey("permanent_voice_identity")
        val EMOTION_INTENSITY = floatPreferencesKey("emotion_intensity")
        val USE_CLOUD_TTS = booleanPreferencesKey("use_cloud_emotional_tts")
        val AUTO_GREET_ON_LAUNCH = booleanPreferencesKey("auto_greet_on_launch")
        val VOICE_SPEED = floatPreferencesKey("voice_speed")
        val VOICE_PITCH = floatPreferencesKey("voice_pitch")
        val VOICE_VOLUME = floatPreferencesKey("voice_volume")
        val VOICE_MUTED = booleanPreferencesKey("voice_muted")
        val SELECTED_TTS_VOICE = stringPreferencesKey("selected_tts_voice")
        val EMOTION_MODE = stringPreferencesKey("emotion_mode")
        val ONLINE_SEARCH = booleanPreferencesKey("online_search_enabled")
        val CONTINUOUS_VOICE = booleanPreferencesKey("continuous_voice")
        val AUTO_SPEAK = booleanPreferencesKey("auto_speak")
        val BG_VOICE_SERVICE = booleanPreferencesKey("bg_voice_service")
        val WAKE_WORD_ENABLED = booleanPreferencesKey("wake_word_enabled")
        val CALL_ANNOUNCE_ENABLED = booleanPreferencesKey("call_announce_enabled")
        val CALL_ANNOUNCE_MUTED = booleanPreferencesKey("call_announce_muted")
        val QUIET_HOURS = booleanPreferencesKey("quiet_hours")
        val PRIVACY_MODE = booleanPreferencesKey("privacy_mode")
        val AUTO_READ_NOTIF = booleanPreferencesKey("auto_read_notif")
        val PERF_MODE = stringPreferencesKey("perf_mode")
        val YT_CHANNEL_NAME = stringPreferencesKey("yt_channel_name")
        val YT_CONNECTED = booleanPreferencesKey("yt_connected")

        val HYBRID_MODE = stringPreferencesKey("hybrid_mode")
        val AUTO_PROVIDER_SWITCHING = booleanPreferencesKey("auto_provider_switching")
        val PREFERRED_TEXT_PROVIDER = stringPreferencesKey("preferred_text_provider")
        val PREFERRED_IMAGE_PROVIDER = stringPreferencesKey("preferred_image_provider")
        val LOCAL_THREADS = intPreferencesKey("local_threads")
        val LOCAL_CONTEXT_SIZE = intPreferencesKey("local_context_size")
        val LOCAL_TEMPERATURE = floatPreferencesKey("local_temperature")
    }

    val settingsFlow: Flow<LocalAppSettings> = context.dataStore.data.map { prefs ->
        LocalAppSettings(
            darkTheme = prefs[Keys.DARK_THEME] ?: true,
            languageCode = prefs[Keys.LANGUAGE] ?: "bn",
            permanentVoiceIdentity = prefs[Keys.PERMANENT_VOICE_ID] ?: "Aoede",
            emotionIntensity = prefs[Keys.EMOTION_INTENSITY] ?: 1.0f,
            useCloudEmotionalTts = prefs[Keys.USE_CLOUD_TTS] ?: true,
            autoGreetOnLaunch = prefs[Keys.AUTO_GREET_ON_LAUNCH] ?: true,
            voiceSpeed = prefs[Keys.VOICE_SPEED] ?: 1.0f,
            voicePitch = prefs[Keys.VOICE_PITCH] ?: 1.08f,
            voiceVolume = prefs[Keys.VOICE_VOLUME] ?: 1.0f,
            voiceMuted = prefs[Keys.VOICE_MUTED] ?: false,
            selectedTtsVoiceName = prefs[Keys.SELECTED_TTS_VOICE] ?: "",
            emotionMode = prefs[Keys.EMOTION_MODE] ?: "AUTO",
            onlineSearchEnabled = prefs[Keys.ONLINE_SEARCH] ?: true,
            continuousVoice = prefs[Keys.CONTINUOUS_VOICE] ?: false,
            autoSpeakReplies = prefs[Keys.AUTO_SPEAK] ?: true,
            backgroundVoiceService = prefs[Keys.BG_VOICE_SERVICE] ?: false,
            wakeWordEnabled = prefs[Keys.WAKE_WORD_ENABLED] ?: false,
            callAnnouncementEnabled = prefs[Keys.CALL_ANNOUNCE_ENABLED] ?: true,
            callAnnouncementMuted = prefs[Keys.CALL_ANNOUNCE_MUTED] ?: false,
            quietHoursEnabled = prefs[Keys.QUIET_HOURS] ?: false,
            privacyMode = prefs[Keys.PRIVACY_MODE] ?: false,
            autoReadNotifications = prefs[Keys.AUTO_READ_NOTIF] ?: false,
            adaptivePerformanceMode = prefs[Keys.PERF_MODE] ?: "balanced",
            youtubeChannelName = prefs[Keys.YT_CHANNEL_NAME] ?: "",
            youtubeAccessTokenPresent = prefs[Keys.YT_CONNECTED] ?: false,
            hybridMode = prefs[Keys.HYBRID_MODE] ?: "AUTO",
            autoProviderSwitching = prefs[Keys.AUTO_PROVIDER_SWITCHING] ?: true,
            preferredTextProvider = prefs[Keys.PREFERRED_TEXT_PROVIDER] ?: "AUTO",
            preferredImageProvider = prefs[Keys.PREFERRED_IMAGE_PROVIDER] ?: "AUTO",
            localThreads = prefs[Keys.LOCAL_THREADS] ?: 4,
            localContextSize = prefs[Keys.LOCAL_CONTEXT_SIZE] ?: 2048,
            localTemperature = prefs[Keys.LOCAL_TEMPERATURE] ?: 0.65f
        )
    }

    suspend fun setDarkTheme(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DARK_THEME] = enabled }
    }

    suspend fun setLanguage(code: String) {
        context.dataStore.edit { it[Keys.LANGUAGE] = code }
    }

    suspend fun setPermanentVoiceIdentity(identity: String) {
        context.dataStore.edit { it[Keys.PERMANENT_VOICE_ID] = identity.ifBlank { "Aoede" } }
    }

    suspend fun setEmotionIntensity(intensity: Float) {
        context.dataStore.edit { it[Keys.EMOTION_INTENSITY] = intensity.coerceIn(0.5f, 1.5f) }
    }

    suspend fun setUseCloudEmotionalTts(enabled: Boolean) {
        context.dataStore.edit { it[Keys.USE_CLOUD_TTS] = enabled }
    }

    suspend fun setAutoGreetOnLaunch(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_GREET_ON_LAUNCH] = enabled }
    }

    suspend fun setVoiceParams(speed: Float, pitch: Float) {
        context.dataStore.edit {
            it[Keys.VOICE_SPEED] = speed.coerceIn(0.6f, 1.8f)
            it[Keys.VOICE_PITCH] = pitch.coerceIn(0.7f, 1.5f)
        }
    }

    suspend fun setVoiceVolume(volume: Float) {
        context.dataStore.edit { it[Keys.VOICE_VOLUME] = volume.coerceIn(0f, 1f) }
    }

    suspend fun setVoiceMuted(muted: Boolean) {
        context.dataStore.edit { it[Keys.VOICE_MUTED] = muted }
    }

    suspend fun setSelectedTtsVoiceName(voiceName: String) {
        context.dataStore.edit { it[Keys.SELECTED_TTS_VOICE] = voiceName }
    }

    suspend fun setEmotionMode(mode: String) {
        context.dataStore.edit { it[Keys.EMOTION_MODE] = mode }
    }

    suspend fun setOnlineSearchEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.ONLINE_SEARCH] = enabled }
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

    suspend fun setWakeWordEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.WAKE_WORD_ENABLED] = enabled }
    }

    suspend fun setCallAnnouncementEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.CALL_ANNOUNCE_ENABLED] = enabled }
    }

    suspend fun setCallAnnouncementMuted(muted: Boolean) {
        context.dataStore.edit { it[Keys.CALL_ANNOUNCE_MUTED] = muted }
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

    suspend fun setHybridMode(mode: String) {
        val safe = if (mode in listOf("AUTO", "ONLINE_ONLY", "OFFLINE_ONLY")) mode else "AUTO"
        context.dataStore.edit { it[Keys.HYBRID_MODE] = safe }
    }

    suspend fun setAutoProviderSwitching(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_PROVIDER_SWITCHING] = enabled }
    }

    suspend fun setPreferredTextProvider(providerId: String) {
        context.dataStore.edit { it[Keys.PREFERRED_TEXT_PROVIDER] = providerId.ifBlank { "AUTO" } }
    }

    suspend fun setPreferredImageProvider(providerId: String) {
        context.dataStore.edit { it[Keys.PREFERRED_IMAGE_PROVIDER] = providerId.ifBlank { "AUTO" } }
    }

    suspend fun setLocalInferenceTuning(threads: Int, contextSize: Int, temperature: Float) {
        context.dataStore.edit {
            it[Keys.LOCAL_THREADS] = threads.coerceIn(1, 8)
            it[Keys.LOCAL_CONTEXT_SIZE] = contextSize.coerceIn(512, 4096)
            it[Keys.LOCAL_TEMPERATURE] = temperature.coerceIn(0.05f, 1.4f)
        }
    }
}
