package com.example.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Hearing
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.model.ActiveTimer
import com.example.model.ConversationItem
import com.example.model.DeviceTelemetry
import com.example.model.JarvisPhase
import com.example.model.JarvisSettings
import com.example.ui.components.ArcReactorOrb
import com.example.ui.components.ConversationFeedCard
import com.example.ui.components.HudTelemetryStrip
import com.example.ui.components.StandbyQuickMatrix
import com.example.ui.components.VoiceSettingsSheet
import com.example.ui.theme.ArcCyan
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.DeepHudNavy
import com.example.ui.theme.EmeraldNominal
import com.example.ui.theme.ObsidianVoid
import com.example.viewmodel.JarvisViewModel

@Composable
fun JarvisScreen(
    viewModel: JarvisViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val phase by viewModel.phase.collectAsStateWithLifecycle()
    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
    val activeTimers by viewModel.activeTimers.collectAsStateWithLifecycle()
    val conversation by viewModel.conversation.collectAsStateWithLifecycle()
    val liveTranscript by viewModel.liveTranscript.collectAsStateWithLifecycle()
    val micAmplitude by viewModel.micAmplitude.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val hasMicPermission by viewModel.hasMicPermission.collectAsStateWithLifecycle()
    val statusNotice by viewModel.statusNotice.collectAsStateWithLifecycle()

    var showSettingsSheet by rememberSaveable { mutableStateOf(false) }
    var textInput by rememberSaveable { mutableStateOf("") }
    var requestedPermissionOnce by rememberSaveable { mutableStateOf(false) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.updateMicPermission(granted)
        if (granted) {
            viewModel.onReactorTapped()
        }
    }

    LaunchedEffect(Unit) {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        viewModel.updateMicPermission(granted)
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
                viewModel.updateMicPermission(granted)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val handleReactorClick = {
        if (!hasMicPermission) {
            requestedPermissionOnce = true
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        } else {
            viewModel.onReactorTapped()
        }
    }

    val sendTypedCommand = {
        if (textInput.isNotBlank()) {
            viewModel.submitCommand(textInput)
            textInput = ""
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = ObsidianVoid,
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .drawBehind {
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                ObsidianVoid,
                                DeepHudNavy,
                                ObsidianVoid
                            )
                        )
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                ArcCyan.copy(alpha = 0.08f),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.5f, size.height * 0.24f),
                            radius = size.minDimension * 0.65f
                        ),
                        radius = size.minDimension * 0.65f,
                        center = Offset(size.width * 0.5f, size.height * 0.24f)
                    )
                }
        ) {
            val isWideLayout = maxWidth >= 720.dp

            if (isWideLayout) {
                ExpandedJarvisHud(
                    phase = phase,
                    telemetry = telemetry,
                    activeTimers = activeTimers,
                    conversation = conversation,
                    liveTranscript = liveTranscript,
                    micAmplitude = micAmplitude,
                    settings = settings,
                    hasMicPermission = hasMicPermission,
                    requestedPermissionOnce = requestedPermissionOnce,
                    statusNotice = statusNotice,
                    textInput = textInput,
                    onTextInputChange = { textInput = it },
                    onSendCommand = sendTypedCommand,
                    onReactorClick = handleReactorClick,
                    onToggleHandsFree = { viewModel.setHandsFreeEnabled(!settings.handsFreeEnabled) },
                    onOpenSettings = { showSettingsSheet = true },
                    onRequestMic = {
                        requestedPermissionOnce = true
                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    },
                    onOpenAppSettings = {
                        context.startActivity(
                            Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", context.packageName, null)
                            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    },
                    onDismissNotice = { viewModel.dismissNotice() },
                    onToggleTimer = { viewModel.toggleTimerRunning(it) },
                    onDismissTimer = { viewModel.dismissTimer(it) },
                    onRunPreset = { viewModel.submitCommand(it) }
                )
            } else {
                CompactJarvisHud(
                    phase = phase,
                    telemetry = telemetry,
                    activeTimers = activeTimers,
                    conversation = conversation,
                    liveTranscript = liveTranscript,
                    micAmplitude = micAmplitude,
                    settings = settings,
                    hasMicPermission = hasMicPermission,
                    requestedPermissionOnce = requestedPermissionOnce,
                    statusNotice = statusNotice,
                    textInput = textInput,
                    onTextInputChange = { textInput = it },
                    onSendCommand = sendTypedCommand,
                    onReactorClick = handleReactorClick,
                    onToggleHandsFree = { viewModel.setHandsFreeEnabled(!settings.handsFreeEnabled) },
                    onOpenSettings = { showSettingsSheet = true },
                    onRequestMic = {
                        requestedPermissionOnce = true
                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    },
                    onOpenAppSettings = {
                        context.startActivity(
                            Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", context.packageName, null)
                            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    },
                    onDismissNotice = { viewModel.dismissNotice() },
                    onToggleTimer = { viewModel.toggleTimerRunning(it) },
                    onDismissTimer = { viewModel.dismissTimer(it) },
                    onRunPreset = { viewModel.submitCommand(it) }
                )
            }
        }
    }

    if (showSettingsSheet) {
        VoiceSettingsSheet(
            settings = settings,
            onDismiss = { showSettingsSheet = false },
            onHandsFreeChanged = viewModel::setHandsFreeEnabled,
            onWakeWordChanged = viewModel::setRequireWakeWord,
            onAutoSpeakChanged = viewModel::setAutoSpeakEnabled,
            onSpeechRateChanged = viewModel::setSpeechRate,
            onClearConversation = viewModel::clearConversation
        )
    }
}

