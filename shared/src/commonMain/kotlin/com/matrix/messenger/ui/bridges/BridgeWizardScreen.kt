package com.matrix.messenger.ui.bridges

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import com.matrix.messenger.call.bots.BotServiceSettings
import com.matrix.messenger.data.repository.MatrixRepository
import com.matrix.messenger.i18n.rememberAppStrings
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

/**
 * The wizard of a bridge: it writes the registration of the application
 * (the YAML the homeserver reads) and the command that starts the bridge.
 *
 * The wizard is the local part of the setup: the user still has to give the
 * credentials of the network (the token of Telegram and the like) to the
 * bridge itself.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BridgeWizardScreen(
    bridgeId: String,
    onNavigateBack: () -> Unit
) {
    val strings = rememberAppStrings()
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val clipboard = LocalClipboardManager.current
    val matrixRepository: MatrixRepository = koinInject()
    val serviceSettings by matrixRepository.botServiceSettings.collectAsState(initial = BotServiceSettings())
    val bridge = bridgeById(bridgeId)
    val bridgeName = bridge?.name ?: bridgeId
    val bridgeImage = bridge?.image

    var homeserver by remember { mutableStateOf("") }
    var botUser by remember { mutableStateOf("") }
    var token by remember { mutableStateOf("") }
    var step by remember { mutableStateOf(0) }

    val localpart = botUser.substringBefore(":").ifBlank { "mautrix" }
    val registration = """
        id: $bridgeId
        url: http://127.0.0.1:${serviceSettings.port}
        as_token: $token
        hs_token: $token
        sender_localpart: $localpart
        rate_limited: false
    """.trimIndent()
    val runCommand = "docker run -d --name matrixtalk-$bridgeId " +
        "-v ${"$"}{PWD}/registration.yaml:/app/registration.yaml " +
        (bridgeImage?.let { "ghcr.io/matrixtalk/$it:latest " } ?: "") +
        "-e BRIDGE_${bridgeId.uppercase()}_API_TOKEN=${"$"}{TOKEN} " +
        "ghcr.io/matrixtalk/${bridgeImage ?: bridgeId}:latest"

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(strings.bridgeWizardTitle + ": " + bridgeName) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = strings.back)
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
        ) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = when (step) {
                    0 -> strings.bridgeWizardStepBridge
                    1 -> strings.bridgeWizardStepRegistration
                    else -> strings.bridgeWizardStepRun
                },
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(12.dp))
            when (step) {
                0 -> {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(bridgeName, style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = strings.bridgeWizardStepBridge,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            bridgeImage?.let {
                                Text(
                                    text = it,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
                1 -> {
                    OutlinedTextField(
                        value = homeserver,
                        onValueChange = { homeserver = it },
                        label = { Text(strings.bridgeWizardHomeserver) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                    )
                    OutlinedTextField(
                        value = botUser,
                        onValueChange = { botUser = it },
                        label = { Text(strings.bridgeWizardBotUser) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                    )
                    OutlinedTextField(
                        value = token,
                        onValueChange = { token = it },
                        label = { Text(strings.bridgeWizardToken) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                    )
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(registration, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                else -> {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(runCommand, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = strings.bridgeWizardStepRun,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (step > 0) {
                    TextButton(onClick = { step-- }) { Text(strings.back) }
                }
                if (step < 2) {
                    Button(
                        onClick = {
                            if (step == 0) {
                                // The addresses of the bridge are known from the room it serves.
                                step = 1
                            } else {
                                step = 2
                            }
                        }
                    ) {
                        Text(strings.continueLabel)
                    }
                }
                if (step >= 1) {
                    TextButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(registration))
                            scope.launch { snackbarHostState.showSnackbar(strings.bridgeWizardCopied) }
                        }
                    ) { Text(strings.bridgeWizardCopyYaml) }
                }
                if (step >= 2) {
                    TextButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(runCommand))
                            scope.launch { snackbarHostState.showSnackbar(strings.bridgeWizardCopied) }
                        }
                    ) { Text(strings.bridgeWizardCopyCommand) }
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}
