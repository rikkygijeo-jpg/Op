package com.example.ai

import android.util.Log
import com.example.model.DeviceTelemetry
import com.example.model.JarvisAction
import com.example.model.JarvisActionType
import com.example.model.JarvisAiResponse
import com.example.model.LiveUpdateCard
import com.example.model.TelemetryMetric
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "JarvisAiRepository"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class ChatTurn(
    val userText: String,
    val assistantSummary: String
)

class JarvisAiRepository {

    private val responseSchema = Schema.obj(
        properties = mapOf(
            "spokenResponse" to Schema.string(
                description = "Concise, natural, intelligent Jarvis-style spoken response (1 to 3 sentences, plain text without markdown)."
            ),
            "action" to Schema.obj(
                properties = mapOf(
                    "type" to Schema.enumeration(
                        values = JarvisActionType.entries.map { it.name },
                        description = "Device or assistant task to execute."
                    ),
                    "label" to Schema.string(
                        description = "Short label for timer, alarm, or calendar event."
                    ),
                    "seconds" to Schema.integer(
                        description = "Duration in seconds for SET_TIMER."
                    ),
                    "hour" to Schema.integer(
                        description = "24-hour clock hour (0-23) for SET_ALARM."
                    ),
                    "minute" to Schema.integer(
                        description = "Minute (0-59) for SET_ALARM."
                    ),
                    "enabled" to Schema.boolean(
                        description = "True or false for TOGGLE_FLASHLIGHT. Omit or null to toggle."
                    ),
                    "query" to Schema.string(
                        description = "Search query for WEB_SEARCH."
                    ),
                    "appName" to Schema.string(
                        description = "Installed app name to launch for OPEN_APP."
                    ),
                    "settingTarget" to Schema.enumeration(
                        values = listOf("GENERAL", "WIFI", "BLUETOOTH", "SOUND", "DISPLAY", "BATTERY"),
                        description = "Target system settings panel for OPEN_SETTINGS."
                    )
                ),
                optionalProperties = listOf(
                    "label",
                    "seconds",
                    "hour",
                    "minute",
                    "enabled",
                    "query",
                    "appName",
                    "settingTarget"
                )
            ),
            "liveCard" to Schema.obj(
                properties = mapOf(
                    "title" to Schema.string(description = "Short HUD card title"),
                    "subtitle" to Schema.string(description = "Brief live update summary"),
                    "category" to Schema.string(description = "Category badge such as TELEMETRY, BRIEFING, TIMER, SYSTEM, SEARCH"),
                    "statusBadge" to Schema.string(description = "Short status indicator such as ACTIVE, NOMINAL, DISPATCHED, LIVE"),
                    "metrics" to Schema.array(
                        items = Schema.obj(
                            properties = mapOf(
                                "label" to Schema.string(),
                                "value" to Schema.string()
                            )
                        ),
                        description = "Up to 4 concise key-value telemetry or update metrics."
                    )
                ),
                optionalProperties = listOf("metrics")
            )
        ),
        optionalProperties = listOf("liveCard")
    )

    private val jarvisSystemInstruction: Content = content {
        text(
            """
            You are J.A.R.V.I.S., a calm, witty, hyper-competent hands-free AI voice assistant running on Android.
            Always respond with raw JSON matching the configured schema.
            
            Rules for spokenResponse:
            - Keep spokenResponse crisp, conversational, and ready to be read aloud by Text-to-Speech (no markdown, no asterisks, no bullet symbols, no emojis).
            - Address the user respectfully and decisively, occasionally with subtle dry wit.
            - If executing a device task, confirm what you are doing cleanly in 1-2 sentences.
            - If the user asks for real-time diagnostics or system status, summarize the live telemetry snapshot provided in the prompt accurately—never invent hardware metrics.
            
            Rules for action:
            - Choose the single best action.type for the user's intent:
              - SET_TIMER: when user asks for a countdown/timer (convert minutes/hours to seconds).
              - SET_ALARM: when user asks to set an alarm for a specific clock time (24h hour, 0-59 minute).
              - TOGGLE_FLASHLIGHT: when user asks to turn flashlight/torch on, off, or toggle.
              - OPEN_APP: when user asks to open or launch an app (set appName, e.g. "Chrome", "Camera", "Settings", "YouTube").
              - WEB_SEARCH: when user asks to search the web or look up live info online (set query).
              - CREATE_CALENDAR_EVENT: when user asks to schedule a meeting, appointment, or calendar event (set label).
              - READ_DEVICE_STATUS: when user asks about battery, network, RAM, volume, time, or system diagnostics.
              - OPEN_SETTINGS: when user asks to open Wi-Fi, Bluetooth, Sound, Display, Battery, or device Settings.
              - CANCEL_TIMERS: when user asks to stop, cancel, or clear active timers.
              - STOP_HANDS_FREE: when user says "stop listening", "go to standby", "pause hands-free", or "dismiss Jarvis".
              - NONE: for general questions, briefings, calculations, explanations, or conversation.
            
            Rules for liveCard:
            - Include liveCard whenever providing real-time updates, system diagnostics, briefings, timers, alarms, or multi-step summaries.
            """.trimIndent()
        )
    }

    private fun buildGenerationConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = responseSchema()
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    // Helper needed because responseSchema property is initialized above
    private fun responseSchema(): Schema = responseSchema