@Composable
private fun CompactJarvisHud(
    phase: JarvisPhase,
    telemetry: DeviceTelemetry,
    activeTimers: List<ActiveTimer>,
    conversation: List<ConversationItem>,
    liveTranscript: String,
    micAmplitude: Float,
    settings: JarvisSettings,
    hasMicPermission: Boolean,
    requestedPermissionOnce: Boolean,
    statusNotice: String?,
    textInput: String,
    onTextInputChange: (String) -> Unit,
    onSendCommand: () -> Unit,
    onReactorClick: () -> Unit,
    onToggleHandsFree: () -> Unit,
    onOpenSettings: () -> Unit,
    onRequestMic: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onDismissNotice: () -> Unit,
    onToggleTimer: (String) -> Unit,
    onDismissTimer: (String) -> Unit,
    onRunPreset: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        JarvisTopBar(
            settings = settings,
            onToggleHandsFree = onToggleHandsFree,
            onOpenSettings = onOpenSettings
        )

        HudTelemetryStrip(
            telemetry = telemetry,
            activeTimers = activeTimers,
            onToggleTimer = onToggleTimer,
            onDismissTimer = onDismissTimer
        )

        Spacer(modifier = Modifier.height(8.dp))

        // Central Interactive Reactor & Live Transcript
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ArcReactorOrb(
                phase = phase,
                micAmplitude = micAmplitude,
                handsFreeEnabled = settings.handsFreeEnabled,
                onTap = onReactorClick,
                orbSize = 152.dp
            )

            LiveTranscriptBanner(
                phase = phase,
                liveTranscript = liveTranscript,
                handsFreeEnabled = settings.handsFreeEnabled,
                requireWakeWord = settings.requireWakeWord
            )
        }

        if (!hasMicPermission) {
            MicPermissionCard(
                requestedOnce = requestedPermissionOnce,
                onRequestMic = onRequestMic,
                onOpenAppSettings = onOpenAppSettings,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            )
        }

        AnimatedVisibility(
            visible = !statusNotice.isNullOrBlank(),
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            StatusNoticeBanner(
                message = statusNotice.orEmpty(),
                onDismiss = onDismissNotice,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            )
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (conversation.isEmpty()) {
                item {
                    StandbyQuickMatrix(onRunPreset = onRunPreset)
                }
            } else {
                items(conversation, key = { it.id }) { item ->
                    ConversationFeedCard(item = item)
                }
            }
        }

        CommandInputBar(
            textInput = textInput,
            onTextInputChange = onTextInputChange,
            onSendCommand = onSendCommand
        )
    }
}

@Composable
private fun ExpandedJarvisHud(
    phase: JarvisPhase,
    telemetry: DeviceTelemetry,
    activeTimers: List<ActiveTimer>,
    conversation: List<ConversationItem>,
    liveTranscript: String,
    micAmplitude: Float,
    settings: JarvisSettings,
    hasMicPermission: Boolean,
    requestedPermissionOnce: Boolean,
    statusNotice: String?,
    textInput: String,
    onTextInputChange: (String) -> Unit,
    onSendCommand: () -> Unit,
    onReactorClick: () -> Unit,
    onToggleHandsFree: () -> Unit,
    onOpenSettings: () -> Unit,
    onRequestMic: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onDismissNotice: () -> Unit,
    onToggleTimer: (String) -> Unit,
    onDismissTimer: (String) -> Unit,
    onRunPreset: (String) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Left Control & Telemetry Pane
        Column(
            modifier = Modifier
                .weight(0.44f)
                .fillMaxHeight(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            JarvisTopBar(
                settings = settings,
                onToggleHandsFree = onToggleHandsFree,
                onOpenSettings = onOpenSettings
            )

            ArcReactorOrb(
                phase = phase,
                micAmplitude = micAmplitude,
                handsFreeEnabled = settings.handsFreeEnabled,
                onTap = onReactorClick,
                orbSize = 188.dp
            )

            LiveTranscriptBanner(
                phase = phase,
                liveTranscript = liveTranscript,
                handsFreeEnabled = settings.handsFreeEnabled,
                requireWakeWord = settings.requireWakeWord
            )

            HudTelemetryStrip(
                telemetry = telemetry,
                activeTimers = activeTimers,
                onToggleTimer = onToggleTimer,
                onDismissTimer = onDismissTimer
            )

            if (!hasMicPermission) {
                MicPermissionCard(
                    requestedOnce = requestedPermissionOnce,
                    onRequestMic = onRequestMic,
                    onOpenAppSettings = onOpenAppSettings
                )
            }
        }

        // Right Command Feed & Input Pane
        Column(
            modifier = Modifier
                .weight(0.56f)
                .fillMaxHeight()
        ) {
            AnimatedVisibility(visible = !statusNotice.isNullOrBlank()) {
                StatusNoticeBanner(
                    message = statusNotice.orEmpty(),
                    onDismiss = onDismissNotice,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            }

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (conversation.isEmpty()) {
                    item {
                        StandbyQuickMatrix(onRunPreset = onRunPreset)
                    }
                } else {
                    items(conversation, key = { it.id }) { item ->
                        ConversationFeedCard(item = item)
                    }
                }
            }

            CommandInputBar(
                textInput = textInput,
                onTextInputChange = onTextInputChange,
                onSendCommand = onSendCommand
            )
        }
    }
}

