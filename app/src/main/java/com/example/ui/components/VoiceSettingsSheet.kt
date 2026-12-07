package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.JarvisSettings

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceSettingsSheet(
    settings: JarvisSettings,
    onDismiss: () -> Unit,
    onHandsFreeChanged: (Boolean) -> Unit,
    onWakeWordChanged: (Boolean) -> Unit,
    onAutoSpeakChanged: (Boolean) -> Unit,
    onSpeechRateChanged: (Float) -> Unit,
    onClearConversation: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = stringResource(R.string.voice_settings_title),
                style = MaterialTheme.typography.headlineSmall
            )

            SettingToggleRow(
                title = "Hands-Free Auto-Loop",
                subtitle = "Automatically resume listening after Jarvis finishes speaking.",
                checked = settings.handsFreeEnabled,
                onCheckedChange = onHandsFreeChanged,
                testTag = "hands_free_switch"
            )

            SettingToggleRow(
                title = stringResource(R.string.wake_word_label),
                subtitle = "Only process speech when \"Jarvis\" is spoken.",
                checked = settings.requireWakeWord,
                onCheckedChange = onWakeWordChanged,
                testTag = "wake_word_switch"
            )

            SettingToggleRow(
                title = stringResource(R.string.auto_speak_label),
                subtitle = "Read responses aloud via Text-to-Speech.",
                checked = settings.autoSpeakEnabled,
                onCheckedChange = onAutoSpeakChanged,
                testTag = "auto_speak_switch"
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.speech_rate_label),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "${"%.2f".format(settings.speechRate)}x",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Slider(
                    value = settings.speechRate,
                    onValueChange = onSpeechRateChanged,
                    valueRange = 0.75f..1.50f,
                    modifier = Modifier.testTag("speech_rate_slider")
                )
            }

            OutlinedButton(
                onClick = {
                    onClearConversation()
                    onDismiss()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("clear_feed_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.DeleteSweep,
                    contentDescription = null
                )
                Spacer(modifier = Modifier.padding(4.dp))
                Text(stringResource(R.string.clear_feed))
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 16.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}