    private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = buildGenerationConfig(level),
            systemInstruction = jarvisSystemInstruction
        )

    private val primaryModel by lazy {
        // gemini-4-hydrogen defaults to HIGH and rejects MINIMAL with HTTP 400; LOW minimizes latency safely.
        createModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackModel by lazy {
        createModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun processCommand(
        command: String,
        telemetry: DeviceTelemetry,
        activeTimersCount: Int,
        recentHistory: List<ChatTurn>,
        onStreamingText: (String) -> Unit
    ): JarvisAiResponse {
        val contextHeader = buildString {
            appendLine("LIVE DEVICE TELEMETRY:")
            appendLine("- Local Time: ${telemetry.currentTimeFormatted}, ${telemetry.currentDateFormatted}")
            appendLine("- Battery: ${telemetry.batteryPercent}% (${if (telemetry.isCharging) "Charging" else "Discharging"}, ${"%.1f".format(telemetry.batteryTempC)}°C)")
            appendLine("- Network: ${telemetry.networkType}")
            appendLine("- Memory: ${telemetry.availableRamMb} MB free / ${telemetry.totalRamMb} MB total")
            appendLine("- Media Volume: ${telemetry.mediaVolumePercent}%")
            appendLine("- Flashlight: ${if (telemetry.torchEnabled) "ON" else "OFF"}")
            appendLine("- Active Jarvis Timers: $activeTimersCount")
            if (recentHistory.isNotEmpty()) {
                appendLine()
                appendLine("RECENT CONVERSATION CONTEXT:")
                recentHistory.takeLast(4).forEach { turn ->
                    appendLine("User: ${turn.userText}")
                    appendLine("Jarvis: ${turn.assistantSummary}")
                }
            }
            appendLine()
            append("CURRENT USER VOICE COMMAND: $command")
        }

        val jsonString = runWithFallback { model ->
            val buffer = StringBuilder()
            model.generateContentStream(contextHeader).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    extractPartialSpokenResponse(buffer.toString())?.let { partial ->
                        if (partial.isNotBlank()) {
                            onStreamingText(partial)
                        }
                    }
                }
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("Model returned an empty response.")
        }

        return parseJarvisResponse(jsonString)
    }

    private fun extractPartialSpokenResponse(partialJson: String): String? {
        val keyIndex = partialJson.indexOf("\"spokenResponse\"")
        if (keyIndex < 0) return null
        val colonIndex = partialJson.indexOf(':', keyIndex + 16)
        if (colonIndex < 0) return null
        val startQuote = partialJson.indexOf('"', colonIndex + 1)
        if (startQuote < 0) return null

        val out = StringBuilder()
        var i = startQuote + 1
        var escaped = false
        while (i < partialJson.length) {
            val c = partialJson[i]
            if (escaped) {
                when (c) {
                    'n' -> out.append('\n')
                    't' -> out.append(' ')
                    '"' -> out.append('"')
                    '\\' -> out.append('\\')
                    else -> out.append(c)
                }
                escaped = false
            } else {
                when (c) {
                    '\\' -> escaped = true
                    '"' -> return out.toString()
                    else -> out.append(c)
                }
            }
            i++
        }
        return out.toString()
    }

    private fun parseJarvisResponse(rawJson: String): JarvisAiResponse {
        val root = JSONObject(rawJson)
        val spoken = root.optString("spokenResponse", "").trim()
        if (spoken.isBlank()) {
            throw IllegalStateException("Jarvis response missing spokenResponse.")
        }

        val actionObj = root.optJSONObject("action")
        val actionTypeStr = actionObj?.optString("type", "NONE") ?: "NONE"
        val actionType = runCatching { JarvisActionType.valueOf(actionTypeStr) }
            .getOrDefault(JarvisActionType.NONE)

        val enabledVal = if (actionObj != null && actionObj.has("enabled") && !actionObj.isNull("enabled")) {
            actionObj.optBoolean("enabled")
        } else {
            null
        }

        val action = JarvisAction(
            type = actionType,
            label = actionObj?.optString("label", "")?.trim().orEmpty(),
            seconds = actionObj?.optInt("seconds", 0) ?: 0,
            hour = actionObj?.optInt("hour", -1) ?: -1,
            minute = actionObj?.optInt("minute", -1) ?: -1,
            enabled = enabledVal,
            query = actionObj?.optString("query", "")?.trim().orEmpty(),
            appName = actionObj?.optString("appName", "")?.trim().orEmpty(),
            settingTarget = actionObj?.optString("settingTarget", "GENERAL")?.trim().orEmpty()
        )

        val cardObj = root.optJSONObject("liveCard")
        val liveCard = cardObj?.let { obj ->
            val metricsArr = obj.optJSONArray("metrics")
            val metrics = if (metricsArr != null) {
                (0 until metricsArr.length()).mapNotNull { idx ->
                    val item = metricsArr.optJSONObject(idx) ?: return@mapNotNull null
                    val label = item.optString("label", "").trim()
                    val value = item.optString("value", "").trim()
                    if (label.isNotEmpty() && value.isNotEmpty()) TelemetryMetric(label, value) else null
                }
            } else {
                emptyList()
            }
            val title = obj.optString("title", "").trim()
            if (title.isNotEmpty()) {
                LiveUpdateCard(
                    title = title,
                    subtitle = obj.optString("subtitle", "").trim(),
                    category = obj.optString("category", "LIVE").trim(),
                    statusBadge = obj.optString("statusBadge", "ACTIVE").trim(),
                    metrics = metrics
                )
            } else {
                null
            }
        }

        return JarvisAiResponse(
            spokenResponse = spoken,
            action = action,
            liveCard = liveCard
        )
    }
}
