package com.matrix.messenger.ui.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.matrix.messenger.data.model.ChatRoom
import com.matrix.messenger.data.model.GeoLocation
import com.matrix.messenger.data.model.PresenceInfo
import com.matrix.messenger.data.model.ReadReceipt
import com.matrix.messenger.data.model.Message
import com.matrix.messenger.data.model.withBotRules
import com.matrix.messenger.data.model.RoomTrust
import com.matrix.messenger.data.model.StickerItem
import com.matrix.messenger.data.model.StickerPack
import com.matrix.messenger.data.model.UiEvent
import com.matrix.messenger.data.model.UiState
import com.matrix.messenger.data.model.VerificationUiState
import com.matrix.messenger.data.repository.DeviceSettings
import com.matrix.messenger.data.repository.MatrixRepository
import com.matrix.messenger.i18n.currentStrings
import com.matrix.messenger.i18n.withDetail
import com.matrix.messenger.data.repository.SessionStore
import com.matrix.messenger.platform.VoicePlayback
import com.matrix.messenger.platform.VoicePlaybackState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

/** Delay before a read receipt is sent, so a burst of messages produces one receipt. */
private const val READ_RECEIPT_DELAY_MS = 1_000L

/** Delay before the draft of the composer is written to the settings. */
private const val DRAFT_SAVE_DELAY_MS = 400L

/** How often the messages of a room with a message timer are checked for expiry. */
private const val RETENTION_CHECK_INTERVAL_MS = 30_000L

/** How many failed uploads are kept for a retry. */
private const val FAILED_UPLOAD_LIMIT = 5

data class ChatUiState(
    val roomId: String = "",
    val roomName: String? = null,
    val roomAvatarUrl: String? = null,
    val roomTrust: RoomTrust? = null,
    val messages: List<Message> = emptyList(),
    val messageInput: String = "",
    val isLoading: Boolean = true,
    val canLoadMore: Boolean = false,
    val isLoadingMore: Boolean = false,
    val isTyping: Boolean = false,
    val typingUsers: List<String> = emptyList(),
    val pinnedMessages: List<Message> = emptyList(),
    val isRecordingVoice: Boolean = false,
    val recordingSeconds: Int = 0,
    /** True while this device records an MSC3401 voice broadcast in this room. */
    val isRecordingBroadcast: Boolean = false,
    val error: String? = null,
    val replyingTo: Message? = null,
    /** Composer markdown mode: send text with org.matrix.custom.html formatting. */
    val markdownEnabled: Boolean = false,
    /** Unread messages at the moment the room was opened (for jump-to-unread). */
    val initialUnreadCount: Int = 0,
    val unreadSnapshotLoaded: Boolean = false,
    val initialUnreadEventId: String? = null,
    /** Event id of the image currently opened in the fullscreen viewer, null = closed. */
    val imageViewerMessageId: String? = null,
    /** Presence of the direct-chat peer, polled while the chat is open. */
    val peerPresence: PresenceInfo? = null,
    /** MSC2545 sticker/emote packs available in this room (loaded lazily for the picker). */
    val stickerPacks: List<StickerPack> = emptyList(),
    val stickerPacksLoading: Boolean = false,
    /** Room ids whose packs the user subscribed to (sticker pack management). */
    val packRooms: List<String> = emptyList(),
    /** Multi-select mode: event ids currently ticked for delete/forward. */
    val selectedEventIds: Set<String> = emptySet(),
    /** Messages of muted bots that are hidden from the list. */
    val hiddenBotMessages: Int = 0,
    /** The messages of the muted bots are shown (the user asked for them). */
    val showHiddenBotMessages: Boolean = false,
    /** Message timer of the room (m.room.retention) in millis; null = no timer. */
    val retentionMaxLifetimeMs: Long? = null,
    /** Files whose upload failed and can be sent again. */
    val failedUploads: List<FailedUpload> = emptyList()
) {
    /** Custom emoji (MSC2545 usage "emoticon") usable in reactions, deduped by shortcode. */
    val reactionEmotes: List<StickerItem>
        get() = stickerPacks
            .flatMap { pack -> pack.stickers.filter { it.isEmoticon } }
            .distinctBy { it.shortcode }
}

/** A file whose upload failed: the user can send it again. */
data class FailedUpload(
    /** Id of the entry in the retry queue. */
    val id: String,
    /** Local path of the file. */
    val filePath: String,
    /** Mime type of the file. */
    val mimeType: String?,
    /** Caption of the message (may be null). */
    val caption: String? = null,
)

/** One currently-broadcasting live location beacon (MSC3488), latest per sender. */
data class ActiveBeaconInfo(
    val senderId: String,
    val senderName: String,
    val location: GeoLocation,
    /** Beacon broadcast end (epoch ms), null when the server gave no timeout. */
    val endTimestamp: Long?,
    val description: String?
)

/** Playback progress of a chained MSC3401 voice broadcast (one chunk at a time). */
data class BroadcastPlaybackState(
    val infoEventId: String,
    /** Zero-based index of the chunk currently loaded into the player. */
    val currentIndex: Int,
    val totalChunks: Int,
    val playing: Boolean,
    /** True while the next chunk file is still being downloaded/decrypted. */
    val buffering: Boolean
)

/** THIS user's live voice broadcast in the open room, derived from the timeline. */
data class BroadcastState(
    val infoEventId: String,
    /** Start timestamp (origin_server_ts) of the live info event. */
    val startedAt: Long,
    /** Voice message chunks already received for this broadcast. */
    val chunkCount: Int
)

