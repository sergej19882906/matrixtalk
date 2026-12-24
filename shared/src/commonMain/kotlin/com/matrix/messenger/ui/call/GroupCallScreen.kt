package com.matrix.messenger.ui.call

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.PresentToAll
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.matrix.messenger.call.VideoTrackView
import com.matrix.messenger.data.model.GroupCallParticipant
import com.matrix.messenger.data.model.GroupCallStatus
import com.matrix.messenger.data.model.GroupCallVideoTile
import com.matrix.messenger.i18n.rememberAppStrings
import com.matrix.messenger.platform.rememberScreenSharePermission
import com.matrix.messenger.platform.screenSharingSupported
import org.koin.compose.viewmodel.koinViewModel

/**
 * The group call of a room: the participants in a grid, our own camera in a corner and
 * the usual controls below.
 */
@Composable
fun GroupCallScreen(
    roomId: String,
    onCallEnded: () -> Unit,
    viewModel: GroupCallViewModel = koinViewModel(),
) {
    val status by viewModel.status.collectAsState()
    val participants by viewModel.participants.collectAsState()
    val tiles by viewModel.videoTiles.collectAsState()
    val isMuted by viewModel.isMuted.collectAsState()
    val isCameraEnabled by viewModel.isCameraEnabled.collectAsState()
    val isScreenSharing by viewModel.isScreenSharing.collectAsState()
    val isSpeakerOn by viewModel.isSpeakerOn.collectAsState()
    val duration by viewModel.durationSeconds.collectAsState()
    val error by viewModel.error.collectAsState()
    val strings = rememberAppStrings()

    LaunchedEffect(roomId) { viewModel.start(roomId) }

    // The share is a foreground activity: leaving the app ends it (the call itself
    // keeps running in its foreground service).
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) viewModel.stopScreenShare()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Android asks the system for capture consent first; the source is the whole screen.
    val requestScreenShare = rememberScreenSharePermission { granted ->
        if (granted) viewModel.toggleScreenShare() else viewModel.reportScreenShareDenied()
    }

    // The screen is left when the call is over; a call that never came up closes it too.
    var wasActive by remember { mutableStateOf(false) }
    LaunchedEffect(status) {
        when (status) {
            GroupCallStatus.IDLE -> if (wasActive) onCallEnded()
            GroupCallStatus.FAILED -> {
                kotlinx.coroutines.delay(1200)
                onCallEnded()
            }
            else -> wasActive = true
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF1A1C2E), Color(0xFF0F1419))))
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when (status) {
                            GroupCallStatus.CONNECTING -> strings.groupCallConnecting
                            GroupCallStatus.RECONNECTING -> strings.groupCallReconnecting
                            GroupCallStatus.FAILED -> strings.groupCallInterrupted
                            else -> strings.groupCallTitle
                        },
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    if (status == GroupCallStatus.CONNECTED) {
                        Text(
                            text = viewModel.formatDuration(duration),
                            color = Color.White.copy(alpha = 0.7f),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    if (error != null) {
                        Text(
                            text = error.orEmpty(),
                            color = Color(0xFFEF4444),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
                IconButton(onClick = { viewModel.end() }) {
                    Icon(
                        Icons.Default.CallEnd,
                        contentDescription = strings.callEndDesc,
                        tint = Color.White,
                    )
                }
            }

            if (participants.isEmpty()) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text(
                        text = strings.groupCallEmpty,
                        color = Color.White.copy(alpha = 0.6f),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 160.dp),
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(participants, key = { it.identity }) { participant ->
                        ParticipantTile(
                            participant = participant,
                            tile = tiles.firstOrNull { it.identity == participant.identity },
                            eglContext = viewModel.eglContext,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 32.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CallButton(
                    icon = if (isMuted) Icons.Default.MicOff else Icons.Default.Mic,
                    description = strings.micLabel,
                    background = if (isMuted) Color(0xFFEF4444) else Color.White.copy(alpha = 0.12f),
                    onClick = { viewModel.toggleMute() },
                )
                CallButton(
                    icon = if (isCameraEnabled) Icons.Default.Videocam else Icons.Default.VideocamOff,
                    description = strings.cameraLabel,
                    background = if (isCameraEnabled) Color.White.copy(alpha = 0.12f) else Color(0xFFEF4444),
                    onClick = { viewModel.toggleCamera() },
                )
                CallButton(
                    icon = Icons.Default.PresentToAll,
                    description = strings.screenShare,
                    background = if (isScreenSharing) Color(0xFF22C55E) else Color.White.copy(alpha = 0.12f),
                    onClick = {
                        when {
                            isScreenSharing -> viewModel.toggleScreenShare()
                            screenSharingSupported() -> requestScreenShare()
                            else -> viewModel.reportScreenShareUnavailable()
                        }
                    },
                )
                CallButton(
                    icon = if (isSpeakerOn) Icons.Default.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                    description = strings.callSpeaker,
                    background = Color.White.copy(alpha = 0.12f),
                    onClick = { viewModel.toggleSpeaker() },
                )
                CallButton(
                    icon = Icons.Default.Cameraswitch,
                    description = strings.callSwitchCamera,
                    background = Color.White.copy(alpha = 0.12f),
                    onClick = { viewModel.switchCamera() },
                )
                CallButton(
                    icon = Icons.Default.CallEnd,
                    description = strings.callEnd,
                    background = Color(0xFFEF4444),
                    size = 64,
                    iconSize = 32,
                    onClick = { viewModel.end() },
                )
            }
        }
    }
}

/** One participant of the call: the picture, or the name when the camera is off. */
@Composable
private fun ParticipantTile(
    participant: GroupCallParticipant,
    tile: GroupCallVideoTile?,
    eglContext: Any?,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(3f / 4f)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF232735)),
        contentAlignment = Alignment.BottomCenter,
    ) {
        if (tile != null) {
            VideoTrackView(
                track = tile.track,
                eglContext = eglContext,
                modifier = Modifier.fillMaxSize(),
                mirror = tile.isLocal,
            )
        } else {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = participant.displayName.take(1).uppercase(),
                    color = Color.White.copy(alpha = 0.85f),
                    style = MaterialTheme.typography.displayMedium,
                )
            }
        }
        Text(
            text = participant.displayName,
            color = Color.White,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0x66000000))
                .padding(horizontal = 6.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun CallButton(
    icon: ImageVector,
    description: String,
    background: Color,
    size: Int = 56,
    iconSize: Int = 28,
    onClick: () -> Unit,
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(background),
    ) {
        Icon(
            icon,
            contentDescription = description,
            tint = Color.White,
            modifier = Modifier.size(iconSize.dp),
        )
    }
}
