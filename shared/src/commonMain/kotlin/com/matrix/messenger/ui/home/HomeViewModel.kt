package com.matrix.messenger.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.matrix.messenger.data.model.ChatRoom
import com.matrix.messenger.data.model.MatrixUser
import com.matrix.messenger.data.model.ConnectionState
import com.matrix.messenger.data.model.UiEvent
import com.matrix.messenger.data.model.UiState
import com.matrix.messenger.data.repository.MatrixRepository
import com.matrix.messenger.data.repository.ChatSortMode
import com.matrix.messenger.data.repository.DeviceSettings
import com.matrix.messenger.data.repository.StoredAccount
import com.matrix.messenger.i18n.currentStrings
import com.matrix.messenger.i18n.withDetail
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

data class HomeUiState(
    val currentUser: MatrixUser? = null,
    val rooms: List<ChatRoom> = emptyList(),
    val isLoading: Boolean = true,
    val error: String? = null,
    val searchQuery: String = "",
    val contactSearchQuery: String = "",
    val contacts: List<MatrixUser> = emptyList(),
    val isSearchingContacts: Boolean = false,
    val contactSearchError: String? = null,
    val invites: List<ChatRoom> = emptyList(),
    val spaces: List<ChatRoom> = emptyList(),
    val mutedRooms: Set<String> = emptySet(),
    /** Currently selected space filter, null = all chats. */
    val selectedSpaceId: String? = null,
    /** Room ids belonging to the selected space (loaded on selection). */
    val selectedSpaceRoomIds: Set<String> = emptySet(),
    /** Direct-chat roomId -> peer is online (polled). */
    val peerOnline: Map<String, Boolean> = emptyMap(),
    /** Every known account for the switcher (the active one included). */
    val accounts: List<StoredAccount> = emptyList(),
    val activeAccountId: String? = null,
    /** True while another account's client replaces the running one. */
    val isSwitchingAccount: Boolean = false,
    /** Signed-out account the user asked to forget; awaits confirmation. */
    val accountToRemove: StoredAccount? = null,
    /** Rooms the user archived (they leave the main chat list). */
    val archivedRoomIds: Set<String> = emptySet(),
    /** The archived rooms themselves (shown in the archive filter). */
    val archivedRooms: List<ChatRoom> = emptyList(),
    /** Rooms the user pinned to the top of the chat list. */
    val pinnedRoomIds: Set<String> = emptySet(),
    /** Muted rooms are hidden from the chat list. */
    val hideMutedChats: Boolean = false,
    /** Sort mode of the chat list. */
    val chatSortMode: ChatSortMode = ChatSortMode.ACTIVITY,
    /** Unsent drafts of the composer per room id. */
    val drafts: Map<String, String> = emptyMap()
)

