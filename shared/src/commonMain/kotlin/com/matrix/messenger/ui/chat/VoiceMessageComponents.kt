package com.matrix.messenger.ui.chat

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.matrix.messenger.data.model.Message
import com.matrix.messenger.i18n.Localization
import com.matrix.messenger.i18n.rememberAppStrings
import com.matrix.messenger.ui.components.TimeFormat

/** Voice message cards & broadcast UI, extracted from ChatScreen to keep it compilable on low-memory CI runners. */

@Composable
internal fun VoiceMessageRow(
    message: Message,
    playback: com.matrix.messenger.platform.VoicePlaybackState?,
    isMine: Boolean,
    onToggle: () -> Unit,
    onSeek: (Float) -> Unit
) {
    val strings = rememberAppStrings()
    // Inside an outgoing primary bubble the controls invert to onPrimary for contrast.
    val playCircleColor = if (isMine) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary
    val playIconColor = if (isMine) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onPrimary
    val playedBarColor = if (isMine) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary
    val idleBarColor = if (isMine) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.4f)
    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
    val active = playback?.sourceId == message.eventId
    val playing = active && playback?.playing == true
    val durationMs = playback?.takeIf { active }?.durationMs
        ?: message.mediaDurationMs
    val progress = if (active && playback != null && playback.durationMs > 0) {
        (playback.positionMs.toFloat() / playback.durationMs).coerceIn(0f, 1f)
    } else 0f
    val bars = remember(message.voiceWaveform) {
        com.matrix.messenger.data.model.MediaFormat.normalizeWaveform(
            message.voiceWaveform ?: List(28) { 300 }
        )
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.clickable { onToggle() }
    ) {
        Surface(
            shape = CircleShape,
            color = playCircleColor,
            modifier = Modifier.size(32.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    if (playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = if (playing) strings.pause else strings.play,
                    tint = playIconColor,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Column {
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier
                    .widthIn(max = 180.dp)
                    .pointerInput(message.eventId) {
                        detectTapGestures { offset ->
                            val width = size.width.toFloat()
                            if (width > 0) onSeek((offset.x / width).coerceIn(0f, 1f))
                        }
                    }
            ) {
                bars.forEachIndexed { i, amplitude ->
                    val played = (i + 0.5f) / bars.size <= progress
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .height((4 + (amplitude / 1024f) * 22).dp)
                            .background(
                                color = if (played) playedBarColor else idleBarColor,
                                shape = RoundedCornerShape(2.dp)
                            )
                    )
                }
            }
            Text(
                text = buildString {
                    if (active && playback != null) {
                        append(com.matrix.messenger.data.model.MediaFormat.duration(playback.positionMs))
                        append(" / ")
                        append(com.matrix.messenger.data.model.MediaFormat.duration(playback.durationMs))
                    } else {
                        append(strings.voiceMessage)
                        message.mediaDurationMs?.let {
                            append(" · ")
                            append(com.matrix.messenger.data.model.MediaFormat.duration(it))
                        }
                    }
                },
                style = MaterialTheme.typography.labelSmall,
                color = if (isMine) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.75f)
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** Localized chunk count: 1 чанк / 2 чанка / 5 чанков (or 1 chunk / 2 chunks). */
internal fun chunkCountLabel(count: Int): String = Localization.strings.value.chunkCount(count)

/**
 * MSC3401 broadcast tile replacing the text bubble: play/pause with chunk
 * progress, or the REC state for THIS user's live broadcast.
 */
@Composable
internal fun BroadcastCard(
    message: Message,
    chunkTotal: Int,
    playback: BroadcastPlaybackState?,
    clickEnabled: Boolean,
    onClick: () -> Unit,
    onTogglePlayback: (() -> Unit)?
) {
    val strings = rememberAppStrings()
    val info = message.broadcastInfo ?: return
    val isMyLive = info.live && info.isMine
    val active = playback != null && playback.infoEventId == info.infoEventId
    val buffering = active && playback.buffering
    val playing = active && playback.playing

    // Same color convention as text bubbles: outgoing = primary, incoming = surfaceContainerHigh.
    val cardColor = if (message.isMine) MaterialTheme.colorScheme.primary
    else MaterialTheme.colorScheme.surfaceContainerHigh
    val contentColor = if (message.isMine) MaterialTheme.colorScheme.onPrimary
    else MaterialTheme.colorScheme.onSurface
    val secondaryColor = if (message.isMine) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.7f)
    else MaterialTheme.colorScheme.onSurfaceVariant
    val accentColor = if (message.isMine) MaterialTheme.colorScheme.onPrimary
    else MaterialTheme.colorScheme.primary
    val playCircleColor = if (message.isMine) MaterialTheme.colorScheme.onPrimary
    else MaterialTheme.colorScheme.primary
    val playIconColor = if (message.isMine) MaterialTheme.colorScheme.primary
    else MaterialTheme.colorScheme.onPrimary

    val title = when {
        info.live -> strings.voiceBroadcast
        info.isMine -> strings.broadcastStopped
        else -> strings.broadcastFinished
    }
    val statusText = when {
        isMyLive -> if (chunkTotal > 0) "REC · ${strings.chunkCount(chunkTotal)}" else "REC"
        buffering -> strings.loadingChunk((playback?.currentIndex ?: 0) + 1, playback?.totalChunks ?: 0)
        active -> buildString {
            if (!playing) append(strings.pause + " · ")
            append(strings.chunkLabel((playback?.currentIndex ?: 0) + 1, playback?.totalChunks ?: 0))
        }
        chunkTotal > 0 -> strings.chunkCount(chunkTotal)
        info.live -> strings.waitingAudio
        else -> strings.noRecordings
    }
    // A live own broadcast has nothing to play back; otherwise any received chunk is playable.
    val playEnabled = onTogglePlayback != null && !isMyLive && (chunkTotal > 0 || active)

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = cardColor,
        contentColor = contentColor,
        modifier = Modifier.clickable(enabled = clickEnabled) { onClick() }
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isMyLive) {
                    // Recording state: red mic circle instead of a play button.
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Default.Mic,
                                contentDescription = strings.recordingInProgress,
                                tint = MaterialTheme.colorScheme.onError,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                } else {
                    Surface(
                        shape = CircleShape,
                        color = playCircleColor,
                        modifier = Modifier
                            .size(36.dp)
                            .clickable(enabled = playEnabled) { onTogglePlayback?.invoke() }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                if (playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = if (playing) strings.pause else strings.play,
                                tint = if (playEnabled) playIconColor else playIconColor.copy(alpha = 0.45f),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = contentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelSmall,
                        color = secondaryColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                when {
                    buffering -> CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = accentColor
                    )
                    !isMyLive -> Icon(
                        Icons.Default.GraphicEq,
                        contentDescription = null,
                        tint = secondaryColor,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Row(
                modifier = Modifier.align(Alignment.End).padding(top = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = TimeFormat.timeOnly(message.timestamp),
                    style = MaterialTheme.typography.labelSmall,
                    color = secondaryColor
                )
            }
        }
    }
}

/** Persistent bar above the composer while THIS user records a broadcast in this room. */
@Composable
internal fun BroadcastRecordingBar(
    chunkCount: Int,
    onStop: () -> Unit
) {
    val strings = rememberAppStrings()
    val pulse = rememberInfiniteTransition(label = "broadcastRecording").animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 600, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "broadcastRecordingPulse"
    )
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.error.copy(alpha = pulse.value))
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = strings.broadcastOngoing(strings.chunkCount(chunkCount)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onStop) {
                Icon(
                    Icons.Default.Stop,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = strings.stop,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
        }
    }
}
