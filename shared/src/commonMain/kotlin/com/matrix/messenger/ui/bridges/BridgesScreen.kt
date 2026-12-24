package com.matrix.messenger.ui.bridges

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Link
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.matrix.messenger.data.repository.MatrixRepository
import com.matrix.messenger.i18n.rememberAppStrings
import org.koin.compose.koinInject

private data class BridgeInfo(
    val name: String,
    val protocol: String,
    /** Bridge id (telegram, whatsapp, ...) used for localization. */
    val id: String,
    /** Category id: "messengers", "networks", "integrations". */
    val category: String,
    /** Our GHCR image slug (matrixtalk-<image>), null when none is published. */
    val image: String? = null
)

private val bridges = listOf(
    BridgeInfo("Telegram", "mautrix-telegram", "telegram", "messengers", image = "mautrix-telegram"),
    BridgeInfo("WhatsApp", "mautrix-whatsapp", "whatsapp", "messengers", image = "mautrix-whatsapp"),
    BridgeInfo("Signal", "mautrix-signal", "signal", "messengers", image = "mautrix-signal"),
    BridgeInfo("Meta (Facebook, Instagram)", "mautrix-meta", "meta", "messengers", image = "mautrix-meta"),
    BridgeInfo("Google Messages", "mautrix-gmessages", "gmessages", "messengers", image = "mautrix-gmessages"),
    BridgeInfo("Discord", "mautrix-discord", "discord", "messengers", image = "mautrix-discord"),
    BridgeInfo("Slack", "mautrix-slack", "slack", "messengers"),
    BridgeInfo("IRC", "heisenbridge", "irc", "networks", image = "heisenbridge"),
    BridgeInfo("XMPP", "biboumi / matrix-xmpp", "xmpp", "networks"),
    BridgeInfo("Email", "mautrix-email", "email", "networks"),
    BridgeInfo("GitHub / GitLab / Jira", "matrix-hookshot", "hookshot", "integrations", image = "hookshot"),
    BridgeInfo("RSS / Atom", "mautrix-rss", "rss", "integrations")
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BridgesScreen(onNavigateBack: () -> Unit) {
    var selectedBridge by remember { mutableStateOf<BridgeInfo?>(null) }
    val strings = rememberAppStrings()

    val categories = bridges.groupBy { it.category }

    // Rooms bridged right now, grouped by network name.
    val matrixRepository: MatrixRepository = koinInject()
    val bridgedRooms by matrixRepository.getRoomsFlow().collectAsState(initial = emptyList())
    val runningBridges = remember(bridgedRooms) {
        bridgedRooms
            .filter { it.bridge != null }
            .groupBy { it.bridge!! }
            .map { (network, rooms) -> network to rooms.size }
            .sortedBy { it.first.lowercase() }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(strings.bridgesTitle) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = strings.back)
                    }
                }
            )
        }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "running_header") {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    strings.bridgesRunningTitle,
                    style = MaterialTheme.typography.titleMedium
                )
                if (runningBridges.isEmpty()) {
                    Text(
                        strings.bridgesNoneRunning,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Spacer(modifier = Modifier.height(8.dp))
                    runningBridges.forEach { (network, count) ->
                        val known = bridges.firstOrNull {
                            it.name.contains(network, ignoreCase = true) ||
                                it.protocol.contains(network, ignoreCase = true)
                        }
                        Text(
                            text = strings.bridgeRunningLine(network, count, known != null),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider()
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    strings.bridgesConnectTitle,
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    strings.bridgesConnectDesc,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))
            }
            categories.forEach { (category, list) ->
                item(key = "category_$category") {
                    Text(
                        strings.bridgeCategory(category),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
                items(list, key = { "${it.protocol}_${it.name}" }) { bridge ->
                    val isRunning = runningBridges.any { (network, _) ->
                        bridge.name.contains(network, ignoreCase = true) ||
                            bridge.protocol.contains(network, ignoreCase = true)
                    }
                    BridgeCard(bridge = bridge, isRunning = isRunning, onSetup = { selectedBridge = bridge })
                }
            }
            item { Spacer(modifier = Modifier.height(8.dp)) }
        }
    }

    selectedBridge?.let { bridge ->
        AlertDialog(
            onDismissRequest = { selectedBridge = null },
            title = { Text(strings.bridgeSetupTitle(bridge.name)) },
            text = {
                Column {
                    Text(strings.bridgeSetup(bridge.id))
                    if (bridge.image != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = strings.bridgeImageHint(bridge.image),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedBridge = null }) {
                    Text(strings.gotIt)
                }
            }
        )
    }
}

@Composable
private fun BridgeCard(bridge: BridgeInfo, isRunning: Boolean, onSetup: () -> Unit) {
    val strings = rememberAppStrings()
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = androidx.compose.material3.CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                Icons.Default.Link,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isRunning) "${bridge.name}  ✓" else bridge.name,
                    style = MaterialTheme.typography.titleMedium
                )
                Text(bridge.protocol, style = MaterialTheme.typography.labelMedium)
                Spacer(modifier = Modifier.height(4.dp))
                Text(strings.bridgeSummary(bridge.id), style = MaterialTheme.typography.bodyMedium)
                Spacer(modifier = Modifier.height(8.dp))
                Button(onClick = onSetup) {
                    Text(strings.bridgesConfigureAction)
                }
            }
        }
    }
}
