package com.matrix.messenger.data.repository

import com.matrix.messenger.data.call.CallSignalingCommand
import com.matrix.messenger.data.call.CallSignalingEvent
import com.matrix.messenger.data.model.ChatRoom
import com.matrix.messenger.data.model.ConnectionState
import com.matrix.messenger.data.model.DeviceInfo
import com.matrix.messenger.data.model.IceServer
import com.matrix.messenger.data.model.RoomMemberInfo
import com.matrix.messenger.data.model.KeyBackupStatus
import com.matrix.messenger.data.model.PresenceInfo
import com.matrix.messenger.data.model.ReadReceipt
import com.matrix.messenger.data.repository.AccountNotificationMode
import com.matrix.messenger.data.repository.PushRuleView
import com.matrix.messenger.data.repository.PushersView
import de.connect2x.trixnity.core.model.push.PushRule
import de.connect2x.trixnity.core.model.push.PushRuleKind
import com.matrix.messenger.data.model.RoomNotificationLevel
import com.matrix.messenger.data.model.RoomSettingsInfo
import com.matrix.messenger.data.model.RoomTrust
import com.matrix.messenger.call.bots.BotServiceSettings
import com.matrix.messenger.data.model.BotInfo
import com.matrix.messenger.data.model.BotRules
import com.matrix.messenger.data.model.RtcCallIntent
import com.matrix.messenger.data.model.RtcMediaKeyState
import com.matrix.messenger.data.model.RtcMemberInfo
import com.matrix.messenger.data.model.RtcNotificationInfo
import com.matrix.messenger.data.model.RtcSessionAccess
import com.matrix.messenger.data.model.RtcTransportInfo
import com.matrix.messenger.data.model.SelfVerificationInfo
import com.matrix.messenger.data.model.LoginResult
import com.matrix.messenger.data.model.MatrixUser
import com.matrix.messenger.data.model.Message
import com.matrix.messenger.data.model.PublicRoomItem
import com.matrix.messenger.data.model.SearchResultItem
import com.matrix.messenger.data.model.UrlPreview
import com.matrix.messenger.data.model.VerificationUiState
import com.matrix.messenger.data.widget.RoomWidget
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

interface MatrixRepository {

    val currentUser: Flow<MatrixUser?>

    val connectionState: Flow<ConnectionState>

    /** VoIP signaling events (m.call.*) from other users, live timeline only. */
    val callEvents: Flow<CallSignalingEvent>

    suspend fun sendCallEvent(roomId: String, command: CallSignalingCommand)

    /** TURN/STUN credentials from the homeserver (empty if unsupported or unreachable). */
    suspend fun getTurnServers(): List<IceServer>

    // --- MatrixRTC (group calls) ---

    /** The members of the room call, as the room state has them. */
    suspend fun getRtcMembers(roomId: String): List<RtcMemberInfo>

    /** The members of the room call, live: it changes when somebody joins or leaves. */
    fun getRtcMembersFlow(roomId: String): Flow<List<RtcMemberInfo>>

    /**
     * The media keys of the call (MSC4143 over MSC4195), as the media layer needs
     * them: the key of every participant by the identity the media backend knows
     * it by, and the index our own media is encrypted with.
     */
    val rtcMediaKeys: Flow<RtcMediaKeyState?>

    /**
     * The bot rules of the account: which bots are muted, which show a badge and
     * which commands they understand.
     */
    val botRules: Flow<BotRules>

    /** The bots the account knows: the bridge bots of its rooms and the added ones. */
    val knownBots: Flow<List<BotInfo>>

    /** Saves the bot rules of the account. */
    suspend fun saveBotRules(rules: BotRules)

    /** The settings of the local Matrix API of the bot. */
    val botServiceSettings: Flow<BotServiceSettings>

    /** Starts or stops the local Matrix API of the bot. */
    suspend fun setBotServiceEnabled(enabled: Boolean)

    /** Changes the port of the local Matrix API of the bot. */
    suspend fun setBotServicePort(port: Int)

    /** Issues a new token for the local Matrix API of the bot. */
    suspend fun regenerateBotServiceToken()

