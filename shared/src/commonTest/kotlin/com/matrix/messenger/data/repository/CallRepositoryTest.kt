package com.matrix.messenger.data.repository

import com.matrix.messenger.call.WebRtcEngine
import com.matrix.messenger.call.WebRtcEvent
import com.matrix.messenger.data.call.CallCandidate
import com.matrix.messenger.data.call.CallSignalingCommand
import com.matrix.messenger.data.call.CallSignalingEvent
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
import com.matrix.messenger.data.model.RoomMemberInfo
import com.matrix.messenger.data.model.CallState
import com.matrix.messenger.data.model.ChatRoom
import com.matrix.messenger.data.model.RoomTrust
import com.matrix.messenger.data.model.SelfVerificationInfo
import com.matrix.messenger.data.model.ConnectionState
import com.matrix.messenger.data.model.DeviceInfo
import com.matrix.messenger.data.model.VerificationUiState
import com.matrix.messenger.data.model.IceServer
import com.matrix.messenger.data.model.LoginResult
import com.matrix.messenger.data.model.MatrixUser
import com.matrix.messenger.data.model.PublicRoomItem
import com.matrix.messenger.data.model.RtcCallIntent
import com.matrix.messenger.call.bots.BotServiceSettings
import com.matrix.messenger.data.model.BotInfo
import com.matrix.messenger.data.model.BotRules
import com.matrix.messenger.data.model.RtcMediaKeyState
import com.matrix.messenger.data.model.RtcMemberInfo
import com.matrix.messenger.data.model.RtcNotificationInfo
import com.matrix.messenger.data.model.RtcSessionAccess
import com.matrix.messenger.data.model.RtcTransportInfo
import com.matrix.messenger.data.model.SearchResultItem
import com.matrix.messenger.data.model.Message
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

private val testSdp = "v=0\r\nm=audio 9 UDP/TLS/RTP/SAVPF 111\r\n"

class CallRepositoryTest {

    private class FakeMatrixRepository : MatrixRepository {
        val callEventsFlow = MutableSharedFlow<CallSignalingEvent>(replay = 16)
        val sentCommands = CopyOnWriteArrayList<Pair<String, CallSignalingCommand>>()

        override val callEvents: Flow<CallSignalingEvent> = callEventsFlow

        override suspend fun sendCallEvent(roomId: String, command: CallSignalingCommand) {
            sentCommands.add(roomId to command)
        }

