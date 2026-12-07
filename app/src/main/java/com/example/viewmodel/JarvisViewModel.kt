package com.example.viewmodel

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.ChatTurn
import com.example.ai.JarvisAiRepository
import com.example.data.SettingsRepository
import com.example.model.ActiveTimer
import com.example.model.ConversationItem
import com.example.model.DeviceTelemetry
import com.example.model.JarvisActionType
import com.example.model.JarvisPhase
import com.example.model.JarvisSettings
import com.example.model.LiveUpdateCard
import com.example.model.TelemetryMetric
import com.example.system.DeviceTelemetryProvider
import com.example.system.JarvisActionExecutor
import com.example.voice.VoiceEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

private const val TAG = "JarvisViewModel"
private const val MAX_SILENT_RETRIES = 12

class JarvisViewModel(application: Application) : AndroidViewModel(application) {

    private val aiRepository = JarvisAiRepository()
    private val settingsRepository = SettingsRepository(application)
    private val telemetryProvider = DeviceTelemetryProvider(application)
    private val actionExecutor = JarvisActionExecutor(application, telemetryProvider)

    val settings: StateFlow<JarvisSettings> = settingsRepository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, JarvisSettings())

    private val _phase = MutableStateFlow(JarvisPhase.STANDBY)
    val phase: StateFlow<JarvisPhase> = _phase.asStateFlow()

    private val _telemetry = MutableStateFlow(telemetryProvider.readSnapshot())
    val telemetry: StateFlow<DeviceTelemetry> = _telemetry.asStateFlow()

    private val _activeTimers = MutableStateFlow<List<ActiveTimer>>(emptyList())
    val activeTimers: StateFlow<List<ActiveTimer>> = _activeTimers.asStateFlow()

    private val _conversation = MutableStateFlow<List<ConversationItem>>(emptyList())
    val conversation: StateFlow<List<ConversationItem>> = _conversation.asStateFlow()

    private val _liveTranscript = MutableStateFlow("")
    val liveTranscript: StateFlow<String> = _liveTranscript.asStateFlow()

    private val _micAmplitude = MutableStateFlow(0f)
    val micAmplitude: StateFlow<Float> = _micAmplitude.asStateFlow()

    private val _hasMicPermission = MutableStateFlow(false)
    val hasMicPermission: StateFlow<Boolean> = _hasMicPermission.asStateFlow()

    private val _statusNotice = MutableStateFlow<String?>(null)
    val statusNotice: StateFlow<String?> = _statusNotice.asStateFlow()

    private val chatHistory = mutableListOf<ChatTurn>()
    private var activeCommandJob: Job? = null
    private var relistenJob: Job? = null
    private var consecutiveSilentTimeouts = 0
    private var handsFreeSessionActive = false

    private val voiceEngine = VoiceEngine(
        context = application,
        onPartialTranscript = { partial ->
            _liveTranscript.value = partial
        },
        onFinalTranscript = { transcript ->
            consecutiveSilentTimeouts = 0
            handleSpokenTranscript(transcript)
        },
        onRmsAmplitude = { amp ->
            _micAmplitude.value = amp
        },
        onSpeechTimeoutOrNoMatch = {
            handleSilentTimeout()
        },
        onRecognizerError = { msg ->
            handsFreeSessionActive = false
            _phase.value = JarvisPhase.ERROR
            _statusNotice.value = msg
        },
        onTtsStart = {
            _phase.value = JarvisPhase.SPEAKING
        },
        onTtsDone = {
            onSpeechPlaybackComplete()
        }
    )

    val isSpeechRecognitionAvailable: Boolean
        get() = voiceEngine.isRecognitionAvailable

    init {
        startTelemetryTicker()
        startTimerTicker()
        observeSettings()
    }

    private fun observeSettings() {
        viewModelScope.launch {
            settings.collect { current ->
                voiceEngine.updateSpeechRate(current.speechRate)
                if (!current.handsFreeEnabled) {
                    handsFreeSessionActive = false
                }
            }
        }
    }

    private fun startTelemetryTicker() {
        viewModelScope.launch {
            while (isActive) {
                _telemetry.value = telemetryProvider.readSnapshot()
                delay(1_500L)
            }
        }
    }

    private fun startTimerTicker() {
        viewModelScope.launch {
            while (isActive) {
                delay(1_000L)
                val finishedTimers = mutableListOf<ActiveTimer>()
                _activeTimers.update { list ->
                    list.mapNotNull { timer ->
                        if (!timer.isRunning) {
                            timer
                        } else if (timer.remainingSeconds <= 1) {
                            finishedTimers += timer
                            null
                        } else {
                            timer.copy(remainingSeconds = timer.remainingSeconds - 1)
                        }
                    }
                }
                finishedTimers.forEach { timer ->
                    val alertText = "Time is up. Your ${timer.label} countdown has completed."
                    appendConversationItem(
                        ConversationItem(
                            id = UUID.randomUUID().toString(),
                            timestampFormatted = currentTimestamp(),
                            userCommand = "Timer Alert",
                            spokenResponse = alertText,
                            actionSummary = "TIMER COMPLETED • ${timer.label.uppercase()}",
                            actionSuccess = true,
                            liveCard = LiveUpdateCard(
                                title = "Timer Completed",
                                subtitle = timer.label,
                                category = "TIMER",
                                statusBadge = "ELAPSED",
                                metrics = listOf(
                                    TelemetryMetric("Duration", "${timer.totalSeconds}s"),
                                    TelemetryMetric("Completed", currentTimestamp())
                                )
                            )
                        )
                    )
                    if (settings.value.autoSpeakEnabled && _phase.value != JarvisPhase.LISTENING) {
                        voiceEngine.speak(alertText)
                    }
                }
            }
        }
    }

    fun updateMicPermission(granted: Boolean) {
        _hasMicPermission.value = granted
        if (granted && _statusNotice.value?.contains("Microphone", ignoreCase = true) == true) {
            _statusNotice.value = null
        }
    }

    fun onReactorTapped() {
        when (_phase.value) {
            JarvisPhase.LISTENING -> {
                handsFreeSessionActive = false
                relistenJob?.cancel()
                voiceEngine.stopListening()
                _liveTranscript.value = ""
                _phase.value = JarvisPhase.STANDBY
            }
            JarvisPhase.SPEAKING -> {
                voiceEngine.stopSpeaking()
                if (settings.value.handsFreeEnabled && _hasMicPermission.value) {
                    beginListeningSession(fromHandsFreeLoop = true)
                } else {
                    _phase.value = JarvisPhase.STANDBY
                }
            }
            JarvisPhase.PROCESSING, JarvisPhase.EXECUTING -> {
                activeCommandJob?.cancel()
                _liveTranscript.value = ""
                _phase.value = JarvisPhase.STANDBY
            }
            JarvisPhase.STANDBY, JarvisPhase.ERROR -> {
                if (!_hasMicPermission.value) {
                    _statusNotice.value = "Grant microphone permission to speak, or type a command below."
                    return
                }
                if (!voiceEngine.isRecognitionAvailable) {
                    _statusNotice.value = "Speech recognition service is unavailable on this device. Type a command below."
                    return
                }
                consecutiveSilentTimeouts = 0
                handsFreeSessionActive = settings.value.handsFreeEnabled
                beginListeningSession(fromHandsFreeLoop = false)
            }
        }
    }

    private fun beginListeningSession(fromHandsFreeLoop: Boolean) {
        relistenJob?.cancel()
        if (!_hasMicPermission.value || !voiceEngine.isRecognitionAvailable) {
            _phase.value = JarvisPhase.STANDBY
            return
        }
        if (!fromHandsFreeLoop) {
            _statusNotice.value = null
        }
        _liveTranscript.value = ""
        _phase.value = JarvisPhase.LISTENING
        voiceEngine.startListening()
    }

    private fun handleSilentTimeout() {
        if (handsFreeSessionActive && settings.value.handsFreeEnabled &&
            consecutiveSilentTimeouts < MAX_SILENT_RETRIES
        ) {
            consecutiveSilentTimeouts++
            relistenJob?.cancel()
            relistenJob = viewModelScope.launch {
                delay(450L)
                if (handsFreeSessionActive && _phase.value == JarvisPhase.LISTENING) {
                    voiceEngine.startListening()
                }
            }
        } else {
            handsFreeSessionActive = false
            _liveTranscript.value = ""
            _phase.value = JarvisPhase.STANDBY
        }
    }

    private fun handleSpokenTranscript(rawTranscript: String) {
        val currentSettings = settings.value
        val cleaned = if (currentSettings.requireWakeWord) {
            val lower = rawTranscript.lowercase(Locale.getDefault())
            val wakeIdx = lower.indexOf("jarvis")
            if (wakeIdx < 0) {
                // Ignore background speech when wake word is required
                _liveTranscript.value = ""
                if (handsFreeSessionActive && currentSettings.handsFreeEnabled) {
                    relistenJob?.cancel()
                    relistenJob = viewModelScope.launch {
                        delay(350L)
                        beginListeningSession(fromHandsFreeLoop = true)
                    }
                } else {
                    _phase.value = JarvisPhase.STANDBY
                }
                return
            }
            rawTranscript.substring(wakeIdx + "jarvis".length)
                .trimStart(',', '.', ':', ';', ' ')
                .ifBlank { "Hello Jarvis" }
        } else {
            rawTranscript
        }

        submitCommand(cleaned)
    }

    fun submitCommand(command: String) {
        val trimmed = command.trim()
        if (trimmed.isEmpty()) return

        relistenJob?.cancel()
        voiceEngine.stopListening()
        voiceEngine.stopSpeaking()
        activeCommandJob?.cancel()

        _statusNotice.value = null
        _liveTranscript.value = ""
        _phase.value = JarvisPhase.PROCESSING

        activeCommandJob = viewModelScope.launch {
            try {
                val snapshot = telemetryProvider.readSnapshot()
                _telemetry.value = snapshot

                val aiResponse = aiRepository.processCommand(
                    command = trimmed,
                    telemetry = snapshot,
                    activeTimersCount = _activeTimers.value.size,
                    recentHistory = chatHistory,
                    onStreamingText = { partialReply ->
                        _liveTranscript.value = partialReply
                    }
                )

                _phase.value = JarvisPhase.EXECUTING
                val execResult = actionExecutor.execute(aiResponse.action)

                execResult.createdTimer?.let { newTimer ->
                    _activeTimers.update { it + newTimer }
                }
                if (execResult.cancelTimers) {
                    _activeTimers.value = emptyList()
                }
                if (execResult.stopHandsFree) {
                    handsFreeSessionActive = false
                }

                // Refresh telemetry immediately after hardware actions like torch
                _telemetry.value = telemetryProvider.readSnapshot()

                chatHistory.add(ChatTurn(trimmed, aiResponse.spokenResponse))
                if (chatHistory.size > 12) {
                    chatHistory.removeAt(0)
                }

                val item = ConversationItem(
                    id = UUID.randomUUID().toString(),
                    timestampFormatted = currentTimestamp(),
                    userCommand = trimmed,
                    spokenResponse = aiResponse.spokenResponse,
                    actionSummary = execResult.summary,
                    actionSuccess = execResult.success,
                    liveCard = aiResponse.liveCard
                )
                appendConversationItem(item)
                _liveTranscript.value = ""

                if (settings.value.autoSpeakEnabled &&
                    aiResponse.action.type != JarvisActionType.STOP_HANDS_FREE
                ) {
                    _phase.value = JarvisPhase.SPEAKING
                    voiceEngine.speak(aiResponse.spokenResponse)
                } else {
                    onSpeechPlaybackComplete()
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Command timed out", e)
                handleCommandError(trimmed, "Response timed out. Please try your command again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Command failed", e)
                val message = e.localizedMessage ?: "Unable to process command."
                handleCommandError(trimmed, message)
            }
        }
    }

    private fun handleCommandError(command: String, errorMessage: String) {
        _liveTranscript.value = ""
        _phase.value = JarvisPhase.ERROR
        _statusNotice.value = errorMessage
        appendConversationItem(
            ConversationItem(
                id = UUID.randomUUID().toString(),
                timestampFormatted = currentTimestamp(),
                userCommand = command,
                spokenResponse = errorMessage,
                actionSummary = "EXECUTION ERROR",
                actionSuccess = false,
                isError = true
            )
        )
    }

    private fun onSpeechPlaybackComplete() {
        if (handsFreeSessionActive && settings.value.handsFreeEnabled && _hasMicPermission.value) {
            relistenJob?.cancel()
            relistenJob = viewModelScope.launch {
                delay(450L)
                if (handsFreeSessionActive && settings.value.handsFreeEnabled) {
                    beginListeningSession(fromHandsFreeLoop = true)
                } else {
                    _phase.value = JarvisPhase.STANDBY
                }
            }
        } else {
            _phase.value = JarvisPhase.STANDBY
        }
    }

    fun toggleTimerRunning(timerId: String) {
        _activeTimers.update { list ->
            list.map { timer ->
                if (timer.id == timerId) timer.copy(isRunning = !timer.isRunning) else timer
            }
        }
    }

    fun dismissTimer(timerId: String) {
        _activeTimers.update { list -> list.filterNot { it.id == timerId } }
    }

    fun setHandsFreeEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setHandsFreeEnabled(enabled)
            if (!enabled) {
                handsFreeSessionActive = false
                relistenJob?.cancel()
            }
        }
    }

    fun setRequireWakeWord(required: Boolean) {
        viewModelScope.launch {
            settingsRepository.setRequireWakeWord(required)
        }
    }

    fun setAutoSpeakEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setAutoSpeakEnabled(enabled)
            if (!enabled) {
                voiceEngine.stopSpeaking()
                if (_phase.value == JarvisPhase.SPEAKING) {
                    _phase.value = JarvisPhase.STANDBY
                }
            }
        }
    }

    fun setSpeechRate(rate: Float) {
        viewModelScope.launch {
            settingsRepository.setSpeechRate(rate)
        }
    }

    fun clearConversation() {
        _conversation.value = emptyList()
        chatHistory.clear()
        _statusNotice.value = null
    }

    fun dismissNotice() {
        _statusNotice.value = null
        if (_phase.value == JarvisPhase.ERROR) {
            _phase.value = JarvisPhase.STANDBY
        }
    }

    private fun appendConversationItem(item: ConversationItem) {
        _conversation.update { listOf(item) + it }
    }

    private fun currentTimestamp(): String =
        SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())

    override fun onCleared() {
        super.onCleared()
        relistenJob?.cancel()
        activeCommandJob?.cancel()
        voiceEngine.destroy()
        telemetryProvider.unregister()
    }
}