    /** The call notifications of the rooms: somebody asks us to join a call. */
    val rtcNotifications: Flow<RtcNotificationInfo>

    /** The transport the homeserver offers for MatrixRTC sessions; null when it offers none. */
    suspend fun getRtcTransport(): RtcTransportInfo?

    /**
     * Joins the room call: writes our membership into the room state and returns the
     * way to the media of the session.
     */
    suspend fun joinRtcSession(
        roomId: String,
        intent: RtcCallIntent,
        notificationType: String? = null,
    ): Result<RtcSessionAccess>

    /** Leaves the room call we are in. */
    suspend fun leaveRtcSession(roomId: String)

    /** Sends the notification of the call (MSC4075). */
    suspend fun sendRtcNotification(roomId: String): Result<String>

    /** Declines a call notification (MSC4310). */
    suspend fun declineRtcCall(roomId: String, notificationEventId: String): Result<Unit>

    /** The other member's user id for a direct (1:1) room, null for group rooms. */
    suspend fun resolveDirectChatPeerId(roomId: String): String?

    /** Server-side full-text search over message bodies. */
    suspend fun searchMessages(query: String, limit: Int = 30): List<SearchResultItem>

    /**
     * OpenGraph preview of [url] fetched through the homeserver; the link is never
     * requested directly. Null when previews are disabled in the settings or the
     * fetch failed (the result is cached per url).
     */
    suspend fun getUrlPreview(url: String): UrlPreview?
    /** Public room directory of the homeserver. */
    suspend fun searchPublicRooms(query: String?, limit: Int = 30): List<PublicRoomItem>

    /** Joined spaces (rooms with m.space type). */
    fun getSpacesFlow(): Flow<List<ChatRoom>>

    /** Rooms of a space via the hierarchy endpoint. */
    suspend fun getSpaceChildren(spaceId: String): List<PublicRoomItem>

    /** Current user's tags of a room (m.favourite / m.lowpriority). */
    suspend fun getRoomTags(roomId: String): Set<String>

    /** Adds or removes the m.favourite tag. Returns the new favorite state. */
    suspend fun toggleFavorite(roomId: String): Boolean

    /** Invites a user to a room. */
    suspend fun inviteUserToRoom(roomId: String, userId: String)

    /** Creates an MSC3381 poll in the room. */
    suspend fun sendPoll(roomId: String, question: String, answers: List<String>, disclosed: Boolean = true, maxSelections: Int = 1)

    /** Votes in a poll (replaces the previous vote of this device/user). */
    suspend fun sendPollVote(roomId: String, pollEventId: String, answerIds: List<String>)
    /** Closes a poll the user created (m.poll.end). */
    suspend fun sendPollEnd(roomId: String, pollEventId: String)
    /** matrix.to link for sharing the room (canonical alias when present). */
    suspend fun getRoomShareLink(roomId: String): String?

    suspend fun initialize()

    suspend fun login(
        homeServer: String,
        username: String,
        password: String
    ): LoginResult

    suspend fun loginWithToken(
        homeServer: String,
        userId: String,
        accessToken: String
    ): LoginResult

    /**
     * Completes an SSO/OIDC sign-in: the provider redirect carries a short-lived
     * [loginToken], exchanged for a session with m.login.token.
     */
    suspend fun loginWithSso(homeServer: String, loginToken: String): LoginResult

    /** Signs the active account out of its homeserver and deletes its local data; another account, if any, becomes active. */
    suspend fun logout()

    // --- Multi-account ---
    // Exactly one account has a running client ("active"); every operation above and
    // below acts on it. Other accounts exist as persisted sessions with their own store.

    /** All accounts and the active one; null until the registry was read (app start, migration). */
    val accounts: StateFlow<AccountsSnapshot?>

    /** Makes another signed-in account the active one. Its client replaces the running one. */
    suspend fun switchAccount(accountId: String)

    /**
     * Removes an account that is not active together with its local data. A signed-in
     * account is first logged out on its homeserver; a signed-out one only locally.
     */
    suspend fun removeAccount(accountId: String)

