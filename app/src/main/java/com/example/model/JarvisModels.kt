package com.example.model

enum class JarvisPhase {
    STANDBY,
    LISTENING,
    PROCESSING,
    EXECUTING,
    SPEAKING,
    ERROR
}

enum class JarvisActionType {
    NONE,
    SET_TIMER,
    SET_ALARM,
    TOGGLE_FLASHLIGHT,
    OPEN_APP,
    WEB_SEARCH,
    CREATE_CALENDAR_EVENT,
    READ_DEVICE_STATUS,
    OPEN_SETTINGS,
    CANCEL_TIMERS,
    STOP_HANDS_FREE
}

data class JarvisAction(
    val type: JarvisActionType = JarvisActionType.NONE,
    val label: String = "",
    val seconds: Int = 0,
    val hour: Int = -1,
    val minute: Int = -1,
    val enabled: Boolean? = null,
    val query: String = "",
    val appName: String = "",
    val settingTarget: String = ""
)

data class TelemetryMetric(
    val label: String,
    val value: String
)

data class LiveUpdateCard(
    val title: String,
    val subtitle: String,
    val category: String,
    val statusBadge: String,
    val metrics: List<TelemetryMetric> = emptyList()
)

data class JarvisAiResponse(
    val spokenResponse: String,
    val action: JarvisAction,
    val liveCard: LiveUpdateCard? = null
)

data class ActiveTimer(
    val id: String,
    val label: String,
    val totalSeconds: Int,
    val remainingSeconds: Int,
    val isRunning: Boolean = true
)

data class DeviceTelemetry(
    val batteryPercent: Int = 0,
    val isCharging: Boolean = false,
    val batteryTempC: Float = 0f,
    val networkType: String = "Checking…",
    val availableRamMb: Long = 0L,
    val totalRamMb: Long = 0L,
    val mediaVolumePercent: Int = 0,
    val torchEnabled: Boolean = false,
    val currentTimeFormatted: String = "--:--",
    val currentDateFormatted: String = ""
)

data class ConversationItem(
    val id: String,
    val timestampFormatted: String,
    val userCommand: String,
    val spokenResponse: String,
    val actionSummary: String? = null,
    val actionSuccess: Boolean = true,
    val liveCard: LiveUpdateCard? = null,
    val isError: Boolean = false
)

data class JarvisSettings(
    val handsFreeEnabled: Boolean = true,
    val requireWakeWord: Boolean = false,
    val autoSpeakEnabled: Boolean = true,
    val speechRate: Float = 1.05f
)

sealed interface AiCallState {
    data object Idle : AiCallState
    data object Loading : AiCallState
    data class Streaming(val partialText: String) : AiCallState
    data class Success(val response: JarvisAiResponse) : AiCallState
    data class Error(val message: String) : AiCallState
}
