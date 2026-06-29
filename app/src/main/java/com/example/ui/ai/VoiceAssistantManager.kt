package com.example.ui.ai

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale

enum class TtsStatus {
    PLAYING,
    PAUSED,
    STOPPED
}

class VoiceAssistantManager private constructor(private val context: Context) : TextToSpeech.OnInitListener {

    companion object {
        @Volatile
        private var instance: VoiceAssistantManager? = null

        fun getInstance(context: Context): VoiceAssistantManager {
            return instance ?: synchronized(this) {
                instance ?: VoiceAssistantManager(context.applicationContext).also { instance = it }
            }
        }
    }

    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    private var speechRecognizer: SpeechRecognizer? = null
    private var isTtsInitialized = false

    // State properties observable by Compose UI
    var isListening by mutableStateOf(false)
        private set
    var recognizedText by mutableStateOf("")
        private set
    var rmsPower by mutableStateOf(0f)
        private set
    var currentlyPlayingMessageId by mutableStateOf<String?>(null)
        private set
    var isTtsSpeaking by mutableStateOf(false)
        private set
    var ttsStatus by mutableStateOf(TtsStatus.STOPPED)
        private set

    // Configuration Settings (Mutable and observable)
    var isVoiceAssistantEnabled by mutableStateOf(true)
    var isAutoSpeakEnabled by mutableStateOf(true)
    var speechLanguage by mutableStateOf("Auto") // "Auto", "English", "Hindi"
    var speechSpeed by mutableStateOf(1.0f) // 0.5f to 2.0f

    init {
        mainHandler.post {
            try {
                tts = TextToSpeech(context, this)
            } catch (e: Exception) {
                Log.e("VoiceAssistant", "Error creating TTS", e)
            }
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            isTtsInitialized = true
            // Default language setup
            val result = tts?.setLanguage(Locale("en", "IN"))
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                Log.e("VoiceAssistant", "Indian English language is missing or not supported")
            }

            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    mainHandler.post {
                        isTtsSpeaking = true
                        ttsStatus = TtsStatus.PLAYING
                    }
                }

