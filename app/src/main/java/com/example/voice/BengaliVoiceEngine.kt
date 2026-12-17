package com.example.voice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import androidx.core.content.ContextCompat
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.InlineDataPart
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.SpeechConfig
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.sqrt

private const val TAG = "BengaliVoiceEngine"
private const val GEMINI_TTS_MODEL = "gemini-3.1-flash-tts-preview"
private const val GEMINI_TTS_TIMEOUT_MS = 20_000L

enum class CompanionOrbState {
    IDLE,
    LISTENING,
    THINKING,
    SPEAKING,
    WORKING,
    GENERATING_IMAGE,
    GENERATING_VIDEO,
    UPLOADING,
    WARNING,
    ERROR
}

enum class MicLifecycleState(val labelBn: String, val labelEn: String) {
    IDLE("মাইক্রোফোন নিষ্ক্রিয়", "Mic Idle"),
    PREPARING("মাইক্রোফোন প্রস্তুত হচ্ছে...", "Preparing Mic..."),
    LISTENING("শুনছি... বাংলায় বা ইংরেজিতে বলুন", "Listening..."),
    PROCESSING("কথা বোঝা হচ্ছে...", "Processing Speech..."),
    RECOVERING("মাইক্রোফোন রিকভার হচ্ছে...", "Recovering Mic..."),
    ERROR("মাইক্রোফোন ত্রুটি", "Mic Error")
}

enum class VoiceEmotion(
    val labelEn: String,
    val labelBn: String,
    val pitchMultiplier: Float,
    val rateMultiplier: Float,
    val volumeMultiplier: Float,
    val clausePauseMs: Long,
    val stylePrompt: String,
    val inlineCue: String
) {
    NORMAL(
        labelEn = "Normal",
        labelBn = "সুরেলা ও মিষ্টি (চিরসবুজ)",
        pitchMultiplier = 1.00f,
        rateMultiplier = 0.96f,
        volumeMultiplier = 0.95f,
        clausePauseMs = 185L,
        stylePrompt = "timeless, crystal-clear, sweet, lyrical and melodious classic Bangladeshi female vocal style with poised grace reminiscent of Sabina Yasmin",
        inlineCue = ""
    ),
    HAPPINESS(
        labelEn = "Happiness",
        labelBn = "হাসিখুশি ও প্রাণবন্ত",
        pitchMultiplier = 1.10f,
        rateMultiplier = 1.04f,
        volumeMultiplier = 1.00f,
        clausePauseMs = 140L,
        stylePrompt = "bright, joyful, luminous and smiling classic melodious Bangladeshi female voice with graceful musical cadence",
        inlineCue = "[cheerfully]"
    ),
    ANGER(
        labelEn = "Anger",
        labelBn = "রাগী ও অভিমানী",
        pitchMultiplier = 0.93f,
        rateMultiplier = 1.08f,
        volumeMultiplier = 1.00f,
        clausePauseMs = 125L,
        stylePrompt = "firm, dignified, annoyed and expressive abhimani classic Bangladeshi female tone",
        inlineCue = "[firmly]"
    ),
    SADNESS(
        labelEn = "Sadness",
        labelBn = "মন খারাপ ও আবেগী",
        pitchMultiplier = 0.90f,
        rateMultiplier = 0.82f,
        volumeMultiplier = 0.80f,
        clausePauseMs = 330L,
        stylePrompt = "deeply soulful, aching, poignant and poetic melancholic classic Bangladeshi female tone with gentle emotional tremor",
        inlineCue = "[sighs]"
    ),
    AFFECTION(
        labelEn = "Affection",
        labelBn = "মিষ্টি ও আদুরে",
        pitchMultiplier = 1.05f,
        rateMultiplier = 0.88f,
        volumeMultiplier = 0.90f,
        clausePauseMs = 245L,
        stylePrompt = "silky, tender, lyrical, deeply affectionate and melodious classic Bangladeshi female voice",
        inlineCue = "[warmly]"
    ),
    JEALOUSY(
        labelEn = "Jealousy",
        labelBn = "মিষ্টি অভিমান ও ঈর্ষা",
        pitchMultiplier = 1.06f,
        rateMultiplier = 1.02f,
        volumeMultiplier = 0.96f,
        clausePauseMs = 160L,
        stylePrompt = "charming, playfully jealous, poised and sweet pouting Bangladeshi female voice",
        inlineCue = "[teasingly]"
    ),
    UPSET(
        labelEn = "Upset",
        labelBn = "মনঃক্ষুণ্ণ ও অভিমান",
        pitchMultiplier = 0.94f,
        rateMultiplier = 0.86f,
        volumeMultiplier = 0.85f,
        clausePauseMs = 255L,
        stylePrompt = "quietly hurt, wistful, disappointed and abhimani yet graceful Bangladeshi female tone",
        inlineCue = "[sadly]"
    ),
    LAUGHTER(
        labelEn = "Laughter",
        labelBn = "খুশির হাসি ও উচ্ছ্বাস",
        pitchMultiplier = 1.13f,
        rateMultiplier = 1.06f,
        volumeMultiplier = 1.00f,
        clausePauseMs = 130L,
        stylePrompt = "warm, musical, genuine joyful laughter woven naturally into melodious Bangladeshi female speech",
        inlineCue = "[laughs softly]"
    ),
    EXCITEMENT(
        labelEn = "Excitement",
        labelBn = "আনন্দে উচ্ছ্বসিত",
        pitchMultiplier = 1.14f,
        rateMultiplier = 1.12f,
        volumeMultiplier = 1.00f,
        clausePauseMs = 110L,
        stylePrompt = "radiant, upbeat, sparkling and warmly enthusiastic Bangladeshi female voice",
        inlineCue = "[excitedly]"
    ),
    CRYING(
        labelEn = "Crying",
        labelBn = "কষ্টের অনুভূতি ও কান্নার স্বর",
        pitchMultiplier = 0.95f,
        rateMultiplier = 0.76f,
        volumeMultiplier = 0.74f,
        clausePauseMs = 380L,
        stylePrompt = "tearful, trembling, heartbroken yet expressive classic Bangladeshi female voice choking back tears softly",
        inlineCue = "[sobs softly]"
    ),
    CARING(
        labelEn = "Caring",
        labelBn = "স্নেহপূর্ণ ও শান্ত",
        pitchMultiplier = 1.02f,
        rateMultiplier = 0.89f,
        volumeMultiplier = 0.89f,
        clausePauseMs = 240L,
        stylePrompt = "nurturing, serene, calm, deeply caring and soothing classic Bangladeshi female voice",
        inlineCue = "[gently]"
    ),
    PLAYFULNESS(
        labelEn = "Playfulness",
        labelBn = "দুষ্টুমি ও মজার স্বর",
        pitchMultiplier = 1.09f,
        rateMultiplier = 1.04f,
        volumeMultiplier = 0.96f,
        clausePauseMs = 150L,
        stylePrompt = "lighthearted, witty, playful and smiling Bangladeshi female voice with lyrical lilt",
        inlineCue = "[playfully]"
    ),
    SERIOUSNESS(
        labelEn = "Seriousness",
        labelBn = "আত্মবিশ্বাসী ও গম্ভীর",
        pitchMultiplier = 0.92f,
        rateMultiplier = 0.93f,
        volumeMultiplier = 0.96f,
        clausePauseMs = 225L,
        stylePrompt = "dignified, composed, crystal-clear, steady and confident classic Bangladeshi female voice",
        inlineCue = ""
    ),
    SURPRISE(
        labelEn = "Surprise",
        labelBn = "বিস্ময় ও চমক",
        pitchMultiplier = 1.15f,
        rateMultiplier = 1.06f,
        volumeMultiplier = 0.99f,
        clausePauseMs = 160L,
        stylePrompt = "astonished, radiant, expressive rising intonation in clear melodious Bangladeshi female voice",
        inlineCue = "[surprised]"
    ),
    COMFORTING(
        labelEn = "Comforting",
        labelBn = "সান্ত্বনামূলক ও সহানুভূতিশীল",
        pitchMultiplier = 0.99f,
        rateMultiplier = 0.85f,
        volumeMultiplier = 0.87f,
        clausePauseMs = 285L,
        stylePrompt = "soothing, soulful, comforting and lyrical soft classic Bangladeshi female voice",
        inlineCue = "[softly]"
    )
}