@Composable
private fun JarvisTopBar(
    settings: JarvisSettings,
    onToggleHandsFree: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text(
                text = "J.A.R.V.I.S.",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = stringResource(R.string.jarvis_subtitle),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val active = settings.handsFreeEnabled
            Surface(
                modifier = Modifier
                    .clickable(onClick = onToggleHandsFree)
                    .testTag("hands_free_pill"),
                color = if (active) EmeraldNominal.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant,
                shape = MaterialTheme.shapes.small,
                border = BorderStroke(
                    1.dp,
                    if (active) EmeraldNominal.copy(alpha = 0.65f) else MaterialTheme.colorScheme.outline
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.Hearing,
                        contentDescription = null,
                        tint = if (active) EmeraldNominal else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (active) "HANDS-FREE ON" else "MANUAL",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (active) EmeraldNominal else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            IconButton(
                onClick = onOpenSettings,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("settings_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Tune,
                    contentDescription = "Voice and hands-free settings",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun LiveTranscriptBanner(
    phase: JarvisPhase,
    liveTranscript: String,
    handsFreeEnabled: Boolean,
    requireWakeWord: Boolean
) {
    val displayText = when {
        liveTranscript.isNotBlank() -> liveTranscript
        phase == JarvisPhase.LISTENING -> if (requireWakeWord) {
            "Listening… Say \"Jarvis\" followed by your command"
        } else {
            "Listening… Speak your command naturally"
        }
        phase == JarvisPhase.PROCESSING -> "Interpreting natural language intent…"
        phase == JarvisPhase.EXECUTING -> "Executing task on device…"
        phase == JarvisPhase.SPEAKING -> "Delivering voice response…"
        handsFreeEnabled -> "Tap the Arc Reactor to begin hands-free voice loop"
        else -> "Tap the Arc Reactor or type a command below"
    }

    Text(
        text = displayText,
        style = MaterialTheme.typography.bodyMedium,
        color = if (liveTranscript.isNotBlank()) {
            MaterialTheme.colorScheme.onBackground
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        textAlign = TextAlign.Center,
        maxLines = 3,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .widthIn(max = 520.dp)
            .padding(top = 6.dp, bottom = 4.dp)
            .testTag("live_transcript_text")
    )
}

@Composable
private fun MicPermissionCard(
    requestedOnce: Boolean,
    onRequestMic: () -> Unit,
    onOpenAppSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.MicOff,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (requestedOnce) {
                        stringResource(R.string.mic_permission_denied)
                    } else {
                        stringResource(R.string.mic_permission_rationale)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
            if (requestedOnce) {
                OutlinedButton(
                    onClick = onOpenAppSettings,
                    modifier = Modifier.testTag("open_settings_permission_button")
                ) {
                    Text(stringResource(R.string.open_app_settings))
                }
            } else {
                Button(
                    onClick = onRequestMic,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondary,
                        contentColor = MaterialTheme.colorScheme.onSecondary
                    ),
                    modifier = Modifier.testTag("enable_mic_button")
                ) {
                    Text(stringResource(R.string.mic_permission_enable))
                }
            }
        }
    }
}

@Composable
private fun StatusNoticeBanner(
    message: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.85f),
        shape = MaterialTheme.shapes.small,
        border = BorderStroke(1.dp, CrimsonAlert.copy(alpha = 0.6f))
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("dismiss_notice_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Dismiss notice",
                    tint = MaterialTheme.colorScheme.onErrorContainer
                )
            }
        }
    }
}

@Composable
private fun CommandInputBar(
    textInput: String,
    onTextInputChange: (String) -> Unit,
    onSendCommand: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = textInput,
                    onValueChange = onTextInputChange,
                    placeholder = {
                        Text(
                            text = stringResource(R.string.command_hint),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { onSendCommand() }),
                    shape = MaterialTheme.shapes.large,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("command_input_field")
                )

                IconButton(
                    onClick = onSendCommand,
                    enabled = textInput.isNotBlank(),
                    modifier = Modifier
                        .size(48.dp)
                        .background(
                            color = if (textInput.isNotBlank()) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                            shape = MaterialTheme.shapes.medium
                        )
                        .testTag("send_command_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = stringResource(R.string.send_command),
                        tint = if (textInput.isNotBlank()) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }
        }
    }
}
