package com.matrix.messenger.ui.call

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.matrix.messenger.i18n.rememberAppStrings
import com.matrix.messenger.call.VideoTrackView
import com.matrix.messenger.data.model.CallState
import com.matrix.messenger.data.repository.DeviceSettings
import com.matrix.messenger.platform.startIncomingCallRingtone
import org.koin.compose.viewmodel.koinViewModel

/**
 * Active/incoming call UI. Reflects [CallRepository] state via [CallViewModel]:
 * the call itself is started/accepted by the caller of this screen
 * (chat screen buttons, CallActivity, incoming-call observer).
 */
@Composable
fun CallScreen(
    onCallEnded: () -> Unit,
    viewModel: CallViewModel = koinViewModel()
) {
    val callState by viewModel.callState.collectAsState()
    val isMuted by viewModel.isMuted.collectAsState()
    val isVideoEnabled by viewModel.isVideoEnabled.collectAsState()
    val isSpeakerOn by viewModel.isSpeakerOn.collectAsState()
    val session by viewModel.session.collectAsState()
    val callDuration by viewModel.callDuration.collectAsState()
    val remoteTrack by viewModel.remoteVideoTrack.collectAsState(initial = null)
    val localTrack by viewModel.localVideoTrack.collectAsState(initial = null)
    val strings = rememberAppStrings()

    val isVideo = session?.isVideo == true
    val isScreenShare = session?.hasScreenShare == true
    val peerName = when (val state = callState) {
        is CallState.Incoming -> state.callerName
        is CallState.Outgoing -> state.calleeName
        is CallState.Connected -> state.peerName
        else -> session?.peerDisplayName ?: strings.peerFallback
    }

    // Close only after the call was actually active — a fresh screen starts in Idle
    // while the activity is still requesting permissions.
    var wasActive by remember { mutableStateOf(false) }
    LaunchedEffect(callState) {
        when (callState) {
            is CallState.Idle -> if (wasActive) onCallEnded()
            is CallState.Ended -> {
                kotlinx.coroutines.delay(600)
                onCallEnded()
            }
            else -> wasActive = true
        }
    }

    // Ring while the call is incoming (unless call notifications are turned off).
    val callNotificationsEnabled by DeviceSettings.callNotifications.collectAsState()
    val ringtoneEnabled by DeviceSettings.callRingtoneEnabled.collectAsState()
    DisposableEffect(callState, callNotificationsEnabled, ringtoneEnabled) {
        if (callState is CallState.Incoming && callNotificationsEnabled && ringtoneEnabled) {
            val stopRingtone = startIncomingCallRingtone()
            onDispose { stopRingtone() }
        } else {
            onDispose { }
        }
    }

    // The device vibrates when a call comes in (unless it was turned off).
    val vibrationEnabled by DeviceSettings.callVibrationEnabled.collectAsState()
    LaunchedEffect(callState, vibrationEnabled) {
        if (callState is CallState.Incoming && vibrationEnabled) {
            com.matrix.messenger.platform.vibrateIncomingCall()
        }
    }

    // A second call that waits while this one is running.
    val waitingCall by viewModel.waitingCall.collectAsState()

    Box(modifier = Modifier.fillMaxSize()) {
        // The call that waits: the user decides after this call is over.
        waitingCall?.let { waiting ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(16.dp)
            ) {
                WaitingCallBanner(
                    peerName = waiting.peerDisplayName,
                    onAccept = viewModel::acceptWaitingCall,
                    onReject = viewModel::rejectWaitingCall
                )
            }
        }
        if (isVideo && remoteTrack != null) {
            VideoTrackView(
                track = remoteTrack,
                eglContext = viewModel.eglContext,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(colors = listOf(Color(0xFF1A1C2E), Color(0xFF0F1419)))
                )
            )
        }

        if (isVideo && localTrack != null) {
            VideoTrackView(
                track = localTrack,
                eglContext = viewModel.eglContext,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(16.dp)
                    .size(width = 96.dp, height = 160.dp)
                    .clip(RoundedCornerShape(12.dp)),
                mirror = !isScreenShare
            )
        }

        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = peerName,
                color = Color.White,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = when (val state = callState) {
                    is CallState.Connected ->
                        if (isScreenShare) strings.screenShareWithDuration(viewModel.formatDuration(callDuration))
                        else viewModel.formatDuration(callDuration)
                    is CallState.Incoming ->
                        if (isVideo) strings.callIncomingVideo else strings.callIncomingAudio
                    is CallState.Outgoing -> strings.callOutgoing
                    is CallState.Ended -> state.reason
                    CallState.Idle -> ""
                },
                color = Color.White.copy(alpha = 0.7f),
                style = MaterialTheme.typography.bodyLarge
            )

            Spacer(modifier = Modifier.weight(1f).fillMaxWidth())

            if (callState is CallState.Incoming) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 48.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    CallButton(
                        icon = Icons.Default.CallEnd,
                        description = strings.decline,
                        background = Color(0xFFEF4444),
                        size = 72,
                        onClick = { viewModel.rejectCall() }
                    )
                    CallButton(
                        icon = Icons.Default.Call,
                        description = strings.accept,
                        background = Color(0xFF22C55E),
                        size = 72,
                        onClick = { viewModel.acceptCall() }
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 48.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    CallButton(
                        icon = if (isMuted) Icons.Default.MicOff else Icons.Default.Mic,
                        description = strings.micLabel,
                        background = if (isMuted) Color(0xFFEF4444) else Color.White.copy(alpha = 0.1f),
                        onClick = { viewModel.toggleMute() }
                    )
                    // A screen share stream has no camera to toggle or switch.
                    if (isVideo && !isScreenShare) {
                        CallButton(
                            icon = if (isVideoEnabled) Icons.Default.Videocam else Icons.Default.VideocamOff,
                            description = strings.cameraLabel,
                            background = if (isVideoEnabled) Color.White.copy(alpha = 0.1f) else Color(0xFFEF4444),
                            onClick = { viewModel.toggleVideo() }
                        )
                        CallButton(
                            icon = Icons.Default.Cameraswitch,
                            description = strings.callSwitchCamera,
                            background = Color.White.copy(alpha = 0.1f),
                            onClick = { viewModel.switchCamera() }
                        )
                    }
                    CallButton(
                        icon = if (isSpeakerOn) Icons.Default.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                        description = strings.callSpeaker,
                        background = Color.White.copy(alpha = 0.1f),
                        onClick = { viewModel.toggleSpeaker() }
                    )
                    CallButton(
                        icon = Icons.Default.CallEnd,
                        description = strings.callEnd,
                        background = Color(0xFFEF4444),
                        size = 64,
                        iconSize = 32,
                        onClick = { viewModel.endCall() }
                    )
                }
            }
        }
    }
}

@Composable
private fun CallButton(
    icon: ImageVector,
    description: String,
    background: Color,
    size: Int = 56,
    iconSize: Int = 28,
    onClick: () -> Unit
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.size(size.dp).clip(CircleShape).background(background)
    ) {
        Icon(
            icon,
            contentDescription = description,
            tint = Color.White,
            modifier = Modifier.size(iconSize.dp)
        )
    }
}

/**
 * The card of the call that waits while another one is running: the user
 * answers it later (call waiting).
 */
@Composable
private fun WaitingCallBanner(
    peerName: String,
    onAccept: () -> Unit,
    onReject: () -> Unit
) {
    val strings = rememberAppStrings()
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = strings.callWaitingTitle,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = peerName.ifBlank { strings.callIncomingWaiting },
                style = MaterialTheme.typography.bodyLarge,
                color = Color.White
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onReject) { Text(strings.decline) }
                Spacer(modifier = Modifier.width(8.dp))
                TextButton(onClick = onAccept) { Text(strings.accept) }
            }
        }
    }
}