    /** Homeserver base URL of the active account, null when no account is active. */
    suspend fun activeHomeServer(): String?

    /** One-shot notices about accounts for the UI (e.g. a session expired while another account took over). */
    val accountNotices: Flow<String>

    /**
     * Background pass over every signed-in account: a one-shot sync, then its pending
     * notifications (the active account through the running client, the rest through a
     * temporary one). A targeted lookup fails while no account has the event yet.
     */
    suspend fun syncAccountsForNotifications(roomId: String?, eventId: String?): Result<List<com.matrix.messenger.data.push.AccountNotifications>>

    /**
     * Registers the pusher on the homeserver of the account with plain authenticated
     * requests, so no running client is needed (inactive accounts included).
     */
    suspend fun setHttpPusherForAccount(accountId: String, pushKey: String, gatewayUrl: String, appId: String, deviceDisplayName: String): Result<Unit>
    suspend fun removeHttpPusherForAccount(accountId: String, pushKey: String, appId: String): Result<Unit>

    fun getRoomsFlow(): Flow<List<ChatRoom>>

    /** Rooms the user is invited to (membership=invite). */
    fun getInvitesFlow(): Flow<List<ChatRoom>>

    suspend fun searchUsers(query: String): List<MatrixUser>

    fun getMessagesFlow(roomId: String): Flow<List<Message>>

    /** Resolves one event independently of the current timeline page. */
    suspend fun getMessage(roomId: String, eventId: String): Message?

    /** One repository-owned client is used by foreground and background jobs. */
    suspend fun backgroundSync(): Result<Unit>
    suspend fun getBackgroundNotifications(roomId: String?, eventId: String?): Result<List<com.matrix.messenger.data.push.BackgroundNotification>>
    suspend fun setHttpPusher(pushKey: String, gatewayUrl: String, appId: String, deviceDisplayName: String): Result<Unit>
    suspend fun removeHttpPusher(pushKey: String, appId: String): Result<Unit>
    suspend fun setNotificationsEnabled(enabled: Boolean)

    suspend fun loadEarlierMessages(roomId: String)

    suspend fun canLoadMoreMessages(roomId: String): Boolean

    /** Downloads and decrypts an encrypted attachment to a local file; returns its path. */
    suspend fun resolveMediaFile(eventId: String, fileName: String, roomId: String? = null): String?

    /** Sends a text message to a room; returns the id of the new event. */
    suspend fun sendTextMessage(roomId: String, text: String, formattedBody: String? = null): String

    /** Sends an m.emote message ("/me" style action). */
    suspend fun sendEmoteMessage(roomId: String, text: String)

    /** Sends a reply: text with m.in_reply_to relation to [eventId];
     * keeps the thread when [threadRootId] is set. */
    suspend fun replyToMessage(roomId: String, eventId: String, text: String, threadRootId: String? = null)

    suspend fun sendFileMessage(
        roomId: String,
        filePath: String,
        mimeType: String,
        caption: String? = null
    )

    /**
     * Sends a message with a media file that is already uploaded (mxc://).
     * The local API of the bot uses it to send images and files.
     */
    suspend fun sendMediaMessage(roomId: String, mxcUrl: String, body: String, mimeType: String)

    /** Sends a reaction to an event of a room (the room of the event is known). */
    suspend fun sendReactionInRoom(roomId: String, eventId: String, reaction: String)

    suspend fun getRoomInfo(roomId: String): ChatRoom?

    /** Widgets embedded into the room from its `m.widgets` account data. */
    suspend fun getRoomWidgets(roomId: String): List<RoomWidget>

    /** Room state for the room settings screen (reactive). */
    fun getRoomSettingsFlow(roomId: String): Flow<RoomSettingsInfo>

    /** Joined members of the room with power levels (reactive). */
    fun getRoomMembersFlow(roomId: String): Flow<List<RoomMemberInfo>>

    suspend fun setRoomName(roomId: String, name: String)
    suspend fun setRoomTopic(roomId: String, topic: String)
    suspend fun setRoomAvatar(roomId: String, filePath: String)