class HomeViewModel(
    private val matrixRepository: MatrixRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private val _uiStateSealed = MutableStateFlow<UiState<List<ChatRoom>>>(UiState.Loading)
    val uiStateSealed: StateFlow<UiState<List<ChatRoom>>> = _uiStateSealed.asStateFlow()

    private val _events = Channel<UiEvent>()
    val events = _events.receiveAsFlow()
    private var contactSearchJob: Job? = null

    init {
        observeUser()
        observeRooms()
        viewModelScope.launch {
            matrixRepository.mutedRoomsFlow().collect { muted ->
                _uiState.value = _uiState.value.copy(mutedRooms = muted)
            }
        }
        viewModelScope.launch {
            matrixRepository.connectionState.collect { state ->
                if (state is ConnectionState.Disconnected &&
                    state.reason.contains(currentStrings.accountSessionExpiredLong)
                ) {
                    _events.send(UiEvent.NavigateToLogin)
                }
            }
        }
        observePeerPresence()
        viewModelScope.launch {
            matrixRepository.getInvitesFlow().flowOn(Dispatchers.Default).collect { invites ->
                _uiState.value = _uiState.value.copy(invites = invites)
            }
        }
        viewModelScope.launch {
            matrixRepository.getSpacesFlow().flowOn(Dispatchers.Default).collect { spaces ->
                _uiState.value = _uiState.value.copy(spaces = spaces)
            }
        }
        viewModelScope.launch {
            matrixRepository.accounts.collect { snapshot ->
                _uiState.value = _uiState.value.copy(
                    accounts = snapshot?.accounts.orEmpty(),
                    activeAccountId = snapshot?.activeAccountId,
                    // An account removed elsewhere must not linger in the confirmation dialog.
                    accountToRemove = _uiState.value.accountToRemove?.takeIf { pending ->
                        snapshot?.account(pending.id) != null
                    }
                )
            }
        }
        viewModelScope.launch {
            matrixRepository.accountNotices.collect { _events.send(UiEvent.ShowSnackbar(it)) }
        }
        observeDeviceSettings()
    }

    /**
     * The chat-list preferences of the device (archive, pinning, sorting and
     * the hidden muted chats) change the list, not the rooms themselves.
     */
    private fun observeDeviceSettings() {
        viewModelScope.launch {
            DeviceSettings.archivedRooms.collect { archived ->
                _uiState.value = _uiState.value.copy(archivedRoomIds = archived)
                refreshRoomLists()
            }
        }
        viewModelScope.launch {
            DeviceSettings.pinnedRooms.collect { pinned ->
                _uiState.value = _uiState.value.copy(pinnedRoomIds = pinned)
                refreshRoomLists()
            }
        }
        viewModelScope.launch {
            DeviceSettings.hideMutedChats.collect { hidden ->
                _uiState.value = _uiState.value.copy(hideMutedChats = hidden)
                refreshRoomLists()
            }
        }
        viewModelScope.launch {
            DeviceSettings.chatSortMode.collect { mode ->
                _uiState.value = _uiState.value.copy(chatSortMode = mode)
                refreshRoomLists()
            }
        }
        viewModelScope.launch {
            DeviceSettings.chatDrafts.collect { drafts ->
                _uiState.value = _uiState.value.copy(drafts = drafts)
            }
        }
    }

    /** Replaces the running client by the one of [accountId]; screens are rebuilt on [UiEvent.AccountSwitched]. */
    fun switchAccount(accountId: String) {
        if (_uiState.value.isSwitchingAccount || accountId == _uiState.value.activeAccountId) return
        _uiState.value = _uiState.value.copy(isSwitchingAccount = true)
        viewModelScope.launch {
            try {
                matrixRepository.switchAccount(accountId)
                _events.send(UiEvent.AccountSwitched)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                _events.send(UiEvent.ShowSnackbar(currentStrings.withDetail(currentStrings.failedToSwitchAccount, e.message)))
            } finally {
                _uiState.value = _uiState.value.copy(isSwitchingAccount = false)
            }
        }
    }

    fun askToRemoveAccount(account: StoredAccount) {
        _uiState.value = _uiState.value.copy(accountToRemove = account)
    }

    fun cancelRemoveAccount() {
        _uiState.value = _uiState.value.copy(accountToRemove = null)
    }

    /** Forgets a signed-out account and deletes its local data (its session cannot be ended server-side). */
    fun confirmRemoveAccount() {
        val account = _uiState.value.accountToRemove ?: return
        _uiState.value = _uiState.value.copy(accountToRemove = null)
        viewModelScope.launch {
            try {
                matrixRepository.removeAccount(account.id)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                _events.send(UiEvent.ShowSnackbar(currentStrings.withDetail(currentStrings.failedToDeleteAccount, e.message)))
            }
        }
    }

    fun acceptInvite(roomId: String) {
        viewModelScope.launch {
            try {
                matrixRepository.joinRoom(roomId)
            } catch (e: Exception) {
                _events.send(UiEvent.ShowSnackbar(currentStrings.withDetail(currentStrings.failedToAcceptInvite, e.message)))
            }
        }
    }

    fun declineInvite(roomId: String) {
        viewModelScope.launch {
            try {
                matrixRepository.leaveRoom(roomId)
            } catch (e: Exception) {
                _events.send(UiEvent.ShowSnackbar(currentStrings.withDetail(currentStrings.failedToDeclineInvite, e.message)))
            }
        }
    }

    private fun observeUser() {
        viewModelScope.launch {
            matrixRepository.currentUser.collect { user ->
                _uiState.value = _uiState.value.copy(currentUser = user)
            }
        }
    }

    private fun observeRooms() {
        viewModelScope.launch {
            // A single mapping/sorting error must not kill the rooms flow forever.
            matrixRepository.getRoomsFlow().flowOn(Dispatchers.Default)
                .catch { e ->
                    com.matrix.messenger.platform.logError("Home", "Rooms flow failed", e)
                }
                .collect { rooms ->
                    allRooms = rooms
                    val filteredRooms = runCatching { filterRooms(rooms, _uiState.value.searchQuery) }
                        .onFailure { e ->
                            com.matrix.messenger.platform.logError("Home", "filterRooms failed", e)
                        }
                        .getOrNull()
                        ?: return@collect
                    _uiState.value = _uiState.value.copy(
                        rooms = filteredRooms,
                        archivedRooms = rooms.filter { it.roomId in _uiState.value.archivedRoomIds },
                        isLoading = false
                    )
                    _uiStateSealed.value = UiState.Success(filteredRooms)
                }
        }
    }

    /** Every room of the account (before the archive, mute and search filters). */
    private var allRooms: List<ChatRoom> = emptyList()

    /** Applies the archive, mute, search and sort rules to the room list again. */
    private fun refreshRoomLists() {
        val state = _uiState.value
        val filtered = runCatching { filterRooms(allRooms, state.searchQuery) }.getOrNull() ?: return
        _uiState.value = state.copy(
            rooms = filtered,
            archivedRooms = allRooms.filter { it.roomId in state.archivedRoomIds }
        )
        _uiStateSealed.value = UiState.Success(filtered)
    }

    fun onSearchQueryChange(query: String) {
        _uiState.value = _uiState.value.copy(searchQuery = query)
        refreshRoomLists()
    }

    fun onContactSearchQueryChange(query: String) {
        _uiState.value = _uiState.value.copy(
            contactSearchQuery = query,
            contacts = emptyList(),
            isSearchingContacts = query.trim().length >= 2,
            contactSearchError = null
        )
        contactSearchJob?.cancel()
        if (query.trim().length < 2) {
            _uiState.value = _uiState.value.copy(isSearchingContacts = false)
            return
        }
        contactSearchJob = viewModelScope.launch {
            delay(350)
            try {
                val contacts = matrixRepository.searchUsers(query)
                currentCoroutineContext().ensureActive()
                _uiState.value = _uiState.value.copy(
                    contacts = contacts,
                    isSearchingContacts = false
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    isSearchingContacts = false,
                    contactSearchError = e.message ?: currentStrings.contactSearchFailed
                )
            }
        }
    }

    fun onContactClick(userId: String) {
        createDirectChat(userId)
    }

    fun onRoomClick(roomId: String) {
        viewModelScope.launch {
            matrixRepository.markRoomAsRead(roomId)
            _events.send(UiEvent.NavigateToChat(roomId))
        }
    }

    fun createGroupChat(name: String, userIds: List<String>, isEncrypted: Boolean) {
        viewModelScope.launch {
            try {
                val roomId = matrixRepository.createRoom(
                    name = name.takeIf { it.isNotBlank() },
                    topic = null,
                    isDirect = false,
                    userIds = userIds,
                    isEncrypted = isEncrypted
                )
                _events.send(UiEvent.NavigateToChat(roomId))
            } catch (e: Exception) {
                _events.send(UiEvent.ShowSnackbar(currentStrings.withDetail(currentStrings.createChatError, e.message)))
            }
        }
    }

    fun createDirectChat(userId: String) {
        viewModelScope.launch {
            try {
                val existingRoom = matrixRepository.getRoomsFlow().first()
                    .firstOrNull { room ->
                        room.isDirect && matrixRepository.resolveDirectChatPeerId(room.roomId) == userId
                    }
                // Element-style: direct chats are always encrypted
                val roomId = existingRoom?.roomId ?: matrixRepository.createRoom(
                    name = null,
                    topic = null,
                    isDirect = true,
                    userIds = listOf(userId),
                    isEncrypted = true
                )
                _events.send(UiEvent.NavigateToChat(roomId))
            } catch (e: Exception) {
                _events.send(UiEvent.ShowSnackbar(currentStrings.withDetail(currentStrings.createChatError, e.message)))
            }
        }
    }

    fun joinRoom(aliasOrId: String) {
        viewModelScope.launch {
            try {
                val roomId = matrixRepository.joinRoom(aliasOrId)
                _events.send(UiEvent.NavigateToChat(roomId))
            } catch (e: Exception) {
                _events.send(UiEvent.ShowSnackbar(currentStrings.withDetail(currentStrings.joinRoomError, e.message)))
            }
        }
    }

    fun logout() {
        viewModelScope.launch {
            matrixRepository.logout()
            _events.send(UiEvent.NavigateToLogin)
        }
    }

    fun setDisplayName(name: String) {
        viewModelScope.launch {
            try {
                matrixRepository.setDisplayName(name)
                _events.send(UiEvent.ShowSnackbar(currentStrings.profileNameUpdated))
            } catch (e: Exception) {
                _events.send(UiEvent.ShowSnackbar(currentStrings.withDetail(currentStrings.profileNameUpdateError, e.message)))
            }
        }
    }

    fun uploadAvatar(filePath: String, mimeType: String) {
        viewModelScope.launch {
            try {
                matrixRepository.uploadAvatar(filePath, mimeType)
                _events.send(UiEvent.ShowSnackbar(currentStrings.avatarUpdated))
            } catch (e: Exception) {
                _events.send(UiEvent.ShowSnackbar(currentStrings.withDetail(currentStrings.avatarUploadError, e.message)))
            }
        }
    }

    fun leaveRoom(roomId: String) {
        viewModelScope.launch {
            try {
                matrixRepository.leaveRoom(roomId)
                _events.send(UiEvent.ShowSnackbar(currentStrings.chatRemoved))
            } catch (e: Exception) {
                _events.send(UiEvent.ShowSnackbar(currentStrings.withDetail(currentStrings.chatDeleteError, e.message)))
            }
        }
    }

    private fun filterRooms(rooms: List<ChatRoom>, query: String): List<ChatRoom> {
        val state = _uiState.value
        val visible = rooms.filter { room ->
            // The archived rooms leave the chat list; the muted ones only when
            // the user asked to hide them.
            if (room.roomId in state.archivedRoomIds) return@filter false
            if (state.hideMutedChats && room.roomId in state.mutedRooms) return@filter false
            true
        }
        val searched = if (query.isBlank()) {
            visible
        } else {
            visible.filter {
                it.name?.contains(query, ignoreCase = true) == true ||
                    it.topic?.contains(query, ignoreCase = true) == true
            }
        }
        return sortRooms(searched)
    }

    /** The order of the chat list: pinned rooms first, then the sort mode. */
    private fun sortRooms(rooms: List<ChatRoom>): List<ChatRoom> {
        val state = _uiState.value
        val pinned = state.pinnedRoomIds
        return when (state.chatSortMode) {
            ChatSortMode.ACTIVITY -> rooms.sortedWith(
                compareByDescending<ChatRoom> { it.roomId in pinned }
                    .thenByDescending { it.isFavorite }
                    .thenByDescending { it.lastMessage?.timestamp ?: 0L }
            )
            ChatSortMode.UNREAD -> rooms.sortedWith(
                compareByDescending<ChatRoom> { it.roomId in pinned }
                    .thenByDescending { it.unreadCount > 0 }
                    .thenByDescending { it.unreadCount }
                    .thenByDescending { it.lastMessage?.timestamp ?: 0L }
            )
            ChatSortMode.NAME -> rooms.sortedWith(
                compareByDescending<ChatRoom> { it.roomId in pinned }
                    .thenBy { it.name?.lowercase() ?: it.roomId.lowercase() }
            )
        }
    }

    /** Moves a room into the archive or brings it back to the chat list. */
    fun toggleArchive(roomId: String) {
        viewModelScope.launch {
            val archived = roomId in _uiState.value.archivedRoomIds
            runCatching { DeviceSettings.setRoomArchived(roomId, !archived) }
                .onFailure { e ->
                    _events.send(
                        UiEvent.ShowSnackbar(currentStrings.withDetail(currentStrings.failedToChangeFavorite, e.message))
                    )
                }
        }
    }

    /** Pins a room to the top of the chat list or unpins it. */
    fun togglePin(roomId: String) {
        viewModelScope.launch {
            val pinned = roomId in _uiState.value.pinnedRoomIds
            runCatching { DeviceSettings.setRoomPinned(roomId, !pinned) }
                .onFailure { e ->
                    _events.send(
                        UiEvent.ShowSnackbar(currentStrings.withDetail(currentStrings.failedToChangeFavorite, e.message))
                    )
                }
        }
    }

    /** Hides the muted chats (or shows them again). */
    fun setHideMutedChats(enabled: Boolean) {
        viewModelScope.launch { runCatching { DeviceSettings.setHideMutedChats(enabled) } }
    }

    /** Changes the order of the chat list. */
    fun setSortMode(mode: ChatSortMode) {
        viewModelScope.launch { runCatching { DeviceSettings.setChatSortMode(mode) } }
    }

    /** Polls presence of direct-chat peers every minute (Element shows online dots). */
    private fun observePeerPresence() {
        viewModelScope.launch {
            while (true) {
                val directRooms = _uiState.value.rooms.filter { it.isDirect }
                if (directRooms.isNotEmpty()) {
                    val online = mutableMapOf<String, Boolean>()
                    for (room in directRooms) {
                        val peer = runCatching {
                            matrixRepository.resolveDirectChatPeerId(room.roomId)
                        }.getOrNull() ?: continue
                        val presence = runCatching {
                            matrixRepository.getPresence(peer)
                        }.getOrNull()
                        online[room.roomId] = presence?.presence == "online"
                    }
                    _uiState.value = _uiState.value.copy(peerOnline = online)
                }
                kotlinx.coroutines.delay(60_000)
            }
        }
    }

    fun openSpaces() {
        viewModelScope.launch { _events.send(UiEvent.OpenSpaces) }
    }

    fun selectSpace(spaceId: String?) {
        val current = _uiState.value
        if (spaceId.isNullOrEmpty() || current.selectedSpaceId == spaceId) {
            _uiState.value = current.copy(selectedSpaceId = null, selectedSpaceRoomIds = emptySet())
            return
        }
        _uiState.value = current.copy(selectedSpaceId = spaceId, selectedSpaceRoomIds = emptySet())
        viewModelScope.launch {
            val children = runCatching { matrixRepository.getSpaceChildren(spaceId) }.getOrDefault(emptyList())
            if (_uiState.value.selectedSpaceId == spaceId) {
                _uiState.value = _uiState.value.copy(selectedSpaceRoomIds = children.map { it.roomId }.toSet())
            }
        }
    }

    fun setRoomMarkedUnread(roomId: String, unread: Boolean) {
        viewModelScope.launch {
            runCatching { matrixRepository.setRoomMarkedUnread(roomId, unread) }
        }
    }

    fun toggleFavorite(roomId: String) {
        viewModelScope.launch {
            try {
                matrixRepository.toggleFavorite(roomId)
            } catch (e: Exception) {
                _events.send(UiEvent.ShowSnackbar(currentStrings.withDetail(currentStrings.failedToChangeFavorite, e.message)))
            }
        }
    }
}