class ChatViewModel(
    private val matrixRepository: MatrixRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(ChatUiState())
    val uiState: StateFlow<ChatUiState> = _uiState.asStateFlow()

    private val _uiStateSealed = MutableStateFlow<UiState<List<Message>>>(UiState.Loading)
    val uiStateSealed: StateFlow<UiState<List<Message>>> = _uiStateSealed.asStateFlow()

    private val _events = Channel<UiEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    /** SAS verification state (in-chat verification of the requesting device). */
    val verificationState: StateFlow<VerificationUiState> = matrixRepository.verificationState
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), VerificationUiState.Idle)

    /** Read receipts of other members keyed by the message event id. */
    /** Whether the messages of the muted bots are shown in the list. */
    private val showHiddenBots = MutableStateFlow(false)

    private val _botCommands = MutableStateFlow<List<String>>(emptyList())

    /** The commands of the bots in the room; they complete the input. */
    val botCommands: StateFlow<List<String>> = _botCommands.asStateFlow()

    private val _readReceipts = MutableStateFlow<Map<String, List<ReadReceipt>>>(emptyMap())
    val readReceipts: StateFlow<Map<String, List<ReadReceipt>>> = _readReceipts.asStateFlow()

    private fun launchRoomAction(error: String, block: suspend () -> Unit): Job? = roomScope?.launch {
        try { block() }
        catch (e: CancellationException) { throw e }
        catch (e: Exception) { _events.send(UiEvent.ShowSnackbar(currentStrings.withDetail(error, e.message))) }
    }

    fun confirmVerification(matches: Boolean) {
        launchRoomAction(currentStrings.verificationErrorPrefix) { matrixRepository.confirmVerification(matches) }
    }

    fun cancelVerification() {
        launchRoomAction(currentStrings.cancelVerificationError) { matrixRepository.cancelVerification() }
    }

    private var roomScope: CoroutineScope? = null
    private var readReceiptJob: Job? = null
    private var lastReceiptEventId: String? = null

    /** Pending write of the composer draft (debounced while typing). */
    private var draftJob: Job? = null

    /** How many people are in the group call of this room; zero when there is none. */
    private val _groupCallParticipants = MutableStateFlow(0)
    val groupCallParticipants: StateFlow<Int> = _groupCallParticipants.asStateFlow()

    fun setRoomId(roomId: String) {
        if (_uiState.value.roomId != roomId) {
            // The draft of the room we leave is kept: it is written before the
            // room scope (and with it the pending save) is cancelled.
            val previousRoomId = _uiState.value.roomId
            val previousDraft = _uiState.value.messageInput
            if (previousRoomId.isNotBlank() && previousDraft.isNotBlank()) {
                viewModelScope.launch {
                    runCatching { DeviceSettings.setChatDraft(previousRoomId, previousDraft) }
                }
            }
            roomScope?.cancel()
            recordingTimerJob?.cancel()
            voiceRecorder?.cancel()
            voiceRecorder = null
            stopBroadcastPlayback()
            readReceiptJob?.cancel()
            readReceiptJob = null
            lastReceiptEventId = null
            draftJob?.cancel()
            // The composer of the room starts with the draft the user left there.
            _uiState.value = ChatUiState(
                roomId = roomId,
                messageInput = DeviceSettings.chatDrafts.value[roomId].orEmpty()
            )
            _uiStateSealed.value = UiState.Loading
            _readReceipts.value = emptyMap()
            _chatListPreview.value = emptyList()
            chatListPreviewLoaded = false
            stickerPacksLoadedForRoom = null
            roomScope = CoroutineScope(viewModelScope.coroutineContext + SupervisorJob(viewModelScope.coroutineContext[Job]))
            observeMessages(roomId)
            observeBotCommands(roomId)
            observePeerPresence(roomId)
            observeGroupCall(roomId)
            if (!presencePublished) {
                presencePublished = true
                roomScope?.launch { runCatching { matrixRepository.setOwnPresence(true) } }
            }
        }
    }

    /**
     * Sends a public read receipt for the newest visible message after a short pause.
     * The pause coalesces bursts of messages; nothing is sent when the user turned
     * read receipts off on this device.
     */
    private fun scheduleReadReceipt(roomId: String, messages: List<Message>) {
        if (!DeviceSettings.sendReadReceipts.value) return
        val lastEventId = messages.lastOrNull()?.eventId ?: return
        if (lastEventId == lastReceiptEventId) return
        readReceiptJob?.cancel()
        readReceiptJob = roomScope?.launch {
            kotlinx.coroutines.delay(READ_RECEIPT_DELAY_MS)
            if (!DeviceSettings.sendReadReceipts.value) return@launch
            runCatching { matrixRepository.sendReadReceipt(roomId, lastEventId) }
                .onSuccess { lastReceiptEventId = lastEventId }
        }
    }

    /** Watches the MatrixRTC session of the room: its members are the ones in the call. */
    private fun observeGroupCall(roomId: String) {
        roomScope?.launch {
            // The banner of the group call is a convenience: a failing read of the
            // room state must never take the chat down with it.
            try {
                matrixRepository.getRtcMembersFlow(roomId).collect { members ->
                    _groupCallParticipants.value = members.map { it.userId }.distinct().size
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                com.matrix.messenger.platform.logError("Chat", "The members of the call are unknown", failure)
            }
        }
    }

    private fun unreadAnchor(state: ChatUiState): String? = state.initialUnreadEventId
        ?: state.messages.takeIf { state.unreadSnapshotLoaded && state.initialUnreadCount > 0 && it.isNotEmpty() }
            ?.let { it[(it.size - state.initialUnreadCount).coerceAtLeast(0)].eventId }

    /** Shows the messages of the muted bots again, or hides them. */
    fun toggleHiddenBotMessages() {
        showHiddenBots.value = !showHiddenBots.value
    }

    /** The commands the bots of the room understand; the input offers them. */
    private fun observeBotCommands(roomId: String) {
        roomScope?.launch {
            try {
                combine(
                    matrixRepository.getRoomMembersFlow(roomId),
                    matrixRepository.botRules,
                ) { members, rules ->
                    members.mapNotNull { member ->
                        val rule = rules.ruleFor(member.userId, member.name)
                        if (rule.isBot) rule.commands else null
                    }.flatten().distinct().sorted()
                }.collect { commands -> _botCommands.value = commands }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // The commands are a convenience; the chat works without them.
            }
        }
    }

    private fun observeMessages(roomId: String) {
        roomScope?.launch {
            try {
                combine(
                    matrixRepository.getMessagesFlow(roomId),
                    matrixRepository.botRules,
                    showHiddenBots,
                ) { messages, rules, showHidden -> Triple(messages, rules, showHidden) }
                    .flowOn(Dispatchers.Default)
                    .collect { (messages, rules, showHidden) ->
                    // The messages of the muted bots are not shown; the user can ask for them.
                    val hidden = if (showHidden) {
                        emptyList()
                    } else {
                        messages.filter { rules.hidesMessages(it.senderId, it.senderName) }
                    }
                    val visible = if (hidden.isEmpty()) {
                        messages
                    } else {
                        messages.filterNot { rules.hidesMessages(it.senderId, it.senderName) }
                    }
                    val state = _uiState.value.copy(
                        messages = applyRetention(visible.sortedBy { it.timestamp }.map { it.withBotRules(rules) }),
                        hiddenBotMessages = hidden.size,
                        showHiddenBotMessages = showHidden,
                        isLoading = false,
                        canLoadMore = matrixRepository.canLoadMoreMessages(roomId)
                    )
                    _uiState.value = state.copy(initialUnreadEventId = unreadAnchor(state))
                    _uiStateSealed.value = UiState.Success(visible)
                    scheduleReadReceipt(roomId, state.messages)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isLoading = false, error = currentStrings.withDetail(currentStrings.failedToLoadMessages, e.message))
                _events.send(UiEvent.ShowSnackbar(currentStrings.withDetail(currentStrings.failedToLoadMessages, e.message)))
            }
        }

        roomScope?.launch {
            try {
                val roomInfo = matrixRepository.getRoomInfo(roomId)
                val state = _uiState.value.copy(
                    roomName = roomInfo?.name,
                    roomAvatarUrl = roomInfo?.avatarUrl,
                    initialUnreadCount = roomInfo?.unreadCount ?: 0,
                    unreadSnapshotLoaded = true
                )
                _uiState.value = state.copy(initialUnreadEventId = unreadAnchor(state))
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { _events.send(UiEvent.ShowSnackbar(currentStrings.withDetail(currentStrings.failedToLoadRoomInfo, e.message))) }
        }

        // Message timer of the room (m.room.retention): the messages that are
        // older than the timer are not shown anymore.
        launchRoomAction(currentStrings.failedToLoadRoomInfo) {
            matrixRepository.getRoomSettingsFlow(roomId).flowOn(Dispatchers.Default).collect { info ->
                _uiState.value = _uiState.value.copy(retentionMaxLifetimeMs = info.retentionMaxLifetimeMs)
            }
        }

        // The messages of a room with a timer expire while the chat is open.
        roomScope?.launch {
            while (true) {
                kotlinx.coroutines.delay(RETENTION_CHECK_INTERVAL_MS)
                val current = _uiState.value.messages
                val filtered = applyRetention(current)
                if (filtered.size != current.size) {
                    _uiState.value = _uiState.value.copy(messages = filtered)
                }
            }
        }

        launchRoomAction(currentStrings.failedToLoadRoomTrust) {
            matrixRepository.getRoomTrustFlow(roomId).flowOn(Dispatchers.Default).collect { trust ->
                _uiState.value = _uiState.value.copy(roomTrust = trust)
            }
        }

        launchRoomAction(currentStrings.failedToLoadReadReceipts) {
            matrixRepository.getReadReceiptsFlow(roomId).flowOn(Dispatchers.Default).collect { receipts ->
                _readReceipts.value = receipts
            }
        }

        launchRoomAction(currentStrings.failedToLoadTyping) {
            matrixRepository.getTypingUsersFlow(roomId).flowOn(Dispatchers.Default).collect { users ->
                _uiState.value = _uiState.value.copy(typingUsers = users)
            }
        }

        launchRoomAction(currentStrings.failedToLoadPinnedMessages) {
            matrixRepository.getPinnedMessagesFlow(roomId).flowOn(Dispatchers.Default).collect { pinned ->
                _uiState.value = _uiState.value.copy(pinnedMessages = pinned)
            }
        }
    }

    fun togglePin(message: Message) {
        val roomId = _uiState.value.roomId
        val pinned = _uiState.value.pinnedMessages.any { it.eventId == message.eventId }
        roomScope?.launch {
            try {
                matrixRepository.setPinnedMessage(roomId, message.eventId, pinned = !pinned)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _events.send(UiEvent.ShowSnackbar(currentStrings.withDetail(currentStrings.failedToChangePin, e.message)))
            }
        }
    }

    fun loadEarlierMessages() {
        val roomId = _uiState.value.roomId
        if (roomId.isBlank() || _uiState.value.isLoadingMore) return
        _uiState.value = _uiState.value.copy(isLoadingMore = true)
        roomScope?.launch {
            try {
                matrixRepository.loadEarlierMessages(roomId)
                _uiState.value = _uiState.value.copy(canLoadMore = matrixRepository.canLoadMoreMessages(roomId))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isLoadingMore = false)
                _events.send(UiEvent.ShowSnackbar(currentStrings.withDetail(currentStrings.loadErrorPrefix, e.message)))
            } finally {
                _uiState.value = _uiState.value.copy(isLoadingMore = false)
            }
        }
    }

    /** Removes the messages the message timer of the room already deleted. */
    private fun applyRetention(messages: List<Message>): List<Message> {
        val lifetime = _uiState.value.retentionMaxLifetimeMs ?: return messages
        if (lifetime <= 0L) return messages
        val now = kotlinx.datetime.Clock.System.now().toEpochMilliseconds()
        return messages.filter { now - it.timestamp <= lifetime }
    }

    /** Removes the draft of the room (the message was sent). */
    private suspend fun clearDraft(roomId: String) {
        runCatching { DeviceSettings.clearChatDraft(roomId) }
    }

    fun onMessageInputChange(input: String) {
        _uiState.value = _uiState.value.copy(
            messageInput = input,
            isTyping = input.isNotBlank()
        )

        // The draft of the room survives leaving the chat and a restart of the app.
        val roomId = _uiState.value.roomId
        draftJob?.cancel()
        draftJob = roomScope?.launch {
            kotlinx.coroutines.delay(DRAFT_SAVE_DELAY_MS)
            runCatching { DeviceSettings.setChatDraft(roomId, input) }
        }

        launchRoomAction(currentStrings.failedToSendTyping) {
            matrixRepository.sendTypingNotification(
                _uiState.value.roomId,
                input.isNotBlank()
            )
        }
    }

    /**
     * Element-style slash commands. Returns true when the input was a command
     * and must not be sent as a message. The grammar itself lives in
     * [SlashCommandHandler] so it can be unit tested without a ViewModel.
     */
    private suspend fun handleSlashCommand(raw: String): Boolean =
        slashCommands.handle(raw, _uiState.value.roomId)

    private val slashCommands by lazy {
        SlashCommandHandler(
            send = { _events.send(it) },
            emote = { roomId, text -> matrixRepository.sendEmoteMessage(roomId, text) },
            join = { matrixRepository.joinRoom(it) },
            leave = { matrixRepository.leaveRoom(it) },
            invite = matrixRepository::inviteUserToRoom,
            kick = matrixRepository::kickUser,
            ban = { roomId, userId, reason -> matrixRepository.banUser(roomId, userId, reason) },
            unban = matrixRepository::unbanUser,
        )
    }

    fun sendMessage() {
        roomScope?.launch {
            val state = _uiState.value
            val message = state.messageInput.trim()
            if (message.isBlank()) return@launch

            try {
                if (handleSlashCommand(message)) {
                    if (_uiState.value.messageInput == state.messageInput) {
                        _uiState.value = _uiState.value.copy(messageInput = "", isTyping = false)
                        clearDraft(state.roomId)
                    }
                    return@launch
                }
                val replyingTo = state.replyingTo
                if (replyingTo != null) {
                    matrixRepository.replyToMessage(
                        roomId = state.roomId,
                        eventId = replyingTo.eventId,
                        text = message,
                        threadRootId = replyingTo.threadRootId
                    )
                } else if (state.markdownEnabled) {
                    matrixRepository.sendTextMessage(
                        state.roomId,
                        message,
                        formattedBody = MarkdownToHtml.convert(message)
                    )
                } else {
                    matrixRepository.sendTextMessage(
                        state.roomId,
                        message
                    )
                }
                if (_uiState.value.messageInput == state.messageInput) {
                    _uiState.value = _uiState.value.copy(
                        messageInput = "",
                        isTyping = false,
                        replyingTo = null
                    )
                    clearDraft(state.roomId)
                }
                matrixRepository.sendTypingNotification(_uiState.value.roomId, false)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _events.send(UiEvent.ShowSnackbar(currentStrings.withDetail(currentStrings.sendErrorPrefix, e.message)))
            }
        }
    }

    private var presencePublished = false

    private fun observePeerPresence(roomId: String) {
        roomScope?.launch {
            val peer = runCatching { matrixRepository.resolveDirectChatPeerId(roomId) }.getOrNull()
                ?: return@launch
            while (_uiState.value.roomId == roomId) {
                val presence = runCatching { matrixRepository.getPresence(peer) }.getOrNull()
                currentCoroutineContext().ensureActive()
                if (_uiState.value.roomId != roomId) return@launch
                _uiState.value = _uiState.value.copy(peerPresence = presence)
                kotlinx.coroutines.delay(60_000)
            }
        }
    }

    fun seekVoice(fraction: Float) {
        com.matrix.messenger.platform.VoicePlayback.seekTo(fraction)
    }

    fun sendVideoMessage(path: String) {
        roomScope?.launch {
            try {
                matrixRepository.sendFileMessage(_uiState.value.roomId, path, "video/mp4")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _events.send(UiEvent.ShowSnackbar(currentStrings.withDetail(currentStrings.videoSendError, e.message)))
            }
        }
    }

    fun sendSticker(filePath: String, mimeType: String) {
        roomScope?.launch {
            try {
                matrixRepository.sendSticker(_uiState.value.roomId, filePath, mimeType)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _events.send(UiEvent.ShowSnackbar(currentStrings.withDetail(currentStrings.stickerSendError, e.message)))
            }
        }
    }

    // --- Sticker packs (MSC2545) ---

    private var stickerPacksLoadedForRoom: String? = null

    /** Lazily loads the sticker packs for the current room (guard against double-load). */
    fun loadStickerPacks() {
        val roomId = _uiState.value.roomId
        if (roomId.isBlank() || _uiState.value.stickerPacksLoading) return
        if (stickerPacksLoadedForRoom == roomId) return
        stickerPacksLoadedForRoom = roomId
        _uiState.value = _uiState.value.copy(stickerPacksLoading = true)
        roomScope?.launch {
            try {
                val packs = matrixRepository.getStickerPacks(roomId)
                _uiState.value = _uiState.value.copy(stickerPacks = packs, stickerPacksLoading = false)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Allow a retry on the next sheet open.
                stickerPacksLoadedForRoom = null
                _uiState.value = _uiState.value.copy(stickerPacksLoading = false)
                _events.send(UiEvent.ShowSnackbar(currentStrings.withDetail(currentStrings.failedToLoadStickerPacks, e.message)))
            }
        }
    }

    /** Sends an m.sticker from an already-uploaded pack URL (sticker picker tap). */
    fun sendStickerUrl(mxcUrl: String, body: String) {
        roomScope?.launch {
            try {
                matrixRepository.sendStickerUrl(_uiState.value.roomId, mxcUrl, body, null)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _events.send(UiEvent.ShowSnackbar(currentStrings.withDetail(currentStrings.stickerSendError, e.message)))
            }
        }
    }

    /** Room ids the user subscribed to for their packs (loaded when the manage dialog opens). */
    fun loadStickerPackRooms() {
        roomScope?.launch {
            try {
                val rooms = matrixRepository.getStickerPackRooms()
                _uiState.value = _uiState.value.copy(packRooms = rooms)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _events.send(UiEvent.ShowSnackbar(currentStrings.withDetail(currentStrings.failedToLoadPacks, e.message)))
            }
        }
    }

    /** Adds a pack by matrix.to link / alias / roomId, then force-reloads the picker. */
    fun addStickerPackByReference(reference: String) {
        val trimmed = reference.trim()
        if (trimmed.isEmpty()) return
        launchRoomAction(currentStrings.failedToAddPack) {
            matrixRepository.addStickerPackByReference(trimmed)
            _events.send(UiEvent.ShowSnackbar(currentStrings.packAdded))
            reloadStickerPacks()
        }
    }

    /** Unsubscribes a room's packs and force-reloads the picker. */
    fun removeStickerPackRoom(roomIdToRemove: String) {
        launchRoomAction(currentStrings.failedToRemovePack) {
            matrixRepository.removeStickerPackRoom(roomIdToRemove)
            _uiState.value = _uiState.value.copy(packRooms = _uiState.value.packRooms - roomIdToRemove)
            _events.send(UiEvent.ShowSnackbar(currentStrings.packRemoved))
            reloadStickerPacks()
        }
    }

    /** Forces a fresh pack fetch on the next load (bypasses the double-load guard). */
    private fun reloadStickerPacks() {
        stickerPacksLoadedForRoom = null
        loadStickerPacks()
    }

    // --- Message reporting ---

    fun reportMessage(eventId: String, reason: String?) {
        val roomId = _uiState.value.roomId
        launchRoomAction(currentStrings.failedToSendReport) {
            matrixRepository.reportMessage(roomId, eventId, reason?.trim()?.takeIf { it.isNotBlank() }, null)
            _events.send(UiEvent.ShowSnackbar(currentStrings.reportSent))
        }
    }

    // --- Multi-select (delete + forward) ---

    fun toggleSelection(eventId: String) {
        val current = _uiState.value.selectedEventIds
        _uiState.value = _uiState.value.copy(
            selectedEventIds = if (eventId in current) current - eventId else current + eventId
        )
    }

    fun clearSelection() {
        _uiState.value = _uiState.value.copy(selectedEventIds = emptySet())
    }

    fun deleteSelected() {
        val roomId = _uiState.value.roomId
        val eventIds = _uiState.value.selectedEventIds.toList()
        if (eventIds.isEmpty()) return
        roomScope?.launch {
            try {
                matrixRepository.deleteMessages(roomId, eventIds)
                _uiState.value = _uiState.value.copy(selectedEventIds = emptySet())
                _events.send(UiEvent.ShowSnackbar(currentStrings.deletedCount(eventIds.size)))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _events.send(UiEvent.ShowSnackbar(currentStrings.withDetail(currentStrings.deleteError, e.message)))
            }
        }
    }

    fun forwardSelected(targetRoomId: String) {
        val state = _uiState.value
        val selectedIds = state.selectedEventIds
        if (selectedIds.isEmpty()) return
        val messages = state.messages.filter { it.eventId in selectedIds }
        roomScope?.launch {
            try {
                val count = matrixRepository.forwardMessages(targetRoomId, messages)
                _uiState.value = _uiState.value.copy(selectedEventIds = emptySet())
                _events.send(UiEvent.ShowSnackbar(currentStrings.forwardedCount(count)))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _events.send(UiEvent.ShowSnackbar(currentStrings.withDetail(currentStrings.forwardError, e.message)))
            }
        }
    }

    /** Direct forward of one message via its context menu (Element «Переслать»). */
    fun forwardMessage(message: Message, targetRoomId: String) {
        roomScope?.launch {
            try {
                matrixRepository.forwardMessages(targetRoomId, listOf(message))
                _events.send(UiEvent.ShowSnackbar(currentStrings.forwarded))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _events.send(UiEvent.ShowSnackbar(currentStrings.withDetail(currentStrings.forwardError, e.message)))
            }
        }
    }

    /** Room list snapshot for the forward dialog, fetched on demand. */
    private val _chatListPreview = MutableStateFlow<List<ChatRoom>>(emptyList())
    val chatListPreview: StateFlow<List<ChatRoom>> = _chatListPreview.asStateFlow()

    private var chatListPreviewLoaded = false

    fun loadChatListPreview() {
        if (chatListPreviewLoaded) return
        chatListPreviewLoaded = true
        roomScope?.launch {
            try {
                _chatListPreview.value = matrixRepository.getRoomsFlow().first()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                chatListPreviewLoaded = false
                _events.send(UiEvent.ShowSnackbar(currentStrings.withDetail(currentStrings.failedToLoadChatList, e.message)))
            }
        }
    }

    // --- Live location (MSC3488) ---

    fun startLiveLocationShare(durationMs: Long) {
        launchRoomAction(currentStrings.failedToStartLiveLocation) {
            matrixRepository.startLiveLocationShare(_uiState.value.roomId, durationMs)
            _events.send(UiEvent.ShowSnackbar(currentStrings.liveLocationStarted))
        }
    }

    /**
     * Live location beacons still broadcasting in this room, newest message per
     * sender (for the «Активные трансляции» attach-menu summary).
     */
    fun activeLocationBeacons(): List<ActiveBeaconInfo> {
        val now = kotlinx.datetime.Clock.System.now().toEpochMilliseconds()
        return _uiState.value.messages
            .asReversed()
            .filter { message ->
                val beacon = message.liveBeacon
                !message.isDeleted && beacon != null && beacon.live &&
                    (beacon.endTimestamp == null || beacon.endTimestamp > now)
            }
            .distinctBy { it.senderId }
            .map { message ->
                val beacon = message.liveBeacon!!
                ActiveBeaconInfo(
                    senderId = message.senderId,
                    senderName = message.senderName?.substringBefore(":") ?: message.senderId,
                    location = beacon.location,
                    endTimestamp = beacon.endTimestamp,
                    description = beacon.description
                )
            }
    }

    fun stopLiveLocationShare() {
        launchRoomAction(currentStrings.failedToStopLiveLocation) {
            matrixRepository.stopLiveLocationShare(_uiState.value.roomId)
        }
    }

    fun sendLocation(latitude: Double, longitude: Double, accuracyMeters: Double? = null) {
        roomScope?.launch {
            try {
                matrixRepository.sendLocation(_uiState.value.roomId, latitude, longitude, accuracyMeters)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _events.send(UiEvent.ShowSnackbar(currentStrings.withDetail(currentStrings.locationSendError, e.message)))
            }
        }
    }

    fun toggleMarkdown() {
        _uiState.value = _uiState.value.copy(markdownEnabled = !_uiState.value.markdownEnabled)
    }

    fun openImageViewer(message: Message) {
        _uiState.value = _uiState.value.copy(imageViewerMessageId = message.eventId)
    }

    fun closeImageViewer() {
        _uiState.value = _uiState.value.copy(imageViewerMessageId = null)
    }

    private val _recentReactions = MutableStateFlow<List<String>>(emptyList())
    val recentReactions: StateFlow<List<String>> = _recentReactions.asStateFlow()

    init {
        viewModelScope.launch {
            _recentReactions.value = runCatching { SessionStore.readRecentReactions() }.getOrDefault(emptyList())
        }
        observeVoicePlaybackForBroadcast()
    }

    private suspend fun rememberReaction(reaction: String) {
        val updated = (listOf(reaction) + _recentReactions.value.filter { it != reaction }).take(8)
        _recentReactions.value = updated
        runCatching { SessionStore.saveRecentReactions(updated) }
    }

    fun sendReaction(eventId: String, reaction: String) {
        roomScope?.launch {
            try {
                matrixRepository.sendReaction(eventId, reaction)
                rememberReaction(reaction)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _events.send(UiEvent.ShowSnackbar(currentStrings.withDetail(currentStrings.reactionSendError, e.message)))
            }
        }
    }

    /** Toggles a reaction: adds it, or removes it when the user already reacted with it. */
    fun toggleReaction(message: Message, reaction: String) {
        roomScope?.launch {
            try {
                if (reaction in message.myReactions) {
                    matrixRepository.unreact(_uiState.value.roomId, message.eventId, reaction)
                } else {
                    matrixRepository.sendReaction(message.eventId, reaction)
                    rememberReaction(reaction)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _events.send(UiEvent.ShowSnackbar(currentStrings.withDetail(currentStrings.reactionError, e.message)))
            }
        }
    }

    fun replyToMessage(message: Message) {
        _uiState.value = _uiState.value.copy(replyingTo = message)
    }

    fun cancelReply() {
        _uiState.value = _uiState.value.copy(replyingTo = null)
    }

    fun editMessage(eventId: String, newText: String) {
        roomScope?.launch {
            try {
                matrixRepository.editMessage(
                    eventId = eventId,
                    roomId = _uiState.value.roomId,
                    newText = newText
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _events.send(UiEvent.ShowSnackbar(currentStrings.withDetail(currentStrings.editError, e.message)))
            }
        }
    }

    fun deleteMessage(eventId: String) {
        roomScope?.launch {
            try {
                matrixRepository.deleteMessage(
                    eventId = eventId,
                    roomId = _uiState.value.roomId
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _events.send(UiEvent.ShowSnackbar(currentStrings.withDetail(currentStrings.deleteError, e.message)))
            }
        }
    }

    fun sendFile(filePath: String, mimeType: String?) {
        roomScope?.launch {
            try {
                val type = mimeType.orEmpty()
                // Images are compressed before the upload: a photo of a modern
                // camera is much bigger than a chat needs.
                val compressed = if (type.startsWith("image/") && DeviceSettings.compressImages.value) {
                    com.matrix.messenger.platform.compressImage(filePath)
                } else {
                    null
                }
                val path = compressed ?: filePath
                matrixRepository.sendFileMessage(
                    roomId = _uiState.value.roomId,
                    filePath = path,
                    mimeType = type,
                    // The name of the compressed copy must not become the name
                    // of the attachment in the chat.
                    caption = if (compressed != null) fileNameOf(filePath) else null
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                com.matrix.messenger.platform.logError("Chat", "File send failed ($filePath)", e)
                addFailedUpload(filePath, mimeType)
                _events.send(UiEvent.ShowSnackbar(currentStrings.withDetail(currentStrings.fileSendError, e.message)))
            }
        }
    }

    /** The name of a local file (the last part of its path). */
    private fun fileNameOf(path: String): String =
        path.substringAfterLast('/').substringAfterLast('\\').ifBlank { "file" }

    /** Puts a file into the retry queue after a failed upload. */
    private fun addFailedUpload(filePath: String, mimeType: String?, caption: String? = null) {
        val entry = FailedUpload(
            id = "upload-" + System.currentTimeMillis() + "-" + filePath.hashCode(),
            filePath = filePath,
            mimeType = mimeType,
            caption = caption,
        )
        _uiState.value = _uiState.value.copy(
            failedUploads = (_uiState.value.failedUploads + entry).takeLast(FAILED_UPLOAD_LIMIT)
        )
    }

    /** Sends a failed file again. */
    fun retryUpload(upload: FailedUpload) {
        dismissFailedUpload(upload)
        sendFile(upload.filePath, upload.mimeType)
    }

    /** Removes a file from the retry queue. */
    fun dismissFailedUpload(upload: FailedUpload) {
        _uiState.value = _uiState.value.copy(
            failedUploads = _uiState.value.failedUploads.filterNot { it.id == upload.id }
        )
    }

    /** Saves an attachment into the gallery of the device (the Pictures folder). */
    fun saveToGallery(message: Message) {
        roomScope?.launch {
            try {
                val path = matrixRepository.resolveMediaFile(
                    message.eventId,
                    message.body,
                    _uiState.value.roomId
                )
                if (path == null) {
                    _events.send(UiEvent.ShowSnackbar(currentStrings.failedToOpenFile))
                    return@launch
                }
                val name = message.body.substringAfterLast('/').substringAfterLast('\\')
                    .ifBlank { "matrixtalk-" + message.eventId.take(8) }
                val saved = com.matrix.messenger.platform.saveMediaToGallery(
                    path = path,
                    fileName = name,
                    mimeType = mimeTypeForFileName(name)
                )
                _events.send(
                    UiEvent.ShowSnackbar(
                        if (saved) currentStrings.imageSaved else currentStrings.imageSaveFailed
                    )
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _events.send(
                    UiEvent.ShowSnackbar(currentStrings.withDetail(currentStrings.imageSaveFailed, e.message))
                )
            }
        }
    }

    /** Mime type of a file name (by its extension); used for the gallery. */
    private fun mimeTypeForFileName(name: String): String =
        when (name.substringAfterLast('.', "").lowercase()) {
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "gif" -> "image/gif"
            "webp" -> "image/webp"
            "mp4" -> "video/mp4"
            "webm" -> "video/webm"
            "mkv" -> "video/x-matroska"
            "mp3" -> "audio/mpeg"
            "ogg" -> "audio/ogg"
            "wav" -> "audio/wav"
            "pdf" -> "application/pdf"
            else -> "application/octet-stream"
        }

    // --- Voice messages ---

    private var voiceRecorder: com.matrix.messenger.platform.VoiceRecorder? = null
    private var recordingTimerJob: Job? = null

    fun startVoiceRecording() {
        if (_uiState.value.isRecordingVoice) return
        val recorder = com.matrix.messenger.platform.createVoiceRecorder()
        if (!recorder.start()) {
            roomScope?.launch {
                _events.send(UiEvent.ShowSnackbar(currentStrings.voiceRecordingStartFailed))
            }
            return
        }
        voiceRecorder = recorder
        _uiState.value = _uiState.value.copy(isRecordingVoice = true, recordingSeconds = 0)
        recordingTimerJob = roomScope?.launch {
            while (true) {
                kotlinx.coroutines.delay(1000)
                _uiState.value = _uiState.value.copy(recordingSeconds = _uiState.value.recordingSeconds + 1)
            }
        }
    }

    fun stopVoiceRecording(send: Boolean) {
        val recorder = voiceRecorder ?: return
        voiceRecorder = null
        recordingTimerJob?.cancel()
        recordingTimerJob = null
        _uiState.value = _uiState.value.copy(isRecordingVoice = false, recordingSeconds = 0)
        if (!send) {
            recorder.cancel()
            return
        }
        roomScope?.launch {
            val path = recorder.stop()
            if (path == null) {
                _events.send(UiEvent.ShowSnackbar(currentStrings.recordingNotSaved))
                return@launch
            }
            try {
                matrixRepository.sendVoiceMessage(
                    _uiState.value.roomId,
                    path,
                    durationMs = null,
                    waveform = recorder.waveform
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _events.send(UiEvent.ShowSnackbar(currentStrings.withDetail(currentStrings.voiceSendError, e.message)))
            }
        }
    }

    val voicePlayback = com.matrix.messenger.platform.VoicePlayback.state

    fun playAudioMessage(message: Message) {
        roomScope?.launch {
            try {
                // Both encrypted and plain media resolve to a local file through
                // the authenticated media client.
                val source = matrixRepository.resolveMediaFile(message.eventId, message.body, _uiState.value.roomId)
                if (source != null) {
                    com.matrix.messenger.platform.VoicePlayback.toggle(message.eventId, source)
                } else {
                    _events.send(UiEvent.ShowSnackbar(currentStrings.failedToOpenAudio))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _events.send(UiEvent.ShowSnackbar(currentStrings.withDetail(currentStrings.playbackError, e.message)))
            }
        }
    }

    // --- Voice broadcast (MSC3401) ---

    /** THIS user's live broadcast in the open room (recording bar + attach menu state). */
    val myBroadcast: StateFlow<BroadcastState?> = _uiState
        .map { state ->
            // The live=false replacement arrives as a newer info event; only the
            // newest info event of mine counts, otherwise a stopped broadcast
            // would still look live through its older live=true event.
            val latestMine = state.messages.lastOrNull { it.broadcastInfo?.isMine == true }
            val info = latestMine?.broadcastInfo?.takeIf { it.live }
            info?.let {
                BroadcastState(
                    infoEventId = it.infoEventId,
                    startedAt = latestMine.timestamp,
                    chunkCount = state.messages.count { msg -> msg.broadcastChunkRef == it.infoEventId }
                )
            }
        }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Playback progress of the broadcast currently played from this chat (null = idle). */
    private val _broadcastPlayback = MutableStateFlow<BroadcastPlaybackState?>(null)
    val broadcastPlayback: StateFlow<BroadcastPlaybackState?> = _broadcastPlayback.asStateFlow()

    // Chained single-source playback: one chunk loaded into VoicePlayback at a time.
    private var bcastPlaying = false
    private var bcastInfoEventId: String? = null
    private var bcastQueue: List<Message> = emptyList()
    private var bcastIndex = 0
    /** Resolved local path of the current chunk (pause/resume must re-toggle it). */
    private var bcastChunkPath: String? = null
    private var bcastAdvanceJob: Job? = null

    /** Ordered chunk list of a broadcast as currently present in the timeline. */
    private fun broadcastChunkQueue(infoEventId: String): List<Message> =
        _uiState.value.messages
            .filter { !it.isDeleted && it.broadcastChunkRef == infoEventId }
            .sortedBy { it.timestamp }

    /**
     * Info event id whose chunks a broadcast card plays. Stopping a broadcast
     * sends a NEW live=false state event, so the stopped card carries a different
     * event id while its chunks still reference the original live=true event.
     */
    private fun resolveBroadcastChunkInfoId(message: Message): String {
        val info = message.broadcastInfo ?: return message.eventId
        if (info.live || broadcastChunkQueue(info.infoEventId).isNotEmpty()) return info.infoEventId
        return _uiState.value.messages
            .asReversed()
            .firstOrNull { prev ->
                prev.timestamp <= message.timestamp &&
                    prev.senderId == message.senderId &&
                    prev.broadcastInfo?.live == true
            }
            ?.broadcastInfo?.infoEventId
            ?: info.infoEventId
    }

    /** Play / pause / resume tap on a broadcast bubble. */
    fun toggleBroadcastPlayback(message: Message) {
        val info = message.broadcastInfo ?: return
        // My own live broadcast has no recorded audio to play back yet.
        if (info.isMine && info.live) return
        val chunkInfoId = resolveBroadcastChunkInfoId(message)
        val current = _broadcastPlayback.value
        if (current?.infoEventId == chunkInfoId) {
            when {
                // While a chunk is still loading a tap means "cancel".
                current.buffering -> stopBroadcastPlayback()
                bcastPlaying -> pauseBroadcast()
                else -> resumeBroadcast()
            }
            return
        }
        startBroadcastPlayback(chunkInfoId)
    }

    private fun startBroadcastPlayback(infoEventId: String) {
        // Starting another broadcast always tears down the previous chain first.
        stopBroadcastPlayback()
        val queue = broadcastChunkQueue(infoEventId)
        if (queue.isEmpty()) return
        bcastInfoEventId = infoEventId
        bcastQueue = queue
        bcastIndex = 0
        bcastPlaying = true
        playCurrentChunk()
    }

    private fun pauseBroadcast() {
        val infoId = bcastInfoEventId ?: return
        val chunk = bcastQueue.getOrNull(bcastIndex) ?: return
        bcastPlaying = false
        _broadcastPlayback.value = BroadcastPlaybackState(
            infoEventId = infoId,
            currentIndex = bcastIndex,
            totalChunks = bcastQueue.size,
            playing = false,
            buffering = false
        )
        bcastChunkPath?.let { VoicePlayback.toggle(chunk.eventId, it) }
    }

    private fun resumeBroadcast() {
        val infoId = bcastInfoEventId ?: return
        val chunk = bcastQueue.getOrNull(bcastIndex) ?: return
        bcastPlaying = true
        _broadcastPlayback.value = BroadcastPlaybackState(
            infoEventId = infoId,
            currentIndex = bcastIndex,
            totalChunks = bcastQueue.size,
            playing = true,
            buffering = false
        )
        val path = bcastChunkPath
        if (path == null) {
            playCurrentChunk()
        } else {
            VoicePlayback.toggle(chunk.eventId, path)
        }
    }

    private fun stopBroadcastPlayback(sendStop: Boolean = true) {
        val wasActive = bcastInfoEventId != null
        bcastPlaying = false
        bcastAdvanceJob?.cancel()
        bcastAdvanceJob = null
        bcastInfoEventId = null
        bcastQueue = emptyList()
        bcastIndex = 0
        bcastChunkPath = null
        _broadcastPlayback.value = null
        // Only stop the shared player when a broadcast chain actually owned it,
        // so a plain voice message keeps playing across room switches.
        if (sendStop && wasActive) VoicePlayback.stop()
    }

    /** Resolves and starts the chunk at [bcastIndex]; shows buffering while loading. */
    private fun playCurrentChunk() {
        val infoId = bcastInfoEventId ?: return
        val chunk = bcastQueue.getOrNull(bcastIndex) ?: run {
            stopBroadcastPlayback()
            return
        }
        val roomId = _uiState.value.roomId
        bcastAdvanceJob?.cancel()
        bcastAdvanceJob = roomScope?.launch {
            _broadcastPlayback.value = BroadcastPlaybackState(
                infoEventId = infoId,
                currentIndex = bcastIndex,
                totalChunks = bcastQueue.size,
                playing = false,
                buffering = true
            )
            val path = try {
                matrixRepository.resolveMediaFile(chunk.eventId, chunk.body.ifBlank { "chunk.ogg" }, roomId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                com.matrix.messenger.platform.logError("Chat", "Broadcast chunk ${chunk.eventId} resolve failed", e)
                null
            }
            if (!bcastPlaying) return@launch
            if (path == null) {
                // Skip a broken chunk instead of dropping the whole broadcast.
                _events.send(UiEvent.ShowSnackbar(currentStrings.failedToLoadBroadcastChunk))
                advanceToNextChunk()
                return@launch
            }
            bcastChunkPath = path
            _broadcastPlayback.value = BroadcastPlaybackState(
                infoEventId = infoId,
                currentIndex = bcastIndex,
                totalChunks = bcastQueue.size,
                playing = true,
                buffering = false
            )
            VoicePlayback.toggle(chunk.eventId, path)
        }
    }

    private fun advanceToNextChunk() {
        if (!bcastPlaying) return
        if (bcastIndex + 1 >= bcastQueue.size) {
            // A live broadcast keeps producing chunks — refresh the queue before giving up.
            val infoId = bcastInfoEventId ?: return
            bcastQueue = broadcastChunkQueue(infoId)
        }
        val next = bcastIndex + 1
        if (next >= bcastQueue.size) {
            // Everything currently sent has been played.
            stopBroadcastPlayback()
            return
        }
        bcastIndex = next
        playCurrentChunk()
    }

    /**
     * Chains the shared single-source player: when the current broadcast chunk
     * finishes (state back to null), the next one starts automatically. Foreign
     * playback (a plain voice message) detaches the chain instead.
     */
    private fun observeVoicePlaybackForBroadcast() {
        viewModelScope.launch {
            var previous: VoicePlaybackState? = null
            VoicePlayback.state.collect { current ->
                handleBroadcastPlaybackTransition(previous, current)
                previous = current
            }
        }
    }

    private suspend fun handleBroadcastPlaybackTransition(previous: VoicePlaybackState?, current: VoicePlaybackState?) {
        if (current != null) {
            val expected = bcastQueue.getOrNull(bcastIndex)?.eventId
            if (bcastPlaying && expected != null && current.sourceId != expected) {
                // A plain voice/audio message took over the shared player —
                // detach the broadcast chain without stopping the new audio.
                stopBroadcastPlayback(sendStop = false)
            }
            return
        }
        val ended = previous ?: return
        val expectedChunk = bcastQueue.getOrNull(bcastIndex) ?: return
        if (!bcastPlaying || ended.sourceId != expectedChunk.eventId) return
        // A foreign toggle also passes through null before its own state
        // appears; give it a moment to surface before advancing the queue.
        kotlinx.coroutines.delay(300)
        if (!bcastPlaying) return
        val after = VoicePlayback.state.value
        if (after != null && after.sourceId != expectedChunk.eventId) {
            stopBroadcastPlayback(sendStop = false)
            return
        }
        advanceToNextChunk()
    }

    /** Starts recording an MSC3401 voice broadcast in this room (mic permission required). */
    fun startVoiceBroadcast() {
        // A running voice recording or broadcast playback would fight over the mic/player.
        if (_uiState.value.isRecordingVoice) stopVoiceRecording(send = false)
        stopBroadcastPlayback()
        if (_uiState.value.isRecordingBroadcast) return
        val roomId = _uiState.value.roomId
        if (roomId.isBlank()) return
        _uiState.value = _uiState.value.copy(isRecordingBroadcast = true)
        roomScope?.launch {
            try {
                matrixRepository.startVoiceBroadcast(roomId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isRecordingBroadcast = false)
                _events.send(UiEvent.ShowSnackbar(currentStrings.withDetail(currentStrings.failedToStartBroadcast, e.message)))
            }
        }
    }

    /** Stops THIS user's voice broadcast (recording bar stop button). */
    fun stopVoiceBroadcast() {
        val roomId = _uiState.value.roomId
        if (roomId.isBlank()) return
        _uiState.value = _uiState.value.copy(isRecordingBroadcast = false)
        roomScope?.launch {
            try {
                matrixRepository.stopVoiceBroadcast(roomId)
                _events.send(UiEvent.ShowSnackbar(currentStrings.broadcastStopped))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _events.send(UiEvent.ShowSnackbar(currentStrings.withDetail(currentStrings.failedToStopBroadcast, e.message)))
            }
        }
    }

    fun openAttachment(message: Message) {
        roomScope?.launch {
            try {
                val path = matrixRepository.resolveMediaFile(message.eventId, message.body, _uiState.value.roomId)
                if (path != null) {
                    com.matrix.messenger.platform.openLocalFile(path)
                } else {
                    // No EncryptedFile was captured for this event (e.g. message
                    // loaded before the mapping existed) — log for diagnostics.
                    com.matrix.messenger.platform.logError(
                        "Chat",
                        "Attachment ${message.eventId} has no media descriptor",
                        null
                    )
                    _events.send(UiEvent.ShowSnackbar(currentStrings.failedToOpenFile))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                com.matrix.messenger.platform.logError(
                    "Chat",
                    "Attachment open failed: ${message.eventId} (${message.body})",
                    e
                )
                _events.send(UiEvent.ShowSnackbar(currentStrings.withDetail(currentStrings.fileOpenError, e.message)))
            }
        }
    }

    fun leaveRoom() {
        roomScope?.launch {
            try {
                matrixRepository.leaveRoom(_uiState.value.roomId)
                _events.send(UiEvent.NavigateBack)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _events.send(UiEvent.ShowSnackbar(currentStrings.withDetail(currentStrings.leaveRoomError, e.message)))
            }
        }
    }

    fun inviteUser(userId: String) {
        val target = userId.trim()
        if (target.isBlank() || !target.startsWith("@")) {
            roomScope?.launch {
                _events.send(UiEvent.ShowSnackbar(currentStrings.inviteUserIdPrompt))
            }
            return
        }
        roomScope?.launch {
            try {
                matrixRepository.inviteUserToRoom(_uiState.value.roomId, target)
                _events.send(UiEvent.ShowSnackbar(currentStrings.invitationSent))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _events.send(UiEvent.ShowSnackbar(currentStrings.withDetail(currentStrings.failedToInvite, e.message)))
            }
        }
    }

    fun createPoll(question: String, answers: List<String>) {
        roomScope?.launch {
            try {
                matrixRepository.sendPoll(_uiState.value.roomId, question.trim(), answers.map { it.trim() })
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _events.send(UiEvent.ShowSnackbar(currentStrings.withDetail(currentStrings.failedToCreatePoll, e.message)))
            }
        }
    }

    fun endPoll(pollEventId: String) {
        roomScope?.launch {
            try {
                matrixRepository.sendPollEnd(_uiState.value.roomId, pollEventId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _events.send(UiEvent.ShowSnackbar(currentStrings.withDetail(currentStrings.failedToEndPoll, e.message)))
            }
        }
    }

    fun votePoll(message: Message, answerIds: List<String>) {
        roomScope?.launch {
            try {
                matrixRepository.sendPollVote(_uiState.value.roomId, message.eventId, answerIds)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _events.send(UiEvent.ShowSnackbar(currentStrings.withDetail(currentStrings.failedToVote, e.message)))
            }
        }
    }

    override fun onCleared() {
        // Never leave a running recorder behind when the chat is closed.
        readReceiptJob?.cancel()
        readReceiptJob = null
        recordingTimerJob?.cancel()
        recordingTimerJob = null
        voiceRecorder?.cancel()
        voiceRecorder = null
        roomScope?.cancel()
        super.onCleared()
    }
}
