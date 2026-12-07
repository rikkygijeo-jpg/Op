package com.example.system

import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.net.Uri
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.Settings
import com.example.model.ActiveTimer
import com.example.model.JarvisAction
import com.example.model.JarvisActionType
import java.util.UUID

data class ActionExecutionResult(
    val summary: String?,
    val success: Boolean = true,
    val createdTimer: ActiveTimer? = null,
    val cancelTimers: Boolean = false,
    val stopHandsFree: Boolean = false
)

class JarvisActionExecutor(
    private val context: Context,
    private val telemetryProvider: DeviceTelemetryProvider
) {

    fun execute(action: JarvisAction): ActionExecutionResult {
        return when (action.type) {
            JarvisActionType.NONE -> ActionExecutionResult(summary = null)

            JarvisActionType.SET_TIMER -> executeTimer(action)

            JarvisActionType.SET_ALARM -> executeAlarm(action)

            JarvisActionType.TOGGLE_FLASHLIGHT -> executeTorch(action.enabled)

            JarvisActionType.OPEN_APP -> executeOpenApp(action.appName)

            JarvisActionType.WEB_SEARCH -> executeWebSearch(action.query)

            JarvisActionType.CREATE_CALENDAR_EVENT -> executeCalendarEvent(action.label)

            JarvisActionType.READ_DEVICE_STATUS -> {
                val snap = telemetryProvider.readSnapshot()
                ActionExecutionResult(
                    summary = "DIAGNOSTICS • ${snap.batteryPercent}% BAT • ${snap.networkType.uppercase()} • ${snap.availableRamMb}MB FREE",
                    success = true
                )
            }

            JarvisActionType.OPEN_SETTINGS -> executeOpenSettings(action.settingTarget)

            JarvisActionType.CANCEL_TIMERS -> ActionExecutionResult(
                summary = "TIMERS CLEARED",
                success = true,
                cancelTimers = true
            )

            JarvisActionType.STOP_HANDS_FREE -> ActionExecutionResult(
                summary = "HANDS-FREE PAUSED",
                success = true,
                stopHandsFree = true
            )
        }
    }

    private fun executeTimer(action: JarvisAction): ActionExecutionResult {
        val seconds = action.seconds.coerceAtLeast(1)
        val label = action.label.ifBlank { "Jarvis Timer" }

        val systemIntent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            putExtra(AlarmClock.EXTRA_LENGTH, seconds)
            putExtra(AlarmClock.EXTRA_MESSAGE, label)
            putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val dispatchedSystem = runCatching {
            if (systemIntent.resolveActivity(context.packageManager) != null) {
                context.startActivity(systemIntent)
                true
            } else {
                false
            }
        }.getOrDefault(false)

        val timer = ActiveTimer(
            id = UUID.randomUUID().toString(),
            label = label,
            totalSeconds = seconds,
            remainingSeconds = seconds,
            isRunning = true
        )

        val formattedDuration = formatSeconds(seconds)
        val tag = if (dispatchedSystem) "SYSTEM + HUD TIMER • $formattedDuration" else "HUD TIMER • $formattedDuration"
        return ActionExecutionResult(
            summary = tag,
            success = true,
            createdTimer = timer
        )
    }

    private fun executeAlarm(action: JarvisAction): ActionExecutionResult {
        val hour = action.hour
        val minute = action.minute
        if (hour !in 0..23 || minute !in 0..59) {
            return ActionExecutionResult(
                summary = "ALARM TIME INVALID",
                success = false
            )
        }
        val label = action.label.ifBlank { "Jarvis Alarm" }
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hour)
            putExtra(AlarmClock.EXTRA_MINUTES, minute)
            putExtra(AlarmClock.EXTRA_MESSAGE, label)
            putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val launched = runCatching {
            if (intent.resolveActivity(context.packageManager) != null) {
                context.startActivity(intent)
                true
            } else {
                false
            }
        }.getOrDefault(false)

        val timeText = "%02d:%02d".format(hour, minute)
        return if (launched) {
            ActionExecutionResult(summary = "ALARM SET • $timeText", success = true)
        } else {
            ActionExecutionResult(summary = "NO CLOCK APP FOR ALARM ($timeText)", success = false)
        }
    }

    private fun executeTorch(desiredState: Boolean?): ActionExecutionResult {
        val cm = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
            ?: return ActionExecutionResult("CAMERA SERVICE UNAVAILABLE", success = false)

        return runCatching {
            val flashCameraId = cm.cameraIdList.firstOrNull { id ->
                val chars = cm.getCameraCharacteristics(id)
                chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
            if (flashCameraId == null) {
                ActionExecutionResult("NO FLASH HARDWARE DETECTED", success = false)
            } else {
                val target = desiredState ?: !telemetryProvider.isTorchEnabled()
                cm.setTorchMode(flashCameraId, target)
                telemetryProvider.setTorchStateHint(target)
                ActionExecutionResult(
                    summary = if (target) "FLASHLIGHT ON" else "FLASHLIGHT OFF",
                    success = true
                )
            }
        }.getOrElse {
            ActionExecutionResult("FLASHLIGHT UNAVAILABLE", success = false)
        }
    }

    private fun executeOpenApp(requestedName: String): ActionExecutionResult {
        if (requestedName.isBlank()) {
            return ActionExecutionResult("NO APP SPECIFIED", success = false)
        }
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val apps = pm.queryIntentActivities(mainIntent, 0)
        val needle = requestedName.trim().lowercase()

        val matched = apps.firstOrNull { resolveInfo ->
            val label = resolveInfo.loadLabel(pm).toString().lowercase()
            label == needle
        } ?: apps.firstOrNull { resolveInfo ->
            val label = resolveInfo.loadLabel(pm).toString().lowercase()
            label.contains(needle) || needle.contains(label)
        }

        if (matched == null) {
            return ActionExecutionResult("APP NOT FOUND: ${requestedName.uppercase()}", success = false)
        }

        val packageName = matched.activityInfo.packageName
        val launchIntent = pm.getLaunchIntentForPackage(packageName)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return if (launchIntent != null) {
            runCatching {
                context.startActivity(launchIntent)
                ActionExecutionResult("LAUNCHED ${matched.loadLabel(pm).toString().uppercase()}", success = true)
            }.getOrElse {
                ActionExecutionResult("FAILED TO LAUNCH $requestedName", success = false)
            }
        } else {
            ActionExecutionResult("CANNOT LAUNCH $requestedName", success = false)
        }
    }

    private fun executeWebSearch(query: String): ActionExecutionResult {
        if (query.isBlank()) {
            return ActionExecutionResult("EMPTY SEARCH QUERY", success = false)
        }
        val searchIntent = Intent(Intent.ACTION_WEB_SEARCH).apply {
            putExtra(SearchManager.QUERY, query)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val launched = runCatching {
            if (searchIntent.resolveActivity(context.packageManager) != null) {
                context.startActivity(searchIntent)
                true
            } else {
                val browserIntent = Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://www.google.com/search?q=${Uri.encode(query)}")
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(browserIntent)
                true
            }
        }.getOrDefault(false)

        return if (launched) {
            ActionExecutionResult("WEB SEARCH • ${query.take(28).uppercase()}", success = true)
        } else {
            ActionExecutionResult("NO BROWSER AVAILABLE", success = false)
        }
    }

    private fun executeCalendarEvent(title: String): ActionExecutionResult {
        val eventTitle = title.ifBlank { "Jarvis Event" }
        val intent = Intent(Intent.ACTION_INSERT).apply {
            data = CalendarContract.Events.CONTENT_URI
            putExtra(CalendarContract.Events.TITLE, eventTitle)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val launched = runCatching {
            if (intent.resolveActivity(context.packageManager) != null) {
                context.startActivity(intent)
                true
            } else {
                false
            }
        }.getOrDefault(false)

        return if (launched) {
            ActionExecutionResult("CALENDAR DRAFT • ${eventTitle.uppercase()}", success = true)
        } else {
            ActionExecutionResult("NO CALENDAR APP FOUND", success = false)
        }
    }

    private fun executeOpenSettings(target: String): ActionExecutionResult {
        val action = when (target.uppercase()) {
            "WIFI" -> Settings.ACTION_WIFI_SETTINGS
            "BLUETOOTH" -> Settings.ACTION_BLUETOOTH_SETTINGS
            "SOUND" -> Settings.ACTION_SOUND_SETTINGS
            "DISPLAY" -> Settings.ACTION_DISPLAY_SETTINGS
            "BATTERY" -> Settings.ACTION_BATTERY_SAVER_SETTINGS
            else -> Settings.ACTION_SETTINGS
        }
        val intent = Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val launched = runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)

        return if (launched) {
            ActionExecutionResult("OPENED ${target.ifBlank { "SYSTEM" }.uppercase()} SETTINGS", success = true)
        } else {
            ActionExecutionResult("SETTINGS UNAVAILABLE", success = false)
        }
    }

    private fun formatSeconds(totalSeconds: Int): String {
        val hrs = totalSeconds / 3600
        val mins = (totalSeconds % 3600) / 60
        val secs = totalSeconds % 60
        return if (hrs > 0) {
            "%d:%02d:%02d".format(hrs, mins, secs)
        } else {
            "%02d:%02d".format(mins, secs)
        }
    }
}
