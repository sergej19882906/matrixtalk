package com.matrix.messenger.ui.call

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallMissed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.matrix.messenger.data.model.CallHistoryEntry
import com.matrix.messenger.i18n.rememberAppStrings
import com.matrix.messenger.ui.components.TimeFormat
import org.koin.compose.viewmodel.koinViewModel

/**
 * The calls of this device: the newest call first, missed calls marked.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CallHistoryScreen(
    onNavigateBack: () -> Unit,
    onOpenRoom: (String) -> Unit = {},
    viewModel: CallHistoryViewModel = koinViewModel()
) {
    val history by viewModel.history.collectAsState()
    val strings = rememberAppStrings()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(strings.callHistoryTitle) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = strings.back)
                    }
                },
                actions = {
                    if (history.isNotEmpty()) {
                        TextButton(onClick = viewModel::clear) { Text(strings.delete) }
                    }
                }
            )
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier.fillMaxSize().padding(paddingValues),
            contentAlignment = Alignment.Center
        ) {
            if (history.isEmpty()) {
                Text(
                    text = strings.callHistoryEmpty,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(history, key = { it.callId }) { entry ->
                        CallHistoryRow(entry = entry, onClick = { onOpenRoom(entry.roomId) })
                    }
                }
            }
        }
    }
}

/** One call of the history. */
@Composable
private fun CallHistoryRow(
    entry: CallHistoryEntry,
    onClick: () -> Unit
) {
    val strings = rememberAppStrings()
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (entry.missed) Icons.Default.CallMissed else Icons.Default.Call,
                contentDescription = null,
                tint = if (entry.missed) Color(0xFFEF4444) else MaterialTheme.colorScheme.primary,
                modifier = Modifier.width(20.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.peerName.ifBlank { entry.roomId },
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = buildString {
                        append(
                            when {
                                entry.missed -> strings.callMissed
                                entry.isOutgoing -> strings.callOutgoingCall
                                else -> strings.callIncomingCall
                            }
                        )
                        if (entry.durationMs > 0) {
                            append(" · ")
                            append(
                                strings.callDurationLabel(
                                    formatDuration(entry.durationMs / 1000)
                                )
                            )
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = TimeFormat.listLabel(entry.timestamp),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** Seconds as mm:ss. */
private fun formatDuration(seconds: Long): String =
    String.format(java.util.Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60)
