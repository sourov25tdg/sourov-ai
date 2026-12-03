package com.example.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.example.data.TtsVoiceOption
import com.example.data.VoiceAssistantLanguageMode
import com.example.localization.AppLanguage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

data class TtsState(
    val isReady: Boolean = false,
    val speakingMessageId: String? = null,
    val isMuted: Boolean = false,
    val selectedVoiceName: String = "",
    val availableVoices: List<TtsVoiceOption> = emptyList(),
    val error: TtsError? = null,
)

enum class TtsError {
    ENGINE_UNAVAILABLE,
    LANGUAGE_NOT_SUPPORTED,
}

object LanguageDetector {
    fun detectLanguage(
        text: String,
        mode: VoiceAssistantLanguageMode,
        fallbackLanguage: AppLanguage,
    ): AppLanguage {
        return when (mode) {
            VoiceAssistantLanguageMode.BANGLA -> AppLanguage.BANGLA
            VoiceAssistantLanguageMode.ENGLISH -> AppLanguage.ENGLISH
            VoiceAssistantLanguageMode.AUTO -> {
                val hasBanglaScript = text.any { it in '\u0980'..'\u09FF' }
                if (hasBanglaScript) {
                    AppLanguage.BANGLA
                } else if (text.any { it in 'a'..'z' || it in 'A'..'Z' }) {
                    AppLanguage.ENGLISH
                } else {
                    fallbackLanguage
                }
            }
        }
    }

    fun resolveSpeechRecognizerLocale(
        mode: VoiceAssistantLanguageMode,
        defaultVoiceTag: String,
        lastDetectedLanguage: AppLanguage?,
    ): String {
        return when (mode) {
            VoiceAssistantLanguageMode.BANGLA -> "bn-BD"
            VoiceAssistantLanguageMode.ENGLISH -> "en-US"
            VoiceAssistantLanguageMode.AUTO -> {
                when (lastDetectedLanguage) {
                    AppLanguage.BANGLA -> "bn-BD"
                    AppLanguage.ENGLISH -> "en-US"
                    null -> defaultVoiceTag.ifBlank { "bn-BD" }
                }
            }
        }
    }
}

interface VoicePlayer {
    val state: StateFlow<TtsState>
    fun speak(
        text: String,
        messageId: String,
        fallbackLanguage: AppLanguage,
        speechRate: Float,
    )
    fun stop()
    fun clearError()
    fun shutdown()
    fun setMuted(muted: Boolean) {}
    fun setPreferredVoice(voiceName: String) {}
    fun refreshAvailableVoices() {}
}

class TtsController(context: Context) : VoicePlayer {
    private val appContext = context.applicationContext
    private val _state = MutableStateFlow(TtsState())
    override val state: StateFlow<TtsState> = _state.asStateFlow()

    private var tts: TextToSpeech? = null

