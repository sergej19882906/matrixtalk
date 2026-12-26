package com.matrix.messenger.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.HorizontalDivider
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GppMaybe
import androidx.compose.material.icons.filled.MarkChatUnread
import androidx.compose.material.icons.filled.PhonelinkLock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.matrix.messenger.data.model.DeviceInfo
import com.matrix.messenger.i18n.currentStrings
import com.matrix.messenger.i18n.rememberAppStrings
import com.matrix.messenger.data.model.VerificationUiState
import com.matrix.messenger.platform.readFileBytes
import com.matrix.messenger.platform.rememberFilePicker
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.koin.compose.viewmodel.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SecurityPrivacyScreen(
    onNavigateBack: () -> Unit,
    onOpenBlockedUsers: () -> Unit,
    viewModel: DevicesViewModel = koinViewModel(),
    settingsViewModel: SettingsViewModel = koinViewModel()
) {
    val strings = rememberAppStrings()
    val uiState by viewModel.uiState.collectAsState()
    val settingsState by settingsViewModel.uiState.collectAsState()
    var pinDialog by remember { mutableStateOf(false) }
    val verificationState by viewModel.verificationState.collectAsState()
    val showPasswordPrompt by viewModel.showPasswordPrompt.collectAsState()
    var passwordInput by remember { mutableStateOf("") }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is com.matrix.messenger.data.model.UiEvent.ShowSnackbar ->
                    snackbarHostState.showSnackbar(event.message)
                else -> Unit
            }
        }
    }
    LaunchedEffect(settingsViewModel) {
        settingsViewModel.events.collect { event ->
            when (event) {
                SettingsEvent.PinSaved -> pinDialog = false
                SettingsEvent.LoggedOut -> Unit
            }
        }
    }
    LaunchedEffect(settingsState.errorMessage) {
        settingsState.errorMessage?.let {
            snackbarHostState.showSnackbar(it)
            settingsViewModel.consumeError()
        }
    }
    if (pinDialog) {
        PinSetupDialog(
            pinEnabled = settingsState.pinEnabled,
            busy = settingsState.isSavingPin,
            error = settingsState.errorMessage,
            onDismiss = { if (!settingsState.isSavingPin) pinDialog = false },
            onSet = { pin, oldPin -> settingsViewModel.setPin(pin, oldPin) },
            onClear = { oldPin -> settingsViewModel.clearPin(oldPin) }
        )
    }
    var renameTarget by remember { mutableStateOf<DeviceInfo?>(null) }
    var renameText by remember { mutableStateOf("") }
    var deleteTarget by remember { mutableStateOf<DeviceInfo?>(null) }
    var keyPassphrase by remember { mutableStateOf("") }
    var selfVerifySecret by remember { mutableStateOf("") }
    val pickKeyFile = rememberFilePicker { file ->
        runCatching {
            val bytes = readFileBytes(file.path)
            viewModel.importKeys(bytes, keyPassphrase)
        }.onFailure {
            viewModel.onImportFailed(it)
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(strings.securityPrivacyTitle) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = strings.back)
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.refresh() }) {
                        Icon(Icons.Default.Refresh, contentDescription = strings.refresh)
                    }
                }
            )
        }
    ) { paddingValues ->
        when {
            uiState.isLoading -> {
                Column(
                    modifier = Modifier.fillMaxSize().padding(paddingValues),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center
                ) { CircularProgressIndicator() }
            }
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize().padding(paddingValues)
            ) {
                item(key = "backup") {
                    KeyBackupSection(
                        version = uiState.keyBackupVersion,
                        isBootstrapping = uiState.isBootstrapping,
                        onBootstrap = viewModel::bootstrapKeyBackup
                    )
                }
                item(key = "session") {
                    SessionTrustRow(
                        verified = uiState.sessionVerified,
                        canVerifyWithRecoveryKey = uiState.canVerifyWithRecoveryKey,
                        selfVerifySecret = selfVerifySecret,
                        onSelfVerifySecretChange = { selfVerifySecret = it },
                        isVerifyingSelf = uiState.isVerifyingSelf,
                        onVerifySelf = { viewModel.verifySelf(selfVerifySecret) }
                    )
                }
                item(key = "privacy") {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    settingsViewModel.setSendReadReceipts(!settingsState.sendReadReceipts)
                                }
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.MarkChatUnread,
                                contentDescription = null,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(strings.sendReadReceiptsLabel, style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    text = strings.sendReadReceiptsDesc,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = settingsState.sendReadReceipts,
                                onCheckedChange = settingsViewModel::setSendReadReceipts
                            )
                        }
                        HorizontalDivider()
                    }
                }
                item(key = "pin") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !settingsState.isSavingPin) { pinDialog = true }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.PhonelinkLock,
                            contentDescription = null,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(strings.pinLock, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                if (settingsState.pinEnabled) strings.pinEnabledState else strings.pinDisabledState,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    HorizontalDivider()
                }
                item(key = "blocked") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenBlockedUsers)
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.Block,
                            contentDescription = null,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(strings.blockedUsersTitle, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                text = strings.blockedUsersDesc,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    HorizontalDivider()
                }
                item(key = "devices_header") {
                    Text(
                        text = strings.devicesTitle,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 6.dp)
                    )
                }
                item(key = "keys") {
                    KeyExportSection(
                        isExporting = uiState.isExportingKeys,
                        isImporting = uiState.isImportingKeys,
                        passphrase = keyPassphrase,
                        onPassphraseChange = { keyPassphrase = it },
                        onExport = { viewModel.exportKeys(keyPassphrase) },
                        onImport = { pickKeyFile() }
                    )
                }
                uiState.error?.let { error ->
                    item(key = "error") {
                        Text(
                            text = error,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
                items(
                    items = uiState.devices,
                    key = { it.deviceId }
                ) { device ->
                    DeviceRow(
                        device = device,
                        isCurrent = device.deviceId == uiState.currentDeviceId,
                        onRename = {
                            renameTarget = device
                            renameText = device.displayName ?: ""
                        },
                        onDelete = { deleteTarget = device },
                        onVerify = { viewModel.verify(device.deviceId) }
                    )
                }
            }
        }
    }

    renameTarget?.let { device ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text(strings.renameDeviceTitle) },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true,
                    label = { Text(strings.deviceNameLabel) }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.rename(device.deviceId, renameText.trim())
                    renameTarget = null
                }) { Text(strings.save) }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text(strings.cancel) }
            }
        )
    }

    deleteTarget?.let { device ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(strings.deleteDeviceTitle) },
            text = { Text(strings.deleteDeviceBody(device.displayName ?: device.deviceId)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.delete(device.deviceId)
                    deleteTarget = null
                }) { Text(strings.delete, color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text(strings.cancel) }
            }
        )
    }

    // UIA password prompt (device deletion / backup bootstrap)
    if (showPasswordPrompt) {
        AlertDialog(
            onDismissRequest = { viewModel.submitPassword(null) },
            title = { Text(strings.confirmationTitle) },
            text = {
                OutlinedTextField(
                    value = passwordInput,
                    onValueChange = { passwordInput = it },
                    label = { Text(strings.accountPasswordLabel) },
                    singleLine = true,
                    visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.submitPassword(passwordInput.takeIf { it.isNotBlank() })
                        passwordInput = ""
                    }
                ) { Text(strings.confirm) }
            },
            dismissButton = {
                TextButton(onClick = {
                    viewModel.submitPassword(null)
                    passwordInput = ""
                }) { Text(strings.cancel) }
            }
        )
    }

    // Recovery key — shown exactly once after bootstrap
    uiState.recoveryKey?.let { key ->
        AlertDialog(
            onDismissRequest = viewModel::dismissRecoveryKey,
            title = { Text(strings.backupEnabledTitle) },
            text = {
                Column {
                    Text(
                        strings.backupRecoveryKeyWarning
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text(
                            text = key,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = viewModel::dismissRecoveryKey) { Text(strings.savedAction) }
            }
        )
    }

    // Interactive verification dialog
    when (val vs = verificationState) {
        is VerificationUiState.Waiting, is VerificationUiState.Compare -> {
            AlertDialog(
                // Outside clicks must NOT cancel the ongoing SAS flow.
                onDismissRequest = {},
                title = { Text(strings.verifyDeviceTitle) },
                text = {
                    when (vs) {
                        is VerificationUiState.Compare -> {
                            Column {
                                Text(strings.verifyCompareEmoji)
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = vs.emojis.joinToString("  ") { it.second },
                                    style = MaterialTheme.typography.headlineSmall
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = strings.verifyCode(vs.decimal.joinToString(" ")),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        else -> Text(strings.verifyWaiting)
                    }
                },
                confirmButton = {
                    if (vs is VerificationUiState.Compare) {
                        TextButton(onClick = { viewModel.confirmVerification(matches = true) }) {
                            Text(strings.verifyMatch)
                        }
                    }
                },
                dismissButton = {
                    Row {
                        if (vs is VerificationUiState.Compare) {
                            TextButton(onClick = { viewModel.confirmVerification(matches = false) }) {
                                Text(strings.verifyNoMatch, color = MaterialTheme.colorScheme.error)
                            }
                        }
                        TextButton(onClick = viewModel::cancelVerification) { Text(strings.cancel) }
                    }
                }
            )
        }
        VerificationUiState.Done -> {
            AlertDialog(
                onDismissRequest = {},
                title = { Text(strings.verifiedTitle) },
                text = { Text(strings.verifiedDesc) },
                confirmButton = {
                    TextButton(onClick = viewModel::cancelVerification) { Text(strings.done) }
                }
            )
        }
        is VerificationUiState.Cancelled -> {
            AlertDialog(
                onDismissRequest = viewModel::cancelVerification,
                title = { Text(strings.verificationCancelledTitle) },
                text = { Text(vs.reason ?: strings.verificationCancelledFallback) },
                confirmButton = {
                    TextButton(onClick = viewModel::cancelVerification) { Text(strings.close) }
                }
            )
        }
        VerificationUiState.Idle -> Unit
    }
}

/** "This session" cross-signing trust indicator. */
@Composable
private fun SessionTrustRow(
    verified: Boolean?,
    canVerifyWithRecoveryKey: Boolean,
    selfVerifySecret: String,
    onSelfVerifySecretChange: (String) -> Unit,
    isVerifyingSelf: Boolean,
    onVerifySelf: () -> Unit
) {
    val strings = rememberAppStrings()
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (verified == true) Icons.Default.VerifiedUser else Icons.Default.GppMaybe,
            contentDescription = null,
            tint = when (verified) {
                true -> MaterialTheme.colorScheme.primary
                false -> com.matrix.messenger.ui.theme.ElementAmber
                null -> MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column {
            Text(
                text = strings.thisSession,
                style = MaterialTheme.typography.bodyLarge
            )
            Text(
                text = when (verified) {
                    true -> strings.trustVerifiedCrossSigned
                    false -> strings.trustUnverifiedRecovery
                    null -> strings.trustUnknown
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
    if (verified == false && canVerifyWithRecoveryKey) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = selfVerifySecret,
                onValueChange = onSelfVerifySecretChange,
                label = { Text(strings.recoveryKeyLabel) },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Button(
                onClick = onVerifySelf,
                enabled = selfVerifySecret.isNotBlank() && !isVerifyingSelf
            ) {
                Text(strings.confirm)
            }
        }
    }
    HorizontalDivider()
}

/** Key export/import (Element-compatible m.megolm_backup.v1.export files). */
@Composable
private fun KeyExportSection(
    isExporting: Boolean,
    isImporting: Boolean,
    passphrase: String,
    onPassphraseChange: (String) -> Unit,
    onExport: () -> Unit,
    onImport: () -> Unit
) {
    val strings = rememberAppStrings()
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        Text(
            text = strings.keysExportImportTitle,
            style = MaterialTheme.typography.bodyLarge
        )
        Text(
            text = strings.keysExportImportDesc,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = passphrase,
            onValueChange = onPassphraseChange,
            label = { Text(strings.passphraseLabel) },
            singleLine = true,
            visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row {
            Button(onClick = onExport, enabled = !isExporting && passphrase.isNotBlank()) {
                if (isExporting) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Text(strings.exportAction)
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            OutlinedButton(onClick = onImport, enabled = !isImporting && passphrase.isNotBlank()) {
                if (isImporting) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Text(strings.importAction)
                }
            }
        }
    }
    HorizontalDivider()
}

@Composable
private fun KeyBackupSection(
    version: String?,
    isBootstrapping: Boolean,
    onBootstrap: () -> Unit
) {
    val strings = rememberAppStrings()
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(strings.keyBackupSectionTitle, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = version?.let { strings.keyBackupActive(it) }
                    ?: strings.keyBackupNotConfigured,
                style = MaterialTheme.typography.bodySmall,
                color = if (version != null) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (version == null) {
            TextButton(onClick = onBootstrap, enabled = !isBootstrapping) {
                Text(if (isBootstrapping) strings.settingUp else strings.enableAction)
            }
        }
    }
    HorizontalDivider()
}

@Composable
private fun DeviceRow(
    device: DeviceInfo,
    isCurrent: Boolean,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onVerify: () -> Unit
) {
    val strings = rememberAppStrings()
    Surface(color = MaterialTheme.colorScheme.surface) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = device.displayName ?: device.deviceId,
                        style = MaterialTheme.typography.bodyLarge
                    )
                    if (isCurrent) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text(
                                text = strings.thisDeviceLower,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Text(
                    text = device.deviceId,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                val seen = device.lastSeenTs?.let(::formatSeen)
                if (seen != null) {
                    Text(
                        text = seen,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            IconButton(onClick = onRename) {
                Icon(Icons.Default.Edit, contentDescription = strings.renameAction, modifier = Modifier.width(20.dp))
            }
            if (!isCurrent) {
                IconButton(onClick = onVerify) {
                    Icon(
                        Icons.Default.CheckCircle,
                        contentDescription = strings.verifyAction,
                        modifier = Modifier.width(20.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = strings.delete,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.width(20.dp)
                    )
                }
            }
        }
    }
}

private fun formatSeen(ts: Long): String {
    val strings = currentStrings
    val seen = Instant.fromEpochMilliseconds(ts)
    val now = Clock.System.now()
    val days = (now - seen).inWholeDays
    return when {
        days > 30 -> strings.inactiveMoreMonth
        days > 0 -> strings.activeDaysAgo(days.toInt())
        else -> {
            val local = seen.toLocalDateTime(TimeZone.currentSystemDefault())
            strings.activeToday(
                "${local.hour.toString().padStart(2, '0')}:${local.minute.toString().padStart(2, '0')}"
            )
        }
    }
}
