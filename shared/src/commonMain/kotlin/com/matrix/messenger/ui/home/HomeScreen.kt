package com.matrix.messenger.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MarkChatRead
import androidx.compose.material.icons.filled.MarkChatUnread
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Workspaces
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.matrix.messenger.data.model.ChatRoom
import com.matrix.messenger.data.model.MatrixUser
import com.matrix.messenger.data.model.UiEvent
import com.matrix.messenger.data.repository.StoredAccount
import com.matrix.messenger.i18n.rememberAppStrings
import com.matrix.messenger.platform.rememberFilePicker
import com.matrix.messenger.ui.components.MatrixAvatar
import com.matrix.messenger.ui.components.TimeFormat
import com.matrix.messenger.ui.components.UnreadBadge
import coil3.compose.AsyncImage
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel

/** Client-side room-list filters (Element X chips). */
private enum class RoomFilter {
    ALL, DIRECT, GROUPS, FAVORITES, UNREAD
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onRoomClick: (String) -> Unit,
    onLogout: () -> Unit,
    onBridges: () -> Unit,
    onOpenSpaces: () -> Unit = {},
    onSettings: () -> Unit,
    onSearch: () -> Unit,
    onRoomsCatalog: () -> Unit,
    onOpenSpace: (String) -> Unit,
    /** Room currently open in the two-pane right pane, highlighted in the list. */
    selectedRoomId: String? = null,
    /** Sign in to one more account (Element X «Add account»); the current one stays. */
    onAddAccount: () -> Unit = {},
    /** Another account became the active one: every screen of the previous one must go. */
    onAccountSwitched: () -> Unit = {},
    viewModel: HomeViewModel = koinViewModel()
) {
    val strings = rememberAppStrings()
    val uiState by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var showCreateChatDialog by remember { mutableStateOf(false) }
    var createChatName by remember { mutableStateOf("") }
    var createChatUsers by remember { mutableStateOf("") }
    var createChatEncrypted by remember { mutableStateOf(true) }
    var profileDialogVisible by remember { mutableStateOf(false) }
    var avatarMenuExpanded by remember { mutableStateOf(false) }
    var selectedTab by remember { mutableStateOf(0) }
    var selectedFilter by remember { mutableStateOf(RoomFilter.ALL) }
    var roomToLeave by remember { mutableStateOf<ChatRoom?>(null) }
    var displayName by remember(uiState.currentUser?.displayName) {
        mutableStateOf(uiState.currentUser?.displayName.orEmpty())
    }
    val pickAvatar = rememberFilePicker(listOf("image/*")) { file ->
        viewModel.uploadAvatar(file.path, file.mimeType)
    }

    val filteredRooms = remember(uiState.rooms, selectedFilter, uiState.selectedSpaceId, uiState.selectedSpaceRoomIds) {
        val byFilter = when (selectedFilter) {
            RoomFilter.ALL -> uiState.rooms
            RoomFilter.DIRECT -> uiState.rooms.filter { it.isDirect }
            RoomFilter.GROUPS -> uiState.rooms.filter { !it.isDirect }
            RoomFilter.FAVORITES -> uiState.rooms.filter { it.isFavorite }
            RoomFilter.UNREAD -> uiState.rooms.filter { it.unreadCount > 0 }
        }
        if (uiState.selectedSpaceId != null) {
            byFilter.filter { it.roomId in uiState.selectedSpaceRoomIds }
        } else {
            byFilter
        }
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is UiEvent.NavigateToChat -> onRoomClick(event.roomId)
                is UiEvent.NavigateToLogin -> onLogout()
                is UiEvent.AccountSwitched -> onAccountSwitched()
                is UiEvent.OpenSpaces -> onOpenSpaces()
                is UiEvent.ShowSnackbar -> snackbarHostState.showSnackbar(event.message)
                else -> {}
            }
        }
    }

    // Other accounts are ordered by the registry; the active one is shown first.
    val otherAccounts = remember(uiState.accounts, uiState.activeAccountId) {
        uiState.accounts.filter { it.id != uiState.activeAccountId }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (selectedTab == 0) strings.chats else strings.contactsTab) },
                actions = {
                    IconButton(onClick = onSearch) {
                        Icon(Icons.Default.Search, contentDescription = strings.searchMessagesAction)
                    }
                    // Element X: one avatar button in the corner opening the account menu
                    Box {
                        if (uiState.isSwitchingAccount) {
                            CircularProgressIndicator(Modifier.size(24.dp))
                        } else {
                            IconButton(onClick = { avatarMenuExpanded = true }, enabled = !uiState.isSwitchingAccount) {
                                MatrixAvatar(
                                    name = uiState.currentUser?.displayName
                                        ?: uiState.currentUser?.userId,
                                    avatarUrl = uiState.currentUser?.avatarUrl,
                                    size = 32.dp,
                                    shape = CircleShape
                                )
                            }
                        }
                        DropdownMenu(
                            expanded = avatarMenuExpanded,
                            onDismissRequest = { avatarMenuExpanded = false }
                        ) {
                            // The active account with its own row; tapping it edits the profile.
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text(
                                            text = uiState.currentUser?.displayName
                                                ?: uiState.currentUser?.userId.orEmpty(),
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = uiState.currentUser?.userId.orEmpty(),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                },
                                leadingIcon = {
                                    MatrixAvatar(
                                        name = uiState.currentUser?.displayName
                                            ?: uiState.currentUser?.userId,
                                        avatarUrl = uiState.currentUser?.avatarUrl,
                                        size = 36.dp,
                                        shape = CircleShape
                                    )
                                },
                                onClick = {
                                    avatarMenuExpanded = false
                                    profileDialogVisible = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(strings.settings) },
                                leadingIcon = { Icon(Icons.Default.Settings, contentDescription = null) },
                                onClick = {
                                    avatarMenuExpanded = false
                                    onSettings()
                                }
                            )
                            // --- other accounts: tap to switch, Element X account switcher style ---
                            if (otherAccounts.isNotEmpty()) {
                                HorizontalDivider()
                                otherAccounts.forEach { account ->
                                    AccountMenuItem(
                                        account = account,
                                        onClick = {
                                            avatarMenuExpanded = false
                                            // A signed-out account can only be signed in again (it is replaced then).
                                            if (account.needsAuth) onAddAccount() else viewModel.switchAccount(account.id)
                                        },
                                        onRemove = {
                                            avatarMenuExpanded = false
                                            viewModel.askToRemoveAccount(account)
                                        }
                                    )
                                }
                            }
                            DropdownMenuItem(
                                text = { Text(strings.addAccount) },
                                leadingIcon = { Icon(Icons.Default.AccountCircle, contentDescription = null) },
                                onClick = {
                                    avatarMenuExpanded = false
                                    onAddAccount()
                                }
                            )
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text(strings.createChat) },
                                leadingIcon = { Icon(Icons.Default.Add, contentDescription = null) },
                                onClick = {
                                    avatarMenuExpanded = false
                                    showCreateChatDialog = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(strings.spaces) },
                                leadingIcon = { Icon(Icons.Default.Workspaces, contentDescription = null) },
                                onClick = {
                                    avatarMenuExpanded = false
                                    viewModel.openSpaces()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(strings.roomCatalog) },
                                leadingIcon = { Icon(Icons.Default.Explore, contentDescription = null) },
                                onClick = {
                                    avatarMenuExpanded = false
                                    onRoomsCatalog()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(strings.bridges) },
                                leadingIcon = { Icon(Icons.Default.Link, contentDescription = null) },
                                onClick = {
                                    avatarMenuExpanded = false
                                    onBridges()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(strings.settings) },
                                leadingIcon = { Icon(Icons.Default.Settings, contentDescription = null) },
                                onClick = {
                                    avatarMenuExpanded = false
                                    onSettings()
                                }
                            )
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text(strings.logout) },
                                leadingIcon = { Icon(Icons.Default.Logout, contentDescription = null) },
                                onClick = {
                                    avatarMenuExpanded = false
                                    viewModel.logout()
                                }
                            )
                        }
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.ChatBubbleOutline, contentDescription = null) },
                    label = { Text(strings.chats) }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.People, contentDescription = null) },
                    label = { Text(strings.contactsTab) }
                )
            }
        },
        floatingActionButton = {
            if (selectedTab == 0) {
                ExtendedFloatingActionButton(
                    onClick = { showCreateChatDialog = true },
                    icon = { Icon(Icons.Default.Add, contentDescription = null) },
                    text = { Text(strings.newChat) }
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { paddingValues ->
        Column(modifier = Modifier.fillMaxSize().padding(paddingValues)) {
            when (selectedTab) {
                0 -> {
                    OutlinedTextField(
                        value = uiState.searchQuery,
                        onValueChange = viewModel::onSearchQueryChange,
                        placeholder = { Text(strings.searchChats) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                        singleLine = true,
                        shape = MaterialTheme.shapes.extraLarge
                    )
                    FilterChipsRow(
                        selected = selectedFilter,
                        onSelect = { selectedFilter = it }
                    )
                    if (uiState.invites.isNotEmpty()) {
                        InvitesSection(
                            invites = uiState.invites,
                            onAccept = viewModel::acceptInvite,
                            onDecline = viewModel::declineInvite
                        )
                    }
                    if (uiState.spaces.isNotEmpty()) {
                        SpacesRow(
                            spaces = uiState.spaces,
                            selectedSpaceId = uiState.selectedSpaceId,
                            onSpaceClick = { viewModel.selectSpace(it) },
                            onSpaceLongClick = onOpenSpace
                        )
                    }
                    when {
                        uiState.isLoading -> {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator()
                            }
                        }
                        filteredRooms.isEmpty() -> {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = when {
                                            uiState.searchQuery.isNotBlank() -> strings.chatsNotFound
                                            selectedFilter != RoomFilter.ALL -> strings.noChatsInCategory
                                            else -> strings.noChats
                                        },
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        else -> {
                            LazyColumn(contentPadding = PaddingValues(bottom = 88.dp)) {
                                items(filteredRooms, key = { it.roomId }) { room ->
                                    RoomItem(
                                        room = room,
                                        isMuted = uiState.mutedRooms.contains(room.roomId),
                                        isPeerOnline = uiState.peerOnline[room.roomId] == true,
                                        isSelected = room.roomId == selectedRoomId,
                                        onClick = { viewModel.onRoomClick(room.roomId) },
                                        onLeave = { roomToLeave = room },
                                        onToggleFavorite = { viewModel.toggleFavorite(room.roomId) },
                                        onMarkUnread = { unread -> viewModel.setRoomMarkedUnread(room.roomId, unread) }
                                    )
                                }
                            }
                        }
                    }
                }
                else -> {
                    OutlinedTextField(
                        value = uiState.contactSearchQuery,
                        onValueChange = viewModel::onContactSearchQueryChange,
                        placeholder = { Text(strings.searchContactsPlaceholder) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                        singleLine = true,
                        shape = MaterialTheme.shapes.extraLarge
                    )
                    when {
                        uiState.contactSearchQuery.trim().length < 2 -> ContactSearchMessage(
                            text = strings.enterAtLeast2Chars
                        )
                        uiState.isSearchingContacts -> {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator()
                            }
                        }
                        uiState.contactSearchError != null -> ContactSearchMessage(
                            text = uiState.contactSearchError ?: strings.contactSearchFailed
                        )
                        uiState.contacts.isEmpty() -> ContactSearchMessage(text = strings.contactsNotFound)
                        else -> LazyColumn {
                            items(uiState.contacts, key = { it.userId }) { user ->
                                ContactItem(
                                    user = user,
                                    onClick = { viewModel.onContactClick(user.userId) }
                                )
                            }
                        }
                    }
                }
            }

        }
    }

    if (profileDialogVisible) {
        AlertDialog(
            onDismissRequest = { profileDialogVisible = false },
            title = { Text(strings.profile) },
            text = {
                Column {
                    MatrixAvatar(
                        name = uiState.currentUser?.displayName
                            ?: uiState.currentUser?.userId,
                        avatarUrl = uiState.currentUser?.avatarUrl,
                        size = 72.dp,
                        shape = CircleShape
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = uiState.currentUser?.userId.orEmpty(),
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = displayName,
                        onValueChange = { displayName = it },
                        label = { Text(strings.displayName) },
                        singleLine = true
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = pickAvatar
                    ) {
                        Icon(Icons.Default.AccountCircle, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(strings.uploadAvatar)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.setDisplayName(displayName)
                        profileDialogVisible = false
                    },
                    enabled = displayName.isNotBlank()
                ) {
                    Text(strings.save)
                }
            },
            dismissButton = {
                TextButton(onClick = { profileDialogVisible = false }) {
                    Text(strings.cancel)
                }
            }
        )
    }

    roomToLeave?.let { room ->
        AlertDialog(
            onDismissRequest = { roomToLeave = null },
            title = { Text(strings.leaveChatTitle) },
            text = { Text(strings.leaveChatBody(room.name ?: strings.titleUntitled)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.leaveRoom(room.roomId)
                        roomToLeave = null
                    }
                ) {
                    Text(strings.leaveAndDelete)
                }
            },
            dismissButton = {
                TextButton(onClick = { roomToLeave = null }) {
                    Text(strings.cancel)
                }
            }
        )
    }
    // Deleting an account also deletes its room keys: the dialog names the consequence.
    uiState.accountToRemove?.let { account ->
        AlertDialog(
            onDismissRequest = viewModel::cancelRemoveAccount,
            title = { Text(strings.deleteAccountTitle) },
            text = { Text(strings.deleteAccountBody(account.userId)) },
            confirmButton = {
                TextButton(onClick = viewModel::confirmRemoveAccount) {
                    Text(strings.delete, color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::cancelRemoveAccount) { Text(strings.cancel) }
            }
        )
    }
    if (showCreateChatDialog) {
        AlertDialog(
            onDismissRequest = { showCreateChatDialog = false },
            title = { Text(strings.createChatTitle) },
            text = {
                Column {
                    OutlinedTextField(
                        value = createChatName,
                        onValueChange = { createChatName = it },
                        label = { Text(strings.chatNameOptional) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = createChatUsers,
                        onValueChange = { createChatUsers = it },
                        label = { Text(strings.participants) },
                        placeholder = { Text(strings.participantsPlaceholder) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().clickable {
                            createChatEncrypted = !createChatEncrypted
                        }
                    ) {
                        Checkbox(
                            checked = createChatEncrypted,
                            onCheckedChange = { createChatEncrypted = it }
                        )
                        Text(
                            text = strings.enableE2ee,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val ids = createChatUsers.split(",", ";", " ")
                        .map { it.trim() }
                        .filter { it.startsWith("@") && it.contains(":") }
                    if (ids.isEmpty()) {
                        scope.launch {
                            snackbarHostState.showSnackbar(strings.needParticipant)
                        }
                    } else {
                        showCreateChatDialog = false
                        viewModel.createGroupChat(createChatName, ids, createChatEncrypted)
                        createChatName = ""
                        createChatUsers = ""
                        createChatEncrypted = true
                    }
                }) { Text(strings.create) }
            },
            dismissButton = {
                TextButton(onClick = { showCreateChatDialog = false }) { Text(strings.cancel) }
            }
        )
    }
}

/** One inactive account in the account menu: avatar with unread badge, name, and its state. */
@Composable
private fun AccountMenuItem(account: StoredAccount, onClick: () -> Unit, onRemove: () -> Unit) {
    val strings = rememberAppStrings()
    DropdownMenuItem(
        text = {
            Column {
                Text(
                    text = account.displayName ?: account.userId,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (account.needsAuth) strings.accountSessionExpired else account.userId,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        leadingIcon = {
            Box {
                MatrixAvatar(
                    name = account.displayName,
                    avatarUrl = account.avatarUrl,
                    size = 36.dp,
                    shape = CircleShape
                )
                if (!account.needsAuth && account.unreadRooms > 0) {
                    UnreadBadge(
                        count = account.unreadRooms,
                        muted = false,
                        modifier = Modifier.align(Alignment.BottomEnd)
                    )
                }
            }
        },
        // A signed-out account has no usable session: the only way to drop it is here.
        trailingIcon = if (account.needsAuth) {
            {
                IconButton(onClick = onRemove) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = strings.deleteAccount,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else null,
        onClick = onClick
    )
}

@Composable
private fun FilterChipsRow(
    selected: RoomFilter,
    onSelect: (RoomFilter) -> Unit
) {
    val strings = rememberAppStrings()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        RoomFilter.entries.forEach { filter ->
            FilterChip(
                selected = selected == filter,
                onClick = { onSelect(filter) },
                label = {
                    Text(
                        when (filter) {
                            RoomFilter.ALL -> strings.filterAll
                            RoomFilter.DIRECT -> strings.filterDirect
                            RoomFilter.GROUPS -> strings.filterGroups
                            RoomFilter.FAVORITES -> strings.filterFavorites
                            RoomFilter.UNREAD -> strings.filterUnread
                        }
                    )
                },
                shape = MaterialTheme.shapes.extraLarge,
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            )
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun SpacesRow(
    spaces: List<com.matrix.messenger.data.model.ChatRoom>,
    selectedSpaceId: String?,
    onSpaceClick: (String) -> Unit,
    onSpaceLongClick: (String) -> Unit = {}
) {
    val strings = rememberAppStrings()
    LazyRow(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(horizontal = 16.dp)
    ) {
        item(key = "space_all") {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = if (selectedSpaceId == null) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.clickable { onSpaceClick("") }
            ) {
                Text(
                    text = strings.filterAll,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (selectedSpaceId == null) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }
        items(
            items = spaces,
            key = { "space_${it.roomId}" }
        ) { space ->
            val isSelected = selectedSpaceId == space.roomId
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = when {
                    isSelected -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.primaryContainer
                },
                modifier = Modifier.combinedClickable(
                    onClick = { onSpaceClick(space.roomId) },
                    onLongClick = { onSpaceLongClick(space.roomId) }
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.Workspaces,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = space.name ?: space.roomId,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (isSelected) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun InvitesSection(
    invites: List<com.matrix.messenger.data.model.ChatRoom>,
    onAccept: (String) -> Unit,
    onDecline: (String) -> Unit
) {
    val strings = rememberAppStrings()
    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
            Text(
                text = strings.invitesCount(invites.size),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
            invites.forEach { invite ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = invite.name ?: invite.roomId,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = strings.accept,
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier
                            .clip(MaterialTheme.shapes.small)
                            .clickable { onAccept(invite.roomId) }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = strings.decline,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier
                            .clip(MaterialTheme.shapes.small)
                            .clickable { onDecline(invite.roomId) }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ContactSearchMessage(text: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
            text = text,
            modifier = Modifier.padding(24.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ContactItem(user: MatrixUser, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        color = MaterialTheme.colorScheme.surface
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MatrixAvatar(
                name = user.displayName ?: user.userId,
                avatarUrl = user.avatarUrl,
                size = 48.dp
            )
            Spacer(modifier = Modifier.width(16.dp))
            Column {
                Text(
                    text = user.displayName ?: user.userId,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (user.displayName != null) {
                    Text(
                        text = user.userId,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun RoomItem(
    room: ChatRoom,
    isMuted: Boolean,
    isPeerOnline: Boolean = false,
    isSelected: Boolean = false,
    onClick: () -> Unit,
    onLeave: () -> Unit,
    onToggleFavorite: () -> Unit,
    onMarkUnread: (Boolean) -> Unit = {}
) {
    val strings = rememberAppStrings()
    var menuExpanded by remember { mutableStateOf(false) }
    val hasUnread = room.unreadCount > 0
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        color = if (isSelected) MaterialTheme.colorScheme.surfaceContainerHighest
        else MaterialTheme.colorScheme.surface
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 72.dp)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box {
                MatrixAvatar(
                    name = room.name ?: room.roomId,
                    avatarUrl = room.avatarUrl,
                    size = 48.dp
                )
                if (isPeerOnline) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(14.dp)
                            .background(MaterialTheme.colorScheme.surface, CircleShape)
                            .padding(2.dp)
                            .background(MaterialTheme.colorScheme.primary, CircleShape)
                    )
                }
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(
                modifier = Modifier.weight(1f)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = room.name ?: strings.titleUntitled,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    if (room.bridge != null) {
                        Icon(
                            Icons.Default.Link,
                            contentDescription = strings.bridgeLabel(room.bridge),
                            modifier = Modifier.size(13.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.width(2.dp))
                        Text(
                            text = room.bridge,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    room.lastMessage?.timestamp?.let { ts ->
                        Text(
                            text = TimeFormat.listLabel(ts),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = room.lastMessage?.let { msg ->
                            "${msg.senderName?.substringBefore(":") ?: strings.unknownSender}: ${msg.body}"
                        } ?: strings.noMessagesYet,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (isMuted) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(
                            Icons.Default.NotificationsOff,
                            contentDescription = strings.notificationsMuted,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (hasUnread) {
                        Spacer(modifier = Modifier.width(8.dp))
                        // Element X: gray pill for muted rooms, primary otherwise.
                        UnreadBadge(count = room.unreadCount, muted = isMuted)
                    } else if (room.isMarkedUnread) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .background(MaterialTheme.colorScheme.primary, CircleShape)
                        )
                    }

                    Spacer(modifier = Modifier.width(4.dp))

                    Box {
                        IconButton(
                            onClick = { menuExpanded = true },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                Icons.Default.MoreVert,
                                contentDescription = strings.chatActions,
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(if (room.isFavorite) strings.removeFromFavorites else strings.addToFavorites) },
                                leadingIcon = {
                                    Icon(
                                        if (room.isFavorite) Icons.Default.Star else Icons.Default.StarBorder,
                                        contentDescription = null
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    onToggleFavorite()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(if (room.isMarkedUnread) strings.markAsRead else strings.markAsUnread) },
                                leadingIcon = {
                                    Icon(
                                        if (room.isMarkedUnread) Icons.Default.MarkChatRead else Icons.Default.MarkChatUnread,
                                        contentDescription = null
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    onMarkUnread(!room.isMarkedUnread)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(strings.leaveAndDeleteChat) },
                                leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    onLeave()
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
