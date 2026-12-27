package com.matrix.messenger.ui.bots

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Description
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.matrix.messenger.call.bots.BotTemplate
import com.matrix.messenger.call.bots.botTemplates
import com.matrix.messenger.data.repository.MatrixRepository
import com.matrix.messenger.i18n.rememberAppStrings
import com.matrix.messenger.platform.openUrl
import com.matrix.messenger.platform.saveBotTemplate
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

/**
 * The examples of bots: the code of a program that talks to the local API.
 *
 * The user copies the code (or saves it on the disk) and runs it with the
 * token of the bot.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BotTemplatesScreen(onNavigateBack: () -> Unit) {
    val strings = rememberAppStrings()
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val clipboard = LocalClipboardManager.current
    val matrixRepository: MatrixRepository = koinInject()
    val serviceSettings by matrixRepository.botServiceSettings.collectAsState(initial = com.matrix.messenger.call.bots.BotServiceSettings())
    var selected by remember { mutableStateOf<BotTemplate?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(strings.botTemplatesTitle) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = strings.back)
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text(strings.botTemplatesDesc, style = MaterialTheme.typography.bodyMedium)
            }
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(strings.botApiDocs, style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = strings.botApiDocsDesc,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(
                            onClick = {
                                // The documentation of the local API of the bot.
                                openUrl(
                                    "http://127.0.0.1:" + serviceSettings.port +
                                        "/_matrix/local/bot/docs"
                                )
                            }
                        ) {
                            Icon(Icons.Default.Description, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(strings.botApiDocs)
                        }
                    }
                }
            }
            items(botTemplates, key = { it.id }) { template ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(template.name, style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = template.description,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row {
                            Button(onClick = { selected = template }) {
                                Text(strings.botTemplateCopy)
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            TextButton(
                                onClick = {
                                    val path = saveBotTemplate(template.fileName, template.code)
                                    scope.launch {
                                        snackbarHostState.showSnackbar(
                                            if (path != null) {
                                                strings.botTemplateSaved + ": " + path
                                            } else {
                                                strings.failedToSaveDeviceSettings
                                            }
                                        )
                                    }
                                }
                            ) {
                                Text(strings.botTemplateSave)
                            }
                        }
                    }
                }
            }
        }
    }

    selected?.let { template ->
        AlertDialog(
            onDismissRequest = { selected = null },
            title = { Text(template.name) },
            text = {
                Column {
                    Text(template.description, style = MaterialTheme.typography.bodyMedium)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(template.code, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(template.code))
                        selected = null
                        scope.launch { snackbarHostState.showSnackbar(strings.botTemplateCopied) }
                    }
                ) { Text(strings.botTemplateCopy) }
            },
            dismissButton = {
                TextButton(onClick = { selected = null }) { Text(strings.close) }
            }
        )
    }
}