        override suspend fun getTurnServers(): List<IceServer> = emptyList()
        override suspend fun getRtcMembers(roomId: String): List<RtcMemberInfo> = emptyList()
        override fun getRtcMembersFlow(roomId: String): Flow<List<RtcMemberInfo>> = MutableStateFlow(emptyList())
        override val rtcNotifications: Flow<RtcNotificationInfo> = MutableSharedFlow()
        override val rtcMediaKeys: Flow<RtcMediaKeyState?> = MutableStateFlow(null)
        override val botRules: Flow<BotRules> = MutableStateFlow(BotRules())
        override val botServiceSettings: Flow<BotServiceSettings> = MutableStateFlow(BotServiceSettings())
        override suspend fun setBotServiceEnabled(enabled: Boolean) = Unit
        override suspend fun setBotServicePort(port: Int) = Unit
        override suspend fun regenerateBotServiceToken() = Unit
        override val knownBots: Flow<List<BotInfo>> = MutableStateFlow(emptyList())
        override suspend fun saveBotRules(rules: BotRules) = Unit
        override suspend fun getRtcTransport(): RtcTransportInfo? = null
        override suspend fun joinRtcSession(
            roomId: String,
            intent: RtcCallIntent,
            notificationType: String?,
        ): Result<RtcSessionAccess> = Result.failure(UnsupportedOperationException())
        override suspend fun leaveRtcSession(roomId: String) = Unit
        override suspend fun sendRtcNotification(roomId: String): Result<String> =
            Result.failure(UnsupportedOperationException())
        override suspend fun declineRtcCall(roomId: String, notificationEventId: String): Result<Unit> =
            Result.failure(UnsupportedOperationException())
        override suspend fun resolveDirectChatPeerId(roomId: String): String? = null
        override suspend fun searchMessages(query: String, limit: Int): List<SearchResultItem> = emptyList()
        override suspend fun searchPublicRooms(query: String?, limit: Int): List<PublicRoomItem> = emptyList()
        override fun getSpacesFlow(): Flow<List<ChatRoom>> = MutableStateFlow(emptyList())
        override suspend fun getSpaceChildren(spaceId: String): List<PublicRoomItem> = emptyList()
        override suspend fun getRoomTags(roomId: String): Set<String> = emptySet()
        override suspend fun toggleFavorite(roomId: String): Boolean = false
        override suspend fun inviteUserToRoom(roomId: String, userId: String) = Unit
        override suspend fun sendPoll(roomId: String, question: String, answers: List<String>, disclosed: Boolean, maxSelections: Int) = Unit
        override suspend fun sendPollVote(roomId: String, pollEventId: String, answerIds: List<String>) = Unit
        override val currentUser: Flow<MatrixUser?> = MutableStateFlow(null)
        override val connectionState: Flow<ConnectionState> = MutableStateFlow(ConnectionState.Connected)
        override suspend fun getMessage(roomId: String, eventId: String): Message? = null
        override suspend fun backgroundSync(): Result<Unit> = Result.success(Unit)
        override suspend fun getBackgroundNotifications(roomId: String?, eventId: String?): Result<List<com.matrix.messenger.data.push.BackgroundNotification>> = Result.success(emptyList())
        override suspend fun setHttpPusher(pushKey: String, gatewayUrl: String, appId: String, deviceDisplayName: String): Result<Unit> = Result.success(Unit)
        override suspend fun removeHttpPusher(pushKey: String, appId: String): Result<Unit> = Result.success(Unit)
        override suspend fun setNotificationsEnabled(enabled: Boolean) = Unit
        override suspend fun initialize() = Unit
        override suspend fun login(homeServer: String, username: String, password: String) = LoginResult.Error("test")
        override suspend fun loginWithToken(homeServer: String, userId: String, accessToken: String) = LoginResult.Error("test")
        override suspend fun loginWithSso(homeServer: String, loginToken: String) = LoginResult.Error("test")
        override suspend fun getUrlPreview(url: String): com.matrix.messenger.data.model.UrlPreview? = null
        override suspend fun logout() = Unit
        override val accounts: StateFlow<AccountsSnapshot?> = MutableStateFlow(null)
        override suspend fun switchAccount(accountId: String) = Unit
        override suspend fun removeAccount(accountId: String) = Unit
        override suspend fun activeHomeServer(): String? = null
        override val accountNotices: Flow<String> = MutableSharedFlow()
        override suspend fun syncAccountsForNotifications(roomId: String?, eventId: String?): Result<List<com.matrix.messenger.data.push.AccountNotifications>> = Result.success(emptyList())
        override suspend fun setHttpPusherForAccount(accountId: String, pushKey: String, gatewayUrl: String, appId: String, deviceDisplayName: String): Result<Unit> = Result.success(Unit)
        override suspend fun removeHttpPusherForAccount(accountId: String, pushKey: String, appId: String): Result<Unit> = Result.success(Unit)
        override fun getRoomsFlow(): Flow<List<ChatRoom>> = MutableStateFlow(emptyList())
        override fun getInvitesFlow(): Flow<List<ChatRoom>> = MutableStateFlow(emptyList())
        override fun getMessagesFlow(roomId: String): Flow<List<Message>> = MutableStateFlow(emptyList())
        override suspend fun loadEarlierMessages(roomId: String) = Unit
        override suspend fun canLoadMoreMessages(roomId: String) = true
        override suspend fun resolveMediaFile(eventId: String, fileName: String, roomId: String?): String? = null
        override suspend fun searchUsers(query: String): List<MatrixUser> = emptyList()
        override suspend fun sendTextMessage(roomId: String, text: String, formattedBody: String?): String = ""
        override suspend fun isRoomMuted(roomId: String): Boolean = false
        override fun mutedRoomsFlow(): StateFlow<Set<String>> = MutableStateFlow(emptySet())
        override fun getRoomSettingsFlow(roomId: String): Flow<RoomSettingsInfo> = MutableStateFlow(
            RoomSettingsInfo(roomId = roomId, name = null, topic = null, avatarUrl = null, isEncrypted = false, memberCount = 0, canEdit = false)
        )
        override fun getRoomMembersFlow(roomId: String): Flow<List<RoomMemberInfo>> = MutableStateFlow(emptyList())
        override suspend fun setRoomName(roomId: String, name: String) = Unit
        override suspend fun setRoomTopic(roomId: String, topic: String) = Unit
        override suspend fun setRoomAvatar(roomId: String, filePath: String) = Unit
        override suspend fun setRoomRetention(roomId: String, maxLifetimeMs: Long?) = Unit
        override suspend fun enableRoomEncryption(roomId: String) = Unit
        override suspend fun kickUser(roomId: String, userId: String) = Unit
        override suspend fun setRoomMuted(roomId: String, muted: Boolean) = Unit
        override suspend fun banUser(roomId: String, userId: String, reason: String?) = Unit
        override suspend fun unbanUser(roomId: String, userId: String) = Unit
        override suspend fun setUserPowerLevel(roomId: String, userId: String, level: Long) = Unit
        override suspend fun getRoomNotificationLevel(roomId: String): RoomNotificationLevel =
            RoomNotificationLevel.ALL_MESSAGES
        override suspend fun setRoomNotificationLevel(roomId: String, level: RoomNotificationLevel) = Unit
        override suspend fun unreact(roomId: String, eventId: String, reaction: String) = Unit
        override suspend fun setRoomMarkedUnread(roomId: String, unread: Boolean) = Unit
        override fun getReadReceiptsFlow(roomId: String): Flow<Map<String, List<ReadReceipt>>> =
            MutableStateFlow(emptyMap())
        override suspend fun getPresence(userId: String): PresenceInfo? = null
        override suspend fun setOwnPresence(online: Boolean) = Unit
        override suspend fun sendSticker(roomId: String, filePath: String, mimeType: String) = Unit
        override suspend fun getKeyBackupStatus(): KeyBackupStatus? = null
        override suspend fun sendLocation(roomId: String, latitude: Double, longitude: Double, accuracyMeters: Double?) = Unit
        override suspend fun sendEmoteMessage(roomId: String, text: String) = Unit
        override suspend fun sendPollEnd(roomId: String, pollEventId: String) = Unit
        override suspend fun getRoomShareLink(roomId: String): String? = null
        override suspend fun setDefaultNotificationLevel(level: RoomNotificationLevel) = Unit
        override suspend fun getDefaultNotificationLevel(): RoomNotificationLevel = RoomNotificationLevel.ALL_MESSAGES
        override suspend fun sendVoiceMessage(roomId: String, filePath: String, durationMs: Long?, waveform: List<Int>, referenceEventId: String?) = Unit
        override suspend fun startVoiceBroadcast(roomId: String, chunkMs: Long) = Unit
        override suspend fun stopVoiceBroadcast(roomId: String) = Unit
        override suspend fun getAccountNotificationMode(): AccountNotificationMode = AccountNotificationMode.ALL_MESSAGES
        override suspend fun setAccountNotificationMode(mode: AccountNotificationMode) = Unit
        override suspend fun getKeywords(): List<PushRule.Content> = emptyList()
        override suspend fun addKeyword(keyword: String) = Unit
        override suspend fun removeKeyword(ruleId: String) = Unit
        override suspend fun getPushRulesDebug(): List<PushRuleView> = emptyList()
        override suspend fun setRuleEnabled(kind: PushRuleKind, ruleId: String, enabled: Boolean) = Unit
        override suspend fun getPushersDebug(): List<PushersView> = emptyList()
        // ChatRoom.bridge is read inside toChatRoom via the registered m.bridge mapping
        override suspend fun replyToMessage(roomId: String, eventId: String, text: String, threadRootId: String?) = Unit
        override suspend fun sendFileMessage(roomId: String, filePath: String, mimeType: String, caption: String?) = Unit
        override suspend fun sendMediaMessage(roomId: String, mxcUrl: String, body: String, mimeType: String) = Unit
        override suspend fun sendReactionInRoom(roomId: String, eventId: String, reaction: String) = Unit
        override suspend fun getRoomInfo(roomId: String): ChatRoom? = null
        override suspend fun getRoomWidgets(roomId: String): List<com.matrix.messenger.data.widget.RoomWidget> = emptyList()
        override suspend fun createRoom(
            name: String?,
            topic: String?,
            isDirect: Boolean,
            userIds: List<String>,
            isEncrypted: Boolean
        ): String = "!room:test"
        override suspend fun exportRoomKeys(passphrase: String): ByteArray = ByteArray(0)
        override suspend fun importRoomKeys(bytes: ByteArray, passphrase: String): Int = 0
        override fun getRoomTrustFlow(roomId: String): Flow<RoomTrust> =
            MutableStateFlow(RoomTrust(isEncrypted = false, verified = null))
        override fun getOwnSessionVerifiedFlow(): Flow<Boolean?> = MutableStateFlow(null)
        override val selfVerification: Flow<SelfVerificationInfo> =
            MutableStateFlow(SelfVerificationInfo(verified = null))
        override suspend fun verifySelfWithSecret(secret: String): Result<Unit> = Result.success(Unit)
        override suspend fun joinRoom(aliasOrId: String): String = aliasOrId
        override suspend fun leaveRoom(roomId: String) = Unit
        override suspend fun markRoomAsRead(roomId: String) = Unit
        override suspend fun sendReadReceipt(roomId: String, eventId: String) = Unit
        override fun getPinnedMessagesFlow(roomId: String): Flow<List<Message>> = MutableStateFlow(emptyList())
        override suspend fun setPinnedMessage(roomId: String, eventId: String, pinned: Boolean) = Unit
        override suspend fun sendTypingNotification(roomId: String, isTyping: Boolean) = Unit
        override fun getTypingUsersFlow(roomId: String): Flow<List<String>> = MutableStateFlow(emptyList())
        override suspend fun sendReaction(eventId: String, reaction: String) = Unit
        override suspend fun editMessage(eventId: String, roomId: String, newText: String) = Unit
        override suspend fun deleteMessage(eventId: String, roomId: String) = Unit
        override suspend fun sendStickerUrl(roomId: String, mxcUrl: String, body: String, mimeType: String?, width: Int?, height: Int?) = Unit
        override suspend fun getStickerPacks(roomId: String): List<com.matrix.messenger.data.model.StickerPack> = emptyList()
        override suspend fun addStickerPackRoom(roomIdToAdd: String) = Unit
        override suspend fun removeStickerPackRoom(roomIdToRemove: String) = Unit
        override suspend fun getStickerPackRooms(): List<String> = emptyList()
        override suspend fun addStickerPackByReference(reference: String): String = ""
        override suspend fun reportMessage(roomId: String, eventId: String, reason: String?, score: Int?) = Unit
        override suspend fun deleteMessages(roomId: String, eventIds: List<String>) = Unit
        override suspend fun forwardMessages(targetRoomId: String, messages: List<Message>): Int = 0
        override suspend fun deactivateAccount(eraseData: Boolean, passwordProvider: suspend () -> String?) = Unit
        override suspend fun startLiveLocationShare(roomId: String, durationMs: Long, description: String?) = Unit
        override suspend fun stopLiveLocationShare(roomId: String) = Unit
        override suspend fun reportUser(userId: String, reason: String?) = Unit
        override suspend fun setOwnStatus(status: String?) = Unit
        override suspend fun exportRoomHistory(roomId: String, html: Boolean): ByteArray = ByteArray(0)
        override suspend fun ignoreUser(userId: String) = Unit
        override suspend fun unignoreUser(userId: String) = Unit
        override fun getIgnoredUsersFlow(): Flow<Set<String>> = MutableStateFlow(emptySet())
        override suspend fun changePassword(newPassword: String, currentPasswordProvider: suspend () -> String?, logoutDevices: Boolean) = Unit
        override suspend fun getThirdPartyIdentifiers(): List<com.matrix.messenger.data.model.ThirdPartyId> = emptyList()
        override suspend fun removeThirdPartyIdentifier(address: String): Boolean = false
        override suspend fun getRoomMediaPage(roomId: String, from: String?): com.matrix.messenger.data.model.RoomMediaPage = com.matrix.messenger.data.model.RoomMediaPage(emptyList(), null)
        override suspend fun getSpaceChildStates(spaceId: String): List<com.matrix.messenger.data.model.SpaceChildState> = emptyList()
        override suspend fun updateSpaceChild(spaceId: String, childRoomId: String, order: String?, suggested: Boolean) = Unit
        override suspend fun removeSpaceChild(spaceId: String, childRoomId: String) = Unit
        override suspend fun reorderSpaceChildren(spaceId: String, orderedChildRoomIds: List<String>) = Unit
        override suspend fun uploadAvatar(filePath: String, mimeType: String) = Unit
        override suspend fun setDisplayName(name: String) = Unit
        override suspend fun getDevices(): List<DeviceInfo> = emptyList()
        override suspend fun renameDevice(deviceId: String, newName: String) = Unit
        override suspend fun deleteDevice(deviceId: String, passwordProvider: suspend () -> String?) = Unit
        override suspend fun currentDeviceId(): String? = null
        override suspend fun currentUserId(): String? = null
        override fun getKeyBackupVersionFlow(): Flow<String?> = MutableStateFlow(null)
        override suspend fun bootstrapKeyBackup(passwordProvider: suspend () -> String?): String = ""
        override val verificationState: Flow<VerificationUiState> = MutableStateFlow(VerificationUiState.Idle)
        override suspend fun startDeviceVerification(deviceId: String) = Unit
        override suspend fun confirmVerification(matches: Boolean) = Unit
        override suspend fun cancelVerification() = Unit
    }

