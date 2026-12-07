package com.example.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import java.util.Locale
import java.util.UUID

private const val TAG = "VoiceEngine"

class VoiceEngine(
    private val context: Context,
    private val onPartialTranscript: (String) -> Unit,
    private val onFinalTranscript: (String) -> Unit,
    private val onRmsAmplitude: (Float) -> Unit,
    private val onSpeechTimeoutOrNoMatch: () -> Unit,
    private val onRecognizerError: (String) -> Unit,
    private val onTtsStart: () -> Unit,
    private val onTtsDone: () -> Unit
) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var isTtsReady = false
    private var currentSpeechRate = 1.05f
    private var isListening = false

    val isRecognitionAvailable: Boolean
        get() = SpeechRecognizer.isRecognitionAvailable(context)

    init {
        initTts()
    }

    private fun initTts() {
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val ukResult = tts?.setLanguage(Locale.UK)
                if (ukResult == TextToSpeech.LANG_MISSING_DATA ||
                    ukResult == TextToSpeech.LANG_NOT_SUPPORTED
                ) {
                    tts?.setLanguage(Locale.US)
                }
                tts?.setSpeechRate(currentSpeechRate)
                tts?.setPitch(0.95f)
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        mainHandler.post { onTtsStart() }
                    }

                    override fun onDone(utteranceId: String?) {
                        mainHandler.post { onTtsDone() }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        mainHandler.post { onTtsDone() }
                    }

                    override fun onError(utteranceId: String?, errorCode: Int) {
                        mainHandler.post { onTtsDone() }
                    }
                })
                isTtsReady = true
            } else {
                Log.w(TAG, "TextToSpeech init failed with status $status")
            }
        }
    }

    fun updateSpeechRate(rate: Float) {
        currentSpeechRate = rate
        if (isTtsReady) {
            tts?.setSpeechRate(rate)
        }
    }

    fun startListening() {
        mainHandler.post {
            if (!isRecognitionAvailable) {
                onRecognizerError("On-device speech recognition is unavailable on this device.")
                return@post
            }
            stopListeningInternal()
            val recognizer = SpeechRecognizer.createSpeechRecognizer(context.applicationContext)
            speechRecognizer = recognizer
            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    isListening = true
                }

                override fun onBeginningOfSpeech() {}

                override fun onRmsChanged(rmsdB: Float) {
                    // Typical rmsdB ranges from -2 to 10+
                    val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                    onRmsAmplitude(normalized)
                }

                override fun onBufferReceived(buffer: ByteArray?) {}

                override fun onEndOfSpeech() {
                    isListening = false
                    onRmsAmplitude(0f)
                }

                override fun onError(error: Int) {
                    isListening = false
                    onRmsAmplitude(0f)
                    when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH,
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                            onSpeechTimeoutOrNoMatch()
                        }
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                            onRecognizerError("Microphone permission is required for voice commands.")
                        }
                        SpeechRecognizer.ERROR_CLIENT -> {
                            // Usually triggered when cancelled intentionally
                        }
                        else -> {
                            onRecognizerError("Speech recognizer error ($error). Tap reactor or type below.")
                        }
                    }
                }

                override fun onResults(results: Bundle?) {
                    isListening = false
                    onRmsAmplitude(0f)
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val best = matches?.firstOrNull()?.trim().orEmpty()
                    if (best.isNotEmpty()) {
                        onFinalTranscript(best)
                    } else {
                        onSpeechTimeoutOrNoMatch()
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val partial = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                        .orEmpty()
                    if (partial.isNotEmpty()) {
                        onPartialTranscript(partial)
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) {}
            })

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                )
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1400L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1200L)
            }
            runCatching {
                recognizer.startListening(intent)
                isListening = true
            }.onFailure { e ->
                isListening = false
                onRecognizerError(e.localizedMessage ?: "Failed to start voice listener.")
            }
        }
    }

    fun stopListening() {
        mainHandler.post {
            stopListeningInternal()
        }
    }

    private fun stopListeningInternal() {
        isListening = false
        onRmsAmplitude(0f)
        runCatching {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        }
        speechRecognizer = null
    }

    fun speak(text: String) {
        mainHandler.post {
            if (!isTtsReady || text.isBlank()) {
                onTtsDone()
                return@post
            }
            val utteranceId = UUID.randomUUID().toString()
            val params = Bundle()
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
        }
    }

    fun stopSpeaking() {
        mainHandler.post {
            runCatching { tts?.stop() }
        }
    }

    fun destroy() {
        mainHandler.post {
            stopListeningInternal()
            runCatching {
                tts?.stop()
                tts?.shutdown()
            }
            tts = null
        }
    }
}