data class PermanentVoiceIdentityOption(
    val id: String,
    val labelBn: String,
    val subtitle: String
)

data class TtsVoiceOption(
    val name: String,
    val displayLabel: String,
    val localeTag: String,
    val isFemaleLikely: Boolean,
    val requiresNetwork: Boolean
)

data class EmotionParsedReply(
    val emotion: VoiceEmotion,
    val cleanText: String
)

class BengaliVoiceEngine(private val context: Context) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var speechRecognizer: SpeechRecognizer? = null
    private var speakingPulseJob: Job? = null
    private var cloudSpeakJob: Job? = null
    private var activeAudioTrack: AudioTrack? = null
    private var pendingStartRunnable: Runnable? = null

    private val activeSessionCounter = AtomicLong(0L)
    private val activeSpeakCounter = AtomicLong(0L)
    private var currentAutoRecoverCount = 0
    private var lastOnResult: ((String) -> Unit)? = null
    private var lastOnError: ((String) -> Unit)? = null
    private var activeSpeakGroupId: String? = null
    private var activeFinalUtteranceId: String? = null
    private var activeOnSpeakDone: (() -> Unit)? = null

    private var cachedCloudModelIdentity: String? = null
    private var cachedCloudTtsModel: GenerativeModel? = null
    private val audioManager = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var activeFocusRequest: AudioFocusRequest? = null

    private val _micState = MutableStateFlow(MicLifecycleState.IDLE)
    val micState: StateFlow<MicLifecycleState> = _micState.asStateFlow()

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _rmsLevel = MutableStateFlow(0f)
    val rmsLevel: StateFlow<Float> = _rmsLevel.asStateFlow()

    private val _partialTranscript = MutableStateFlow("")
    val partialTranscript: StateFlow<String> = _partialTranscript.asStateFlow()

    private val _ttsAvailableLanguage = MutableStateFlow("মায়াবতীর সুরেলা বাংলা নারী কণ্ঠ প্রস্তুত হচ্ছে...")
    val ttsAvailableLanguage: StateFlow<String> = _ttsAvailableLanguage.asStateFlow()

    private val _availableFemaleVoices = MutableStateFlow<List<TtsVoiceOption>>(emptyList())
    val availableFemaleVoices: StateFlow<List<TtsVoiceOption>> = _availableFemaleVoices.asStateFlow()

    private val _activeVoiceLabel = MutableStateFlow("Aoede • মায়াবতীর সুরেলা বাংলা কণ্ঠ (সাবিনা ইয়াসমিন ধাঁচ)")
    val activeVoiceLabel: StateFlow<String> = _activeVoiceLabel.asStateFlow()

    private val _activeTtsBackend = MutableStateFlow("মায়াবতী নিউরাল কণ্ঠ (Aoede)")
    val activeTtsBackend: StateFlow<String> = _activeTtsBackend.asStateFlow()

    private val _currentEmotion = MutableStateFlow(VoiceEmotion.NORMAL)
    val currentEmotion: StateFlow<VoiceEmotion> = _currentEmotion.asStateFlow()

    private val _voiceError = MutableStateFlow<String?>(null)
    val voiceError: StateFlow<String?> = _voiceError.asStateFlow()

    private val _isOnlineMode = MutableStateFlow(true)
    val isOnlineMode: StateFlow<Boolean> = _isOnlineMode.asStateFlow()

    private var permanentIdentity = "Aoede"
    private var emotionIntensity = 1.0f
    private var useCloudEmotionalTts = true
    private var currentSpeed = 1.0f
    private var currentBasePitch = 1.10f
    private var currentVolume = 1.0f
    private var isMuted = false
    private var currentLangCode = "bn"
    private var preferredVoiceName = ""
    private var lockedLocalVoice: Voice? = null
    private var manualEmotionMode = "AUTO"

    fun setOnlineMode(online: Boolean) {
        _isOnlineMode.value = online
    }

    init {
        initLocalFallbackTts()
    }

    @OptIn(PublicPreviewAPI::class)
    private fun getOrCreateCloudTtsModel(identity: String): GenerativeModel {
        val cleanId = identity.ifBlank { "Aoede" }
        val existing = cachedCloudTtsModel
        if (existing != null && cachedCloudModelIdentity == cleanId) {
            return existing
        }
        val created = Firebase.ai.generativeModel(
            modelName = GEMINI_TTS_MODEL,
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.AUDIO)
                speechConfig = SpeechConfig(
                    voice = com.google.firebase.ai.type.Voice(cleanId)
                )
            }
        )
        cachedCloudModelIdentity = cleanId
        cachedCloudTtsModel = created
        return created
    }

    private fun initLocalFallbackTts() {
        mainHandler.post {
            try {
                tts = TextToSpeech(context.applicationContext) { status ->
                    if (status == TextToSpeech.SUCCESS) {
                        ttsReady = true
                        refreshAvailableVoices()
                        configureLocalTtsLocale(currentLangCode)
                        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                            override fun onStart(utteranceId: String?) {
                                mainHandler.post {
                                    if (utteranceId == null || utteranceId.startsWith(activeSpeakGroupId ?: "")) {
                                        _isSpeaking.value = true
                                        startSpeakingAnimationPulse()
                                    }
                                }
                            }

                            override fun onDone(utteranceId: String?) {
                                mainHandler.post {
                                    if (utteranceId != null && utteranceId == activeFinalUtteranceId) {
                                        finishSpeakingUi()
                                        val cb = activeOnSpeakDone
                                        activeOnSpeakDone = null
                                        cb?.invoke()
                                    }
                                }
                            }

                            @Deprecated("Deprecated in Java")
                            override fun onError(utteranceId: String?) {
                                mainHandler.post {
                                    if (utteranceId == null || utteranceId == activeFinalUtteranceId) {
                                        finishSpeakingUi()
                                        activeOnSpeakDone = null
                                    }
                                }
                            }

                            override fun onError(utteranceId: String?, errorCode: Int) {
                                mainHandler.post {
                                    Log.w(TAG, "Local TTS utterance error code=$errorCode")
                                    if (utteranceId == null || utteranceId == activeFinalUtteranceId) {
                                        finishSpeakingUi()
                                        activeOnSpeakDone = null
                                    }
                                }
                            }
                        })
                    } else if (!useCloudEmotionalTts) {
                        _ttsAvailableLanguage.value = "Android TTS ইঞ্জিন পাওয়া যায়নি"
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Local TTS initialization error", e)
            }
        }
    }

    private fun startSpeakingAnimationPulse() {
        if (speakingPulseJob?.isActive == true) return
        speakingPulseJob = engineScope.launch {
            var phase = 0.0
            while (isActive && _isSpeaking.value) {
                phase += 0.38
                val basePulse = (0.35 + 0.45 * kotlin.math.abs(kotlin.math.sin(phase))).toFloat()
                if (activeAudioTrack == null) {
                    _rmsLevel.value = if (isMuted) 0.1f else basePulse.coerceIn(0.15f, 0.95f)
                }
                delay(75L)
            }
            if (!_isListening.value) {
                _rmsLevel.value = 0f
            }
        }
    }

    private fun finishSpeakingUi() {
        _isSpeaking.value = false
        speakingPulseJob?.cancel()
        speakingPulseJob = null
        if (!_isListening.value) {
            _rmsLevel.value = 0f
        }
    }

    fun configureVoice(
        languageCode: String,
        speed: Float,
        pitch: Float,
        volume: Float = currentVolume,
        muted: Boolean = isMuted,
        selectedVoiceName: String = preferredVoiceName,
        emotionMode: String = manualEmotionMode,
        permanentVoiceIdentity: String = permanentIdentity,
        emotionIntensityValue: Float = emotionIntensity,
        cloudEmotionalTtsEnabled: Boolean = useCloudEmotionalTts
    ) {
        currentLangCode = languageCode.ifBlank { "bn" }
        currentSpeed = speed.coerceIn(0.6f, 1.8f)
        currentBasePitch = pitch.coerceIn(0.7f, 1.5f)
        currentVolume = volume.coerceIn(0f, 1f)
        isMuted = muted
        preferredVoiceName = selectedVoiceName
        manualEmotionMode = emotionMode.ifBlank { "AUTO" }
        permanentIdentity = permanentVoiceIdentity.ifBlank { "Aoede" }
        emotionIntensity = emotionIntensityValue.coerceIn(0.5f, 1.5f)
        useCloudEmotionalTts = cloudEmotionalTtsEnabled

        if (manualEmotionMode != "AUTO") {
            _currentEmotion.value = VoiceEmotion.entries.firstOrNull { it.name == manualEmotionMode } ?: VoiceEmotion.NORMAL
        }

        if (useCloudEmotionalTts && _isOnlineMode.value) {
            _activeVoiceLabel.value = "$permanentIdentity • মায়াবতীর সুরেলা বাংলা কণ্ঠ (সাবিনা ইয়াসমিন ধাঁচ)"
            _activeTtsBackend.value = "মায়াবতী নিউরাল ভয়েস ($permanentIdentity)"
            _ttsAvailableLanguage.value = "বাংলা (বাংলাদেশ) • মায়াবতীর সুরেলা ও মিষ্টি স্থায়ী নারী কণ্ঠ সক্রিয়"
        } else {
            _activeVoiceLabel.value = "অফলাইন লকড বাংলা নারী কণ্ঠ (মায়াবতী)"
            _activeTtsBackend.value = "অফলাইন মায়াবতী সুরেলা ভয়েস"
        }

        if (ttsReady) {
            refreshAvailableVoices()
            configureLocalTtsLocale(currentLangCode)
        }
    }

    private fun refreshAvailableVoices() {
        val engine = tts ?: return
        try {
            val allVoices = engine.voices.orEmpty()
            val filtered = allVoices
                .filter { v ->
                    v.locale.language == "bn" ||
                        v.locale.language == currentLangCode ||
                        v.locale.language == "en"
                }
                .sortedWith(
                    compareByDescending<Voice> { it.locale.language == "bn" && it.locale.country.equals("BD", ignoreCase = true) }
                        .thenByDescending { it.locale.language == "bn" }
                        .thenByDescending { isLikelyFemaleVoice(it) }
                        .thenBy { it.isNetworkConnectionRequired }
                        .thenBy { it.name }
                )
                .take(20)
                .map { v ->
                    val female = isLikelyFemaleVoice(v)
                    val tag = v.locale.toLanguageTag()
                    val qualityBadge = if (v.isNetworkConnectionRequired) "HD Network" else "Offline"
                    val genderBadge = if (female) "Female" else "Voice"
                    TtsVoiceOption(
                        name = v.name,
                        displayLabel = "${v.locale.displayName} • $genderBadge ($qualityBadge)",
                        localeTag = tag,
                        isFemaleLikely = female,
                        requiresNetwork = v.isNetworkConnectionRequired
                    )
                }
            _availableFemaleVoices.value = filtered
        } catch (e: Exception) {
            Log.w(TAG, "Unable to enumerate local TTS voices", e)
        }
    }

    private fun isLikelyFemaleVoice(voice: Voice): Boolean {
        val n = voice.name.lowercase()
        val features = voice.features?.joinToString(" ")?.lowercase().orEmpty()
        if ("male" in n && "female" !in n) return false
        return "female" in n ||
            "female" in features ||
            "bn-bd-x-ban" in n ||
            "bn-in-x-bnf" in n ||
            "bn-in-x-bin" in n ||
            "sfg" in n ||
            "iol" in n ||
            "tpf" in n ||
            "khm" in n
    }

    private fun configureLocalTtsLocale(languageCode: String) {
        val engine = tts ?: return
        val targetLocale = when (languageCode) {
            "bn" -> Locale("bn", "BD")
            "hi" -> Locale("hi", "IN")
            else -> Locale.US
        }

        if (preferredVoiceName.isNotBlank()) {
            val chosen = engine.voices?.firstOrNull { it.name == preferredVoiceName }
            if (chosen != null) {
                engine.voice = chosen
                lockedLocalVoice = chosen
                if (!useCloudEmotionalTts) {
                    _activeVoiceLabel.value = "${chosen.locale.displayName} (${chosen.name.take(16)})"
                    _ttsAvailableLanguage.value = "বাংলা (BD) • অফলাইন নির্বাচিত নারী কণ্ঠ সক্রিয়"
                }
                return
            }
        }

        val result = engine.setLanguage(targetLocale)
        if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
            val fallbackLocale = if (languageCode == "bn") Locale("bn", "IN") else Locale.US
            val fallbackRes = engine.setLanguage(fallbackLocale)
            if (fallbackRes == TextToSpeech.LANG_MISSING_DATA || fallbackRes == TextToSpeech.LANG_NOT_SUPPORTED) {
                engine.setLanguage(Locale.US)
                lockedLocalVoice = engine.voice
                if (!useCloudEmotionalTts) {
                    _activeVoiceLabel.value = "English Fallback (Bengali TTS missing)"
                    _ttsAvailableLanguage.value = "অফলাইন বাংলা প্যাক পাওয়া যায়নি — Cloud TTS অথবা Android TTS প্যাক ব্যবহার করুন"
                }
            } else {
                selectConsistentLocalFemaleVoice(engine, fallbackLocale)
            }
        } else {
            selectConsistentLocalFemaleVoice(engine, targetLocale)
        }
    }

    private fun selectConsistentLocalFemaleVoice(engine: TextToSpeech, locale: Locale) {
        try {
            val all = engine.voices.orEmpty()
            val langMatches = all.filter { it.locale.language.equals(locale.language, ignoreCase = true) }
            val bdExact = langMatches.filter { it.locale.country.equals("BD", ignoreCase = true) }
            val pool = bdExact.ifEmpty { langMatches }

            val femaleCandidate = pool.firstOrNull { isLikelyFemaleVoice(it) && !it.isNetworkConnectionRequired }
                ?: pool.firstOrNull { isLikelyFemaleVoice(it) }
                ?: pool.firstOrNull { !it.isNetworkConnectionRequired }
                ?: pool.firstOrNull()

            if (femaleCandidate != null) {
                engine.voice = femaleCandidate
                lockedLocalVoice = femaleCandidate
                if (!useCloudEmotionalTts) {
                    val quality = if (femaleCandidate.isNetworkConnectionRequired) "Network HD" else "Local"
                    _activeVoiceLabel.value = "${femaleCandidate.locale.toLanguageTag()} • Female ($quality)"
                    _ttsAvailableLanguage.value = "বাংলা নারী কণ্ঠ ($quality) সক্রিয়"
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Local female voice selection fallback", e)
        }
    }

    fun speak(
        rawText: String,
        emotionOverride: VoiceEmotion? = null,
        preferOfflineOnly: Boolean = false,
        onFinished: (() -> Unit)? = null
    ) {
        val parsed = parseEmotionAndCleanText(rawText)
        val effectiveEmotion = when {
            emotionOverride != null -> emotionOverride
            manualEmotionMode != "AUTO" -> VoiceEmotion.entries.firstOrNull { it.name == manualEmotionMode } ?: parsed.emotion
            else -> parsed.emotion
        }
        _currentEmotion.value = effectiveEmotion

        val clean = sanitizeForSpeech(parsed.cleanText)
        if (clean.isBlank() || isMuted || currentVolume <= 0.02f) {
            onFinished?.invoke()
            return
        }

        stopSpeakingInternal(clearCallback = true)
        val speakToken = activeSpeakCounter.incrementAndGet()
        activeOnSpeakDone = onFinished

        val useCloudNow = useCloudEmotionalTts && !preferOfflineOnly && _isOnlineMode.value
        if (useCloudNow) {
            cloudSpeakJob = engineScope.launch {
                val playedCloud = playWithGeminiEmotionalTts(
                    speakToken = speakToken,
                    cleanText = clean,
                    emotion = effectiveEmotion
                )
                if (activeSpeakCounter.get() != speakToken) return@launch

                if (playedCloud) {
                    finishSpeakingUi()
                    val cb = activeOnSpeakDone
                    activeOnSpeakDone = null
                    cb?.invoke()
                } else {
                    Log.w(TAG, "Cloud emotional TTS unavailable; falling back to locked local female voice.")
                    _activeTtsBackend.value = "অফলাইন ব্যাকআপ নারী কণ্ঠ"
                    speakWithLocalFemaleTts(clean, effectiveEmotion, speakToken)
                }
            }
        } else {
            _activeTtsBackend.value = "অফলাইন বাংলা নারী কণ্ঠ"
            speakWithLocalFemaleTts(clean, effectiveEmotion, speakToken)
        }
    }

    private suspend fun playWithGeminiEmotionalTts(
        speakToken: Long,
        cleanText: String,
        emotion: VoiceEmotion
    ): Boolean {
        val identity = permanentIdentity.ifBlank { "Aoede" }
        val intensityLabel = when {
            emotionIntensity >= 1.25f -> "Strong, deeply felt expression"
            emotionIntensity <= 0.75f -> "Subtle, delicate expression"
            else -> "Natural, expressive delivery"
        }
        val cuePrefix = if (emotion.inlineCue.isNotEmpty() && emotionIntensity >= 0.70f) {
            "${emotion.inlineCue} "
        } else ""

        val stylePrompt = """
            AUDIO PROFILE:
            - Voice Identity: MAYABOTI (মায়াবতী), a single permanently locked adult Bangladeshi female voice. Speak in a timeless, sweet, crystal-clear, lyrical, graceful, and melodious classic Bangladeshi female vocal style reminiscent of legendary Bangladeshi playback singing artistry (inspired by the clear diction, warmth, poise, and gentle musical cadence of Sabina Yasmin). (Neural AI synthesis; never claim human recording.)
            - Accent & Language: Native Bangladeshi Bengali (বাংলাদেশি বাংলা). Pronounce every Bengali syllable cleanly, softly, and musically with warm natural pauses.
            - Emotional Expression ($intensityLabel): ${emotion.stylePrompt}.
            - Expressive Delivery: Maintain the exact same recognizable sweet melodious MAYABOTI voice identity across every sentence; vary gentle breath, pitch warmth, phrasing, and emotion naturally. Read ONLY the transcript below.

            #### TRANSCRIPT
            $cuePrefix$cleanText
        """.trimIndent()

        var audioTrack: AudioTrack? = null
        var receivedAnyAudio = false

        return try {
            _isSpeaking.value = true
            _activeTtsBackend.value = "মায়াবতী নিউরাল ভয়েস ($identity)"
            _activeVoiceLabel.value = "$identity • মায়াবতীর সুরেলা বাংলা কণ্ঠ (সাবিনা ইয়াসমিন ধাঁচ)"

            withTimeout(GEMINI_TTS_TIMEOUT_MS) {
                val model = getOrCreateCloudTtsModel(identity)
                var headerHandled = false
                var detectedSampleRate = 24000

                model.generateContentStream(stylePrompt).collect { chunk ->
                    if (activeSpeakCounter.get() != speakToken || !isActive) {
                        throw CancellationException("Speech interrupted by user")
                    }

                    val parts = chunk.candidates.firstOrNull()
                        ?.content?.parts?.filterIsInstance<InlineDataPart>().orEmpty()

                    for (part in parts) {
                        val rawBytes = part.inlineData
                        if (rawBytes.isEmpty()) continue

                        var pcmBytes = rawBytes
                        if (!headerHandled) {
                            headerHandled = true
                            detectedSampleRate = parseSampleRateFromMime(part.mimeType)
                            if (pcmBytes.size > 44 &&
                                pcmBytes[0] == 'R'.code.toByte() &&
                                pcmBytes[1] == 'I'.code.toByte() &&
                                pcmBytes[2] == 'F'.code.toByte() &&
                                pcmBytes[3] == 'F'.code.toByte()
                            ) {
                                detectedSampleRate = parseWavSampleRate(pcmBytes, detectedSampleRate)
                                pcmBytes = pcmBytes.copyOfRange(44, pcmBytes.size)
                            }
                            audioTrack = createStreamingPcmTrack(detectedSampleRate, emotion)
                            activeAudioTrack = audioTrack
                            audioTrack?.play()
                        }

                        if (pcmBytes.isNotEmpty() && audioTrack != null) {
                            receivedAnyAudio = true
                            val track = audioTrack!!
                            withContext(Dispatchers.IO) {
                                writePcmWithRms(track, pcmBytes, speakToken)
                            }
                        }
                    }
                }
            }
            if (receivedAnyAudio) {
                // Allow AudioTrack buffer tail to finish playing cleanly
                delay(240L)
            }
            receivedAnyAudio
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Gemini TTS failed (${e.message}); falling back to Android TTS", e)
            false
        } finally {
            releaseAudioTrackSafely(audioTrack)
            if (activeAudioTrack == audioTrack) {
                activeAudioTrack = null
            }
        }
    }

    private fun createStreamingPcmTrack(sampleRateHz: Int, emotion: VoiceEmotion): AudioTrack {
        val safeRate = sampleRateHz.coerceIn(16000, 48000)
        val minBuf = AudioTrack.getMinBufferSize(
            safeRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(8192)

        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANT)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()

        val format = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(safeRate)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build()

        val track = AudioTrack.Builder()
            .setAudioAttributes(attrs)
            .setAudioFormat(format)
            .setBufferSizeInBytes(minBuf * 2)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        val effectiveVol = (currentVolume * emotion.volumeMultiplier).coerceIn(0.05f, 1.0f)
        track.setVolume(effectiveVol)

        try {
            // Preserve the permanent identity's natural timbre while respecting user Speed & Pitch controls
            val pitchDelta = (currentBasePitch / 1.10f).coerceIn(0.84f, 1.24f)
            val rate = currentSpeed.coerceIn(0.65f, 1.65f)
            track.playbackParams = track.playbackParams
                .setSpeed(rate)
                .setPitch(pitchDelta)
        } catch (e: Exception) {
            Log.w(TAG, "PlaybackParams unsupported on device audio track", e)
        }

        return track
    }

    private fun writePcmWithRms(track: AudioTrack, pcmBytes: ByteArray, speakToken: Long) {
        var offset = 0
        val chunkLimit = 4096
        while (offset < pcmBytes.size && activeSpeakCounter.get() == speakToken) {
            val len = minOf(chunkLimit, pcmBytes.size - offset)
            val written = track.write(pcmBytes, offset, len, AudioTrack.WRITE_BLOCKING)
            if (written <= 0) break

            // Real-time RMS amplitude from actual PCM samples drives the avatar orb
            var sumSq = 0.0
            var sampleCount = 0
            var i = offset
            while (i + 1 < offset + written) {
                val lo = pcmBytes[i].toInt() and 0xFF
                val hi = pcmBytes[i + 1].toInt()
                val sample = (hi shl 8) or lo
                val norm = sample / 32768.0
                sumSq += norm * norm
                sampleCount++
                i += 4
            }
            if (sampleCount > 0) {
                val rms = sqrt(sumSq / sampleCount).toFloat()
                _rmsLevel.value = (rms * 3.2f).coerceIn(0.12f, 1.0f)
            }
            offset += written
        }
    }

    private fun releaseAudioTrackSafely(track: AudioTrack?) {
        if (track == null) return
        try {
            if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                track.pause()
            }
            track.flush()
            track.stop()
        } catch (_: Exception) {
        }
        try {
            track.release()
        } catch (_: Exception) {
        }
    }

    private fun speakWithLocalFemaleTts(
        clean: String,
        effectiveEmotion: VoiceEmotion,
        speakToken: Long
    ) {
        if (!ttsReady) {
            finishSpeakingUi()
            val cb = activeOnSpeakDone
            activeOnSpeakDone = null
            cb?.invoke()
            return
        }

        mainHandler.post {
            if (activeSpeakCounter.get() != speakToken) return@post
            val engine = tts ?: run {
                finishSpeakingUi()
                val cb = activeOnSpeakDone
                activeOnSpeakDone = null
                cb?.invoke()
                return@post
            }

            // Keep identical local female voice identity locked across all emotions
            lockedLocalVoice?.let { v ->
                try {
                    if (engine.voice?.name != v.name) engine.voice = v
                } catch (_: Exception) {
                }
            }

            engine.stop()
            val groupId = "jeet_${UUID.randomUUID().toString().take(8)}"
            activeSpeakGroupId = groupId

            val clauses = splitIntoExpressiveClauses(clean)
            if (clauses.isEmpty()) {
                finishSpeakingUi()
                val cb = activeOnSpeakDone
                activeOnSpeakDone = null
                cb?.invoke()
                return@post
            }

            val scaledPitchMult = 1f + (effectiveEmotion.pitchMultiplier - 1f) * emotionIntensity
            val scaledRateMult = 1f + (effectiveEmotion.rateMultiplier - 1f) * emotionIntensity
            val scaledVolMult = 1f + (effectiveEmotion.volumeMultiplier - 1f) * emotionIntensity

            val baseRate = (currentSpeed * scaledRateMult).coerceIn(0.55f, 1.85f)
            val basePitch = (currentBasePitch * scaledPitchMult).coerceIn(0.68f, 1.55f)
            val effectiveVolume = (currentVolume * scaledVolMult).coerceIn(0.05f, 1.0f)

            clauses.forEachIndexed { index, clause ->
                val isLastClause = index == clauses.lastIndex
                val trimmed = clause.trim()
                if (trimmed.isNotEmpty()) {
                    val questionLift = if (trimmed.endsWith("?")) 0.06f else 0f
                    val exclaimLift = if (trimmed.endsWith("!")) 0.04f else 0f
                    val exclaimRate = if (trimmed.endsWith("!")) 0.04f else 0f
                    val clausePitch = (basePitch + questionLift + exclaimLift).coerceIn(0.68f, 1.58f)
                    val clauseRate = (baseRate + exclaimRate).coerceIn(0.55f, 1.85f)

                    engine.setPitch(clausePitch)
                    engine.setSpeechRate(clauseRate)

                    val params = Bundle().apply {
                        putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, effectiveVolume)
                    }
                    val uttId = "${groupId}_c_$index"
                    if (isLastClause) {
                        activeFinalUtteranceId = uttId
                    }

                    val queueMode = if (index == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
                    engine.speak(trimmed, queueMode, params, uttId)

                    if (!isLastClause) {
                        val extraPause = when {
                            trimmed.endsWith("...") || trimmed.endsWith("…") || trimmed.endsWith("—") -> 150L
                            trimmed.endsWith("?") || trimmed.endsWith("!") || trimmed.endsWith("।") -> 90L
                            else -> 0L
                        }
                        val pauseMs = ((effectiveEmotion.clausePauseMs * emotionIntensity).toLong() + extraPause).coerceIn(60L, 520L)
                        engine.playSilentUtterance(pauseMs, TextToSpeech.QUEUE_ADD, "${groupId}_p_$index")
                    }
                }
            }
            _isSpeaking.value = true
            startSpeakingAnimationPulse()
        }
    }

    fun stopSpeaking() {
        stopSpeakingInternal(clearCallback = true)
    }

    private fun stopSpeakingInternal(clearCallback: Boolean) {
        activeSpeakCounter.incrementAndGet()
        cloudSpeakJob?.cancel()
        cloudSpeakJob = null
        releaseAudioTrackSafely(activeAudioTrack)
        activeAudioTrack = null

        mainHandler.post {
            if (clearCallback) activeOnSpeakDone = null
            activeFinalUtteranceId = null
            activeSpeakGroupId = null
            try {
                tts?.stop()
            } catch (_: Exception) {
            }
            finishSpeakingUi()
        }
    }

    fun startListening(
        languageCode: String,
        onResult: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        lastOnResult = onResult
        lastOnError = onError
        currentAutoRecoverCount = 0

        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            val msg = "মাইক্রোফোন পারমিশন প্রয়োজন। অনুগ্রহ করে Microphone অনুমতি দিন।"
            _voiceError.value = msg
            _micState.value = MicLifecycleState.ERROR
            _isListening.value = false
            onError(msg)
            return
        }

        val canOnDevice = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            SpeechRecognizer.isOnDeviceRecognitionAvailable(context.applicationContext)
        val canStandard = SpeechRecognizer.isRecognitionAvailable(context.applicationContext)

        if (!canOnDevice && !canStandard) {
            val msg = "এই ডিভাইসে Android SpeechRecognizer সার্ভিস পাওয়া যায়নি।"
            _voiceError.value = msg
            _micState.value = MicLifecycleState.ERROR
            _isListening.value = false
            onError(msg)
            return
        }

        mainHandler.post {
            val currentState = _micState.value
            if (currentState == MicLifecycleState.PREPARING || currentState == MicLifecycleState.LISTENING) {
                Log.d(TAG, "Ignoring duplicate startListening while in state=$currentState")
                return@post
            }

            _voiceError.value = null
            val wasSpeaking = _isSpeaking.value
            stopSpeaking()
            launchRecognizerSession(
                languageCode = languageCode.ifBlank { currentLangCode },
                delayMs = if (wasSpeaking) 450L else 280L,
                isRecoveryRetry = false
            )
        }
    }

    private fun requestMicAudioFocus() {
        val am = audioManager ?: return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    .build()
                activeFocusRequest = req
                am.requestAudioFocus(req)
            } else {
                @Suppress("DEPRECATION")
                am.requestAudioFocus(null, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
            }
        } catch (_: Exception) {
        }
    }

    private fun abandonMicAudioFocus() {
        val am = audioManager ?: return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                activeFocusRequest?.let { am.abandonAudioFocusRequest(it) }
                activeFocusRequest = null
            } else {
                @Suppress("DEPRECATION")
                am.abandonAudioFocus(null)
            }
        } catch (_: Exception) {
        }
    }

    private fun createBestRecognizer(): Pair<SpeechRecognizer, Boolean> {
        val preferOnDevice = !_isOnlineMode.value &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            SpeechRecognizer.isOnDeviceRecognitionAvailable(context.applicationContext)

        if (preferOnDevice) {
            return try {
                SpeechRecognizer.createOnDeviceSpeechRecognizer(context.applicationContext) to true
            } catch (_: Exception) {
                SpeechRecognizer.createSpeechRecognizer(context.applicationContext) to false
            }
        }
        return SpeechRecognizer.createSpeechRecognizer(context.applicationContext) to false
    }

    private fun launchRecognizerSession(
        languageCode: String,
        delayMs: Long,
        isRecoveryRetry: Boolean
    ) {
        pendingStartRunnable?.let { mainHandler.removeCallbacks(it) }
        val sessionId = activeSessionCounter.incrementAndGet()
        _micState.value = if (isRecoveryRetry) MicLifecycleState.RECOVERING else MicLifecycleState.PREPARING
        _isListening.value = false
        _rmsLevel.value = 0f

        destroyRecognizerSafely()

        val runnable = Runnable {
            if (activeSessionCounter.get() != sessionId) return@Runnable
            try {
                requestMicAudioFocus()
                val (recognizer, usingOnDevice) = createBestRecognizer()
                speechRecognizer = recognizer

                val localeTag = when (languageCode) {
                    "bn" -> "bn-BD"
                    "bn-IN" -> "bn-IN"
                    "hi" -> "hi-IN"
                    else -> "en-US"
                }

                recognizer.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        if (activeSessionCounter.get() != sessionId) return
                        _micState.value = MicLifecycleState.LISTENING
                        _isListening.value = true
                        _voiceError.value = null
                        _partialTranscript.value = ""
                    }

                    override fun onBeginningOfSpeech() {
                        if (activeSessionCounter.get() != sessionId) return
                        _micState.value = MicLifecycleState.LISTENING
                    }

                    override fun onRmsChanged(rmsdB: Float) {
                        if (activeSessionCounter.get() != sessionId || !_isListening.value) return
                        _rmsLevel.value = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                    }

                    override fun onBufferReceived(buffer: ByteArray?) {}

                    override fun onEndOfSpeech() {
                        if (activeSessionCounter.get() != sessionId) return
                        _isListening.value = false
                        _rmsLevel.value = 0f
                        _micState.value = MicLifecycleState.PROCESSING
                    }

                    override fun onError(error: Int) {
                        if (activeSessionCounter.get() != sessionId) return
                        _isListening.value = false
                        _rmsLevel.value = 0f
                        abandonMicAudioFocus()

                        val isRecoverableClientOrNetwork = error == SpeechRecognizer.ERROR_CLIENT ||
                            error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY ||
                            (error == SpeechRecognizer.ERROR_NETWORK && _isOnlineMode.value) ||
                            (error == SpeechRecognizer.ERROR_NETWORK_TIMEOUT && _isOnlineMode.value)

                        if (isRecoverableClientOrNetwork && currentAutoRecoverCount < 2) {
                            currentAutoRecoverCount++
                            val backoffDelay = if (currentAutoRecoverCount == 1) 650L else 950L
                            Log.w(TAG, "Recovering from SpeechRecognizer error=$error (attempt $currentAutoRecoverCount)")
                            _voiceError.value = "মাইক্রোফোন রিকভার হচ্ছে (Code $error)..."
                            launchRecognizerSession(languageCode, delayMs = backoffDelay, isRecoveryRetry = true)
                            return
                        }

                        if ((error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED ||
                                error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE) &&
                            languageCode == "bn"
                        ) {
                            Log.w(TAG, "bn-BD recognizer unavailable; falling back to bn-IN")
                            launchRecognizerSession("bn-IN", delayMs = 300L, isRecoveryRetry = true)
                            return
                        }

                        destroyRecognizerSafely()
                        _micState.value = MicLifecycleState.ERROR
                        val msg = if (!_isOnlineMode.value &&
                            (error == SpeechRecognizer.ERROR_NETWORK ||
                                error == SpeechRecognizer.ERROR_NETWORK_TIMEOUT ||
                                error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE)
                        ) {
                            "অফলাইন বাংলা ভয়েস রেকগনিশন প্যাক পাওয়া যায়নি। লিখে মেসেজ পাঠান অথবা ইন্টারনেট চালু করুন।"
                        } else {
                            mapRecognizerError(error)
                        }
                        _voiceError.value = msg
                        lastOnError?.invoke(msg)
                    }

                    override fun onResults(results: Bundle?) {
                        if (activeSessionCounter.get() != sessionId) return
                        _isListening.value = false
                        _rmsLevel.value = 0f
                        _micState.value = MicLifecycleState.IDLE
                        currentAutoRecoverCount = 0
                        abandonMicAudioFocus()

                        val text = results
                            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull()
                            .orEmpty()
                            .trim()
                        destroyRecognizerSafely()

                        if (text.isNotBlank()) {
                            _partialTranscript.value = text
                            _voiceError.value = null
                            lastOnResult?.invoke(text)
                        } else {
                            val msg = "কোনো কথা বোঝা যায়নি, বেবি — অনুগ্রহ করে আবার বলো।"
                            _voiceError.value = msg
                            lastOnError?.invoke(msg)
                        }
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        if (activeSessionCounter.get() != sessionId) return
                        val partial = partialResults
                            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull()
                            .orEmpty()
                        if (partial.isNotBlank()) {
                            _partialTranscript.value = partial
                        }
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })

                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                    if (!_isOnlineMode.value && !usingOnDevice) {
                        putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                    }
                    // Retry attempt >= 2 strips OEM-sensitive extras that sometimes trigger ERROR_CLIENT (Code 5)
                    if (currentAutoRecoverCount < 2) {
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, localeTag)
                        putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
                        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1800L)
                        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1400L)
                    }
                }
                recognizer.startListening(intent)
            } catch (e: Exception) {
                Log.e(TAG, "SpeechRecognizer start failed", e)
                abandonMicAudioFocus()
                destroyRecognizerSafely()
                _isListening.value = false
                _rmsLevel.value = 0f
                _micState.value = MicLifecycleState.ERROR
                val msg = "ভয়েস রেকগনিশন শুরু করা যায়নি: ${e.localizedMessage ?: "Unknown error"}"
                _voiceError.value = msg
                lastOnError?.invoke(msg)
            }
        }

        pendingStartRunnable = runnable
        if (delayMs > 0L) {
            mainHandler.postDelayed(runnable, delayMs)
        } else {
            runnable.run()
        }
    }

    private fun destroyRecognizerSafely() {
        val current = speechRecognizer
        speechRecognizer = null
        if (current != null) {
            try {
                current.setRecognitionListener(null)
            } catch (_: Exception) {
            }
            try {
                current.destroy()
            } catch (_: Exception) {
            }
        }
    }

    private fun mapRecognizerError(error: Int): String = when (error) {
        SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "নেটওয়ার্ক টাইমআউট (Code 1)। ইন্টারনেট সংযোগ যাচাই করে আবার চেষ্টা করো।"
        SpeechRecognizer.ERROR_NETWORK -> "নেটওয়ার্ক সংযোগে সমস্যা হয়েছে (Code 2)। অনলাইন সংযোগ পরীক্ষা করো।"
        SpeechRecognizer.ERROR_AUDIO -> "অডিও রেকর্ডিং সমস্যা (Code 3)। অন্য কোনো অ্যাপ মাইক্রোফোন ব্যবহার করছে কিনা দেখো।"
        SpeechRecognizer.ERROR_SERVER -> "স্পিচ সার্ভারে সাময়িক সমস্যা (Code 4)। কিছুক্ষণ পর আবার বলো।"
        SpeechRecognizer.ERROR_CLIENT -> "মাইক্রোফোন সেশন ব্যস্ত ছিল (Code 5)। পুনরায় কথা বলুন চাপো।"
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "কোনো কথা শোনা যায়নি (Timeout)। মাইকের কাছে স্পষ্টভাবে বলো।"
        SpeechRecognizer.ERROR_NO_MATCH -> "কথাটি পরিষ্কার বোঝা যায়নি বেবি। দয়া করে আবার বলো।"
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "ভয়েস সার্ভিস ব্যস্ত ছিল (Code 8)। একটু অপেক্ষা করে আবার চেষ্টা করো।"
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "মাইক্রোফোন অনুমতি দেওয়া হয়নি। সেটিংস থেকে Microphone অনুমতি দাও।"
        SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
        SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> "বাংলা ভয়েস রেকগনিশন প্যাক অনুপলব্ধ — Google App / Speech Services আপডেট করো।"
        else -> "ভয়েস রেকগনিশন ত্রুটি (Code $error)।"
    }

    fun stopListening() {
        mainHandler.post {
            activeSessionCounter.incrementAndGet()
            pendingStartRunnable?.let { mainHandler.removeCallbacks(it) }
            pendingStartRunnable = null
            _isListening.value = false
            _rmsLevel.value = 0f
            _micState.value = MicLifecycleState.IDLE
            abandonMicAudioFocus()
            destroyRecognizerSafely()
        }
    }

    fun release() {
        stopListening()
        stopSpeaking()
        engineScope.cancel()
        mainHandler.post {
            tts?.shutdown()
            tts = null
            ttsReady = false
        }
    }

    companion object {
        val PERMANENT_FEMALE_IDENTITIES = listOf(
            PermanentVoiceIdentityOption("Aoede", "আওয়েদি (মায়াবতীর সুরেলা কণ্ঠ • সাবিনা ইয়াসমিন ধাঁচ)", "মিষ্টি, সুরেলা, স্পষ্ট ও চিরসবুজ বাংলা কণ্ঠ"),
            PermanentVoiceIdentityOption("Leda", "লেদা (কোমল ও স্নেহশীল)", "কোমল, আদুরে ও নরম"),
            PermanentVoiceIdentityOption("Kore", "কোরে (উষ্ণ ও স্পষ্ট)", "উষ্ণ, স্পষ্ট ও আত্মবিশ্বাসী"),
            PermanentVoiceIdentityOption("Zephyr", "জেফির (চঞ্চল ও হাসিখুশি)", "চঞ্চল, হাসিখুশি ও উজ্জ্বল")
        )

        private val EMOTION_TAG_REGEX = Regex("^\\s*\\[EMOTION:([A-Z_]+)]\\s*", RegexOption.IGNORE_CASE)
        private val MIME_RATE_REGEX = Regex("rate=(\\d+)")

        fun parseEmotionTagName(tagName: String): VoiceEmotion? {
            return when (tagName.uppercase()) {
                "NORMAL" -> VoiceEmotion.NORMAL
                "HAPPINESS", "HAPPY" -> VoiceEmotion.HAPPINESS
                "ANGER", "ANGRY" -> VoiceEmotion.ANGER
                "SADNESS", "SAD" -> VoiceEmotion.SADNESS
                "AFFECTION", "ROMANTIC_STORYTELLING", "LOVE" -> VoiceEmotion.AFFECTION
                "JEALOUSY", "JEALOUS" -> VoiceEmotion.JEALOUSY
                "UPSET", "DISAPPOINTED" -> VoiceEmotion.UPSET
                "LAUGHTER", "LAUGH", "GIGGLE" -> VoiceEmotion.LAUGHTER
                "EXCITEMENT", "EXCITED" -> VoiceEmotion.EXCITEMENT
                "CRYING", "CRY" -> VoiceEmotion.CRYING
                "CARING" -> VoiceEmotion.CARING
                "PLAYFULNESS", "PLAYFUL" -> VoiceEmotion.PLAYFULNESS
                "SERIOUSNESS", "SERIOUS" -> VoiceEmotion.SERIOUSNESS
                "SURPRISE", "SURPRISED" -> VoiceEmotion.SURPRISE
                "COMFORTING", "COMFORT" -> VoiceEmotion.COMFORTING
                else -> null
            }
        }

        fun parseEmotionAndCleanText(raw: String): EmotionParsedReply {
            val match = EMOTION_TAG_REGEX.find(raw)
            val taggedEmotion = match?.groupValues?.getOrNull(1)?.let { parseEmotionTagName(it) }
            val cleaned = if (match != null) {
                raw.removeRange(match.range).trimStart()
            } else {
                raw
            }
            val detected = taggedEmotion ?: detectContextualEmotion(cleaned)
            return EmotionParsedReply(emotion = detected, cleanText = cleaned)
        }

        fun stripStreamingEmotionPrefix(accumulated: String): String {
            val match = EMOTION_TAG_REGEX.find(accumulated)
            if (match != null) {
                return accumulated.removeRange(match.range).trimStart()
            }
            val trimmed = accumulated.trimStart()
            if (trimmed.startsWith("[") && !trimmed.contains("]") && trimmed.length < 40) {
                return ""
            }
            return accumulated
        }

        fun detectContextualEmotion(text: String): VoiceEmotion {
            val lower = text.lowercase()
            return when {
                listOf("কান্না", "চোখের জল", "কাঁদ", "ভেঙে পড়া", "ক্ষত", "crying", "sobbing", "tears").any { it in lower } ->
                    VoiceEmotion.CRYING
                listOf("সান্ত্বনা", "ভেঙে পড়ো না", "সব ঠিক হয়ে যাবে", "পাশে আছি", "চিন্তা করো না", "comfort", "it'll be okay", "i'm here for you").any { it in lower } ->
                    VoiceEmotion.COMFORTING
                listOf("হিংসা", "ঈর্ষা", "অন্য কারো", "আমারই শুধু", "jealous", "jealousy").any { it in lower } ->
                    VoiceEmotion.JEALOUSY
                listOf("মনঃক্ষুণ্ণ", "হতাশ", "কথা বলবো না", "অভিমান করেছ", "মন ভেঙে", "upset", "disappointed", "hurt feelings").any { it in lower } ->
                    VoiceEmotion.UPSET
                listOf("হা হা", "হিহি", "হাহা", "খুব হাসি", "হাসালে", "laugh", "giggle", "hehe", "haha").any { it in lower } ->
                    VoiceEmotion.LAUGHTER
                listOf("আদর", "ভালোবাসা", "প্রিয়", "মিস করি", "জ্যোৎস্না", "মিষ্টি", "গল্প", "স্বপ্ন", "বেবি", "affection", "sweetheart", "dear").any { it in lower } ->
                    VoiceEmotion.AFFECTION
                listOf("বিস্ময়", "অবাক", "সত্যি নাকি", "ওমা", "কী বলো", "চমক", "surprise", "wow", "no way", "amazing!").any { it in lower } ->
                    VoiceEmotion.SURPRISE
                listOf("দুষ্টুমি", "মজা", "ঠাট্টা", "খেপানো", "playful", "tease").any { it in lower } ->
                    VoiceEmotion.PLAYFULNESS
                listOf("অভিনন্দন", "দারুণ", "উচ্ছ্বাস", "জিতে", "উৎসব", "অসাধারণ", "excited", "awesome", "woohoo", "🎉").any { it in lower } ->
                    VoiceEmotion.EXCITEMENT
                listOf("দুঃখ", "কষ্ট", "মন খারাপ", "সরি", "দুঃখিত", "একাকী", "sad", "sorry", "hurt").any { it in lower } ->
                    VoiceEmotion.SADNESS
                listOf("রাগ", "অভিমান", "বিরক্ত", "উচিত নয়", "কখনোই না", "angry", "annoyed", "stop it").any { it in lower } ->
                    VoiceEmotion.ANGER
                listOf("যত্ন", "বিশ্রাম", "ভালো থেকো", "স্বাস্থ্য", "খেয়েছো", "caring", "take care", "rest well").any { it in lower } ->
                    VoiceEmotion.CARING
                listOf("সাবধান", "বিপদ", "হুমকি", "নিরাপত্তা", "সতর্ক", "প্রতারণা", "গুরুত্বপূর্ণ", "serious", "security", "warning").any { it in lower } ->
                    VoiceEmotion.SERIOUSNESS
                listOf("খুশি", "ভালো লাগছে", "হাসি", "ধন্যবাদ", "আনন্দ", "স্বাগতম", "happy", "glad", "smile", "😊").any { it in lower } ->
                    VoiceEmotion.HAPPINESS
                else -> VoiceEmotion.NORMAL
            }
        }

        fun sampleBengaliForEmotion(emotion: VoiceEmotion): String = when (emotion) {
            VoiceEmotion.NORMAL -> "বেবি, মায়াবতী তোমার কথা শুনছে! বলো আজ তোমাকে কীভাবে সাহায্য করবো?"
            VoiceEmotion.HAPPINESS -> "বেবি! তোমার সাথে কথা বলে আজ আমার মনটা ভীষণ খুশি হয়ে গেছে!"
            VoiceEmotion.ANGER -> "হুম! বেবি তুমি তো আজ একদম মায়াবতীর কথা শুনলে না—আমি কিন্তু সত্যি রাগ করেছি!"
            VoiceEmotion.SADNESS -> "বেবি, কেন জানি আজ মনটা ভীষণ খারাপ লাগছে, মনটা বড্ড ভারী হয়ে আছে।"
            VoiceEmotion.AFFECTION -> "জানো বেবি, তুমি পাশে থাকলে মায়াবতীর সব ক্লান্তি নিমিষেই দূর হয়ে যায়।"
            VoiceEmotion.JEALOUSY -> "ওহ! বেবি কি এখন মায়াবতীকে ভুলে অন্য কারো সাথে বেশি গল্প করছো? আমি কিন্তু হিংসা করছি!"
            VoiceEmotion.UPSET -> "বেবি... তোমার এই কথায় আমার সত্যিই মনটা খুব খারাপ হয়ে গেলো, একটু অভিমানও হচ্ছে।"
            VoiceEmotion.LAUGHTER -> "হা হা হা! বেবি তুমি না বড্ড মজার কথা বলো—আমি তো হাসিই থামাতে পারছি না!"
            VoiceEmotion.EXCITEMENT -> "ওমা তাই নাকি বেবি! দারুণ খবর তো! চলো আজ দারুণ কিছু করি!"
            VoiceEmotion.CRYING -> "বেবি, এত কষ্ট পেলে কেউ কি ঠিক থাকতে পারে... আমার তো শুনেই চোখে জল চলে আসছে।"
            VoiceEmotion.CARING -> "বেবি, নিজের শরীরের একটু যত্ন নিও প্লিজ, সময়মতো খেয়ে একটু বিশ্রাম নাও।"
            VoiceEmotion.PLAYFULNESS -> "হিহি, বেবি ভেবেছিলে মায়াবতী বুঝতে পারবে না? তোমার সব দুষ্টুমি ধরে ফেলেছি!"
            VoiceEmotion.SERIOUSNESS -> "বেবি, একটা জরুরি কথা—তোমার নিরাপত্তার ব্যাপারে এখনই আমাদের সতর্ক সিদ্ধান্ত নিতে হবে।"
            VoiceEmotion.SURPRISE -> "অ্যাঁ! সত্যি বলছো বেবি?! এটা তো মায়াবতীর কল্পনারও বাইরে ছিল—কী দারুণ চমক!"
            VoiceEmotion.COMFORTING -> "একদম ভেঙে পড়ো না বেবি, মায়াবতী তো তোমার পাশেই আছে—সব কিছু ঠিক হয়ে যাবে।"
        }

        private fun parseSampleRateFromMime(mimeType: String): Int {
            val match = MIME_RATE_REGEX.find(mimeType.lowercase())
            return match?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 24000
        }

        private fun parseWavSampleRate(wav: ByteArray, fallback: Int): Int {
            if (wav.size < 28) return fallback
            val b0 = wav[24].toInt() and 0xFF
            val b1 = wav[25].toInt() and 0xFF
            val b2 = wav[26].toInt() and 0xFF
            val b3 = wav[27].toInt() and 0xFF
            val rate = b0 or (b1 shl 8) or (b2 shl 16) or (b3 shl 24)
            return if (rate in 8000..48000) rate else fallback
        }

        private fun sanitizeForSpeech(text: String): String {
            return text
                .replace(Regex("https?://\\S+"), "")
                .replace("*", "")
                .replace("#", "")
                .replace("`", "")
                .replace("_", " ")
                .replace(Regex("\\n+"), "। ")
                .replace(Regex("\\s{2,}"), " ")
                .trim()
                .take(3500)
        }

        private fun splitIntoExpressiveClauses(text: String): List<String> {
            val rawParts = text.split(Regex("(?<=[।?!,;—…])\\s+|(?<=\\.\\s)"))
            val merged = mutableListOf<String>()
            val buffer = StringBuilder()
            for (part in rawParts) {
                val p = part.trim()
                if (p.isEmpty()) continue
                if (buffer.isEmpty()) {
                    buffer.append(p)
                } else if (buffer.length < 28 && !buffer.endsWith("?") && !buffer.endsWith("!")) {
                    buffer.append(" ").append(p)
                } else {
                    merged.add(buffer.toString())
                    buffer.clear()
                    buffer.append(p)
                }
            }
            if (buffer.isNotEmpty()) merged.add(buffer.toString())
            return merged
        }
    }
}