    private class FakeWebRtcEngine : WebRtcEngine {
        val eventsFlow = MutableSharedFlow<WebRtcEvent>(replay = 16)
        val started = CopyOnWriteArrayList<Triple<String, Boolean, Long?>>()
        val accepted = CopyOnWriteArrayList<Triple<String, String, Boolean>>()
        val hangups = CopyOnWriteArrayList<String>()
        val mutedStates = CopyOnWriteArrayList<Boolean>()

        override val events: Flow<WebRtcEvent> = eventsFlow
        override val remoteVideoTrack: Flow<Any?> = MutableStateFlow(null)
        override val localVideoTrack: Flow<Any?> = MutableStateFlow(null)
override var preferredVideoDevice: String? = null
    override var preferredAudioInputDevice: String? = null
        override val eglContext: Any? = null

        override fun initialize() = Unit
        override suspend fun startCall(callId: String, isVideo: Boolean, screenShareSourceId: Long?) {
            started.add(Triple(callId, isVideo, screenShareSourceId))
            eventsFlow.tryEmit(WebRtcEvent.Offer(callId, testSdp))
        }
        override suspend fun acceptCall(callId: String, offerSdp: String, isVideo: Boolean) {
            accepted.add(Triple(callId, offerSdp, isVideo))
            eventsFlow.tryEmit(WebRtcEvent.Answer(callId, testSdp))
        }
        override suspend fun setRemoteAnswer(callId: String, answerSdp: String) = Unit
        override suspend fun addCandidates(callId: String, candidates: List<CallCandidate>) = Unit
        override suspend fun hangup(callId: String) { hangups.add(callId) }
        override fun setIceServers(servers: List<Triple<String, String?, String?>>) = Unit
        override fun setMuted(muted: Boolean) { mutedStates.add(muted) }
        override fun setVideoEnabled(enabled: Boolean) = Unit
        override fun switchCamera() = Unit
        override fun setSpeakerOn(speakerOn: Boolean) = Unit
        override fun release() = Unit
    }

