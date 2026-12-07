package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.ActiveTimer
import com.example.model.DeviceTelemetry
import com.example.ui.theme.AmberPulse
import com.example.ui.theme.EmeraldNominal

@Composable
fun HudTelemetryStrip(
    telemetry: DeviceTelemetry,
    activeTimers: List<ActiveTimer>,
    onToggleTimer: (String) -> Unit,
    onDismissTimer: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                TelemetryPill(
                    icon = Icons.Filled.Schedule,
                    text = telemetry.currentTimeFormatted
                )
            }
            item {
                TelemetryPill(
                    icon = if (telemetry.isCharging) Icons.Filled.BatteryChargingFull else Icons.Filled.BatteryStd,
                    text = "${telemetry.batteryPercent}%",
                    highlight = telemetry.isCharging
                )
            }
            item {
                TelemetryPill(
                    icon = Icons.Filled.Wifi,
                    text = telemetry.networkType.uppercase()
                )
            }
            item {
                TelemetryPill(
                    icon = Icons.Filled.Memory,
                    text = "${telemetry.availableRamMb}MB FREE"
                )
            }
            if (telemetry.torchEnabled) {
                item {
                    TelemetryPill(
                        icon = Icons.Filled.FlashlightOn,
                        text = "TORCH ON",
                        accentAmber = true
                    )
                }
            }
        }

        if (activeTimers.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(activeTimers, key = { it.id }) { timer ->
                    ActiveTimerChip(
                        timer = timer,
                        onToggle = { onToggleTimer(timer.id) },
                        onDismiss = { onDismissTimer(timer.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun TelemetryPill(
    icon: ImageVector,
    text: String,
    highlight: Boolean = false,
    accentAmber: Boolean = false
) {
    val tint = when {
        accentAmber -> AmberPulse
        highlight -> EmeraldNominal
        else -> MaterialTheme.colorScheme.primary
    }
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
        shape = MaterialTheme.shapes.small,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun ActiveTimerChip(
    timer: ActiveTimer,
    onToggle: () -> Unit,
    onDismiss: () -> Unit
) {
    val mins = timer.remainingSeconds / 60
    val secs = timer.remainingSeconds % 60
    val formatted = "%02d:%02d".format(mins, secs)

    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.75f),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, AmberPulse.copy(alpha = 0.65f))
    ) {
        Row(
            modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Filled.Timer,
                contentDescription = null,
                tint = AmberPulse,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "${timer.label} • $formatted",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
            IconButton(
                onClick = onToggle,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("toggle_timer_${timer.id}")
            ) {
                Icon(
                    imageVector = if (timer.isRunning) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = if (timer.isRunning) "Pause timer" else "Resume timer",
                    tint = AmberPulse,
                    modifier = Modifier.size(18.dp)
                )
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("dismiss_timer_${timer.id}")
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Dismiss timer",
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
