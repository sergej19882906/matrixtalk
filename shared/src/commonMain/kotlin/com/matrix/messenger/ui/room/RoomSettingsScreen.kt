package com.matrix.messenger.ui.room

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VerticalAlignTop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.matrix.messenger.data.model.RoomMemberInfo
import com.matrix.messenger.data.model.RoomNotificationLevel
import com.matrix.messenger.data.model.RoomSettingsInfo
import com.matrix.messenger.platform.rememberFilePicker
import com.matrix.messenger.i18n.AppStrings
import com.matrix.messenger.i18n.currentStrings
import com.matrix.messenger.i18n.rememberAppStrings
import com.matrix.messenger.ui.components.MatrixAvatar
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * Element X style room settings: avatar, name, topic, notification levels,
 * encryption status, member list with search, member card and moderation
 * actions (kick / ban / unban / power level change / invite).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoomSettingsScreen(
    roomId: String,
    onNavigateBack: () -> Unit,
    onLeftRoom: () -> Unit = {},
    onOpenMedia: () -> Unit = {},
    viewModel: RoomSettingsViewModel = koinViewModel { parametersOf(roomId) }
) {
    val settings by viewModel.settings.collectAsState()
    val members by viewModel.members.collectAsState()
    val notificationLevel by viewModel.notificationLevel.collectAsState()
    val busy by viewModel.busy.collectAsState()
    val message by viewModel.message.collectAsState()
    val ignoredUsers by viewModel.ignoredUsers.collectAsState()
val bridgeCommands by viewModel.bridgeCommands.collectAsState()
    val strings = rememberAppStrings()

    val snackbarHostState = remember { SnackbarHostState() }
    val pickAvatar = rememberFilePicker(listOf("image/*")) { file ->
        viewModel.uploadAvatar(file.path, file.mimeType)
    }
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current

    var editingName by remember { mutableStateOf(false) }
    var editingTopic by remember { mutableStateOf(false) }
    var inviting by remember { mutableStateOf(false) }
    var selectedMember by remember { mutableStateOf<RoomMemberInfo?>(null) }
    var reportingMember by remember { mutableStateOf<RoomMemberInfo?>(null) }
    var reportUserReason by remember { mutableStateOf("") }
    var confirmLeave by remember { mutableStateOf(false) }
    var memberSearch by remember { mutableStateOf("") }
    var showExportDialog by remember { mutableStateOf(false) }
    var showRetentionDialog by remember { mutableStateOf(false) }
    var showEncryptionDialog by remember { mutableStateOf(false) }

    LaunchedEffect(message) {
        message?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.consumeMessage()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(strings.roomSettingsTitle) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = strings.back)
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { paddingValues ->
        val info = settings
        if (info == null) {
            Box(
                modifier = Modifier.fillMaxSize().padding(paddingValues),
                contentAlignment = Alignment.Center
            ) { CircularProgressIndicator() }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
        ) {
            Spacer(Modifier.height(8.dp))

            // Avatar + name header
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(contentAlignment = Alignment.BottomEnd) {
                    MatrixAvatar(
                        name = info.name,
                        avatarUrl = info.avatarUrl,
                        size = 96.dp
                    )
                    if (info.canEdit) {
                        IconButton(
                            onClick = { pickAvatar() },
                            modifier = Modifier
                                .size(32.dp)
                                .clip(RoundedCornerShape(percent = 50))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Icon(
                                Icons.Default.PhotoCamera,
                                contentDescription = strings.editFieldDesc(strings.avatarUpdated),
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = info.name ?: roomId,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (info.isEncrypted) Icons.Default.Shield else Icons.Default.LockOpen,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = buildString {
                            append(if (info.isEncrypted) strings.encryptionEnabledInRoom else strings.encryptionOff)
                            append(" · ${strings.membersCount(info.memberCount)}")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(20.dp))

            // Name
            SettingFieldRow(
                label = strings.roomNameLabel,
                value = info.name,
                onEdit = { editingName = true },
                editable = info.canEdit
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

            // Topic
            SettingFieldRow(
                label = strings.roomTopicLabel,
                value = info.topic,
                emptyHint = strings.addTopicHint,
                onEdit = { editingTopic = true },
                editable = info.canEdit
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

            // Notifications: three levels like Element
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (notificationLevel == RoomNotificationLevel.MUTE) {
                        Icons.Default.NotificationsOff
                    } else {
                        Icons.Default.Notifications
                    },
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.width(12.dp))
                Text(strings.sectionNotifications, style = MaterialTheme.typography.bodyLarge)
            }
            RoomNotificationLevel.entries.forEach { level ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { viewModel.setNotificationLevel(level) }
                        .padding(start = 34.dp, top = 2.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = notificationLevel == level,
                        onClick = { viewModel.setNotificationLevel(level) }
                    )
                    Text(
                        text = when (level) {
                            RoomNotificationLevel.ALL_MESSAGES -> strings.notificationAllMessages
                            RoomNotificationLevel.MENTIONS_ONLY -> strings.notificationMentionsOnly
                            RoomNotificationLevel.MUTE -> strings.notificationMute
                        },
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

            // Message timer of the room (m.room.retention).
            SettingFieldRow(
                label = strings.retentionTitle,
                value = retentionLabel(info.retentionMaxLifetimeMs),
                emptyHint = strings.retentionOff,
                editable = info.canEdit,
                onEdit = { showRetentionDialog = true }
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

            // The encryption of the room can be switched on later (Element style).
            if (!info.isEncrypted) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.LockOpen,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(strings.enableEncryptionTitle, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            text = strings.encryptionUnverifiedWarning,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (info.canEdit) {
                    Button(
                        onClick = { showEncryptionDialog = true },
                        modifier = Modifier.padding(bottom = 12.dp)
                    ) {
                        Text(strings.enableEncryptionConfirm)
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
            }

            // Share room link (matrix.to) — only when an alias exists
            val shareLink by viewModel.shareLink.collectAsState()
            if (shareLink != null && shareLink!!.contains("/#/")) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            clipboard.setText(AnnotatedString(shareLink!!))
                            viewModel.consumeMessage()
                            viewModel.showCopied()
                        }
                        .padding(vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.Link,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(strings.roomLinkLabel, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            text = strings.copyMatrixTo,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        Icons.Default.ContentCopy,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
            }

            // Media & files panel (Element X «Файлы и медиа»)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenMedia)
                    .padding(vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Default.PhotoLibrary,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(strings.filesAndMedia, style = MaterialTheme.typography.bodyLarge)
                    Text(
                        text = strings.filesAndMediaDesc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    Icons.Default.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

            // The bridge of the room: its bot and the commands the bot understands.
            if (info.bridgeNetwork != null || info.bridgeBot != null) {
                Column(modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                    Text(strings.bridgeRoomTitle, style = MaterialTheme.typography.bodyLarge)
                    if (info.bridgeNetwork != null) {
                        Text(
                            text = "${strings.botsNetwork}: ${info.bridgeNetwork}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (info.bridgeBot != null) {
                        Text(
                            text = "${strings.bridgeRoomBot}: ${info.bridgeBot}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (bridgeCommands.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        Text(strings.bridgeRoomCommands, style = MaterialTheme.typography.bodyMedium)
                        bridgeCommands.forEach { command ->
                            TextButton(
                                onClick = { viewModel.sendBridgeCommand(command) },
                                enabled = !busy,
                            ) {
                                Text(command)
                            }
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
            }

            // Export the room history as HTML / JSON
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = !busy) { showExportDialog = true }
                    .padding(vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Default.FileDownload,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(strings.exportChatLabel, style = MaterialTheme.typography.bodyLarge)
                    Text(
                        text = strings.exportChatDesc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (busy) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

            Spacer(Modifier.height(20.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = strings.participantsWithCount(members.size),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                if (info.canInvite) {
                    TextButton(onClick = { inviting = true }) {
                        Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(strings.invite)
                    }
                }
            }
            Spacer(Modifier.height(4.dp))

            OutlinedTextField(
                value = memberSearch,
                onValueChange = { memberSearch = it },
                placeholder = { Text(strings.searchMembersPlaceholder) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            Spacer(Modifier.height(4.dp))

            val query = memberSearch.trim().lowercase()
            val visibleMembers = if (query.isEmpty()) {
                members
            } else {
                members.filter {
                    it.name?.lowercase()?.contains(query) == true || it.userId.lowercase().contains(query)
                }
            }
            visibleMembers.forEach { member ->
                MemberRow(
                    member = member,
                    canModerate = info.canKick && (member.isSelf || member.powerLevel < info.myPowerLevel),
                    onClick = { selectedMember = member }
                )
            }
            if (visibleMembers.isEmpty() && query.isNotEmpty()) {
                Text(
                    text = strings.noMembersFound,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            }

            Spacer(Modifier.height(24.dp))
            Button(
                onClick = { confirmLeave = true },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.error
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(strings.leaveRoomAction)
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    // Edit name dialog
    if (editingName) {
        EditValueDialog(
            title = strings.roomNameDialog,
            initial = settings?.name.orEmpty(),
            onDismiss = { editingName = false },
            onConfirm = { value ->
                editingName = false
                viewModel.saveName(value)
            }
        )
    }

    // Edit topic dialog
    if (editingTopic) {
        EditValueDialog(
            title = strings.roomTopicLabel,
            initial = settings?.topic.orEmpty(),
            multiline = true,
            onDismiss = { editingTopic = false },
            onConfirm = { value ->
                editingTopic = false
                viewModel.saveTopic(value)
            }
        )
    }

    // Message timer of the room.
    if (showRetentionDialog) {
        val current = settings?.retentionMaxLifetimeMs
        AlertDialog(
            onDismissRequest = { showRetentionDialog = false },
            title = { Text(strings.retentionTitle) },
            text = {
                Column {
                    com.matrix.messenger.data.retention.RetentionPeriod.entries.forEach { period ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showRetentionDialog = false
                                    viewModel.setRetention(period.millis)
                                },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = current == period.millis,
                                onClick = {
                                    showRetentionDialog = false
                                    viewModel.setRetention(period.millis)
                                }
                            )
                            Text(
                                text = when (period) {
                                    com.matrix.messenger.data.retention.RetentionPeriod.OFF -> strings.retentionOff
                                    com.matrix.messenger.data.retention.RetentionPeriod.ONE_HOUR -> strings.retentionOneHour
                                    com.matrix.messenger.data.retention.RetentionPeriod.ONE_DAY -> strings.retentionOneDay
                                    com.matrix.messenger.data.retention.RetentionPeriod.ONE_WEEK -> strings.retentionOneWeek
                                    com.matrix.messenger.data.retention.RetentionPeriod.ONE_MONTH -> strings.retentionOneMonth
                                },
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showRetentionDialog = false }) { Text(strings.close) }
            }
        )
    }

    // The warning before the room is encrypted.
    if (showEncryptionDialog) {
        AlertDialog(
            onDismissRequest = { showEncryptionDialog = false },
            title = { Text(strings.enableEncryptionTitle) },
            text = {
                Column {
                    Text(strings.enableEncryptionWarning)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = strings.encryptionUnverifiedWarning,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showEncryptionDialog = false
                        viewModel.enableEncryption()
                    }
                ) { Text(strings.enableEncryptionConfirm) }
            },
            dismissButton = {
                TextButton(onClick = { showEncryptionDialog = false }) { Text(strings.cancel) }
            }
        )
    }

    // Invite dialog
    if (inviting) {
        var inviteUserId by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { inviting = false },
            title = { Text(strings.inviteUser) },
            text = {
                OutlinedTextField(
                    value = inviteUserId,
                    onValueChange = { inviteUserId = it },
                    placeholder = { Text("@user:server") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        inviting = false
                        viewModel.inviteUser(inviteUserId.trim())
                    },
                    enabled = inviteUserId.trim().startsWith("@") && inviteUserId.trim().contains(":")
                ) { Text(strings.invite) }
            },
            dismissButton = {
                TextButton(onClick = { inviting = false }) { Text(strings.cancel) }
            }
        )
    }

    // Member card (Element X style bottom sheet)
    selectedMember?.let { member ->
        settings?.let { info ->
        MemberCardSheet(
            member = member,
            info = info,
            busy = busy,
            isIgnored = member.userId in ignoredUsers,
            onDismiss = { selectedMember = null },
            onKick = {
                viewModel.kickUser(member.userId)
                selectedMember = null
            },
            onBan = {
                viewModel.banUser(member.userId)
                selectedMember = null
            },
            onUnban = {
                viewModel.unbanUser(member.userId)
                selectedMember = null
            },
            onPowerLevel = { level ->
                viewModel.setUserPowerLevel(member.userId, level)
                selectedMember = null
            },
            onToggleIgnore = {
                if (member.userId in ignoredUsers) {
                    viewModel.unignoreUser(member.userId)
                } else {
                    viewModel.ignoreUser(member.userId)
                }
                selectedMember = null
            },
            onReport = {
                reportingMember = member
                selectedMember = null
            }
        )
        }
    }

    // Report a user to the homeserver administrators.
    reportingMember?.let { member ->
        AlertDialog(
            onDismissRequest = { reportingMember = null },
            title = { Text(strings.reportUserTitle) },
            text = {
                OutlinedTextField(
                    value = reportUserReason,
                    onValueChange = { reportUserReason = it },
                    label = { Text(strings.reportReasonHint) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.reportUser(member.userId, reportUserReason)
                    reportingMember = null
                    reportUserReason = ""
                }) { Text(strings.send) }
            },
            dismissButton = {
                TextButton(onClick = { reportingMember = null }) { Text(strings.cancel) }
            }
        )
    }

    // Export history: pick the output format.
    if (showExportDialog) {
        AlertDialog(
            onDismissRequest = { showExportDialog = false },
            title = { Text(strings.exportChatLabel) },
            text = { Text(strings.exportHistoryHint) },
            confirmButton = {
                Row {
                    TextButton(
                        onClick = {
                            showExportDialog = false
                            viewModel.exportHistory(html = true)
                        },
                        enabled = !busy
                    ) { Text("HTML") }
                    Spacer(Modifier.width(8.dp))
                    TextButton(
                        onClick = {
                            showExportDialog = false
                            viewModel.exportHistory(html = false)
                        },
                        enabled = !busy
                    ) { Text("JSON") }
                }
            }
        )
    }

    // Leave confirmation
    if (confirmLeave) {
        AlertDialog(
            onDismissRequest = { confirmLeave = false },
            title = { Text(strings.leaveRoomAction) },
            text = { Text(strings.leaveRoomConfirmText) },
            confirmButton = {
                TextButton(onClick = {
                    confirmLeave = false
                    viewModel.leaveRoom(onLeft = onLeftRoom)
                }) {
                    Text(strings.leaveAction, color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmLeave = false }) { Text(strings.cancel) }
            }
        )
    }
}

@Composable
private fun SettingFieldRow(
    label: String,
    value: String?,
    emptyHint: String? = null,
    editable: Boolean,
    onEdit: () -> Unit,
    strings: AppStrings = currentStrings
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = editable, onClick = onEdit)
            .padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = value?.takeIf { it.isNotBlank() } ?: emptyHint ?: "—",
                style = MaterialTheme.typography.bodyLarge,
                color = if (value.isNullOrBlank() && emptyHint != null && editable) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurface
                }
            )
        }
        if (editable) {
            Icon(
                Icons.Default.Edit,
                contentDescription = strings.editFieldDesc(label),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

/** The message timer of the room as a label (null = the timer is off). */
private fun retentionLabel(maxLifetimeMs: Long?): String? {
    val strings = currentStrings
    val hour = com.matrix.messenger.data.retention.RetentionPeriod.ONE_HOUR.millis ?: return null
    val day = com.matrix.messenger.data.retention.RetentionPeriod.ONE_DAY.millis ?: return null
    val week = com.matrix.messenger.data.retention.RetentionPeriod.ONE_WEEK.millis ?: return null
    val month = com.matrix.messenger.data.retention.RetentionPeriod.ONE_MONTH.millis ?: return null
    return when {
        maxLifetimeMs == null -> null
        maxLifetimeMs <= hour -> strings.retentionOneHour
        maxLifetimeMs <= day -> strings.retentionOneDay
        maxLifetimeMs <= week -> strings.retentionOneWeek
        maxLifetimeMs <= month -> strings.retentionOneMonth
        else -> "${maxLifetimeMs / day} ${strings.retentionOneDay.lowercase()}"
    }
}

@Composable
private fun MemberRow(
    member: RoomMemberInfo,
    canModerate: Boolean,
    onClick: () -> Unit,
    strings: AppStrings = currentStrings
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        MatrixAvatar(name = member.name ?: member.userId, avatarUrl = member.avatarUrl, size = 36.dp)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = member.name ?: member.userId,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (member.isBot) {
                    Spacer(modifier = Modifier.width(6.dp))
                    com.matrix.messenger.ui.chat.BotBadge()
                }
            }
            Text(
                text = if (member.isSelf) strings.youWithId(member.userId) else member.userId,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        val badge = when {
            member.powerLevel >= 100 -> strings.roleAdmin
            member.powerLevel >= 50 -> strings.roleModerator
            else -> null
        }
        if (badge != null) {
            Text(
                text = badge,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .clip(RoundedCornerShape(percent = 50))
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            )
            Spacer(Modifier.width(8.dp))
        }
        if (canModerate) {
            Icon(
                Icons.Default.PersonRemove,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
        }
    }
}

/** Bottom sheet with a member's profile and allowed moderation actions. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MemberCardSheet(
    member: RoomMemberInfo,
    info: RoomSettingsInfo,
    busy: Boolean,
    isIgnored: Boolean,
    onDismiss: () -> Unit,
    onKick: () -> Unit,
    onBan: () -> Unit,
    onUnban: () -> Unit,
    onPowerLevel: (Long) -> Unit,
    onToggleIgnore: () -> Unit,
    onReport: () -> Unit,
    strings: AppStrings = currentStrings
) {
    val canModerateTarget = !member.isSelf && member.powerLevel < info.myPowerLevel
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            MatrixAvatar(name = member.name ?: member.userId, avatarUrl = member.avatarUrl, size = 72.dp)
            Spacer(Modifier.height(8.dp))
            Text(
                text = member.name ?: member.userId,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = member.userId,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = strings.powerLevelLabel(member.powerLevel.toInt()),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(12.dp))

            if (member.membership == "ban") {
                if (info.canBan) {
                    SheetAction(
                        text = strings.unbanAction,
                        icon = Icons.Default.VerticalAlignTop,
                        enabled = !busy,
                        onClick = onUnban
                    )
                }
            } else if (info.canBan && canModerateTarget) {
                SheetAction(
                    text = strings.banAction,
                    icon = Icons.Default.Block,
                    enabled = !busy,
                    onClick = onBan,
                    destructive = true
                )
            }
            if (info.canKick && canModerateTarget) {
                SheetAction(
                    text = strings.kickAction,
                    icon = Icons.Default.PersonRemove,
                    enabled = !busy,
                    onClick = onKick,
                    destructive = true
                )
            }
            if (!member.isSelf) {
                SheetAction(
                    text = if (isIgnored) strings.unignoreAction else strings.ignoreAction,
                    icon = Icons.Default.Block,
                    enabled = !busy,
                    onClick = onToggleIgnore,
                    destructive = !isIgnored
                )
                SheetAction(
                    text = strings.reportUserTitle,
                    icon = Icons.Default.Flag,
                    enabled = !busy,
                    onClick = onReport
                )
            }
            if (info.canChangePowerLevels && !member.isSelf) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = strings.changePowerLevel,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    listOf(0L to strings.roleMember, 50L to strings.roleModerator, 100L to strings.roleAdmin).forEach { (level, label) ->
                        TextButton(
                            onClick = { onPowerLevel(level) },
                            enabled = !busy && level < info.myPowerLevel
                        ) { Text(label) }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SheetAction(
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    enabled: Boolean,
    onClick: () -> Unit,
    destructive: Boolean = false
) {
    TextButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth()
    ) {
        Icon(
            icon,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text,
            color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun EditValueDialog(
    title: String,
    initial: String,
    multiline: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
    strings: AppStrings = currentStrings
) {
    var value by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                modifier = Modifier.fillMaxWidth(),
                minLines = if (multiline) 3 else 1,
                singleLine = !multiline
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(value) },
                enabled = value.isNotBlank()
            ) {
                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(strings.save)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        }
    )
}