    /**
     * Sets the message timer of the room (m.room.retention).
     * [maxLifetimeMs] = null removes the timer.
     */
    suspend fun setRoomRetention(roomId: String, maxLifetimeMs: Long?)

    /**
     * Enables the encryption of the room (m.room.encryption, Megolm).
     * The history of the room stays unencrypted.
     */
    suspend fun enableRoomEncryption(roomId: String)

    suspend fun kickUser(roomId: String, userId: String)
    suspend fun banUser(roomId: String, userId: String, reason: String? = null)
    suspend fun unbanUser(roomId: String, userId: String)
    suspend fun setUserPowerLevel(roomId: String, userId: String, level: Long)
    suspend fun setRoomMuted(roomId: String, muted: Boolean)
    suspend fun isRoomMuted(roomId: String): Boolean

    /** Rooms with notifications disabled (reactive; server push rule + local cache). */
    fun mutedRoomsFlow(): StateFlow<Set<String>>

    /** Element style room notification levels (all / mentions only / mute). */
    suspend fun getRoomNotificationLevel(roomId: String): RoomNotificationLevel
    suspend fun setRoomNotificationLevel(roomId: String, level: RoomNotificationLevel)
    /** Default level applied to newly joined rooms (settings). */
    suspend fun setDefaultNotificationLevel(level: RoomNotificationLevel)

    /** Stored default level of the active account; all messages when never configured. */
    suspend fun getDefaultNotificationLevel(): RoomNotificationLevel

    /** Account-wide notification mode (server push rules). */
    suspend fun getAccountNotificationMode(): AccountNotificationMode
    suspend fun setAccountNotificationMode(mode: AccountNotificationMode)
    suspend fun getKeywords(): List<PushRule.Content>
    suspend fun addKeyword(keyword: String)
    suspend fun removeKeyword(ruleId: String)
    suspend fun getPushRulesDebug(): List<PushRuleView>
    suspend fun setRuleEnabled(kind: PushRuleKind, ruleId: String, enabled: Boolean)
    suspend fun getPushersDebug(): List<PushersView>

    /** Server-side key backup status; null when no backup exists. */
    suspend fun getKeyBackupStatus(): KeyBackupStatus?

    /** Presence snapshot of a user (online / offline / unavailable). */
    suspend fun getPresence(userId: String): PresenceInfo?

    /** Sets the current user's presence (online when entering a chat). */
    suspend fun setOwnPresence(online: Boolean)

    /** Sends an m.sticker image event (Element X style sticker). */
    suspend fun sendSticker(roomId: String, filePath: String, mimeType: String)

    /** Sends a typed m.sticker from an already-uploaded mxc URL (sticker pack picker). */
    suspend fun sendStickerUrl(roomId: String, mxcUrl: String, body: String, mimeType: String?, width: Int? = null, height: Int? = null)

    /** MSC2545 sticker/emote packs visible in this room (global user pack + subscribed rooms + room packs). */
    suspend fun getStickerPacks(roomId: String): List<com.matrix.messenger.data.model.StickerPack>

    /** Subscribes to a room's `im.ponies.room_emotes` pack (adds to user emote rooms). */
    suspend fun addStickerPackRoom(roomIdToAdd: String)

    /** Unsubscribes a room's packs from the user emote rooms. */
    suspend fun removeStickerPackRoom(roomIdToRemove: String)

    /** Room ids whose packs the user subscribed to (emote_rooms + user_emotes.packs). */
    suspend fun getStickerPackRooms(): List<String>

    /**
     * Adds a sticker pack by reference: matrix.to link, `#alias:server` or `!roomId:server`.
     * Joins the room when needed, validates that it carries `im.ponies.room_emotes` packs.
     * Returns the resolved room id.
     */
    suspend fun addStickerPackByReference(reference: String): String

    /** Reports a message to the homeserver administrators (spec report endpoint). */
    suspend fun reportMessage(roomId: String, eventId: String, reason: String?, score: Int? = null)

    /** Reports a user to the homeserver administrators (spec user report endpoint). */
    suspend fun reportUser(userId: String, reason: String?)