                override fun onDone(utteranceId: String?) {
                    mainHandler.post {
                        isTtsSpeaking = false
                        ttsStatus = TtsStatus.STOPPED
                        currentlyPlayingMessageId = null
                    }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    mainHandler.post {
                        isTtsSpeaking = false
                        ttsStatus = TtsStatus.STOPPED
                        currentlyPlayingMessageId = null
                    }
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    mainHandler.post {
                        isTtsSpeaking = false
                        ttsStatus = TtsStatus.STOPPED
                        currentlyPlayingMessageId = null
                    }
                }
            })
        } else {
            Log.e("VoiceAssistant", "TextToSpeech initialization failed with status: $status")
        }
    }

    fun startListening(
        onPartialResult: (String) -> Unit,
        onFinalResult: (String) -> Unit,
        onErrorOccurred: (String) -> Unit
    ) {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            onErrorOccurred("Speech recognition is not available on this device.")
            return
        }

        // Interrupt any ongoing speaker playback to avoid feedback
        stopSpeaking()

        mainHandler.post {
            try {
                // Ensure fresh or active speech recognizer
                if (speechRecognizer != null) {
                    try {
                        speechRecognizer?.destroy()
                    } catch (e: Exception) {
                        // ignore
                    }
                }
                speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context)

                speechRecognizer?.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        isListening = true
                        recognizedText = ""
                        rmsPower = 0f
                    }

                    override fun onBeginningOfSpeech() {
                        isListening = true
                    }

                    override fun onRmsChanged(rmsdB: Float) {
                        rmsPower = rmsdB
                    }

                    override fun onBufferReceived(buffer: ByteArray?) {}

                    override fun onEndOfSpeech() {
                        isListening = false
                    }

                    override fun onError(error: Int) {
                        isListening = false
                        rmsPower = 0f
                        val message = when (error) {
                            SpeechRecognizer.ERROR_AUDIO -> "Audio recording failed."
                            SpeechRecognizer.ERROR_CLIENT -> "Speech recognition client error."
                            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is required."
                            SpeechRecognizer.ERROR_NETWORK -> "Internet connection unavailable."
                            SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Network speed timeout."
                            SpeechRecognizer.ERROR_NO_MATCH -> "No speech detected. Please speak closer to the mic."
                            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Speech system is busy. Please try again."
                            SpeechRecognizer.ERROR_SERVER -> "Server-side speech recognition failure."
                            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Speech input timeout."
                            else -> "Speech recognition failed."
                        }
                        Log.w("VoiceAssistant", "STT Error code: $error - $message")
                        onErrorOccurred(message)
                    }

                    override fun onResults(results: Bundle?) {
                        isListening = false
                        rmsPower = 0f
                        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        if (!matches.isNullOrEmpty()) {
                            val finalResult = matches[0]
                            recognizedText = finalResult
                            onFinalResult(finalResult)
                        } else {
                            onErrorOccurred("No speech detected.")
                        }
                    }

                    override fun onPartialResults(results: Bundle?) {
                        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        if (!matches.isNullOrEmpty()) {
                            val partialText = matches[0]
                            recognizedText = partialText
                            onPartialResult(partialText)
                        }
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })

                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    
                    val selectedLocale = when (speechLanguage) {
                        "Hindi" -> "hi-IN"
                        "English" -> "en-IN"
                        else -> "en-IN" // "Auto" default (Highly capable of Hinglish context)
                    }
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, selectedLocale)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, selectedLocale)
                    
                    if (speechLanguage == "Auto") {
                        putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, false)
                        putExtra(RecognizerIntent.EXTRA_SUPPORTED_LANGUAGES, arrayListOf("en-IN", "hi-IN"))
                    }
                    
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                }

                speechRecognizer?.startListening(intent)
            } catch (e: Exception) {
                isListening = false
                Log.e("VoiceAssistant", "Error initiating speech recognizer", e)
                onErrorOccurred(e.localizedMessage ?: "Failed to initiate voice recording.")
            }
        }
    }

    fun stopListening() {
        mainHandler.post {
            try {
                speechRecognizer?.stopListening()
                isListening = false
                rmsPower = 0f
            } catch (e: Exception) {
                Log.e("VoiceAssistant", "Error stopping speech recognizer", e)
            }
        }
    }

    fun speakText(messageId: String, text: String, force: Boolean = false) {
        if (!isVoiceAssistantEnabled && !force) return
        if (!isTtsInitialized) {
            Log.e("VoiceAssistant", "TTS is not initialized yet")
            return
        }

        mainHandler.post {
            try {
                if (currentlyPlayingMessageId == messageId && ttsStatus == TtsStatus.PLAYING) {
                    stopSpeaking()
                    return@post
                }

                stopSpeaking()

                currentlyPlayingMessageId = messageId
                ttsStatus = TtsStatus.PLAYING
                isTtsSpeaking = true

                // Auto Language Detection or Selected Locale mapping
                val loc = when (speechLanguage) {
                    "Hindi" -> Locale("hi", "IN")
                    "English" -> Locale("en", "IN")
                    else -> {
                        // "Auto" language detection: Check for Hindi/Devanagari characters
                        if (text.any { it.code in 0x0900..0x097F }) {
                            Locale("hi", "IN")
                        } else {
                            Locale("en", "IN")
                        }
                    }
                }
                
                tts?.language = loc
                tts?.setSpeechRate(speechSpeed)

                // Filter out styling syntaxes for natural text-to-speech reading
                var cleanText = text
                    .replace(Regex("`{3}json[\\s\\S]*?`{3}"), "") // remove JSON blocks
                    .replace(Regex("`{3}[\\s\\S]*?`{3}"), "") // remove markdown blocks
                    .replace(Regex("\\*\\*|\\*"), "") // remove bold/italic markdown marks
                    .replace(Regex("`"), "") // remove single ticks
                    .replace(Regex("#"), "") // remove header hashes
                    .replace(Regex("👋|🚇|🚆|🚌|🏥|🚔|📰|🌧|🚦|📍|🌱|🏛|💡"), "") // strip emojis for smoother sound
                    .trim()

                if (cleanText.isEmpty()) {
                    ttsStatus = TtsStatus.STOPPED
                    currentlyPlayingMessageId = null
                    isTtsSpeaking = false
                    return@post
                }

                val params = Bundle()
                params.putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, messageId)
                tts?.speak(cleanText, TextToSpeech.QUEUE_FLUSH, params, messageId)
            } catch (e: Exception) {
                Log.e("VoiceAssistant", "Error during TTS playback", e)
                ttsStatus = TtsStatus.STOPPED
                currentlyPlayingMessageId = null
                isTtsSpeaking = false
            }
        }
    }

    fun stopSpeaking() {
        mainHandler.post {
            try {
                tts?.stop()
                currentlyPlayingMessageId = null
                ttsStatus = TtsStatus.STOPPED
                isTtsSpeaking = false
            } catch (e: Exception) {
                Log.e("VoiceAssistant", "Error calling TTS stop", e)
            }
        }
    }

    fun release() {
        mainHandler.post {
            try {
                speechRecognizer?.destroy()
                speechRecognizer = null
            } catch (e: Exception) {
                Log.e("VoiceAssistant", "Error releasing speech recognizer", e)
            }
            try {
                tts?.stop()
                tts?.shutdown()
                tts = null
            } catch (e: Exception) {
                Log.e("VoiceAssistant", "Error releasing TTS", e)
            }
            instance = null
        }
    }
}