    init {
        try {
            tts = TextToSpeech(appContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {
                            _state.value = _state.value.copy(speakingMessageId = utteranceId, error = null)
                        }

                        override fun onDone(utteranceId: String?) {
                            if (_state.value.speakingMessageId == utteranceId) {
                                _state.value = _state.value.copy(speakingMessageId = null)
                            }
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            if (_state.value.speakingMessageId == utteranceId) {
                                _state.value = _state.value.copy(speakingMessageId = null)
                            }
                        }

                        override fun onError(utteranceId: String?, errorCode: Int) {
                            if (_state.value.speakingMessageId == utteranceId) {
                                _state.value = _state.value.copy(speakingMessageId = null)
                            }
                        }
                    })
                    val loadedVoices = loadDeviceVoices(tts)
                    _state.value = _state.value.copy(
                        isReady = true,
                        availableVoices = loadedVoices,
                        error = null,
                    )
                } else {
                    runCatching { Log.w(TAG, "TextToSpeech init failed with status=$status") }
                    _state.value = _state.value.copy(
                        isReady = false,
                        error = TtsError.ENGINE_UNAVAILABLE,
                    )
                }
            }
        } catch (e: Exception) {
            runCatching { Log.e(TAG, "Failed to initialize TextToSpeech", e) }
            _state.value = _state.value.copy(isReady = false, error = TtsError.ENGINE_UNAVAILABLE)
        }
    }

    override fun refreshAvailableVoices() {
        val engine = tts ?: return
        if (!_state.value.isReady) return
        val voices = loadDeviceVoices(engine)
        _state.value = _state.value.copy(availableVoices = voices)
    }

    private fun loadDeviceVoices(engine: TextToSpeech?): List<TtsVoiceOption> {
        if (engine == null) return emptyList()
        return runCatching {
            engine.voices
                ?.filter { voice ->
                    val lang = voice.locale.language.lowercase()
                    lang == "bn" || lang == "en"
                }
                ?.sortedWith(
                    compareBy<android.speech.tts.Voice>(
                        { if (it.locale.language == "bn") 0 else 1 },
                        { it.isNetworkConnectionRequired },
                        { it.locale.toLanguageTag() },
                        { it.name },
                    ),
                )
                ?.take(16)
                ?.map { voice ->
                    val langLabel = when (voice.locale.language.lowercase()) {
                        "bn" -> "Bangla"
                        "en" -> "English"
                        else -> voice.locale.displayLanguage
                    }
                    val country = voice.locale.country.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
                    val shortId = voice.name.substringAfterLast("-").take(14)
                    TtsVoiceOption(
                        name = voice.name,
                        localeTag = voice.locale.toLanguageTag(),
                        displayLabel = "$langLabel$country • $shortId",
                        isNetworkRequired = voice.isNetworkConnectionRequired,
                    )
                }
                .orEmpty()
        }.getOrDefault(emptyList())
    }

    override fun setMuted(muted: Boolean) {
        if (muted) {
            tts?.stop()
            _state.value = _state.value.copy(isMuted = true, speakingMessageId = null)
        } else {
            _state.value = _state.value.copy(isMuted = false)
        }
    }

    override fun setPreferredVoice(voiceName: String) {
        _state.value = _state.value.copy(selectedVoiceName = voiceName.trim())
    }

    override fun speak(
        text: String,
        messageId: String,
        fallbackLanguage: AppLanguage,
        speechRate: Float,
    ) {
        if (_state.value.isMuted) {
            return
        }
        val engine = tts
        if (engine == null || !_state.value.isReady) {
            _state.value = _state.value.copy(error = TtsError.ENGINE_UNAVAILABLE)
            return
        }

        val cleanText = text.trim()
        if (cleanText.isEmpty()) return

        val hasBangla = cleanText.any { it in '\u0980'..'\u09FF' }
        val targetLocale = when {
            hasBangla -> Locale.forLanguageTag("bn-BD")
            fallbackLanguage == AppLanguage.BANGLA -> Locale.forLanguageTag("bn-BD")
            else -> Locale.US
        }

        val chosenVoiceName = _state.value.selectedVoiceName
        val matchedCustomVoice = if (chosenVoiceName.isNotBlank()) {
            runCatching {
                engine.voices?.firstOrNull {
                    it.name == chosenVoiceName &&
                        it.locale.language.equals(targetLocale.language, ignoreCase = true)
                }
            }.getOrNull()
        } else {
            null
        }

        if (matchedCustomVoice != null) {
            engine.voice = matchedCustomVoice
            _state.value = _state.value.copy(error = null)
        } else {
            val langResult = engine.setLanguage(targetLocale)
            if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                val fallbackResult = engine.setLanguage(Locale.US)
                if (fallbackResult == TextToSpeech.LANG_MISSING_DATA ||
                    fallbackResult == TextToSpeech.LANG_NOT_SUPPORTED
                ) {
                    _state.value = _state.value.copy(error = TtsError.LANGUAGE_NOT_SUPPORTED)
                    return
                }
                _state.value = _state.value.copy(error = TtsError.LANGUAGE_NOT_SUPPORTED)
            } else {
                _state.value = _state.value.copy(error = null)
            }
        }

        engine.setSpeechRate(speechRate.coerceIn(0.7f, 1.5f))
        _state.value = _state.value.copy(speakingMessageId = messageId)
        engine.speak(cleanText, TextToSpeech.QUEUE_FLUSH, null, messageId)
    }

    override fun stop() {
        tts?.stop()
        _state.value = _state.value.copy(speakingMessageId = null)
    }

    override fun clearError() {
        _state.value = _state.value.copy(error = null)
    }

    override fun shutdown() {
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (e: Exception) {
            runCatching { Log.w(TAG, "Error shutting down TTS", e) }
        } finally {
            tts = null
            _state.value = TtsState()
        }
    }

    companion object {
        private const val TAG = "TtsController"
    }
}

class SpeechInputController(
    context: Context,
    private val onListeningChanged: (Boolean) -> Unit,
    private val onPartialResult: (String) -> Unit,
    private val onFinalResult: (String) -> Unit,
    private val onError: (Int?) -> Unit,
    private val onRmsChanged: (Float) -> Unit = {},
) {
    private val appContext = context.applicationContext
    private var recognizer: SpeechRecognizer? = null

    fun isAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(appContext)

    fun startListening(localeTag: String) {
        if (!isAvailable()) {
            onListeningChanged(false)
            onRmsChanged(0f)
            onError(null)
            return
        }

        stopListening()

        val speechRecognizer = SpeechRecognizer.createSpeechRecognizer(appContext)
        recognizer = speechRecognizer

        speechRecognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                onListeningChanged(true)
            }

            override fun onBeginningOfSpeech() {}

            override fun onRmsChanged(rmsdB: Float) {
                val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                onRmsChanged(normalized)
            }

            override fun onBufferReceived(buffer: ByteArray?) {}

            override fun onEndOfSpeech() {
                onRmsChanged(0f)
                onListeningChanged(false)
            }

            override fun onError(error: Int) {
                onRmsChanged(0f)
                onListeningChanged(false)
                onError(error)
            }

            override fun onResults(results: Bundle?) {
                onRmsChanged(0f)
                onListeningChanged(false)
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val best = matches?.firstOrNull()?.trim().orEmpty()
                if (best.isNotEmpty()) {
                    onFinalResult(best)
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.trim()
                    .orEmpty()
                if (partial.isNotEmpty()) {
                    onPartialResult(partial)
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, localeTag)
            putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, false)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
        }

        onListeningChanged(true)
        speechRecognizer.startListening(intent)
    }

    fun stopListening() {
        try {
            recognizer?.stopListening()
            recognizer?.destroy()
        } catch (e: Exception) {
            runCatching { Log.w(TAG, "Error stopping SpeechRecognizer", e) }
        } finally {
            recognizer = null
            onRmsChanged(0f)
            onListeningChanged(false)
        }
    }

    companion object {
        private const val TAG = "SpeechInputController"
    }
}