    /** Sets or clears the user's presence status message (spec presence status_msg). */
    suspend fun setOwnStatus(status: String?)

    /** Exports room history as HTML or JSON bytes (Element Web-style export). */
    suspend fun exportRoomHistory(roomId: String, html: Boolean): ByteArray

    /** Adds a user to the ignore list (m.ignored_user_list): their messages hide everywhere. */
    suspend fun ignoreUser(userId: String)

    /** Removes a user from the ignore list. */
    suspend fun unignoreUser(userId: String)

    /** Current ignore list (reactive). */
    fun getIgnoredUsersFlow(): Flow<Set<String>>

    /** Changes the account password; UIA confirms with the CURRENT password. */
    suspend fun changePassword(newPassword: String, currentPasswordProvider: suspend () -> String?, logoutDevices: Boolean = false)

    /** Lists the account's third-party identifiers (emails / phone numbers). */
    suspend fun getThirdPartyIdentifiers(): List<com.matrix.messenger.data.model.ThirdPartyId>

    /** Removes a third-party identifier by address; returns false when not found. */
    suspend fun removeThirdPartyIdentifier(address: String): Boolean

    /** One page of the room media panel; [from] = continuation token (null = live edge). */
    suspend fun getRoomMediaPage(roomId: String, from: String?): com.matrix.messenger.data.model.RoomMediaPage

    /** m.space.child states of a space (for ordering/suggested editing). */
    suspend fun getSpaceChildStates(spaceId: String): List<com.matrix.messenger.data.model.SpaceChildState>

    /** Creates/updates an m.space.child state (order/suggested; joins via own server when new). */
    suspend fun updateSpaceChild(spaceId: String, childRoomId: String, order: String?, suggested: Boolean)

    /** Removes a child from the space (empty m.space.child content). */
    suspend fun removeSpaceChild(spaceId: String, childRoomId: String)

    /** Writes normalized lexicographic orders (zero-padded indices) for the given child sequence. */
    suspend fun reorderSpaceChildren(spaceId: String, orderedChildRoomIds: List<String>)

    /** Batch redacts several own messages (multi-select delete). Fails fast on first error. */
    suspend fun deleteMessages(roomId: String, eventIds: List<String>)

    /**
     * Forwards messages to another room: text/emoji resent as text, media re-uploaded
     * through the normal per-type send flow (re-encrypted for the target room).
     * Returns the number of forwarded messages.
     */
    suspend fun forwardMessages(targetRoomId: String, messages: List<com.matrix.messenger.data.model.Message>): Int

    /**
     * Permanently deactivates the account (POST /account/deactivate) with password UIA.
     * Irreversible; [eraseData] asks the server to also erase message data.
     */
    suspend fun deactivateAccount(eraseData: Boolean, passwordProvider: suspend () -> String?)

    /** Starts an MSC3488 live location share (m.beacon_info + periodic m.beacon). */
    suspend fun startLiveLocationShare(roomId: String, durationMs: Long, description: String? = null)

    /** Stops the current user's live location share in this room (beacon live=false). */
    suspend fun stopLiveLocationShare(roomId: String)

    /** Sends an m.location message with the given point. */
    suspend fun sendLocation(roomId: String, latitude: Double, longitude: Double, accuracyMeters: Double? = null)

    /** Sends a voice message (m.audio) with an MSC3245 waveform. */
    suspend fun sendVoiceMessage(roomId: String, filePath: String, durationMs: Long?, waveform: List<Int>, referenceEventId: String? = null)
    /** Starts an MSC3401 voice broadcast: m.voice_broadcast_info + periodic chunk voice messages. */
    suspend fun startVoiceBroadcast(roomId: String, chunkMs: Long = 30000L)

    /** Stops the user's voice broadcast in this room (live=false). */
    suspend fun stopVoiceBroadcast(roomId: String)

    /** Read receipts of other members: eventId -> readers (reactive). */
    fun getReadReceiptsFlow(roomId: String): Flow<Map<String, List<ReadReceipt>>>