    private fun waitFor(timeoutMs: Long = 2000, condition: () -> Boolean): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (condition()) return true
            Thread.sleep(20)
        }
        return condition()
    }

    @Test
    fun incomingCallAcceptFlow() = runBlocking {
        val matrix = FakeMatrixRepository()
        val engine = FakeWebRtcEngine()
        val repository = CallRepository(matrix, engine, mediaPreferences = { null to null })

        matrix.callEventsFlow.emit(
            CallSignalingEvent.Incoming("!room:test", "call1", "@caller:test", testSdp, isVideo = false)
        )
        assertTrue(waitFor { repository.callState.value is CallState.Incoming })

        repository.acceptCall()
        assertTrue(waitFor { engine.accepted.isNotEmpty() })
        assertEquals("call1", engine.accepted[0].first)
        assertEquals(testSdp, engine.accepted[0].second)

        // Engine answer -> Answer command sent to the room
        assertTrue(waitFor { matrix.sentCommands.any { it.second is CallSignalingCommand.Answer } })
    }

    @Test
    fun outgoingCallSendsInvite() = runBlocking {
        val matrix = FakeMatrixRepository()
        val engine = FakeWebRtcEngine()
        val repository = CallRepository(matrix, engine, mediaPreferences = { null to null })

        repository.startCall("!room:test", "@peer:test", "Peer", isVideo = false)
        assertTrue(waitFor { repository.callState.value is CallState.Outgoing })
        assertTrue(waitFor { matrix.sentCommands.any { it.second is CallSignalingCommand.Invite } })
        val invite = matrix.sentCommands.map { it.second }.filterIsInstance<CallSignalingCommand.Invite>().first()
        assertEquals(testSdp, invite.offerSdp)
    }

    @Test
    fun secondIncomingCallWhileBusyWaitsForTheCallToEnd() = runBlocking {
        val matrix = FakeMatrixRepository()
        val engine = FakeWebRtcEngine()
        val repository = CallRepository(matrix, engine, mediaPreferences = { null to null })

        repository.startCall("!room:test", "@peer:test", "Peer", isVideo = false)
        assertTrue(waitFor { repository.callState.value is CallState.Outgoing })

        matrix.callEventsFlow.emit(
            CallSignalingEvent.Incoming("!room:test", "call2", "@other:test", testSdp, isVideo = false)
        )
        // Call waiting: the second call is not rejected, it waits.
        assertTrue(waitFor { repository.waitingCall.value != null })
        // The ongoing call is untouched.
        assertTrue(repository.callState.value is CallState.Outgoing)
        assertTrue(matrix.sentCommands.none { it.second is CallSignalingCommand.Reject })
    }

    @Test
    fun waitingCallRingsAfterTheRunningCallEnds() = runBlocking {
        val matrix = FakeMatrixRepository()
        val engine = FakeWebRtcEngine()
        val repository = CallRepository(matrix, engine, mediaPreferences = { null to null })

        repository.startCall("!room:test", "@peer:test", "Peer", isVideo = false)
        assertTrue(waitFor { repository.callState.value is CallState.Outgoing })

        matrix.callEventsFlow.emit(
            CallSignalingEvent.Incoming("!room:test", "call2", "@other:test", testSdp, isVideo = false)
        )
        assertTrue(waitFor { repository.waitingCall.value != null })

        repository.endCall()
        // The waiting call takes over the screen.
        assertTrue(waitFor { repository.callState.value is CallState.Incoming })
        assertEquals("@other:test", (repository.callState.value as CallState.Incoming).callerId)
    }

    @Test
    fun rejectedIncomingCallGoesIntoTheHistory() = runBlocking {
        val matrix = FakeMatrixRepository()
        val engine = FakeWebRtcEngine()
        val repository = CallRepository(matrix, engine, mediaPreferences = { null to null })

        matrix.callEventsFlow.emit(
            CallSignalingEvent.Incoming("!room:test", "call1", "@caller:test", testSdp, isVideo = false)
        )
        assertTrue(waitFor { repository.callState.value is CallState.Incoming })

        repository.rejectCall()
        assertTrue(waitFor { DeviceSettings.callHistory.value.any { it.callId == "call1" } })
        val entry = DeviceSettings.callHistory.value.first { it.callId == "call1" }
        assertTrue(entry.missed)
        assertTrue(!entry.isOutgoing)
    }

    @Test
    fun peerHangupResetsToIdle() = runBlocking {
        val matrix = FakeMatrixRepository()
        val engine = FakeWebRtcEngine()
        val repository = CallRepository(matrix, engine, mediaPreferences = { null to null })

        matrix.callEventsFlow.emit(
            CallSignalingEvent.Incoming("!room:test", "call1", "@caller:test", testSdp, isVideo = false)
        )
        assertTrue(waitFor { repository.callState.value is CallState.Incoming })

        matrix.callEventsFlow.emit(CallSignalingEvent.Hangup("!room:test", "call1"))
        assertTrue(waitFor { repository.callState.value is CallState.Idle })
        assertTrue(engine.hangups.contains("call1"))
    }

    @Test
    fun connectionEstablishedMovesToConnected() = runBlocking {
        val matrix = FakeMatrixRepository()
        val engine = FakeWebRtcEngine()
        val repository = CallRepository(matrix, engine, mediaPreferences = { null to null })

        matrix.callEventsFlow.emit(
            CallSignalingEvent.Incoming("!room:test", "call1", "@caller:test", testSdp, isVideo = false)
        )
        assertTrue(waitFor { repository.callState.value is CallState.Incoming })
        repository.acceptCall()
        engine.eventsFlow.emit(WebRtcEvent.ConnectionEstablished(repository.getCurrentCallId()!!))
        assertTrue(waitFor { repository.callState.value is CallState.Connected })
    }

    @Test
    fun engineErrorEndsCallWithMessage() = runBlocking {
        val matrix = FakeMatrixRepository()
        val engine = FakeWebRtcEngine()
        val repository = CallRepository(matrix, engine, mediaPreferences = { null to null })

        matrix.callEventsFlow.emit(
            CallSignalingEvent.Incoming("!room:test", "call1", "@caller:test", testSdp, isVideo = false)
        )
        assertTrue(waitFor { repository.callState.value is CallState.Incoming })

        engine.eventsFlow.emit(WebRtcEvent.Error("Не удалось инициализировать аудио"))
        assertTrue(waitFor { repository.callState.value is CallState.Ended })
        val ended = repository.callState.value as CallState.Ended
        assertEquals("Не удалось инициализировать аудио", ended.reason)
    }

    @Test
    fun connectionFailedSendsHangupAndEnds() = runBlocking {
        val matrix = FakeMatrixRepository()
        val engine = FakeWebRtcEngine()
        val repository = CallRepository(matrix, engine, mediaPreferences = { null to null })

        repository.startCall("!room:test", "@peer:test", "Peer", isVideo = false)
        assertTrue(waitFor { repository.callState.value is CallState.Outgoing })

        val callId = repository.getCurrentCallId()
        assertTrue(callId != null)
        engine.eventsFlow.emit(WebRtcEvent.ConnectionFailed(callId!!))
        assertTrue(waitFor { repository.callState.value is CallState.Ended })
        assertTrue(matrix.sentCommands.any { it.second is CallSignalingCommand.Hangup })
    }

    @Test
    fun outgoingScreenShareCallCarriesSourceAndFlagsSession() = runBlocking {
        val matrix = FakeMatrixRepository()
        val engine = FakeWebRtcEngine()
        val repository = CallRepository(matrix, engine, mediaPreferences = { null to null })

        repository.startCall(
            "!room:test", "@peer:test", "Peer",
            isVideo = true,
            screenShareSourceId = 1L
        )
        assertTrue(waitFor { repository.callState.value is CallState.Outgoing })
        assertEquals(1L, engine.started.single().third)
        assertEquals(true, engine.started.single().second)
        assertEquals(true, repository.currentCallSession.value?.hasScreenShare)

        repository.endCall()
        assertTrue(waitFor { repository.callState.value is CallState.Idle })
        assertNull(repository.currentCallSession.value)
    }

    @Test
    fun cameraCallIsNotMarkedAsScreenShare() = runBlocking {
        val matrix = FakeMatrixRepository()
        val engine = FakeWebRtcEngine()
        val repository = CallRepository(matrix, engine, mediaPreferences = { null to null })

        repository.startCall("!room:test", "@peer:test", "Peer", isVideo = true)
        assertTrue(waitFor { repository.callState.value is CallState.Outgoing })
        assertNull(engine.started.single().third)
        assertEquals(false, repository.currentCallSession.value?.hasScreenShare)
        repository.endCall()
    }

    @Test
    fun incomingCallIsRejectedWhenCallNotificationsAreDisabled() = runBlocking {
        DeviceSettings.setForTests(callNotifications = false)
        try {
            val matrix = FakeMatrixRepository()
            val engine = FakeWebRtcEngine()
            val repository = CallRepository(matrix, engine, mediaPreferences = { null to null })

            matrix.callEventsFlow.emit(
                CallSignalingEvent.Incoming("!room:test", "call1", "@caller:test", testSdp, isVideo = false)
            )
            assertTrue(waitFor { matrix.sentCommands.any { it.second is CallSignalingCommand.Reject } })
            assertEquals(CallState.Idle, repository.callState.value)
        } finally {
            DeviceSettings.setForTests(callNotifications = true)
        }
    }

    @Test
    fun muteTogglePropagatesToEngine() {
        val engine = FakeWebRtcEngine()
        val repository = CallRepository(FakeMatrixRepository(), engine)
        repository.toggleMute(true)
        repository.toggleMute(false)
        assertEquals(listOf(true, false), engine.mutedStates)
    }
}
