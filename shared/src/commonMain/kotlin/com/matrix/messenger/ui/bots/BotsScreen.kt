package com.matrix.messenger.ui.bots

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.matrix.messenger.call.bots.BotServiceSettings
import com.matrix.messenger.data.model.BotInfo
import com.matrix.messenger.data.model.BotRule
import com.matrix.messenger.data.model.BotRules
import com.matrix.messenger.data.repository.MatrixRepository
import com.matrix.messenger.i18n.rememberAppStrings
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

/**
 * The bots of the account and the rules for them.
 *
 * The bots of the bridges are found in the rooms of the account; the others are
 * added by their Matrix ID. The rules of a bot decide whether its messages are
 * shown, whether the badge stands next to its name and which commands it
 * understands.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BotsScreen(onNavigateBack: () -> Unit, onOpenTemplates: () -> Unit = {}) {
    val matrixRepository: MatrixRepository = koinInject()
    val strings = rememberAppStrings()
    val scope = rememberCoroutineScope()
    val rules by matrixRepository.botRules.collectAsState(initial = BotRules())
    val bots by matrixRepository.knownBots.collectAsState(initial = emptyList())
    val serviceSettings by matrixRepository.botServiceSettings.collectAsState(initial = BotServiceSettings())
    var showAdd by remember { mutableStateOf(false) }

    fun save(newRules: BotRules) {
        scope.launch { matrixRepository.saveBotRules(newRules) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(strings.botsTitle) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = strings.back)
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text(strings.botsDescription, style = MaterialTheme.typography.bodyMedium)
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = strings.botsShowMessages,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = rules.showBotMessages != false,
                        onCheckedChange = { enabled ->
                            save(rules.copy(showBotMessages = enabled))
                        },
                    )
                }
            }
            if (bots.isEmpty()) {
                item {
                    Text(strings.botsEmpty, style = MaterialTheme.typography.bodyMedium)
                }
            }
            item {
                BotServiceCard(
                    settings = serviceSettings,
                    onEnabledChange = { enabled ->
                        scope.launch { matrixRepository.setBotServiceEnabled(enabled) }
                    },
                    onPortChange = { port ->
                        scope.launch { matrixRepository.setBotServicePort(port) }
                    },
                    onNewToken = {
                        scope.launch { matrixRepository.regenerateBotServiceToken() }
                    },
                )
            }
            item {
                // The examples of bots: the code of a program for the local API.
                Button(onClick = onOpenTemplates, modifier = Modifier.padding(top = 4.dp)) {
                    Text(strings.botTemplatesTitle)
                }
            }
            items(bots, key = { it.userId }) { bot ->
                BotCard(
                    bot = bot,
                    rule = rules.byUser[bot.userId] ?: rules.ruleFor(bot.userId, bot.name),
                    onUpdate = { updated -> save(rules.copy(byUser = rules.byUser + (bot.userId to updated))) },
                    onRemove = { save(rules.copy(byUser = rules.byUser - bot.userId)) },
                )
            }
            item {
                TextButton(onClick = { showAdd = true }) {
                    Text(strings.botsAddAction)
                }
            }
        }
    }

    if (showAdd) {
        AddBotDialog(
            onDismiss = { showAdd = false },
            onAdd = { userId ->
                showAdd = false
                val rule = rules.byUser[userId] ?: BotRule(isBot = true)
                save(rules.copy(byUser = rules.byUser + (userId to rule)))
            },
        )
    }
}

/**
 * The local Matrix API of the bot.
 *
 * The program of the bot talks to the client instead of the homeserver, so the
 * credentials of the bot never leave the device. The server listens on the
 * loopback interface only and needs the token of every request.
 */
@Composable
private fun BotServiceCard(
    settings: BotServiceSettings,
    onEnabledChange: (Boolean) -> Unit,
    onPortChange: (Int) -> Unit,
    onNewToken: () -> Unit,
) {
    val strings = rememberAppStrings()
    val clipboard = LocalClipboardManager.current
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(strings.botServiceTitle, style = MaterialTheme.typography.titleMedium)
            Text(
                text = strings.botServiceDescription,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = strings.botServiceEnabled,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f),
                )
                Switch(checked = settings.enabled, onCheckedChange = onEnabledChange)
            }
            var port by remember(settings.port) { mutableStateOf(settings.port.toString()) }
            OutlinedTextField(
                value = port,
                onValueChange = { port = it.filter { char -> char.isDigit() }.take(5) },
                label = { Text(strings.botServicePort) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().onFocusChanged { focus ->
                    if (!focus.isFocused) {
                        val parsed = port.toIntOrNull()
                        if (parsed != null && parsed != settings.port) onPortChange(parsed)
                    }
                },
            )
            Text(
                text = "${strings.botServiceToken}: ${settings.token}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(
                    onClick = { clipboard.setText(AnnotatedString(settings.token)) },
                    enabled = settings.token.isNotEmpty(),
                ) {
                    Text(strings.botServiceCopy)
                }
                TextButton(onClick = onNewToken) { Text(strings.botServiceNewToken) }
            }
            Text(
                text = "${strings.botServiceAddress}: http://127.0.0.1:${settings.port}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** One bot and the rules for it. */
@Composable
private fun BotCard(
    bot: BotInfo,
    rule: BotRule,
    onUpdate: (BotRule) -> Unit,
    onRemove: () -> Unit,
) {
    val strings = rememberAppStrings()
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = bot.name ?: bot.userId,
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = buildString {
                    append(bot.userId)
                    if (bot.network != null) {
                        append(" · ")
                        append(strings.botsNetwork)
                        append(": ")
                        append(bot.network)
                    } else if (!bot.isBridgeBot) {
                        append(" · ")
                        append(strings.botsManual)
                    }
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            BotSwitch(strings.botsIsBot, rule.isBot) { onUpdate(rule.copy(isBot = it)) }
            BotSwitch(strings.botsMute, rule.muted) { onUpdate(rule.copy(muted = it)) }
            BotSwitch(strings.botsBadge, rule.showBadge) { onUpdate(rule.copy(showBadge = it)) }
            var commands by remember(rule.commands) { mutableStateOf(rule.commands.joinToString(", ")) }
            OutlinedTextField(
                value = commands,
                onValueChange = { commands = it },
                label = { Text(strings.botsCommands) },
                placeholder = { Text(strings.botsCommandsHint) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().onFocusChanged { focus ->
                    if (!focus.isFocused) {
                        val parsed = commands.split(',')
                            .map { it.trim() }
                            .filter { it.isNotEmpty() }
                        if (parsed != rule.commands) onUpdate(rule.copy(commands = parsed))
                    }
                },
            )
            TextButton(onClick = onRemove) {
                Text(strings.botsRemoveAction)
            }
        }
    }
}

/** One switch of a bot rule. */
@Composable
private fun BotSwitch(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f),
        )
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

/** The dialog that adds a bot by its Matrix ID. */
@Composable
private fun AddBotDialog(onDismiss: () -> Unit, onAdd: (String) -> Unit) {
    val strings = rememberAppStrings()
    var userId by remember { mutableStateOf("") }
    val valid = userId.startsWith("@") && userId.contains(':')
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.botsAddTitle) },
        text = {
            Column {
                OutlinedTextField(
                    value = userId,
                    onValueChange = { userId = it },
                    label = { Text(strings.botsAddHint) },
                    singleLine = true,
                    isError = userId.isNotEmpty() && !valid,
                )
                if (userId.isNotEmpty() && !valid) {
                    Text(
                        text = strings.botsInvalidId,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onAdd(userId.trim()) }, enabled = valid) {
                Text(strings.save)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        },
    )
}