    /** Room encryption + member-trust summary for the shield indicator. */
    fun getRoomTrustFlow(roomId: String): Flow<RoomTrust>

    /** Whether THIS device session is verified (cross-signed); null = unknown. */
    fun getOwnSessionVerifiedFlow(): Flow<Boolean?>

    /** Self-verification state: is THIS session verified and how it can be fixed. */
    val selfVerification: Flow<SelfVerificationInfo>

    /** Verifies THIS session with the account recovery key (or passphrase). */
    suspend fun verifySelfWithSecret(secret: String): Result<Unit>

    /** Exports all known megolm room keys as an Element-compatible encrypted file. */
    suspend fun exportRoomKeys(passphrase: String): ByteArray

    /** Imports an Element-format key export; returns the number of imported sessions. */
    suspend fun importRoomKeys(bytes: ByteArray, passphrase: String): Int

    suspend fun createRoom(
        name: String?,
        topic: String?,
        isDirect: Boolean,
        userIds: List<String>,
        isEncrypted: Boolean = false
    ): String

    suspend fun joinRoom(aliasOrId: String): String

    suspend fun leaveRoom(roomId: String)

    /** Marks the room unread/read via the m.marked_unread account data (Element X). */
    suspend fun setRoomMarkedUnread(roomId: String, unread: Boolean)

    suspend fun markRoomAsRead(roomId: String)

    /**
     * Sends a public read receipt (m.receipt, m.read) for the event, which also
     * advances the read marker. A no-op when read receipts are disabled on this device.
     */
    suspend fun sendReadReceipt(roomId: String, eventId: String)

    /** Pinned messages of the room (m.room.pinned_events). */
    fun getPinnedMessagesFlow(roomId: String): Flow<List<Message>>

    /** Pins or unpins a message. Requires sufficient power level in the room. */
    suspend fun setPinnedMessage(roomId: String, eventId: String, pinned: Boolean)

    suspend fun sendTypingNotification(roomId: String, isTyping: Boolean)

    /** Display names of users currently typing in the room (excluding self); auto-expires. */
    fun getTypingUsersFlow(roomId: String): Flow<List<String>>

    suspend fun sendReaction(eventId: String, reaction: String)
    /** Removes the current user's reaction (emoji) from a message. */
    suspend fun unreact(roomId: String, eventId: String, reaction: String)

    suspend fun editMessage(eventId: String, roomId: String, newText: String)

    suspend fun deleteMessage(eventId: String, roomId: String)

    suspend fun uploadAvatar(filePath: String, mimeType: String)

    suspend fun setDisplayName(name: String)

    // --- Devices / security ---

    /** All devices (sessions) of the account. */
    suspend fun getDevices(): List<DeviceInfo>

    suspend fun renameDevice(deviceId: String, newName: String)

    /**
     * Deletes a device. If the server requires interactive auth (UIA), [passwordProvider]
     * is invoked to ask the user for their password; returning null cancels the operation.
     */
    suspend fun deleteDevice(deviceId: String, passwordProvider: suspend () -> String? = { null })

    /** The device id of the current session, null when logged out. */
    suspend fun currentDeviceId(): String?

    /** The user id of the current session, null when logged out. */
    suspend fun currentUserId(): String?

    // --- Key backup / verification ---

    /** Current room-key backup version, null when backup is not set up. */
    fun getKeyBackupVersionFlow(): Flow<String?>

    /**
     * Bootstraps cross-signing and creates a room-key backup.
     * Returns the recovery key — shown to the user exactly once.
     * [passwordProvider] is used when the server requires UIA; null cancels.
     */
    suspend fun bootstrapKeyBackup(passwordProvider: suspend () -> String? = { null }): String

    /** Current state of an interactive device verification (own or incoming). */
    val verificationState: Flow<VerificationUiState>

    /** Starts an emoji-SAS verification with another device of the account. */
    suspend fun startDeviceVerification(deviceId: String)


    /** Confirms or rejects the currently shown emoji/decimal comparison. */
    suspend fun confirmVerification(matches: Boolean)

    suspend fun cancelVerification()
}
