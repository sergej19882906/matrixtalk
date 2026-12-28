package com.matrix.messenger.ui.settings

import androidx.compose.material.icons.filled.Close
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Surface
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.matrix.messenger.config.FeatureFlag
import com.matrix.messenger.i18n.AppLanguage
import com.matrix.messenger.i18n.rememberAppStrings
import com.matrix.messenger.ui.chat.MessageFontSize
import com.matrix.messenger.ui.theme.ThemeMode
import com.matrix.messenger.ui.theme.ThemePalette
import com.matrix.messenger.platform.MediaDeviceInfo
import com.matrix.messenger.platform.appVersionName
import com.matrix.messenger.platform.rememberFilePicker
import com.matrix.messenger.ui.components.MatrixAvatar
import org.koin.compose.viewmodel.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onNavigateBack: () -> Unit,
    onOpenSecurityPrivacy: () -> Unit,
    onLogout: () -> Unit = {},
    /** The notification settings of the active account (quiet hours and the like). */
    onOpenAccountNotifications: (String) -> Unit = {},
    viewModel: SettingsViewModel = koinViewModel()
) {
    val strings = rememberAppStrings()
    val uiState by viewModel.uiState.collectAsState()
    val pickAvatar = rememberFilePicker(listOf("image/*")) { file ->
        viewModel.uploadAvatar(file.path, file.mimeType)
    }
    // The import of the settings of the device: the user picks the backup file.
    val pickSettingsFile = rememberFilePicker(listOf("application/json")) { file ->
        viewModel.importDeviceSettings(file.path)
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(uiState.proxyMessage) {
        uiState.proxyMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.consumeProxyMessage()
        }
    }
    LaunchedEffect(uiState.accountMessage) {
        uiState.accountMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.consumeAccountMessage()
        }
    }
    LaunchedEffect(uiState.statusMessage) {
        uiState.statusMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.consumeStatusMessage()
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                SettingsEvent.LoggedOut -> onLogout()
                SettingsEvent.PinSaved -> Unit
            }
        }
    }
    LaunchedEffect(uiState.errorMessage) {
        uiState.errorMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.consumeError()
        }
    }

    // Account deactivation: step 1 explains irreversibility, step 2 asks for the password.
    var showDeactivateConfirm by remember { mutableStateOf(false) }
    var showDeactivatePassword by remember { mutableStateOf(false) }
    var deactivateErase by remember { mutableStateOf(false) }
    var deactivatePassword by remember { mutableStateOf("") }

    // Account rows: password change + third-party identifiers.
    var showChangePasswordDialog by remember { mutableStateOf(false) }
    var changePasswordNew by remember { mutableStateOf("") }
    var changePasswordCurrent by remember { mutableStateOf("") }
    var changePasswordLogoutDevices by remember { mutableStateOf(false) }
    var showIdentifiersDialog by remember { mutableStateOf(false) }
    if (showDeactivateConfirm) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showDeactivateConfirm = false },
            title = { Text(strings.deactivateConfirmTitle) },
            text = {
                Column {
                    Text(
                        strings.deactivateConfirmBody
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = deactivateErase,
                            onCheckedChange = { deactivateErase = it }
                        )
                        Text(
                            text = strings.deactivateEraseMessages,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showDeactivateConfirm = false
                    showDeactivatePassword = true
                }) { Text(strings.continueLabel) }
            },
            dismissButton = {
                TextButton(onClick = { showDeactivateConfirm = false }) { Text(strings.cancel) }
            }
        )
    }
    if (showDeactivatePassword) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { if (!uiState.isDeactivating) showDeactivatePassword = false },
            title = { Text(strings.deactivatePasswordTitle) },
            text = {
                Column {
                    Text(strings.deactivatePasswordDesc)
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = deactivatePassword,
                        onValueChange = { deactivatePassword = it },
                        label = { Text(strings.deactivatePasswordLabel) },
                        singleLine = true,
                        enabled = !uiState.isDeactivating,
                        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeactivatePassword = false
                        viewModel.deactivateAccount(deactivateErase, deactivatePassword)
                        deactivatePassword = ""
                    },
                    enabled = !uiState.isDeactivating && deactivatePassword.isNotBlank()
                ) { Text(strings.deactivateConfirmButton) }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeactivatePassword = false },
                    enabled = !uiState.isDeactivating
                ) { Text(strings.cancel) }
            }
        )
    }

    // Сменить пароль: новый + текущий пароль, опционально выйти на всех устройствах.
    if (showChangePasswordDialog) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { if (!uiState.isChangingPassword) showChangePasswordDialog = false },
            title = { Text(strings.changePasswordTitle) },
            text = {
                Column {
                    OutlinedTextField(
                        value = changePasswordNew,
                        onValueChange = { changePasswordNew = it },
                        label = { Text(strings.newPasswordLabel) },
                        singleLine = true,
                        enabled = !uiState.isChangingPassword,
                        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = changePasswordCurrent,
                        onValueChange = { changePasswordCurrent = it },
                        label = { Text(strings.currentPasswordLabel) },
                        singleLine = true,
                        enabled = !uiState.isChangingPassword,
                        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = changePasswordLogoutDevices,
                            onCheckedChange = { changePasswordLogoutDevices = it },
                            enabled = !uiState.isChangingPassword
                        )
                        Text(
                            text = strings.logoutAllDevices,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showChangePasswordDialog = false
                        viewModel.changePassword(changePasswordNew, changePasswordCurrent, changePasswordLogoutDevices)
                        changePasswordNew = ""
                        changePasswordCurrent = ""
                        changePasswordLogoutDevices = false
                    },
                    enabled = !uiState.isChangingPassword &&
                        changePasswordNew.isNotBlank() &&
                        changePasswordCurrent.isNotBlank()
                ) { Text(strings.save) }
            },
            dismissButton = {
                TextButton(
                    onClick = { showChangePasswordDialog = false },
                    enabled = !uiState.isChangingPassword
                ) { Text(strings.cancel) }
            }
        )
    }

    // Email и телефон: список привязанных идентификаторов с удалением.
    if (showIdentifiersDialog) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showIdentifiersDialog = false },
            title = { Text(strings.identifiersTitle) },
            text = {
                Column {
                    if (uiState.thirdPartyIds.isEmpty()) {
                        Text(
                            text = strings.identifiersNotBound,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        uiState.thirdPartyIds.forEach { id ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(id.address, style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        text = if (id.isEmail) strings.identifierEmail else strings.identifierPhone,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = { viewModel.removeThirdPartyIdentifier(id.address) },
                                    enabled = !uiState.isRemovingIdentifier,
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = strings.removeIdentifier,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = strings.identifiersHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showIdentifiersDialog = false }) { Text(strings.close) }
            }
        )
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    scrolledContainerColor = MaterialTheme.colorScheme.surface
                ),
                title = {
                    Text(
                        text = strings.settingsTitle,
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = strings.back)
                    }
                }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .verticalScroll(rememberScrollState())
        ) {
            // Профиль
            SettingsSectionHeader(strings.sectionProfile)
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MatrixAvatar(
                    name = uiState.user?.displayName ?: uiState.user?.userId,
                    avatarUrl = uiState.user?.avatarUrl,
                    size = 56.dp,
                    shape = CircleShape
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = uiState.user?.displayName ?: "",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = uiState.user?.userId ?: "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = { pickAvatar() }) {
                    Icon(Icons.Default.PhotoCamera, contentDescription = strings.changeAvatar)
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = uiState.displayNameInput,
                    onValueChange = viewModel::onDisplayNameChange,
                    label = { Text(strings.displayNameLabel) },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = viewModel::saveDisplayName,
                    enabled = !uiState.isSavingName &&
                        uiState.displayNameInput.trim() != uiState.user?.displayName
                ) {
                    Text(strings.save)
                }
            }
            // Статус (presence status_msg, виден другим в списке чатов)
            var statusInput by remember { mutableStateOf("") }
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = statusInput,
                    onValueChange = { statusInput = it },
                    label = { Text(strings.statusLabel) },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                TextButton(
                    onClick = {
                        viewModel.setOwnStatus(statusInput)
                        statusInput = ""
                    },
                    enabled = !uiState.isSavingStatus
                ) {
                    Text(strings.save)
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

            // Внешний вид
            SettingsSectionHeader(strings.sectionAppearance)
            Row(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Palette, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(strings.themeModeLabel, style = MaterialTheme.typography.bodyLarge)
            }
            ThemeMode.entries.forEach { mode ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { viewModel.setThemeMode(mode) }
                        .padding(horizontal = 24.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = uiState.themeMode == mode,
                        onClick = { viewModel.setThemeMode(mode) }
                    )
                    Text(
                        text = when (mode) {
                            ThemeMode.SYSTEM -> strings.themeSystem
                            ThemeMode.LIGHT -> strings.themeLight
                            ThemeMode.DARK -> strings.themeDark
                        },
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                strings.paletteLabel,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))
            ThemePalette.entries.chunked(2).forEach { rowPalettes ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    rowPalettes.forEach { palette ->
                        val selected = uiState.themePalette == palette
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clip(MaterialTheme.shapes.medium)
                                .clickable { viewModel.setThemePalette(palette) },
                            shape = MaterialTheme.shapes.medium,
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = if (selected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = palette.displayName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    palette.preview.take(3).forEach { color ->
                                        Box(
                                            modifier = Modifier
                                                .size(18.dp)
                                                .clip(CircleShape)
                                                .background(color)
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (rowPalettes.size == 1) Spacer(modifier = Modifier.weight(1f))
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                strings.messageFontSizeLabel,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
            MessageFontSize.entries.forEach { size ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { viewModel.setMessageFontSize(size) }
                        .padding(horizontal = 24.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = uiState.messageFontSize == size,
                        onClick = { viewModel.setMessageFontSize(size) }
                    )
                    Text(
                        text = when (size) {
                            MessageFontSize.SMALL -> strings.fontSizeSmall
                            MessageFontSize.NORMAL -> strings.fontSizeNormal
                            MessageFontSize.LARGE -> strings.fontSizeLarge
                        },
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { viewModel.setMessageBubbles(!uiState.messageBubbles) }
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Default.ChatBubble,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(strings.messageBubblesLabel, style = MaterialTheme.typography.bodyLarge)
                    Text(
                        text = strings.messageBubblesDesc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = uiState.messageBubbles,
                    onCheckedChange = viewModel::setMessageBubbles
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { viewModel.setShowUnreadCounts(!uiState.showUnreadCounts) }
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Default.Notifications,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(strings.showUnreadCountsLabel, style = MaterialTheme.typography.bodyLarge)
                    Text(
                        text = strings.showUnreadCountsDesc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = uiState.showUnreadCounts,
                    onCheckedChange = viewModel::setShowUnreadCounts
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { viewModel.setCompactChatList(!uiState.compactChatList) }
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Default.ChatBubble,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(strings.compactChatListLabel, style = MaterialTheme.typography.bodyLarge)
                    Text(
                        text = strings.compactChatListDesc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = uiState.compactChatList,
                    onCheckedChange = viewModel::setCompactChatList
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { viewModel.setHideMutedChats(!uiState.hideMutedChats) }
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Default.NotificationsOff,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(strings.hideMutedChats, style = MaterialTheme.typography.bodyLarge)
                }
                Switch(
                    checked = uiState.hideMutedChats,
                    onCheckedChange = viewModel::setHideMutedChats
                )
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

            // Язык интерфейса
            SettingsSectionHeader(strings.sectionLanguage)
            Text(
                text = strings.languageLabel,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
            AppLanguage.entries.forEach { language ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { viewModel.setLanguage(language) }
                        .padding(horizontal = 24.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = uiState.language == language,
                        onClick = { viewModel.setLanguage(language) }
                    )
                    Text(
                        text = when (language) {
                            AppLanguage.RU -> strings.languageRussian
                            AppLanguage.EN -> strings.languageEnglish
                            AppLanguage.BY -> strings.languageBelarusian
                        },
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

            // Шифрование и ключи
            SettingsSectionHeader(strings.sectionNotifications)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { viewModel.setNotificationsEnabled(!uiState.notificationsEnabled) }
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Notifications, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = strings.notificationsMessages,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = uiState.notificationsEnabled,
                    enabled = !uiState.isSavingNotifications,
                    onCheckedChange = viewModel::setNotificationsEnabled
                )
            }
            Text(
                text = uiState.pushStatus ?: strings.notificationsHintAndroid,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { viewModel.setCallNotificationsEnabled(!uiState.callNotificationsEnabled) }
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Notifications, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(strings.callNotificationsLabel, style = MaterialTheme.typography.bodyLarge)
                    Text(
                        text = strings.callNotificationsDesc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = uiState.callNotificationsEnabled,
                    onCheckedChange = viewModel::setCallNotificationsEnabled
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { viewModel.setCallRingtoneEnabled(!uiState.callRingtoneEnabled) }
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Notifications, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(strings.callRingtoneLabel, style = MaterialTheme.typography.bodyLarge)
                    Text(
                        text = strings.callRingtoneDesc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = uiState.callRingtoneEnabled,
                    onCheckedChange = viewModel::setCallRingtoneEnabled
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { viewModel.setCallVibrationEnabled(!uiState.callVibrationEnabled) }
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Vibration, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(strings.callVibrationLabel, style = MaterialTheme.typography.bodyLarge)
                    Text(
                        text = strings.callVibrationDesc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = uiState.callVibrationEnabled,
                    onCheckedChange = viewModel::setCallVibrationEnabled
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { viewModel.setNoiseSuppressionEnabled(!uiState.noiseSuppressionEnabled) }
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(strings.noiseSuppressionLabel, style = MaterialTheme.typography.bodyLarge)
                    Text(
                        text = strings.noiseSuppressionDesc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = uiState.noiseSuppressionEnabled,
                    onCheckedChange = viewModel::setNoiseSuppressionEnabled
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { viewModel.setCompressImages(!uiState.compressImages) }
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(strings.compressImages, style = MaterialTheme.typography.bodyLarge)
                }
                Switch(
                    checked = uiState.compressImages,
                    onCheckedChange = viewModel::setCompressImages
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { viewModel.setUrlPreviewsEnabled(!uiState.urlPreviewsEnabled) }
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Link, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = strings.urlPreviewsSetting,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = uiState.urlPreviewsEnabled,
                    enabled = !uiState.isSavingUrlPreviews,
                    onCheckedChange = viewModel::setUrlPreviewsEnabled
                )
            }
            Text(
                text = strings.urlPreviewsSettingDesc,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = strings.notificationsForNewRooms,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                listOf(
                    com.matrix.messenger.data.model.RoomNotificationLevel.ALL_MESSAGES to strings.allMessages,
                    com.matrix.messenger.data.model.RoomNotificationLevel.MENTIONS_ONLY to strings.mentionsOnly
                ).forEach { (level, label) ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clickable { viewModel.setDefaultNotificationLevel(level) }
                            .padding(end = 16.dp)
                    ) {
                        RadioButton(
                            selected = uiState.defaultNotificationLevel == level,
                            onClick = { viewModel.setDefaultNotificationLevel(level) }
                        )
                        Text(label, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))
            PushRulesSection(
                uiState = uiState,
                onSetMode = viewModel::setAccountMode,
                onAddKeyword = viewModel::addKeyword,
                onRemoveKeyword = viewModel::removeKeyword,
                onToggleRule = viewModel::toggleRule,
                onToggleExpanded = viewModel::togglePushRulesExpanded
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

            // Безопасность и приватность
            SettingsSectionHeader(strings.sectionSecurity)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenSecurityPrivacy)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Default.Shield,
                    contentDescription = null,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(strings.securityPrivacyTitle, style = MaterialTheme.typography.bodyLarge)
                    Text(
                        text = strings.securityPrivacyDesc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

            // Звук и видео
            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

            // Сеть: прокси
            SettingsSectionHeader(strings.sectionAudioVideo)
            if (uiState.audioInputDevices.isNotEmpty()) {
                MediaDeviceSelector(
                    label = strings.micLabel,
                    devices = uiState.audioInputDevices,
                    selectedId = uiState.selectedAudioInput,
                    onSelect = viewModel::selectAudioInputDevice
                )
            }
            if (uiState.videoDevices.isNotEmpty()) {
                MediaDeviceSelector(
                    label = strings.cameraLabel,
                    devices = uiState.videoDevices,
                    selectedId = uiState.selectedVideoDevice,
                    onSelect = viewModel::selectVideoDevice
                )
            }
            if (uiState.audioInputDevices.isEmpty() && uiState.videoDevices.isEmpty()) {
                Text(
                    text = strings.devicesNotFound,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

            // Устройства и безопасность
            SettingsSectionHeader(strings.sectionProxy)
            var proxyType by remember(uiState.proxy) {
                mutableStateOf(uiState.proxy?.type ?: com.matrix.messenger.data.model.ProxyType.NONE)
            }
            var proxyHost by remember(uiState.proxy) {
                mutableStateOf(uiState.proxy?.host.orEmpty())
            }
            var proxyPort by remember(uiState.proxy) {
                mutableStateOf(uiState.proxy?.port?.toString().orEmpty())
            }
            var proxyUser by remember(uiState.proxy) {
                mutableStateOf(uiState.proxy?.username.orEmpty())
            }
            var proxyPass by remember(uiState.proxy) {
                mutableStateOf(uiState.proxy?.password.orEmpty())
            }
            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                listOf(
                    com.matrix.messenger.data.model.ProxyType.NONE to strings.proxyNoneLabel,
                    com.matrix.messenger.data.model.ProxyType.HTTP to strings.proxyTypeHttp,
                    com.matrix.messenger.data.model.ProxyType.SOCKS to strings.proxyTypeSocks,
                ).forEach { (type, label) ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clickable { proxyType = type }
                            .padding(end = 12.dp)
                    ) {
                        RadioButton(
                            selected = proxyType == type,
                            onClick = { proxyType = type }
                        )
                        Text(label, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            if (proxyType != com.matrix.messenger.data.model.ProxyType.NONE) {
                OutlinedTextField(
                    value = proxyHost,
                    onValueChange = { proxyHost = it },
                    label = { Text(strings.proxyHost) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = proxyPort,
                    onValueChange = { proxyPort = it.filter { ch -> ch.isDigit() }.take(5) },
                    label = { Text(strings.proxyPort) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = proxyUser,
                    onValueChange = { proxyUser = it },
                    label = { Text(strings.proxyLogin) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = proxyPass,
                    onValueChange = { proxyPass = it },
                    label = { Text(strings.proxyPassword) },
                    singleLine = true,
                    visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                )
            }
            val proxyValid = proxyType == com.matrix.messenger.data.model.ProxyType.NONE ||
                (proxyHost.isNotBlank() && proxyPort.toIntOrNull() in 1..65535)
            Button(
                onClick = {
                    viewModel.updateProxy(
                        if (proxyType == com.matrix.messenger.data.model.ProxyType.NONE) {
                            null
                        } else {
                            com.matrix.messenger.data.model.ProxySettings(
                                type = proxyType,
                                host = proxyHost.trim(),
                                port = proxyPort.toInt(),
                                username = proxyUser.trim().ifBlank { null },
                                password = proxyPass.ifBlank { null }
                            )
                        }
                    )
                    viewModel.saveProxy()
                },
                enabled = proxyValid && !uiState.isSavingProxy,
                modifier = Modifier.padding(horizontal = 16.dp)
            ) {
                Text(if (uiState.proxyDirty) strings.save else strings.proxySaveWithoutChanges)
            }
            Text(
                text = strings.proxyHint,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp)
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

            // Экспериментальные функции (feature flags)
            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))
            SettingsSectionHeader(strings.sectionExperimental)
            Text(
                text = strings.experimentalNote,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
            FeatureFlag.entries.forEach { flag ->
                val label = when (flag) {
                    FeatureFlag.E2EE_CALLS -> strings.flagE2eeCalls
                    FeatureFlag.WIDGETS -> strings.flagWidgets
                    FeatureFlag.SSO -> strings.flagSso
                }
                val description = when (flag) {
                    FeatureFlag.E2EE_CALLS -> strings.flagE2eeCallsDesc
                    FeatureFlag.WIDGETS -> strings.flagWidgetsDesc
                    FeatureFlag.SSO -> strings.flagSsoDesc
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(label, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            text = description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = uiState.featureFlags[flag] ?: flag.defaultEnabled,
                        onCheckedChange = { viewModel.setFeatureFlag(flag, it) }
                    )
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

            // Настройки устройства: уведомления аккаунта, экспорт и импорт.
            SettingsSectionHeader(strings.sectionDeviceSettings)
            val activeAccountId = uiState.activeAccountId
            if (activeAccountId != null) {
                TextButton(
                    onClick = { onOpenAccountNotifications(activeAccountId) },
                    modifier = Modifier.padding(horizontal = 8.dp)
                ) {
                    Text(strings.accountNotificationsTitle)
                }
            }
            Text(
                text = strings.deviceSettingsBackupDesc,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
                OutlinedButton(
                    onClick = viewModel::exportDeviceSettings,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(strings.exportDeviceSettings)
                }
                Spacer(modifier = Modifier.width(8.dp))
                OutlinedButton(
                    onClick = { pickSettingsFile() },
                    modifier = Modifier.weight(1f)
                ) {
                    Text(strings.importDeviceSettings)
                }
            }
            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

            // Обновления: поиск и загрузка новой версии с GitHub.
            SettingsSectionHeader(strings.sectionUpdates)
            com.matrix.messenger.ui.update.UpdateSection()
            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

            SettingsSectionHeader(strings.sectionAbout)
            Text(
                text = "MatrixTalk ${appVersionName()}",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
            var logsShared by remember { mutableStateOf(false) }
            TextButton(
                onClick = {
                    com.matrix.messenger.platform.readAppLogs()?.let {
                        logsShared = com.matrix.messenger.platform.exportFile("matrixtalk-logs.txt", it)
                    }
                },
                modifier = Modifier.padding(horizontal = 16.dp)
            ) {
                Text(if (logsShared) strings.logsPrepared else strings.shareLogs)
            }
            Text(
                text = strings.clientDesc,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

            SettingsSectionHeader(strings.sectionAccount)

            // Сменить пароль
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showChangePasswordDialog = true }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Default.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(strings.changePasswordRowTitle, style = MaterialTheme.typography.bodyLarge)
                    Text(
                        text = strings.changePasswordRowDesc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Email и телефон
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        viewModel.loadThirdPartyIdentifiers()
                        showIdentifiersDialog = true
                    }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Default.Email,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(strings.identifiersRowTitle, style = MaterialTheme.typography.bodyLarge)
                    Text(
                        text = strings.identifiersRowDesc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Button(
                onClick = viewModel::logout,
                enabled = !uiState.isLoggingOut,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.error
                ),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
            ) {
                Icon(Icons.Default.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(strings.logoutAccount)
            }

            Spacer(modifier = Modifier.height(12.dp))
            Button(
                onClick = {
                    deactivateErase = false
                    deactivatePassword = ""
                    showDeactivateConfirm = true
                },
                enabled = !uiState.isDeactivating,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
            ) {
                Text(strings.deactivateAction)
            }
            Text(
                text = strings.deactivateDesc,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp)
            )

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MediaDeviceSelector(
    label: String,
    devices: List<MediaDeviceInfo>,
    selectedId: String?,
    onSelect: (String) -> Unit
) {
    val strings = rememberAppStrings()
    var expanded by remember { mutableStateOf(false) }
    val selected = devices.firstOrNull { it.id == selectedId }
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(bottom = 2.dp)
        )
        ExposedDropdownMenuBox(
            expanded = expanded,
            onExpandedChange = { expanded = it }
        ) {
            OutlinedTextField(
                value = selected?.name ?: strings.defaultDeviceLabel,
                onValueChange = {},
                readOnly = true,
                singleLine = true,
                label = { Text(strings.deviceLabel) },
                trailingIcon = {
                    Icon(
                        if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                        contentDescription = null
                    )
                },
                modifier = Modifier
                    .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                    .fillMaxWidth()
            )
            ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                devices.forEach { device ->
                    DropdownMenuItem(
                        text = { Text(device.name) },
                        onClick = {
                            onSelect(device.id)
                            expanded = false
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 6.dp)
    )
}

@Composable
internal fun PinSetupDialog(
    pinEnabled: Boolean,
    busy: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onSet: (String, String?) -> Unit,
    onClear: (String) -> Unit
) {
    val strings = rememberAppStrings()
    var oldPin by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (pinEnabled) strings.changePinTitle else strings.setPinTitle) },
        text = {
            Column {
                if (pinEnabled) {
                    OutlinedTextField(
                        value = oldPin,
                        onValueChange = { oldPin = it.filter { ch -> ch in '0'..'9' }.take(4) },
                        label = { Text(strings.currentPinLabel) },
                        enabled = !busy,
                        singleLine = true,
                        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation()
                    )
                    Spacer(Modifier.height(8.dp))
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                androidx.compose.material3.OutlinedTextField(
                    value = pin,
                    onValueChange = { pin = it.filter { ch -> ch.isDigit() }.take(4) },
                    label = { Text(strings.pinDigitsLabel) },
                    singleLine = true,
                    visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation()
                )
                Spacer(modifier = Modifier.height(8.dp))
                androidx.compose.material3.OutlinedTextField(
                    value = confirm,
                    onValueChange = { confirm = it.filter { ch -> ch.isDigit() }.take(4) },
                    label = { Text(strings.repeatPinLabel) },
                    singleLine = true,
                    isError = confirm.length == 4 && confirm != pin,
                    visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSet(pin, oldPin.takeIf { pinEnabled }) },
                enabled = !busy && pin.length == 4 && pin == confirm && (!pinEnabled || oldPin.length == 4)
            ) { Text(if (pinEnabled) strings.changePinButton else strings.enablePinButton) }
        },
        dismissButton = {
            if (pinEnabled) {
                TextButton(onClick = { onClear(oldPin) }, enabled = !busy && oldPin.length == 4) { Text(strings.disablePinButton) }
            } else {
                TextButton(onClick = onDismiss) { Text(strings.cancel) }
            }
        }
    )
}

@Composable
private fun PushRulesSection(
    uiState: SettingsUiState,
    onSetMode: (com.matrix.messenger.data.repository.AccountNotificationMode) -> Unit,
    onAddKeyword: (String) -> Unit,
    onRemoveKeyword: (String) -> Unit,
    onToggleRule: (de.connect2x.trixnity.core.model.push.PushRuleKind, String, Boolean) -> Unit,
    onToggleExpanded: () -> Unit
) {
    val strings = rememberAppStrings()
    var newKeyword by remember { mutableStateOf("") }

    Text(
        text = strings.accountModeLabel,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp)
    )
    Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        listOf(
            com.matrix.messenger.data.repository.AccountNotificationMode.ALL_MESSAGES to strings.allMessages,
            com.matrix.messenger.data.repository.AccountNotificationMode.MENTIONS_ONLY to strings.mentionsOnly,
            com.matrix.messenger.data.repository.AccountNotificationMode.OFF to strings.accountModeOff,
        ).forEach { (mode, label) ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clickable { onSetMode(mode) }
                    .padding(end = 12.dp)
            ) {
                RadioButton(
                    selected = uiState.accountMode == mode,
                    onClick = { onSetMode(mode) }
                )
                Text(label, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }

    Spacer(modifier = Modifier.height(8.dp))
    Text(
        text = strings.keywordsTitle,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp)
    )
    uiState.keywords.forEach { rule ->
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "«${rule.pattern}»",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = { onRemoveKeyword(rule.ruleId) }, modifier = Modifier.size(28.dp)) {
                Icon(Icons.Default.Close, contentDescription = strings.removeKeywordContentDesc, modifier = Modifier.size(16.dp))
            }
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OutlinedTextField(
            value = newKeyword,
            onValueChange = { newKeyword = it },
            placeholder = { Text(strings.newKeywordPlaceholder) },
            singleLine = true,
            shape = MaterialTheme.shapes.extraLarge,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Button(
            onClick = {
                onAddKeyword(newKeyword)
                newKeyword = ""
            },
            enabled = newKeyword.isNotBlank()
        ) { Text(strings.addKeyword) }
    }
    Text(
        text = strings.keywordNotifyHint,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp)
    )

    HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

    // --- Debug: pushers + server rules ---
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onToggleExpanded() }
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = strings.pushRulesServerTitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = if (uiState.pushRulesExpanded) strings.pushRulesToggleHide else strings.pushRulesToggleShow,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary
        )
    }
    if (uiState.pushRulesExpanded) {
        Text(
            text = strings.pushersHint,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp)
        )
        uiState.pushers.forEach { pusher ->
            Text(
                text = "• ${pusher.appDisplayName} — ${pusher.deviceDisplayName}",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 24.dp)
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = strings.pushRulesToggleHint,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp)
        )
        uiState.pushRules.forEach { rule ->
            val kindLabel = when (rule.kind) {
                de.connect2x.trixnity.core.model.push.PushRuleKind.OVERRIDE -> "override"
                de.connect2x.trixnity.core.model.push.PushRuleKind.CONTENT -> "content"
                de.connect2x.trixnity.core.model.push.PushRuleKind.ROOM -> "room"
                de.connect2x.trixnity.core.model.push.PushRuleKind.SENDER -> "sender"
                de.connect2x.trixnity.core.model.push.PushRuleKind.UNDERRIDE -> "underride"
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 1.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "[$kindLabel] ${rule.ruleId}" +
                        if (rule.notify) "" else strings.ruleNoNotifySuffix,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Switch(
                    checked = rule.enabled,
                    onCheckedChange = { onToggleRule(rule.kind, rule.ruleId, it) },
                    modifier = Modifier.height(28.dp)
                )
            }
        }
    }
}
