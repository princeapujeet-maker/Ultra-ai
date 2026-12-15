package com.example.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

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

class BengaliVoiceEngine(private val context: Context) {

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var speechRecognizer: SpeechRecognizer? = null

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _rmsLevel = MutableStateFlow(0f)
    val rmsLevel: StateFlow<Float> = _rmsLevel.asStateFlow()

    private val _partialTranscript = MutableStateFlow("")
    val partialTranscript: StateFlow<String> = _partialTranscript.asStateFlow()

    private val _ttsAvailableLanguage = MutableStateFlow("Initializing...")
    val ttsAvailableLanguage: StateFlow<String> = _ttsAvailableLanguage.asStateFlow()

    private val _voiceError = MutableStateFlow<String?>(null)
    val voiceError: StateFlow<String?> = _voiceError.asStateFlow()

    private var currentSpeed = 1.0f
    private var currentPitch = 1.05f
    private var currentLangCode = "bn"

    init {
        initTts()
    }

    private fun initTts() {
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                ttsReady = true
                configureTtsLocale(currentLangCode)
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        _isSpeaking.value = true
                    }

                    override fun onDone(utteranceId: String?) {
                        _isSpeaking.value = false
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        _isSpeaking.value = false
                    }
                })
            } else {
                _ttsAvailableLanguage.value = "TTS Engine Unavailable"
            }
        }
    }

    fun configureVoice(languageCode: String, speed: Float, pitch: Float) {
        currentLangCode = languageCode
        currentSpeed = speed.coerceIn(0.5f, 2.2f)
        currentPitch = pitch.coerceIn(0.6f, 1.8f)
        if (ttsReady) {
            configureTtsLocale(languageCode)
            tts?.setSpeechRate(currentSpeed)
            tts?.setPitch(currentPitch)
        }
    }

    private fun configureTtsLocale(languageCode: String) {
        val engine = tts ?: return
        val targetLocale = when (languageCode) {
            "bn" -> Locale("bn", "BD")
            "hi" -> Locale("hi", "IN")
            else -> Locale.US
        }
        val result = engine.setLanguage(targetLocale)
        if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
            val fallbackLocale = if (languageCode == "bn") Locale("bn", "IN") else Locale.US
            val fallbackRes = engine.setLanguage(fallbackLocale)
            if (fallbackRes == TextToSpeech.LANG_MISSING_DATA || fallbackRes == TextToSpeech.LANG_NOT_SUPPORTED) {
                engine.setLanguage(Locale.US)
                _ttsAvailableLanguage.value = "English fallback (install Bengali TTS voice in Android Settings)"
            } else {
                selectFemaleVoiceIfPresent(engine, fallbackLocale)
                _ttsAvailableLanguage.value = fallbackLocale.displayName
            }
        } else {
            selectFemaleVoiceIfPresent(engine, targetLocale)
            _ttsAvailableLanguage.value = targetLocale.displayName
        }
    }

    private fun selectFemaleVoiceIfPresent(engine: TextToSpeech, locale: Locale) {
        try {
            val matching = engine.voices?.filter {
                it.locale.language == locale.language && !it.isNetworkConnectionRequired
            }.orEmpty()
            val femaleCandidate = matching.firstOrNull {
                val n = it.name.lowercase()
                "female" in n || "bn-bd-x-ban" in n || "sfg" in n || "iol" in n || "a" in n.takeLast(3)
            } ?: matching.firstOrNull()
            if (femaleCandidate != null) {
                engine.voice = femaleCandidate
            }
        } catch (_: Exception) {
        }
    }

    fun speak(text: String) {
        if (!ttsReady || text.isBlank()) return
        val clean = text
            .replace("*", "")
            .replace("#", "")
            .replace("`", "")
            .take(3500)
        tts?.setSpeechRate(currentSpeed)
        tts?.setPitch(currentPitch)
        tts?.speak(clean, TextToSpeech.QUEUE_FLUSH, null, UUID.randomUUID().toString())
    }

    fun stopSpeaking() {
        tts?.stop()
        _isSpeaking.value = false
    }

    fun startListening(
        languageCode: String,
        onResult: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        _voiceError.value = null
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            val msg = "Android SpeechRecognizer service is not available on this device/emulator."
            _voiceError.value = msg
            onError(msg)
            return
        }
        stopSpeaking() // Interrupt TTS cleanly when user starts speaking

        try {
            speechRecognizer?.destroy()
            val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
            speechRecognizer = recognizer

            val localeTag = when (languageCode) {
                "bn" -> "bn-BD"
                "hi" -> "hi-IN"
                else -> "en-US"
            }

            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    _isListening.value = true
                    _partialTranscript.value = ""
                }

                override fun onBeginningOfSpeech() {}

                override fun onRmsChanged(rmsdB: Float) {
                    _rmsLevel.value = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                }

                override fun onBufferReceived(buffer: ByteArray?) {}

                override fun onEndOfSpeech() {
                    _isListening.value = false
                    _rmsLevel.value = 0f
                }

                override fun onError(error: Int) {
                    _isListening.value = false
                    _rmsLevel.value = 0f
                    val msg = when (error) {
                        SpeechRecognizer.ERROR_AUDIO -> "Audio recording error."
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is required."
                        SpeechRecognizer.ERROR_NETWORK -> "Network error during speech recognition."
                        SpeechRecognizer.ERROR_NO_MATCH -> "কোনো কথা শোনা যায়নি, আবার বলুন (No speech matched)."
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Speech input timed out."
                        else -> "Speech recognizer error ($error)."
                    }
                    _voiceError.value = msg
                    onError(msg)
                }

                override fun onResults(results: Bundle?) {
                    _isListening.value = false
                    _rmsLevel.value = 0f
                    val text = results
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        .orEmpty()
                    _partialTranscript.value = text
                    if (text.isNotBlank()) onResult(text)
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val partial = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        .orEmpty()
                    if (partial.isNotBlank()) _partialTranscript.value = partial
                }

                override fun onEvent(eventType: Int, params: Bundle?) {}
            })

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            }
            recognizer.startListening(intent)
        } catch (e: Exception) {
            _isListening.value = false
            val msg = e.localizedMessage ?: "Failed to start voice recognition."
            _voiceError.value = msg
            onError(msg)
        }
    }

    fun stopListening() {
        _isListening.value = false
        _rmsLevel.value = 0f
        try {
            speechRecognizer?.stopListening()
        } catch (_: Exception) {
        }
    }

    fun release() {
        stopListening()
        speechRecognizer?.destroy()
        speechRecognizer = null
        tts?.stop()
        tts?.shutdown()
        tts = null
    }
}
