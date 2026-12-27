package com.matrix.messenger.data.repository

import com.matrix.messenger.data.call.CallInviteEventContent
import com.matrix.messenger.data.call.StickyMemberEventContent
import com.matrix.messenger.data.call.RtcNotificationEventContent
import com.matrix.messenger.call.rtc.EVENT_DECLINE
import com.matrix.messenger.call.rtc.EVENT_MEMBERSHIP
import com.matrix.messenger.call.rtc.EVENT_NOTIFICATION
import com.matrix.messenger.call.rtc.EVENT_STICKY_MEMBER
import com.matrix.messenger.call.rtc.MatrixRtcApi
import com.matrix.messenger.call.rtc.MatrixRtcSession
import com.matrix.messenger.call.bots.BotService
import com.matrix.messenger.call.bots.BotServiceSettings
import com.matrix.messenger.call.e2ee.RtcKeyMember
import com.matrix.messenger.call.e2ee.RtcMediaKeyCoordinator
import com.matrix.messenger.call.e2ee.TrixnityRtcKeyTransport
import com.matrix.messenger.call.rtc.MatrixRtcSessionManager
import com.matrix.messenger.call.rtc.RtcMember
import com.matrix.messenger.call.rtc.RtcTransport
import com.matrix.messenger.call.rtc.SLOT_ID_ROOM
import com.matrix.messenger.call.rtc.STICKY_DURATION_MS
import com.matrix.messenger.call.rtc.StickyMemberMap
import com.matrix.messenger.call.rtc.TRANSPORT_LIVEKIT
import com.matrix.messenger.call.rtc.TRANSPORT_M_LIVEKIT
import com.matrix.messenger.call.rtc.declineContent
import com.matrix.messenger.data.bridge.displayName
import com.matrix.messenger.data.call.CallSignalingCommand
import com.matrix.messenger.data.call.callEventContentSerializerMappingsModule
import com.matrix.messenger.data.crypto.ExportedSession
import com.matrix.messenger.data.crypto.decodeRoomKeysExport
import com.matrix.messenger.data.crypto.encodeRoomKeysExport
import com.matrix.messenger.data.call.CallSignalingEvent
import com.matrix.messenger.data.call.buildCallContent
import com.matrix.messenger.data.call.parseCallEvent
import com.matrix.messenger.data.model.BotInfo
import com.matrix.messenger.data.model.BotRules
import com.matrix.messenger.data.model.ChatRoom
import com.matrix.messenger.data.model.RoomTrust
import com.matrix.messenger.data.model.SelfVerificationInfo
import com.matrix.messenger.data.model.DeviceInfo
import com.matrix.messenger.data.model.ConnectionState
import com.matrix.messenger.data.model.IceServer
import com.matrix.messenger.data.model.LastMessage
import com.matrix.messenger.data.model.LoginResult
import com.matrix.messenger.data.model.MatrixUser
import com.matrix.messenger.data.model.Message
import com.matrix.messenger.data.model.MessageType
import com.matrix.messenger.data.model.PublicRoomItem
import com.matrix.messenger.data.model.ReplyInfo
import com.matrix.messenger.data.model.RtcCallIntent
import com.matrix.messenger.data.model.RtcMediaKeyState
import com.matrix.messenger.data.model.RtcMemberInfo
import com.matrix.messenger.data.model.RtcNotificationInfo
import com.matrix.messenger.data.model.RtcSessionAccess
import com.matrix.messenger.data.model.RtcTransportInfo
import com.matrix.messenger.data.model.SearchResultItem
import com.matrix.messenger.data.model.UrlPreview
import com.matrix.messenger.data.model.parseUrlPreview
import com.matrix.messenger.data.model.VerificationUiState
import com.matrix.messenger.data.push.AccountNotifications
import com.matrix.messenger.data.push.BackgroundNotification
import com.matrix.messenger.data.push.httpPusherRequest
import com.matrix.messenger.media.MediaBytesProvider
import com.matrix.messenger.platform.forgetPushAccount
import com.matrix.messenger.platform.reconcilePushRegistration
import com.matrix.messenger.platform.attachmentsDir
import com.matrix.messenger.platform.createTrixnityRepositoriesModule
import com.matrix.messenger.platform.logError
import com.matrix.messenger.platform.joinPath
import com.matrix.messenger.platform.pathExists
import com.matrix.messenger.platform.readFileBytes
import com.matrix.messenger.platform.writeFileBytes
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.encodeURLParameter
import io.ktor.http.encodeURLPathPart
import io.ktor.http.isSuccess
import io.ktor.http.Url
import io.ktor.http.contentType
import com.matrix.messenger.i18n.currentStrings
import com.matrix.messenger.i18n.withDetail
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filter
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import de.connect2x.trixnity.core.model.events.m.MarkedUnreadEventContent
import de.connect2x.trixnity.core.model.events.m.Presence
import de.connect2x.trixnity.core.serialization.events.contentSerializer
import de.connect2x.trixnity.core.model.events.EventType
import de.connect2x.trixnity.core.model.events.StateEventContent
import de.connect2x.trixnity.core.model.push.PushRule
import de.connect2x.trixnity.core.model.push.PushRuleSet
import de.connect2x.trixnity.core.model.push.PushAction
import com.matrix.messenger.data.model.KeyBackupStatus
import com.matrix.messenger.data.model.PresenceInfo
import com.matrix.messenger.data.model.ReadReceipt
import com.matrix.messenger.data.model.RoomNotificationLevel
import kotlin.reflect.KClass
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.withContext
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.seconds
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import de.connect2x.trixnity.client.MatrixClient
import de.connect2x.trixnity.client.MatrixClient.LoginState
import de.connect2x.trixnity.client.createTrixnityDefaultModuleFactories
import de.connect2x.trixnity.client.ModuleFactory
import de.connect2x.trixnity.client.MediaStoreModule
import de.connect2x.trixnity.client.CryptoDriverModule
import de.connect2x.trixnity.client.media.inMemory
import de.connect2x.trixnity.client.media.PlatformMedia
import de.connect2x.trixnity.client.notification
import de.connect2x.trixnity.client.cryptodriver.vodozemac.vodozemac
import de.connect2x.trixnity.client.flattenValues
import de.connect2x.trixnity.client.key.KeyBackupService
import de.connect2x.trixnity.clientserverapi.model.authentication.Refresh
import de.connect2x.trixnity.crypto.key.DeviceTrustLevel
import de.connect2x.trixnity.crypto.olm.StoredInboundMegolmSession
import de.connect2x.trixnity.client.create
import de.connect2x.trixnity.crypto.driver.CryptoDriver
import de.connect2x.trixnity.crypto.driver.useAll
import de.connect2x.trixnity.crypto.olm.InboundMegolmSessionSource
import de.connect2x.trixnity.core.model.keys.KeyValue
import de.connect2x.trixnity.client.store.StoreTransactionManager
import de.connect2x.trixnity.client.key.KeyService
import de.connect2x.trixnity.client.verification.ActiveUserVerification
import de.connect2x.trixnity.client.verification.SelfVerificationMethod
import de.connect2x.trixnity.client.store.AccountStore
import de.connect2x.trixnity.client.store.AuthenticationStore
import de.connect2x.trixnity.client.store.KeyStore
import de.connect2x.trixnity.client.store.OlmCryptoStore
import de.connect2x.trixnity.client.store.repository.InboundMegolmSessionRepository
import de.connect2x.trixnity.crypto.key.UserTrustLevel
import org.koin.core.qualifier.named
import de.connect2x.trixnity.client.media
import de.connect2x.trixnity.client.room
import de.connect2x.trixnity.client.room.encrypt
import de.connect2x.trixnity.client.roomEventEncryptionServices
import de.connect2x.trixnity.core.model.events.MessageEventContent
import de.connect2x.trixnity.client.room.getState
import de.connect2x.trixnity.core.model.events.ClientEvent
import de.connect2x.trixnity.client.store.RoomUser
import de.connect2x.trixnity.client.serverDiscovery
import de.connect2x.trixnity.client.room.message.emote
import de.connect2x.trixnity.client.room.message.react
import de.connect2x.trixnity.client.room.message.replace
import de.connect2x.trixnity.client.room.message.reply
import de.connect2x.trixnity.client.room.message.text
import de.connect2x.trixnity.client.room.toFlowList
import de.connect2x.trixnity.client.store.Room
import de.connect2x.trixnity.client.store.TimelineEvent
import de.connect2x.trixnity.client.store.eventId
import de.connect2x.trixnity.client.store.hasBeenReplaced
import de.connect2x.trixnity.client.store.isReplaced
import de.connect2x.trixnity.client.store.originTimestamp
import de.connect2x.trixnity.client.store.roomId
import de.connect2x.trixnity.client.store.sender
import de.connect2x.trixnity.client.user
import de.connect2x.trixnity.client.user.UserService
import de.connect2x.trixnity.client.verification.ActiveSasVerificationMethod
import de.connect2x.trixnity.client.verification.ActiveSasVerificationState
import de.connect2x.trixnity.client.verification.ActiveVerificationState
import de.connect2x.trixnity.client.verification.VerificationService
import de.connect2x.trixnity.clientserverapi.client.SyncState
import de.connect2x.trixnity.clientserverapi.client.MatrixClientAuthProviderData
import de.connect2x.trixnity.clientserverapi.client.classic
import de.connect2x.trixnity.clientserverapi.client.classicLoginWithPassword
import de.connect2x.trixnity.clientserverapi.client.classicLoginWithToken
import de.connect2x.trixnity.core.model.ProfileField
import de.connect2x.trixnity.clientserverapi.client.UIA
import de.connect2x.trixnity.clientserverapi.model.authentication.IdentifierType
import de.connect2x.trixnity.clientserverapi.model.room.GetPublicRoomsWithFilter
import de.connect2x.trixnity.clientserverapi.model.uia.AuthenticationRequest
import de.connect2x.trixnity.clientserverapi.model.uia.AuthenticationType
import de.connect2x.trixnity.core.model.EventId
import de.connect2x.trixnity.core.model.RoomAliasId
import de.connect2x.trixnity.core.model.keys.KeyAlgorithm
import de.connect2x.trixnity.core.model.RoomId
import de.connect2x.trixnity.core.model.UserId
import de.connect2x.trixnity.core.model.events.RedactedEventContent
import de.connect2x.trixnity.core.model.events.RoomEventContent
import de.connect2x.trixnity.core.model.events.UnknownEventContent
import de.connect2x.trixnity.core.model.events.m.ReactionEventContent
import de.connect2x.trixnity.core.model.events.m.RelatesTo
import de.connect2x.trixnity.core.model.events.m.IgnoredUserListEventContent
import de.connect2x.trixnity.core.model.events.m.space.ChildEventContent
import de.connect2x.trixnity.clientserverapi.client.getAccountData
import de.connect2x.trixnity.clientserverapi.model.authentication.ThirdPartyIdentifier
import de.connect2x.trixnity.clientserverapi.model.authentication.ThirdPartyIdentifier.Medium
import de.connect2x.trixnity.clientserverapi.model.push.SetPushers
import de.connect2x.trixnity.clientserverapi.model.room.GetEvents
import com.matrix.messenger.data.emote.EmoteRoomsEventContent
import com.matrix.messenger.data.emote.RoomEmotesEventContent
import com.matrix.messenger.data.emote.UserEmotesEventContent
import com.matrix.messenger.data.location.BeaconEventContent
import com.matrix.messenger.data.location.BeaconInfoEventContent
import com.matrix.messenger.data.location.PinLocationEventContent
import com.matrix.messenger.data.broadcast.VoiceBroadcastInfoEventContent
import com.matrix.messenger.data.sticker.StickerEventContent
import com.matrix.messenger.platform.deleteFileIfExists
import com.matrix.messenger.platform.createVoiceRecorder
import com.matrix.messenger.platform.getCurrentLocation
import com.matrix.messenger.platform.startLiveLocationForeground
import com.matrix.messenger.platform.stopLiveLocationForeground
import com.matrix.messenger.platform.startVoiceBroadcastForeground
import com.matrix.messenger.platform.stopVoiceBroadcastForeground
import de.connect2x.trixnity.core.model.events.InitialStateEvent
import de.connect2x.trixnity.core.model.events.m.room.AudioInfo
import de.connect2x.trixnity.core.model.events.m.room.EncryptedFile
import de.connect2x.trixnity.core.model.events.m.room.CanonicalAliasEventContent
import de.connect2x.trixnity.core.model.events.m.room.EncryptionEventContent
import de.connect2x.trixnity.core.model.events.m.room.FileInfo
import de.connect2x.trixnity.core.model.events.m.room.ImageInfo
import de.connect2x.trixnity.core.model.events.m.room.MemberEventContent
import de.connect2x.trixnity.core.model.events.m.room.Membership
import de.connect2x.trixnity.core.model.events.m.room.PowerLevelsEventContent
import de.connect2x.trixnity.core.model.events.m.room.PinnedEventsEventContent
import de.connect2x.trixnity.core.model.events.m.room.NameEventContent
import de.connect2x.trixnity.core.model.events.m.room.AvatarEventContent
import de.connect2x.trixnity.clientserverapi.model.push.SetPushRule
import de.connect2x.trixnity.core.model.push.PushRuleKind
import com.matrix.messenger.data.model.RoomMemberInfo
import com.matrix.messenger.data.model.RoomSettingsInfo
import de.connect2x.trixnity.core.model.events.m.room.RoomMessageEventContent
import de.connect2x.trixnity.core.model.events.m.room.TombstoneEventContent
import de.connect2x.trixnity.core.model.events.m.room.TopicEventContent
import de.connect2x.trixnity.core.model.events.m.room.VideoInfo
import de.connect2x.trixnity.core.model.events.m.key.verification.VerificationCancelEventContent
import de.connect2x.trixnity.core.model.events.m.key.verification.VerificationMethod
import de.connect2x.trixnity.crypto.core.encryptAes256Ctr
import de.connect2x.trixnity.crypto.core.sha256
import de.connect2x.trixnity.utils.toByteArray
import de.connect2x.trixnity.utils.toByteArrayFlow

private enum class ClientReleaseState { RUNNING, STOPPED, UNKNOWN }

private class ClientDetachException(
    cause: Throwable,
    val releaseConfirmed: Boolean,
) : IllegalStateException("Client detach failed", cause)

private fun Throwable?.isReleaseConfirmed(): Boolean =
    this == null || (this is ClientDetachException && releaseConfirmed)

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class MatrixRepositoryImpl : MatrixRepository {

    private val apiJson = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val repositoryScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    /** Account stores that must not be reopened until process restart after a release failure. */
    private val quarantinedAccountIds = mutableSetOf<String>()

    /** MSC3488 live location broadcaster for the current user's share. */
    private var liveLocationJob: Job? = null

    /** MSC3401 voice broadcast recorder/sender loop. */
    private var broadcastJob: Job? = null
    private var broadcastRecorder: com.matrix.messenger.platform.VoiceRecorder? = null
    private var broadcastChunkIndex = 0

    /** Our membership in the MatrixRTC session of a room, while we are in the call. */
    private var rtcSession: MatrixRtcSessionManager? = null
    private var rtcSessionRoomId: String? = null
    private var rtcNotificationType: String? = null
    private var rtcKeepAliveJob: Job? = null
    private var rtcExpiryRefreshJob: Job? = null

    /** The media keys of the call (MSC4143): the keys of the members, by their identity. */
    private var rtcMediaKeyCoordinator: RtcMediaKeyCoordinator? = null
    private var rtcMediaKeyUnsubscribe: (() -> Unit)? = null

    /** Follows the members of the call: a change of them may rotate the key. */
    private var rtcMediaKeyJob: Job? = null

    /** The state of the media keys, republished whenever a key changes. */
    private val rtcMediaKeyChanges = MutableStateFlow<RtcMediaKeyState?>(null)

    /** Ends the native group call (media room, membership, foreground service) on detach. */
    internal var stopGroupCall: (suspend () -> Unit)? = null

    /** MatrixRTC domain (TURN discovery, focus client, member reading): extracted from this god class. */
    private val rtc = RtcDomain(client = { client }, pageSizeFor = ::pageSizeFor)

    /** Ignored users (m.ignored_user_list): their messages are hidden everywhere. */
    private val ignoredUsers = MutableStateFlow<Set<String>>(emptySet())
    private val lifecycleMutex = Mutex()
    private val clientJobs = mutableListOf<kotlinx.coroutines.Job>()
    private val _clientState = MutableStateFlow<MatrixClient?>(null)
    private var client: MatrixClient? = null
        set(value) {
            field = value
            _clientState.value = value
        }

    // ---- multi-account: exactly one account (the active one) has a running client.
    /** False until the one-time migration of the single-account layout has succeeded. */
    private var accountsReady = false
    private var activeAccount: StoredAccount? = null
    private var accountPrefsField: AccountPreferencesStore? = null
    /** Rooms of the running broadcast / live location share, to end them before a switch. */
    private var broadcastRoomId: String? = null
    private var liveLocationRoomId: String? = null

    override val accounts: StateFlow<AccountsSnapshot?> = AccountRegistry.snapshot

    private val _accountNotices = MutableSharedFlow<String>(extraBufferCapacity = 4)
    override val accountNotices: Flow<String> = _accountNotices

    private var baseUrl: String = ""
    private val userNameCache = mutableMapOf<String, String>()
    private val userAvatarCache = mutableMapOf<String, String>()
    private val eventRoomMap = mutableMapOf<String, String>()
    private val pageSizes = mutableMapOf<String, MutableStateFlow<Int>>()
    private val encryptedFiles = mutableMapOf<String, de.connect2x.trixnity.core.model.events.m.room.EncryptedFile>()
    private val mediaMxcCache = mutableMapOf<String, String>()

    /** Original media MIME per event id (best-effort; forwarded media keeps its type). */
    private val mediaMimeCache = mutableMapOf<String, String>()

    private val _currentUser = MutableStateFlow<MatrixUser?>(null)
    override val currentUser: Flow<MatrixUser?> = _currentUser.asStateFlow()

    private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected("Not connected"))
    override val connectionState: Flow<ConnectionState> = _connectionState.asStateFlow()

    override val callEvents: Flow<CallSignalingEvent> = _clientState.flatMapLatest { c ->
        if (c == null) {
            flowOf()
        } else {
            c.room.getTimelineEventsFromNowOn().mapNotNull { timelineEvent ->
                if (client !== c) return@mapNotNull null
                if (timelineEvent.sender == c.userId) return@mapNotNull null
                val content = timelineEvent.content?.getOrNull() as? MessageEventContent
                    ?: return@mapNotNull null
                parseCallEvent(
                    content,
                    timelineEvent.roomId.full,
                    timelineEvent.sender.full,
                    ourPartyId = c.deviceId
                )?.also { signalEvent ->
                    logError("Call", "signaling received: ${signalEvent::class.simpleName} room=${timelineEvent.roomId.full} from=${timelineEvent.sender.full}", null)
                }
            }
        }
    }

    override suspend fun sendCallEvent(roomId: String, command: CallSignalingCommand) {
        val c = requireClient()
        logError("Call", "signaling send: ${command::class.simpleName} call=${command.callId} room=$roomId", null)
        // In encrypted rooms Element DROPS plaintext call signaling, so m.call.*
        // must go through the megolm pipeline (room.sendMessage). The typed
        // m.call.* serializer mappings (see CallEventContents) make the Room
        // outbox able to persist them.
        c.room.sendMessage(RoomId(roomId)) {
            content(buildCallContent(command, partyId = c.deviceId))
        }
    }

    override suspend fun resolveDirectChatPeerId(roomId: String): String? {
        val c = client ?: return null
        val room = c.room.getById(RoomId(roomId)).firstOrNull() ?: return null
        return room.name?.heroes?.firstOrNull { it != c.userId }?.full
    }

    override suspend fun searchMessages(query: String, limit: Int): List<SearchResultItem> {
        val c = requireClient()
        val response = c.api.server.search(
            de.connect2x.trixnity.clientserverapi.model.server.Search.Request(
                searchCategories = de.connect2x.trixnity.clientserverapi.model.server.Search.Request.Categories(
                    roomEvents = de.connect2x.trixnity.clientserverapi.model.server.Search.Request.Categories.RoomEventsCriteria(
                        searchTerm = query,
                        filter = de.connect2x.trixnity.clientserverapi.model.user.Filters.RoomFilter.RoomEventFilter(
                            types = setOf("m.room.message"),
                            limit = limit.toLong()
                        ),
                        keys = setOf("content.body"),
                        orderBy = de.connect2x.trixnity.clientserverapi.model.server.Search.Request.Categories.RoomEventsCriteria.Ordering.RECENT
                    )
                )
            )
        ).getOrThrow()
        val roomEvents = response.searchCategories.roomEvents ?: return emptyList()
        return roomEvents.results.orEmpty().mapNotNull { hit ->
            val event = hit.result as? de.connect2x.trixnity.core.model.events.ClientEvent.RoomEvent.MessageEvent<*>
                ?: return@mapNotNull null
            val content = event.content as? RoomMessageEventContent ?: return@mapNotNull null
            val rId = RoomId(event.roomId.full)
            SearchResultItem(
                eventId = event.id.full,
                roomId = event.roomId.full,
                roomName = c.room.getById(rId).firstOrNull()?.let { room ->
                    room.name?.explicitName
                        ?: room.name?.heroes?.takeIf { it.isNotEmpty() }
                            ?.joinToString(", ") { it.full.substringBefore(":").removePrefix("@") }
                        ?: event.roomId.full
                },
                senderName = hit.context?.profileInfo?.get(event.sender)?.displayName
                    ?: c.resolveSenderName(rId, event.sender),
                body = content.body.stripReplyFallback().take(SEARCH_SNIPPET_MAX),
                timestamp = event.originTimestamp
            )
        }.take(limit)
    }

    /** Previews of links, one request per url; cleared when it grows too large. */
    private val urlPreviewCache = java.util.concurrent.ConcurrentHashMap<String, UrlPreview>()

    override suspend fun getUrlPreview(url: String): UrlPreview? {
        // Privacy: no link leaves the device unless the user turned previews on.
        if (SessionStore.readUrlPreviewsEnabled() != true) return null
        urlPreviewCache[url]?.let { return it }
        val c = client ?: return null
        return runCatching {
            val response = c.api.baseClient.baseClient.get(
                "/_matrix/client/v1/media/preview_url?url=${url.encodeURLParameter()}"
            )
            if (!response.status.isSuccess()) return@runCatching null
            val body = apiJson.parseToJsonElement(response.bodyAsText()).jsonObject
            parseUrlPreview(url, body)?.also { preview ->
                if (urlPreviewCache.size > 128) urlPreviewCache.clear()
                urlPreviewCache[url] = preview
            }
        }.onFailure { logError("UrlPreview", "Could not load the preview of $url", it) }.getOrNull()
    }

    override suspend fun searchPublicRooms(query: String?, limit: Int): List<PublicRoomItem> {
        val c = requireClient()
        val response = c.api.room.getPublicRooms(
            limit = limit.toLong(),
            filter = GetPublicRoomsWithFilter.Request.Filter(
                genericSearchTerm = query?.trim()?.takeIf { it.isNotEmpty() }
            )
        ).getOrThrow()
        return response.chunk.map { it.toPublicRoomItem() }
    }

    override fun getSpacesFlow(): Flow<List<ChatRoom>> = _clientState.flatMapLatest { c ->
        if (c == null) {
            flowOf(emptyList())
        } else {
            c.room.getAll()
                .flattenValues()
                .mapLatest { rooms ->
                    rooms
                        .filter {
                            it.membership == Membership.JOIN && !it.hasBeenReplaced &&
                                it.createEventContent?.type is de.connect2x.trixnity.core.model.events.m.room.CreateEventContent.RoomType.Space
                        }
                        .map { room -> room.toChatRoom(c) }
                }
        }
    }

    override suspend fun getSpaceChildren(spaceId: String): List<PublicRoomItem> {
        val c = requireClient()
        val joined = c.room.getAll().flattenValues().first().associateBy { it.roomId.full }
        val result = linkedMapOf<String, PublicRoomItem>()
        val cursors = mutableSetOf<String>()
        var cursor: String? = null
        do {
            val response = c.api.room.getHierarchy(RoomId(spaceId), from = cursor ?: "", limit = 100, maxDepth = 1).getOrThrow()
            response.rooms.filter { it.roomId.full != spaceId }.forEach { chunk ->
                val stored = joined[chunk.roomId.full]
                val created = stored?.createEventContent
                val roomType = created?.type ?: chunk.roomType
                result[chunk.roomId.full] = chunk.toPublicRoomItem().copy(
                    isSpace = roomType is de.connect2x.trixnity.core.model.events.m.room.CreateEventContent.RoomType.Space,
                    isJoined = stored?.membership == Membership.JOIN,
                    roomTypeKnown = created != null || chunk.roomType != null
                )
            }
            cursor = response.nextBatch
            if (cursor != null) check(cursors.add(cursor!!)) { "Hierarchy pagination returned a repeated cursor" }
        } while (cursor != null)
        return result.values.toList()
    }

    override suspend fun getTurnServers(): List<IceServer> = rtc.getTurnServers()

    // ---- MatrixRTC (group calls) ----

    override suspend fun getRtcMembers(roomId: String): List<RtcMemberInfo> {
        val c = client ?: return emptyList()
        val members = runCatching { rtc.readRtcMembers(rtcApi(c), roomId, c) }
            .onFailure { logError("Rtc", "Could not read the members of the call", it) }
            .getOrDefault(emptyList())
        return members.map { member -> member.toInfo() }
    }

    /**
     * The media keys of the call, as the media layer needs them.
     *
     * The state is republished whenever a key arrives or is replaced, so the
     * media layer can install the new keys without polling.
     */
    override val rtcMediaKeys: Flow<RtcMediaKeyState?> = rtcMediaKeyChanges

    override val rtcNotifications: Flow<RtcNotificationInfo> = _clientState.flatMapLatest { c ->
        if (c == null) {
            flowOf()
        } else {
            c.room.getTimelineEventsFromNowOn().mapNotNull { event ->
                // The typed content tells a notification from any other event.
                val content = event.content?.getOrNull() as? RtcNotificationEventContent
                    ?: return@mapNotNull null
                RtcNotificationInfo(
                    roomId = event.event.roomId.full,
                    eventId = event.event.id.full,
                    senderUserId = event.event.sender.full,
                    intent = content.intent,
                    lifetimeMs = content.lifetime,
                )
            }
        }
    }

    override fun getRtcMembersFlow(roomId: String): Flow<List<RtcMemberInfo>> = _clientState.flatMapLatest { c ->
        if (c == null) {
            flowOf(emptyList())
        } else {
            // A membership event in the timeline means that the session changed; the
            // ticker is the safety net for the events that never reach the timeline.
            val fromTimeline = c.room.getTimelineEventsFromNowOn()
                .filter { it.roomId.full == roomId }
                .map { roomId }
                .onStart { emit(roomId) }
            val ticker = flow {
                while (true) {
                    emit(roomId)
                    delay(RTC_MEMBERS_POLL_MS)
                }
            }
            merge(fromTimeline, ticker)
                // A failing read (no call in the room, a refused request) must not
                // break the chat: the banner simply shows no participants.
                .map { roomId ->
                    runCatching { rtc.readRtcMembers(rtcApi(c), roomId, c).map { member -> member.toInfo() } }
                        .onFailure { logError("Rtc", "Could not read the members of the call", it) }
                        .getOrDefault(emptyList())
                }

                .flowOn(Dispatchers.IO)
        }
    }

    override suspend fun getRtcTransport(): RtcTransportInfo? {
        val c = client ?: return null
        val transport = runCatching { MatrixRtcSession.preferredTransport(rtcApi(c).transports()) }
            .onFailure { logError("Rtc", "Could not read the transports of the homeserver", it) }
            .getOrNull()
        return transport?.let { RtcTransportInfo(it.type, it.livekitServiceUrl, it.url, it.serverName) }
    }

    override suspend fun joinRtcSession(
        roomId: String,
        intent: RtcCallIntent,
        notificationType: String?,
    ): Result<RtcSessionAccess> = runCatching {
        val c = requireClient()
        val api = rtcApi(c)
        val transport = rtc.resolveRtcTransport(api, roomId, c)
            ?: error("The homeserver offers no LiveKit transport for MatrixRTC sessions")
        val deviceId = c.deviceId
        // MSC4143 members are named by a random id; the legacy state event keeps
        // `user:device`. The SFU token uses the same id as the sticky event, so
        // that the participant can be mapped back to its membership.
        val stickySupported = runCatching { api.supportsStickyEvents() }.getOrDefault(false)
        val stickyMemberId = if (stickySupported) randomMemberId() else null
        val memberId = stickyMemberId ?: "${c.userId.full}:$deviceId"
        val access = when {
            !transport.url.isNullOrBlank() -> {
                // MSC4195: the homeserver asks the LiveKit server for the token.
                val jwt = api.livekitToken(transport.url, transport.serverName, roomId, SLOT_ID_ROOM, memberId)
                RtcSessionAccess(transport.url, jwt, memberId)
            }
            !transport.livekitServiceUrl.isNullOrBlank() -> {
                // The legacy flow: the focus service mints the token for our OpenID token.
                val openId = api.openIdToken(c.userId.full)
                val token = api.jwtServiceToken(transport.livekitServiceUrl, roomId, deviceId, openId)
                RtcSessionAccess(token.url, token.jwt, memberId)
            }
            else -> error("The transport of the homeserver has no address")
        }
        // Our membership tells the other members that we are there.
        val manager = MatrixRtcSessionManager(
            api = api,
            roomId = roomId,
            userId = c.userId.full,
            deviceId = deviceId,
            roomVersion = roomVersionOf(c, roomId),
            log = { message, problem -> logError("Rtc", message, problem) },
            encryptSticky = { content ->
                val rId = RoomId(roomId)
                val room = requireJoinedRoom(c, rId)
                if (!room.encrypted) {
                    EVENT_STICKY_MEMBER to content
                } else {
                    // The membership content of an encrypted room must not go out in
                    // the clear: the sticky key and transports are metadata too.
                    val encrypted = c.roomEventEncryptionServices
                        .encrypt(StickyMemberEventContent(content), rId)
                        ?.getOrThrow()
                        ?: error("The room encryption service does not support this event")
                    val serializer = c.api.eventContentSerializerMappings.message.contentSerializer(encrypted)
                    "m.room.encrypted" to c.api.json.encodeToJsonElement(serializer, encrypted).jsonObject
                }
            },
        )
        rtcKeepAliveJob?.cancel()
        rtcKeepAliveJob = null
        rtcExpiryRefreshJob?.cancel()
        rtcExpiryRefreshJob = null
        rtcSession?.let { previous -> runCatching { previous.leave() } }
        manager.join(rtc.publishedTransport(transport), intent.eventValue, stickyMemberId = stickyMemberId)
        rtcSession = manager
        rtcSessionRoomId = roomId
        // A call in a personal chat rings; a call in a room only shows a notification.
        val direct = runCatching { getRoomInfo(roomId)?.isDirect == true }.getOrDefault(false)
        rtcNotificationType = notificationType ?: if (direct) "ring" else "notification"
        rtcKeepAliveJob = manager.startKeepingAlive(repositoryScope)
        rtcExpiryRefreshJob = manager.startExpiryRefresh(repositoryScope)
        // The media keys travel as Olm-encrypted to-device events (MSC4143).
        startMediaKeyExchange(roomId, c, memberId)
        // The first member of a call tells the others about it.
        val others = rtc.readRtcMembers(api, roomId, c)
            .filter { it.userId != c.userId.full || it.deviceId != deviceId }
        manager.sendNotificationIfFirst(others, notificationType)
        access
    }.onFailure { logError("Rtc", "Could not join the call", it) }

    /**
     * Starts the media key exchange of the call (MSC4143 over MSC4195).
     *
     * Our key is generated and published to the other members, and the keys they
     * publish are collected here. The keys travel Olm-encrypted: a key in the
     * clear is not a key.
     */
    private suspend fun startMediaKeyExchange(roomId: String, c: MatrixClient, memberId: String) {
        stopMediaKeyExchange()
        val coordinator = RtcMediaKeyCoordinator(
            roomId = roomId,
            userId = c.userId.full,
            deviceId = c.deviceId,
            memberId = memberId,
            transport = TrixnityRtcKeyTransport(c),
        )
        rtcMediaKeyCoordinator = coordinator
        // Only the keys that arrived Olm-encrypted are reported here.
        val transport = TrixnityRtcKeyTransport(c)
        rtcMediaKeyUnsubscribe = transport.subscribe { message, senderUserId ->
            if (coordinator.onKeyReceived(message, senderUserId)) {
                publishMediaKeys(coordinator)
            }
        }
        val members = rtc.readRtcMembers(rtcApi(c), roomId, c)
            .map { member ->
                RtcKeyMember(
                    userId = member.userId,
                    deviceId = member.deviceId,
                    memberId = member.memberId,
                    isStickyMember = member.isSticky,
                )
            }
        coordinator.start(members)
        publishMediaKeys(coordinator)
        // A member that leaves makes the key rotate; a member that joins gets it.
        rtcMediaKeyJob = repositoryScope.launch {
            getRtcMembersFlow(roomId).collect { list ->
                // The exchange may have ended while the members were read.
                if (rtcMediaKeyCoordinator !== coordinator) return@collect
                runCatching {
                    coordinator.onMembersChanged(
                        list.map { member ->
                            RtcKeyMember(
                                userId = member.userId,
                                deviceId = member.deviceId,
                                memberId = member.memberId,
                                isStickyMember = member.isSticky,
                            )
                        },
                    )
                }.onFailure { logError("Rtc", "Could not rotate the media key", it) }
                publishMediaKeys(coordinator)
            }
        }
    }

    /** Publishes the state of the media keys to the media layer. */
    private fun publishMediaKeys(coordinator: RtcMediaKeyCoordinator) {
        if (rtcMediaKeyCoordinator !== coordinator) return
        rtcMediaKeyChanges.value = coordinator.state
    }

    /** Ends the media key exchange of the call. */
    private fun stopMediaKeyExchange() {
        rtcMediaKeyUnsubscribe?.invoke()
        rtcMediaKeyUnsubscribe = null
        rtcMediaKeyJob?.cancel()
        rtcMediaKeyJob = null
        rtcMediaKeyCoordinator = null
        rtcMediaKeyChanges.value = null
    }

    override suspend fun leaveRtcSession(roomId: String) {
        val session = rtcSession
        if (rtcSessionRoomId != null && rtcSessionRoomId != roomId) return
        rtcKeepAliveJob?.cancel()
        rtcKeepAliveJob = null
        rtcExpiryRefreshJob?.cancel()
        rtcExpiryRefreshJob = null
        stopMediaKeyExchange()
        if (session == null) return
        rtcSession = null
        rtcSessionRoomId = null
        rtcNotificationType = null
        runCatching { session.leave() }.onFailure { logError("Rtc", "Could not leave the call", it) }
    }

    override suspend fun sendRtcNotification(roomId: String): Result<String> = runCatching {
        val session = rtcSession ?: error("We are not in a call")
        val c = requireClient()
        val others = rtc.readRtcMembers(rtcApi(c), roomId, c)
            .filter { it.userId != c.userId.full || it.deviceId != c.deviceId }
        session.sendNotificationIfFirst(others, rtcNotificationType)
            ?: error("The notification could not be sent")
    }.onFailure { logError("Rtc", "Could not send the notification of the call", it) }

    override suspend fun declineRtcCall(roomId: String, notificationEventId: String): Result<Unit> = runCatching {
        val c = requireClient()
        rtcApi(c).sendRoomEvent(roomId, EVENT_DECLINE, rtcTxnId(), declineContent(notificationEventId))
        Unit
    }.onFailure { logError("Rtc", "Could not decline the call", it) }

    /** The requests of a MatrixRTC session, for the running account. */
    private suspend fun rtcApi(c: MatrixClient): MatrixRtcApi = rtc.api(c)

    override suspend fun initialize() = lifecycleMutex.withLock {
        if (!accountsReady) initializeAccountsLocked()
    }

    /** Migrates the pre-multi-account layout (idempotent) and restores the active account. */
    private suspend fun initializeAccountsLocked() {
        // Directories of accounts whose removal was pending are deleted before anything opens them.
        runCatching { AccountStorage.retryPendingDeletions() }
            .onFailure { logError("Accounts", "Pending account deletions could not be retried", it) }
        val snapshot = try {
            AccountsDisk.ensureMigrated()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (t: Throwable) {
            // Nothing usable was read. Stay signed out and retry on the next start rather
            // than letting a login orphan the data that could not be moved.
            logError("MatrixRepository", "Account migration failed", t)
            _connectionState.value = ConnectionState.Disconnected(ACCOUNT_DATA_UNREADABLE)
            return
        }
        accountsReady = true
        activateLocked(snapshot)
    }

    /**
     * HTTP client and modules of a client acting for an account. The [scope] is what allows
     * the client to be stopped and its store released later; it comes from
     * [withClientScope], which also stops it when the client is never built.
     */
    private suspend fun clientConfiguration(
        scope: ClientScope,
    ): de.connect2x.trixnity.client.MatrixClientConfiguration.() -> Unit {
        val proxy = runCatching { SessionStore.readProxySettings() }.getOrNull()
        return {
            httpClientEngine = scope.httpEngine(proxy)
            // The SDK owns refresh/retry. The repository observes loginState only after
            // that flow has finished, rather than logging out on the first 401 response.
            httpClientConfig = createProxyHttpClientConfig()
            modulesFactories = createTrixnityDefaultModuleFactories() + listOf<ModuleFactory>(
                { com.matrix.messenger.data.bridge.createCustomEventContentSerializerMappingsModule() },
                { createPreservingRootStoreModule() },
                { scope.koinModule },
            )
        }
    }

    /** Creates a client with the Room repository, in-memory media cache and vodozemac. */
    private suspend fun createAccountClient(
        scope: ClientScope,
        accountId: String,
        authProviderData: MatrixClientAuthProviderData?,
    ): MatrixClient = MatrixClient.create(
        repositoriesModule = createTrixnityRepositoriesModule(AccountStorage.storeDirectory(accountId)),
        mediaStoreModule = MediaStoreModule.inMemory(),
        cryptoDriverModule = CryptoDriverModule.vodozemac(),
        authProviderData = authProviderData,
        coroutineContext = scope.coroutineContext,
        configuration = clientConfiguration(scope),
    ).getOrThrow()

    private fun classicAuth(account: StoredAccount): MatrixClientAuthProviderData =
        MatrixClientAuthProviderData.classic(
            baseUrl = Url(account.homeServer),
            accessToken = account.accessToken,
            accessTokenExpiresInMs = account.accessTokenExpiresInMs,
            refreshToken = account.refreshToken,
        )

    /** Restores the client of the active account from its own store; offline when the store is usable. */
    private suspend fun activateLocked(snapshot: AccountsSnapshot) {
        val account = snapshot.activeAccount
        if (account == null) {
            _connectionState.value = ConnectionState.Disconnected("No active session")
            return
        }
        if (account.id in quarantinedAccountIds) {
            _connectionState.value = ConnectionState.Disconnected(ACCOUNT_DATA_UNREADABLE)
            return
        }
        _connectionState.value = ConnectionState.Connecting
        val storeDirectory = AccountStorage.storeDirectory(account.id)
        val databaseExists = pathExists(joinPath(storeDirectory, "trixnity.db"))
        if (!databaseExists) {
            // Realm cannot be read by Room and crypto state is deliberately not migrated.
            // Reusing the old token here would create new keys under the old device id instead
            // of the clean re-authentication required by the 2.0 migration.
            val updated = AccountRegistry.markNeedsAuth(account.id)
            if (updated.activeAccount != null) {
                activateLocked(updated)
            } else {
                _connectionState.value = ConnectionState.Disconnected(currentStrings.accountSessionExpiredLong)
            }
            return
        }
        // An existing Room store already contains its authentication and can be opened offline.
        // The token is only a fallback for a store whose previous initialization was interrupted.
        val authAttempts = listOf<MatrixClientAuthProviderData?>(null, classicAuth(account))
        var lastFailure: Throwable? = null
        for (auth in authAttempts) {
            try {
                val restored = withClientScope { scope ->
                    createAccountClient(scope, account.id, auth)
                } ?: error("Restore returned no client")
                try {
                    attachClient(restored, account)
                    return
                } catch (t: Throwable) {
                    // A second attempt is allowed only after the rejected scope is confirmed stopped.
                    val released = withContext(NonCancellable) {
                        runCatching {
                            if (client === restored) detachClient() else releaseClient(restored)
                        }
                    }
                    if (!released.exceptionOrNull().isReleaseConfirmed()) {
                        quarantinedAccountIds += account.id
                        val failure = released.exceptionOrNull()
                        logError("MatrixRepository", "The failed client could not be released", failure)
                        if (t is CancellationException) throw t
                        _connectionState.value = ConnectionState.Disconnected(ACCOUNT_DATA_UNREADABLE)
                        return
                    }
                    throw t
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (t: ClientScopeNotStoppedException) {
                quarantinedAccountIds += account.id
                lastFailure = t
                logError("MatrixRepository", "Session restore scope did not stop", t)
                _connectionState.value = ConnectionState.Disconnected(ACCOUNT_DATA_UNREADABLE)
                return
            } catch (t: Throwable) {
                lastFailure = t
                logError("MatrixRepository", "Session restore attempt failed", t)
            }
        }
        // Keep the session: the next app start will retry (e.g. when back online).
        _connectionState.value = ConnectionState.Disconnected(
            currentStrings.withDetail(currentStrings.failedToRestoreSessionPrefix, lastFailure?.message)
        )
    }

    override suspend fun login(homeServer: String, username: String, password: String): LoginResult =
        lifecycleMutex.withLock {
            val url = normalizeHomeServer(homeServer)
            signInLocked(url, currentStrings.loginErrorTitle, "Password login") { accountId ->
                withClientScope { scope ->
                    val proxy = runCatching { SessionStore.readProxySettings() }.getOrNull()
                    val auth = MatrixClientAuthProviderData.classicLoginWithPassword(
                        baseUrl = Url(url),
                        identifier = IdentifierType.User(username),
                        password = password,
                        initialDeviceDisplayName = "MatrixTalk · ${com.matrix.messenger.platform.platformLabel()}",
                        refreshToken = true,
                        httpClientEngine = scope.httpEngine(proxy),
                        httpClientConfig = createProxyHttpClientConfig(),
                    ).getOrThrow()
                    createAccountClient(scope, accountId, auth)
                } ?: error("Sign-in returned no client")
            }
        }

    override suspend fun loginWithToken(homeServer: String, userId: String, accessToken: String): LoginResult =
        lifecycleMutex.withLock {
            val url = normalizeHomeServer(homeServer)
            signInLocked(url, currentStrings.loginTokenErrorTitle, "Token login") { accountId ->
                withClientScope { scope ->
                    val auth = MatrixClientAuthProviderData.classic(
                        baseUrl = Url(url),
                        accessToken = accessToken,
                    )
                    createAccountClient(scope, accountId, auth)
                } ?: error("Sign-in returned no client")
            }
        }

    override suspend fun loginWithSso(homeServer: String, loginToken: String): LoginResult =
        lifecycleMutex.withLock {
            val url = normalizeHomeServer(homeServer)
            signInLocked(url, currentStrings.loginSsoErrorTitle, "SSO login") { accountId ->
                withClientScope { scope ->
                    val proxy = runCatching { SessionStore.readProxySettings() }.getOrNull()
                    val auth = MatrixClientAuthProviderData.classicLoginWithToken(
                        baseUrl = Url(url),
                        token = loginToken,
                        initialDeviceDisplayName = "MatrixTalk · ${com.matrix.messenger.platform.platformLabel()}",
                        refreshToken = true,
                        httpClientEngine = scope.httpEngine(proxy),
                        httpClientConfig = createProxyHttpClientConfig(),
                    ).getOrThrow()
                    createAccountClient(scope, accountId, auth)
                } ?: error("SSO sign-in returned no client")
            }
        }

    /**
     * A sign-in always starts in a fresh account directory, so the stores of known
     * accounts are never reused for another session. The running client is replaced
     * only once the new one exists.
     */
    private suspend fun signInLocked(
        url: String,
        errorText: String,
        logTag: String,
        createClient: suspend (accountId: String) -> MatrixClient,
    ): LoginResult {
        if (!accountsReady) {
            initializeAccountsLocked()
            if (!accountsReady) {
                return LoginResult.Error(ACCOUNT_DATA_UNREADABLE)
            }
        }
        val accountId = AccountRegistryStore.newAccountId()
        if (client == null) _connectionState.value = ConnectionState.Connecting
        val signedIn = try {
            createClient(accountId)
        } catch (cancelled: CancellationException) {
            // withClientScope closed the scope before it rethrew, so the directory is free.
            withContext(NonCancellable) { deleteAccountData(accountId) }
            throw cancelled
        } catch (e: Exception) {
            logError("MatrixRepository", "$logTag failed", e)
            if (e is ClientScopeNotStoppedException) {
                // The client may still hold its database: quarantine it and retry removal later.
                quarantinedAccountIds += accountId
                AccountStorage.deferAccountDataDeletion(accountId)
            } else {
                deleteAccountData(accountId)
            }
            publishConnectionState(e.message ?: "Login failed")
            return LoginResult.Error(e.message ?: errorText)
        }
        var previousSnapshot: AccountsSnapshot? = null
        var previousClientState = if (client == null) ClientReleaseState.STOPPED else ClientReleaseState.RUNNING
        val replacedAccount = try {
            previousSnapshot = AccountRegistry.read()
            previousSnapshot?.activeAccountId?.let {
                if (it in quarantinedAccountIds) previousClientState = ClientReleaseState.UNKNOWN
            }
            adoptSignedInClient(signedIn, accountId, url) { previousClientState = it }
        } catch (cancelled: CancellationException) {
            cleanUpFailedSignIn(signedIn, accountId, previousSnapshot, previousClientState)
            throw cancelled
        } catch (e: Exception) {
            cleanUpFailedSignIn(signedIn, accountId, previousSnapshot, previousClientState)
            logError("MatrixRepository", "Signed-in client could not be adopted", e)
            publishConnectionState(e.message ?: "Login failed")
            return LoginResult.Error(e.message ?: errorText)
        }
        // Successful attachment is the commit point. Replacement deletion happens outside
        // the rollback catches: later cancellation/failure must never resurrect deleted keys.
        withContext(NonCancellable) {
            replacedAccount?.let {
                if (it.id in quarantinedAccountIds) {
                    // A live scope may remain from an earlier failure: delete only after process restart.
                    AccountStorage.deferAccountDataDeletion(it.id)
                } else {
                    deleteAccountData(it.id)
                }
            }
        }
        currentCoroutineContext().ensureActive()
        return LoginResult.Success(signedIn.userId.full)
    }

    /** Releases a rejected sign-in and restores the previous account only when both scopes are stopped. */
    private suspend fun cleanUpFailedSignIn(
        signedIn: MatrixClient,
        accountId: String,
        previousSnapshot: AccountsSnapshot?,
        previousClientState: ClientReleaseState,
    ) = withContext(NonCancellable) {
        val released = runCatching {
            if (client === signedIn) detachClient() else releaseClient(signedIn)
        }
        val releaseFailure = released.exceptionOrNull()
        val newClientState = if (releaseFailure.isReleaseConfirmed()) {
            ClientReleaseState.STOPPED
        } else {
            ClientReleaseState.UNKNOWN
        }
        if (releaseFailure != null) {
            logError("MatrixRepository", "The rejected client cleanup reported an error", releaseFailure)
        }
        if (newClientState == ClientReleaseState.UNKNOWN) quarantinedAccountIds += accountId
        if (previousClientState == ClientReleaseState.UNKNOWN) {
            previousSnapshot?.activeAccountId?.let { quarantinedAccountIds += it }
        }
        val mayDelete = newClientState == ClientReleaseState.STOPPED
        if (client == null) {
            _connectionState.value = ConnectionState.Disconnected(currentStrings.syncStopped)
        } else {
            publishConnectionState()
        }
        if (previousSnapshot == null) {
            // The registry could not be read, so adoption never changed it and the new ID is unreferenced.
            if (mayDelete) deleteAccountData(accountId) else AccountStorage.deferAccountDataDeletion(accountId)
            return@withContext
        }
        val restored = runCatching { AccountRegistry.restoreSnapshot(previousSnapshot) }
            .onFailure { logError("Accounts", "Could not roll back a failed sign-in", it) }
            .getOrNull()
        if (restored == null) {
            // Keep both registry entry and directory: a pending deletion here would recreate
            // the missing-database state on the next start. The quarantine still prevents reopen.
            return@withContext
        }
        // The new ID is no longer referenced by the restored registry, so deferred deletion is safe.
        if (mayDelete) deleteAccountData(accountId) else AccountStorage.deferAccountDataDeletion(accountId)
        if (previousClientState == ClientReleaseState.STOPPED && newClientState == ClientReleaseState.STOPPED &&
            client == null && restored.activeAccount != null
        ) {
            runCatching { activateLocked(restored) }
                .onFailure {
                    restored.activeAccountId?.let { quarantinedAccountIds += it }
                    logError("MatrixRepository", "Could not restore the previous account", it)
                }
        }
    }

    /** Connection state of the running client, or "disconnected: [fallback]" when there is none. */
    private fun publishConnectionState(fallback: String = "Not connected") {
        _connectionState.value = client?.let { connectionStateOf(it.syncState.value) }
            ?: ConnectionState.Disconnected(fallback)
    }

    private fun connectionStateOf(state: SyncState): ConnectionState = when (state) {
        SyncState.INITIAL_SYNC, SyncState.STARTED -> ConnectionState.Connecting
        SyncState.RUNNING -> ConnectionState.Connected
        SyncState.ERROR -> ConnectionState.Disconnected(currentStrings.syncError)
        SyncState.TIMEOUT -> ConnectionState.Connected
        SyncState.STOPPED -> ConnectionState.Disconnected(currentStrings.syncStopped)
    }

    /** The signed-in client becomes active; returns the replaced account for post-commit deletion. */
    private suspend fun adoptSignedInClient(
        c: MatrixClient,
        accountId: String,
        url: String,
        onPreviousDetach: (ClientReleaseState) -> Unit,
    ): StoredAccount? {
        val auth = c.classicAuthProviderData()
        val account = StoredAccount(
            id = accountId,
            userId = c.userId.full,
            deviceId = c.deviceId,
            homeServer = url,
            accessToken = auth?.accessToken.orEmpty(),
            refreshToken = auth?.refreshToken,
            accessTokenExpiresInMs = auth?.accessTokenExpiresInMs,
            displayName = c.profileDisplayName(),
            avatarUrl = c.profileAvatarUrl(),
        )
        val existing = AccountRegistry.read().accounts.firstOrNull {
            it.userId == account.userId && it.id != accountId
        }
        check(existing == null || existing.id !in quarantinedAccountIds) { ACCOUNT_DATA_UNREADABLE }
        val upsert = AccountRegistry.upsert(account, makeActive = true)
        try {
            detachClient()
            onPreviousDetach(ClientReleaseState.STOPPED)
        } catch (t: Throwable) {
            val state = if (t.isReleaseConfirmed()) {
                ClientReleaseState.STOPPED
            } else {
                ClientReleaseState.UNKNOWN
            }
            onPreviousDetach(state)
            throw t
        }
        attachClient(c, account)
        // Returning from attachClient is the commit point. The caller deletes replaced
        // data only afterwards and never rolls the registry back from that point on.
        return upsert.replaced
    }

    override suspend fun switchAccount(accountId: String) {
        lifecycleMutex.withLock {
            if (accountId == activeAccount?.id) return@withLock
            val target = AccountRegistry.read().account(accountId) ?: error(currentStrings.accountNotFound)
            check(!target.needsAuth) { currentStrings.accountSessionExpiredLong }
            check(target.id !in quarantinedAccountIds) { ACCOUNT_DATA_UNREADABLE }
            activeAccount?.let { rememberUnread(it, client) }
            detachClient()
            // If the choice cannot be persisted, keep the previous account running.
            val snapshot = runCatching { AccountRegistry.setActive(accountId) }
                .getOrElse { AccountRegistry.read() }
            activateLocked(snapshot)
        }
    }

    override suspend fun activeHomeServer(): String? = activeAccount?.homeServer

    override suspend fun logout() {
        lifecycleMutex.withLock {
            val account = activeAccount ?: return@withLock
            forgetPushAccount(account)
            val c = requireClient()
            // Logout revokes the token, so end calls/broadcasts while it is still valid.
            stopAccountActivity()
            val result = c.logout()
            if (result.isFailure) {
                // The token is still valid: stay signed in and keep syncing.
                c.startSync()
                reconcilePushRegistration()
                result.getOrThrow()
            }
            finishSignOut(account.id)
            com.matrix.messenger.ui.settings.AppLockManager.resetAfterLogout()
            if (activeAccount == null) {
                _connectionState.value = ConnectionState.Disconnected("Logged out")
            } else {
                publishConnectionState()
            }
            reconcilePushRegistration()
        }
    }

    override suspend fun removeAccount(accountId: String) {
        lifecycleMutex.withLock {
            val account = AccountRegistry.read().account(accountId) ?: error(currentStrings.accountNotFound)
            check(accountId != activeAccount?.id) { currentStrings.accountActiveUseLogout }
            check(accountId !in quarantinedAccountIds) { ACCOUNT_DATA_UNREADABLE }
            // The pusher needs a valid token: forget it before the session is revoked.
            forgetPushAccount(account)
            if (!account.needsAuth) {
                revokeSession(account)
                // If local deletion fails, this durable needsAuth entry is the pending removal.
                AccountRegistry.markNeedsAuth(accountId)
            }
            check(deleteAccountData(accountId)) { currentStrings.accountDataDeleteFailed }
            AccountRegistry.remove(accountId)
            reconcilePushRegistration()
        }
    }

    /** A half-deleted directory still holds room keys: report it and keep the entry for retry. */
    private suspend fun deleteAccountData(accountId: String): Boolean {
        val deleted = AccountStorage.deleteAccountData(accountId)
        if (!deleted) {
            logError("Accounts", "Local data of an account was not removed completely", null)
        }
        return deleted
    }

    /** Shared tail of every sign-out: drop the client, then remove registry entry and files. */
    private suspend fun finishSignOut(accountId: String) {
        detachClient()
        val signedOut = AccountRegistry.markNeedsAuth(accountId)
        val deleted = deleteAccountData(accountId)
        val snapshot = if (deleted) AccountRegistry.remove(accountId) else signedOut
        if (!deleted) {
            // The needsAuth entry remains visible and removeAccount can retry the deletion.
            _accountNotices.tryEmit(currentStrings.accountDataDeleteFailed)
        }
        if (snapshot.activeAccount != null) activateLocked(snapshot)
    }

    /** POST /logout with the account's own token; an already revoked session counts as success. */
    private suspend fun revokeSession(account: StoredAccount) {
        var response = logoutRequest(account)
        if (response.status.isSuccess()) return
        if (response.status != HttpStatusCode.Unauthorized) {
            error(currentStrings.serverDidNotEndSession(response.status.value))
        }
        val body = response.bodyAsText()
        val stored = AccountRegistry.read().account(account.id) ?: account
        if (!stored.refreshToken.isNullOrBlank()) {
            // The access token expired, but the session may still be alive: refresh it,
            // store the rotated credentials and end the session with the new token.
            if (!refreshAccountSession(stored)) return
            response = logoutRequest(account)
            if (response.status.isSuccess()) return
            // A fresh refresh token may still exist. A second 401 is not proof of
            // revocation; fail conservatively and let a later attempt retry refresh/logout.
            error(currentStrings.serverDidNotEndSession(response.status.value))
        }
        // Only a non-refreshable M_UNKNOWN_TOKEN proves that the session is already
        // revoked. A soft logout must not delete a still-valid session locally.
        if (unknownTokenProvesRevoked(body, false)) return
        error(currentStrings.serverDidNotEndSession(response.status.value))
    }

    /** Ends the session of [account] with its current access token. */
    private suspend fun logoutRequest(account: StoredAccount): HttpResponse =
        authenticatedRequest(account) { http, base, token ->
            http.post("$base/_matrix/client/v3/logout") {
                bearerAuth(token)
            }
        }

    /**
     * Refreshes the classic session of [account] and stores the rotated credentials.
     * False means that the session is already gone and needs no logout request.
     */
    private suspend fun refreshAccountSession(account: StoredAccount): Boolean {
        val refreshToken = account.refreshToken ?: error(currentStrings.accountSessionExpiredLong)
        val proxy = runCatching { SessionStore.readProxySettings() }.getOrNull()
        val http = createProxyHttpClientFactory(proxy).invoke { }
        val response = try {
            http.post("${account.homeServer.trimEnd('/')}/_matrix/client/v3/refresh") {
                contentType(ContentType.Application.Json)
                setBody(apiJson.encodeToString(Refresh.Request.serializer(), Refresh.Request(refreshToken)))
            }
        } finally {
            http.close()
        }
        if (!response.status.isSuccess()) {
            if (response.status == HttpStatusCode.Unauthorized &&
                unknownTokenProvesRevoked(response.bodyAsText(), false)
            ) return false
            error(currentStrings.serverDidNotEndSession(response.status.value))
        }
        val refreshed = apiJson.decodeFromString(Refresh.Response.serializer(), response.bodyAsText())
        AccountRegistry.update(account.id) {
            it.copy(
                accessToken = refreshed.accessToken,
                refreshToken = refreshed.refreshToken ?: refreshToken,
                accessTokenExpiresInMs = refreshed.accessTokenExpiresInMs,
            )
        }
        return true
    }

    /** Authenticated request on the homeserver of [account]; no client is needed or touched. */
    private suspend fun <T> authenticatedRequest(
        account: StoredAccount,
        block: suspend (http: HttpClient, baseUrl: String, accessToken: String) -> T,
    ): T {
        val running = client
        if (activeAccount?.id == account.id && running != null) {
            check(syncStoredAccount(account, running)) { ACCOUNT_DATA_UNREADABLE }
        }
        val current = AccountRegistry.read().account(account.id) ?: account
        val proxy = runCatching { SessionStore.readProxySettings() }.getOrNull()
        // A rejected token here only concerns [account]; the active one must not be signed out.
        val http: HttpClient = createProxyHttpClientFactory(proxy).invoke { }
        return try {
            block(http, current.homeServer.trimEnd('/'), current.accessToken)
        } finally {
            http.close()
        }
    }

    override suspend fun setHttpPusherForAccount(
        accountId: String, pushKey: String, gatewayUrl: String, appId: String, deviceDisplayName: String,
    ): Result<Unit> = pusherRequestFor(
        accountId, httpPusherRequest(pushKey = pushKey, gatewayUrl = gatewayUrl, appId = appId,
            deviceDisplayName = deviceDisplayName)
    )

    override suspend fun removeHttpPusherForAccount(accountId: String, pushKey: String, appId: String): Result<Unit> =
        pusherRequestFor(
            accountId, httpPusherRequest(pushKey = pushKey, gatewayUrl = "", appId = appId,
                deviceDisplayName = "", remove = true)
        )

    private suspend fun pusherRequestFor(accountId: String, request: SetPushers.Request): Result<Unit> {
        val account = AccountRegistry.read().account(accountId)
            ?: return Result.failure(IllegalStateException(currentStrings.accountNotFound))
        if (account.needsAuth || account.accessToken.isBlank()) {
            return Result.failure(IllegalStateException(currentStrings.accountSessionExpired))
        }
        return try {
            // "kind" absent means deletion on every server; an explicit null is not equally safe.
            val element = apiJson.encodeToJsonElement(SetPushers.Request.serializer(), request).jsonObject
            val body = if (request.kind == null) JsonObject(element - "kind") else element
            val response = authenticatedRequest(account) { http, base, token ->
                http.post("$base/_matrix/client/v3/pushers/set") {
                    contentType(ContentType.Application.Json)
                    bearerAuth(token)
                    setBody(body.toString())
                }
            }
            if (response.status.isSuccess()) Result.success(Unit)
            else Result.failure(IllegalStateException("Pusher request failed (${response.status.value})"))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * The homeserver rejected the token of the active account. Its entry stays in the
     * registry as signed out (local data kept); another account takes over if there is one.
     */
    private suspend fun forceLogout(reason: String, expectedClient: MatrixClient) {
        logError("MatrixRepository", "Forcing logout: $reason")
        lifecycleMutex.withLock {
            // A cancelled collector may resume after an intentional logout/account switch.
            if (client !== expectedClient) return@withLock
            val account = activeAccount
            detachClient()
            val snapshot = account?.let { AccountRegistry.markNeedsAuth(it.id) } ?: AccountRegistry.read()
            if (snapshot.activeAccount != null) {
                activateLocked(snapshot)
                _accountNotices.tryEmit(
                    currentStrings.sessionExpiredForUser(account?.userId ?: "")
                )
            } else {
                _connectionState.value = ConnectionState.Disconnected(reason)
            }
        }
    }

    override fun getRoomsFlow(): Flow<List<ChatRoom>> =
        roomsFlowInternal().onEach { rooms -> runCatching { applyDefaultLevelForNewRooms(rooms) } }

    private fun roomsFlowInternal(): Flow<List<ChatRoom>> = _clientState.flatMapLatest { c ->
        if (c == null) {
            flowOf(emptyList())
        } else {
            c.room.getAll()
                .flattenValues()
                .mapLatest { rooms ->
                    rooms
                        .filter { it.membership == Membership.JOIN && !it.hasBeenReplaced }
                        .map { room -> room.toChatRoom(c) }
                }
        }
    }

    override fun getInvitesFlow(): Flow<List<ChatRoom>> = _clientState.flatMapLatest { c ->
        if (c == null) {
            flowOf(emptyList())
        } else {
            c.room.getAll()
                .flattenValues()
                .mapLatest { rooms ->
                    rooms
                        .filter { it.membership == Membership.INVITE && !it.hasBeenReplaced }
                        .map { room -> room.toChatRoom(c) }
                }
        }
    }

    override suspend fun searchUsers(query: String): List<MatrixUser> {
        val c = requireClient()
        val request = apiJson.encodeToString(UserDirectorySearchRequest(query.trim()))
        val response = c.api.baseClient.baseClient.post(
            "/_matrix/client/v3/user_directory/search"
        ) {
            contentType(ContentType.Application.Json)
            setBody(request)
        }.bodyAsText()
        return apiJson.decodeFromString<UserDirectorySearchResponse>(response).results.map { user ->
            MatrixUser(
                userId = user.user_id,
                displayName = user.display_name,
                // Coil can only load resolved https urls, not raw mxc://
                avatarUrl = user.avatar_url
            )
        }
    }

    override fun getMessagesFlow(roomId: String): Flow<List<Message>> = _clientState.flatMapLatest { c ->
        if (c == null) {
            flowOf(emptyList())
        } else {
            val rId = RoomId(roomId)
            c.room.getLastTimelineEvents(rId)
                .toFlowList(pageSizeFor(roomId))
                .mapLatest { eventFlows ->
                    historyHasMore.getOrPut(roomId) { MutableStateFlow(false) }.value = eventFlows.size >= pageSizeFor(roomId).value
                    if (eventFlows.isEmpty()) {
                        flowOf(emptyList())
                    } else {
                        combine(eventFlows) { events -> events.toList() }
                            .mapLatest { events ->
                                val reactions = aggregateReactions(events)
                                val polls = aggregatePolls(events, c.userId)
                                events.mapNotNull { it.toMessageOrNull(c) }
                                    .map { message ->
                                        val entry = reactions[message.eventId]
                                        val pollEnded = polls[message.eventId]?.ended == true
                                        val withReactions = if (entry.isNullOrEmpty()) message
                                        else message.copy(
                                            reactions = entry.mapValues { it.value.first },
                                            myReactions = entry.filterValues { it.second.contains(c.userId.full) }.keys
                                        )
                                        val pollSummary = polls[message.eventId]
                                        if (pollSummary != null) {
                                            withReactions.copy(
                                                pollVotes = pollSummary.votes,
                                                pollTotalVoters = pollSummary.totalVoters,
                                                pollMyAnswers = pollSummary.myAnswers,
                                                pollEnded = pollEnded
                                            )
                                        } else withReactions.copy(pollEnded = pollEnded)
                                    }
                            }
                    }
                }
                .flatMapLatest { it }
        }
    }

    override suspend fun loadEarlierMessages(roomId: String) {
        pageSizeFor(roomId).value += MESSAGE_PAGE_SIZE
    }

    private val historyHasMore = mutableMapOf<String, MutableStateFlow<Boolean>>()

    override suspend fun canLoadMoreMessages(roomId: String): Boolean = historyHasMore[roomId]?.value ?: false

    override suspend fun getMessage(roomId: String, eventId: String): Message? =
        messageOf(requireClient(), roomId, eventId, ignoredUsers.value)

    private suspend fun messageOf(c: MatrixClient, roomId: String, eventId: String, ignored: Set<String>): Message? =
        withTimeoutOrNull(10_000) {
            c.room.getTimelineEvent(RoomId(roomId), EventId(eventId)).filterNotNull()
                .first { it.content?.isSuccess == true }.toMessageOrNull(c, ignored)
        }

    // Serialize workers: the active account is only ever touched through its running client.
    private val backgroundWorkMutex = Mutex()

    /** One-shot sync; the caller owns the client's lifecycle. */
    private suspend fun drainSync(c: MatrixClient, longPoll: kotlin.time.Duration = 10.seconds) {
        val resumeSync = c === client && c.syncState.value != SyncState.STOPPED
        try {
            // Drain foreground sync before the one-shot sync uses its store/token.
            if (resumeSync) c.stopSync()
            c.syncOnce(presence = null, timeout = longPoll).getOrThrow()
        } finally {
            if (resumeSync && client === c) {
                withContext(NonCancellable) {
                    // Do not advertise ONLINE just because a background job woke up.
                    c.startSync(presence = null)
                }
            }
        }
    }

    private suspend fun <T : Any> withBackgroundClient(block: suspend (MatrixClient) -> T): Result<T> = try {
        val value = withTimeoutOrNull(45_000) {
            backgroundWorkMutex.withLock {
                // initialize owns lifecycleMutex; do not recursively acquire it.
                initialize()
                lifecycleMutex.withLock { block(requireClient()) }
            }
        } ?: error("Background operation timed out")
        Result.success(value)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (failure: Exception) {
        Result.failure(failure)
    }

    override suspend fun backgroundSync(): Result<Unit> = withBackgroundClient { c -> drainSync(c) }

    override suspend fun getBackgroundNotifications(
        roomId: String?,
        eventId: String?,
    ): Result<List<BackgroundNotification>> = withBackgroundClient { c ->
        val notifications = fetchBackgroundNotifications(c, roomId, eventId, ignoredUsers.value)
        if (eventId != null) check(notifications.isNotEmpty()) {
            "Target notification is not available yet"
        }
        notifications
    }

    override suspend fun syncAccountsForNotifications(
        roomId: String?,
        eventId: String?,
    ): Result<List<AccountNotifications>> = try {
        initialize()
        // Every additional account gets its own slice on top of the single-account budget.
        val extraAccounts = (AccountRegistry.read().signedIn.size - 1).coerceAtLeast(0)
        val budget = BACKGROUND_PASS_TIMEOUT_MS + BACKGROUND_ACCOUNT_TIMEOUT_MS * extraAccounts
        val result = withTimeoutOrNull(budget) {
            backgroundWorkMutex.withLock { syncAccountsLocked(roomId, eventId) }
        } ?: error("Background operation timed out")
        Result.success(result)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (failure: Exception) {
        Result.failure(failure)
    }

    /**
     * Every signed-in account is synced once: the active one through its running client,
     * the others through temporary clients that are closed again. The caches the event
     * mapping fills are keyed by globally unique ids, so entries of an inactive account
     * never shadow the active one's.
     */
    private suspend fun syncAccountsLocked(roomId: String?, eventId: String?): List<AccountNotifications> {
        initialize()
        val snapshot = AccountRegistry.read()
        val result = mutableListOf<AccountNotifications>()
        for (account in snapshot.signedIn) {
            val notifications = lifecycleMutex.withLock {
                val running = client
                if (running != null && account.id == activeAccount?.id) {
                    drainSync(running)
                    fetchBackgroundNotifications(running, roomId, eventId, ignoredUsers.value)
                } else {
                    inactiveAccountPass(account, roomId, eventId)
                }
            }
            result += AccountNotifications(account, notifications)
        }
        if (eventId != null) check(result.any { it.notifications.any { notification -> notification.eventId == eventId } }) {
            "Target notification is not available yet"
        }
        return result
    }

    /** One-shot sync of an account without a running client; its store is opened only for this pass. */
    private suspend fun inactiveAccountPass(
        account: StoredAccount,
        roomId: String?,
        eventId: String?,
    ): List<BackgroundNotification> {
        val c = openStoreClient(account) ?: return emptyList()
        try {
            // Nothing may wait here: a push already brought the event, periodic ticks have none.
            try {
                drainSync(c, longPoll = BACKGROUND_IDLE_SYNC)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                if (hasTerminalLogout(c)) {
                    AccountRegistry.markNeedsAuth(account.id)
                    return emptyList()
                }
                throw e
            }
            if (hasTerminalLogout(c)) {
                // The SDK has finished any possible refresh attempt. LOCKED is deliberately
                // excluded: Trixnity clears it after a successful sync.
                AccountRegistry.markNeedsAuth(account.id)
                return emptyList()
            }
            val ignored = c.user.getAccountData(IgnoredUserListEventContent::class).firstOrNull()
                ?.ignoredUsers?.keys?.map { it.full }?.toSet().orEmpty()
            val notifications = fetchBackgroundNotifications(c, roomId, eventId, ignored)
            syncStoredAccount(account, c)
            rememberUnread(account, c)
            return notifications
        } finally {
            runCatching { releaseClient(c) }
                .onFailure {
                    quarantinedAccountIds += account.id
                    logError("Background", "The temporary client could not be released", it)
                }
        }
    }

    /** Mirrors the SDK: soft logout wins over LOCKED; only non-soft LOCKED is temporary. */
    private suspend fun hasTerminalLogout(c: MatrixClient): Boolean =
        c.di.get<AuthenticationStore>().getAuthentication()?.logoutInfo?.isTerminalLogout() == true

    /** Client bound to the account's own store; null when that store cannot be used right now. */
    private suspend fun openStoreClient(account: StoredAccount): MatrixClient? {
        // The active account may use a temporary client only while its running client is absent.
        check(client == null || account.id != activeAccount?.id) { "Two clients for one account store" }
        if (account.id in quarantinedAccountIds) return null
        if (!pathExists(joinPath(AccountStorage.storeDirectory(account.id), "trixnity.db"))) {
            markSignedOutAsync(account.id)
            return null
        }
        return try {
            withClientScope { scope ->
                createAccountClient(scope, account.id, null)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (t: Throwable) {
            if (t is ClientScopeNotStoppedException) quarantinedAccountIds += account.id
            logError("Background", "Temporary client for ${account.userId} is unavailable", t)
            null
        }
    }

    /** A background account's token was rejected: flag it without touching the active account. */
    private fun markSignedOutAsync(accountId: String) {
        repositoryScope.launch { runCatching { AccountRegistry.markNeedsAuth(accountId) } }
    }

    /** Push notifications of [c] that are decrypted and notifiable, filtered by room/event. */
    private suspend fun fetchBackgroundNotifications(
        c: MatrixClient,
        roomId: String?,
        eventId: String?,
        ignored: Set<String>,
    ): List<BackgroundNotification> {
        val notifications = c.api.push.getNotifications(limit = 50).getOrThrow().notifications
            .filter { notification ->
                (roomId == null || notification.roomId.full == roomId) &&
                    (eventId == null || notification.event.id.full == eventId)
            }
        val result = mutableListOf<BackgroundNotification>()
        val roomNames = mutableMapOf<String, String?>()
        for (notification in notifications) {
            if (notification.read || notification.event.sender == c.userId ||
                notification.actions.none { it is PushAction.Notify }) continue
            val sourceEventId = notification.event.id.full
            val message = messageOf(c, notification.roomId.full, sourceEventId, ignored)
            if (message == null) {
                // One poison/not-yet-decryptable event must not abort every account's pass.
                // A specifically requested target, however, must not be reported as delivered.
                if (roomId != null || eventId != null) error("Notification message is not decrypted yet")
                continue
            }
            if (message.isDeleted || message.messageType in setOf(
                    MessageType.UNKNOWN, MessageType.SYSTEM, MessageType.CALL,
                    MessageType.VERIFICATION_REQUEST,
                )) continue
            val roomId = notification.roomId.full
            if (roomId !in roomNames) {
                roomNames[roomId] = runCatching {
                    c.room.getById(notification.roomId).firstOrNull()?.let { room ->
                        room.name?.explicitName
                            ?: room.name?.heroes?.takeIf { it.isNotEmpty() }
                                ?.joinToString(", ") { it.full.substringBefore(":").removePrefix("@") }
                            ?: roomId
                    }
                }.getOrNull()
            }
            result += BackgroundNotification(
                roomId = roomId,
                // Keep source identity even when the timeline projects an edit.
                eventId = sourceEventId,
                senderId = notification.event.sender.full,
                title = message.senderName ?: notification.event.sender.full,
                body = message.body,
                isRead = notification.read,
                isHighlight = notification.actions.any {
                    it is PushAction.SetHighlightTweak && it.value
                },
                roomName = roomNames[roomId],
                timestamp = notification.timestamp.takeIf { it > 0 } ?: 0L,
            )
        }
        return result
    }

    override suspend fun setHttpPusher(
        pushKey: String,
        gatewayUrl: String,
        appId: String,
        deviceDisplayName: String,
    ): Result<Unit> = withBackgroundClient { c ->
        c.api.push.setPushers(com.matrix.messenger.data.push.httpPusherRequest(
            pushKey = pushKey, gatewayUrl = gatewayUrl, appId = appId,
            deviceDisplayName = deviceDisplayName,
        )).getOrThrow()
    }

    override suspend fun removeHttpPusher(pushKey: String, appId: String): Result<Unit> = withBackgroundClient { c ->
        c.api.push.setPushers(com.matrix.messenger.data.push.httpPusherRequest(
            pushKey = pushKey, gatewayUrl = "", appId = appId,
            deviceDisplayName = "", remove = true,
        )).getOrThrow()
    }

    override suspend fun setNotificationsEnabled(enabled: Boolean) {
        SessionStore.saveNotificationsEnabled(enabled)
        // Reconciliation can call removeHttpPusher; hold neither repository mutex here.
        com.matrix.messenger.platform.reconcilePushRegistration()
    }

    override suspend fun resolveMediaFile(eventId: String, fileName: String, roomId: String?): String? {
        val c = client ?: return null
        var encrypted = encryptedFiles[eventId]
        var mxc = mediaMxcCache[eventId]
        var mime: String? = null
        val targetRoom = roomId ?: eventRoomMap[eventId]
        if (targetRoom != null) {
            val event = withTimeoutOrNull(10_000) {
                c.room.getTimelineEvent(RoomId(targetRoom), EventId(eventId)).filterNotNull()
                    .first { it.content?.isSuccess == true }
            }
            event?.content?.getOrNull()?.mediaReference()?.let {
                encrypted = it.file
                mxc = it.url
                mime = it.mimeType
            }
        }
        val bytes = encrypted?.let { c.media.getEncryptedMedia(it, maxSize = MAX_MEDIA_BYTES).getOrThrow().toRequiredByteArray() }
            ?: mxc?.let { c.media.getMedia(it, maxSize = MAX_MEDIA_BYTES).getOrThrow().toRequiredByteArray() } ?: return null
        encrypted?.let { encryptedFiles[eventId] = it }
        mxc?.let { mediaMxcCache[eventId] = it }
        val safeName = fileName.filter { it.isLetterOrDigit() || it in "._ -" }.take(120).ifBlank { "attachment" }
        val suffix = mediaSuffix(mime)
        val name = if (suffix != null && !safeName.endsWith(".$suffix", true)) "$safeName.$suffix" else safeName
        val safeId = eventId.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(120)
        val path = "${attachmentsDir()}/${safeId}_$name"
        writeFileBytes(path, bytes)
        return path
    }

    private fun pageSizeFor(roomId: String) =
        pageSizes.getOrPut(roomId) { MutableStateFlow(MESSAGE_PAGE_SIZE) }

    private fun aggregateReactions(events: List<TimelineEvent>): Map<String, Map<String, Pair<Int, Set<String>>>> {
        val aggregated = mutableMapOf<String, MutableMap<String, MutableSet<String>>>()
        events.forEach { timelineEvent ->
            val content = timelineEvent.content?.getOrNull() as? ReactionEventContent ?: return@forEach
            val annotation = content.relatesTo as? RelatesTo.Annotation ?: return@forEach
            val key = annotation.key ?: return@forEach
            aggregated.getOrPut(annotation.eventId.full) { mutableMapOf() }
                .getOrPut(key) { mutableSetOf() }
                .add(timelineEvent.sender.full)
        }
        return aggregated.mapValues { (_, byKey) ->
            byKey.mapValues { (_, senders) -> senders.size to senders.toSet() }
        }
    }

    private data class PollSummary(
        val votes: Map<String, Int>,
        val totalVoters: Int,
        val myAnswers: List<String>,
        val ended: Boolean
    )

    private fun aggregatePolls(events: List<TimelineEvent>, myUserId: UserId): Map<String, PollSummary> {
        val responses = mutableListOf<com.matrix.messenger.data.poll.PollResponseEvent>()
        val ends = mutableListOf<com.matrix.messenger.data.poll.PollEndEvent>()
        val starts = mutableListOf<Pair<TimelineEvent, com.matrix.messenger.data.poll.PollInfo>>()
        events.forEach { event ->
            val content = event.content?.getOrNull() as? UnknownEventContent ?: return@forEach
            com.matrix.messenger.data.poll.parsePollStart(content.raw)?.let { starts += event to it }
            com.matrix.messenger.data.poll.parsePollResponse(content.raw)?.let {
                responses += com.matrix.messenger.data.poll.PollResponseEvent(event.eventId.full, event.sender.full, event.originTimestamp, it)
            }
            com.matrix.messenger.data.poll.parsePollEnd(content.raw)?.let {
                ends += com.matrix.messenger.data.poll.PollEndEvent(event.eventId.full, event.sender.full, event.originTimestamp, it)
            }
        }
        return starts.associate { (event, poll) ->
            val result = com.matrix.messenger.data.poll.aggregatePoll(
                event.eventId.full, event.sender.full, poll, responses, ends, myUserId.full
            )
            event.eventId.full to PollSummary(result.votes, result.totalVoters, result.myVotes.toList(), result.ended)
        }
    }

    override suspend fun sendTextMessage(roomId: String, text: String, formattedBody: String?): String =
        requireClient().room.sendMessage(RoomId(roomId)) {
            text(
                text,
                format = formattedBody?.let { "org.matrix.custom.html" },
                formattedBody = formattedBody
            )
        }

    override suspend fun replyToMessage(roomId: String, eventId: String, text: String, threadRootId: String?) {
        requireClient().room.sendMessage(RoomId(roomId)) {
            val thread = threadRootId?.let {
                de.connect2x.trixnity.core.model.events.m.RelatesTo.Thread(
                    eventId = EventId(it),
                    replyTo = de.connect2x.trixnity.core.model.events.m.RelatesTo.ReplyTo(EventId(eventId)),
                    isFallingBack = false
                )
            }
            reply(EventId(eventId), thread)
            text(text)
        }
    }

    /**
     * Encrypts media bytes for an encrypted room (Matrix media encryption v2:
     * AES-CTR-256 + SHA-256, key/iv/hashes as EncryptedFile). The IV is
     * 8 random bytes followed by 8 zero bytes, as Element does.
     */
    private suspend fun encryptMediaBytes(bytes: ByteArray): Pair<EncryptedFile, ByteArray> {
        val key = com.matrix.messenger.platform.randomBytes(32)
        val iv = com.matrix.messenger.platform.randomBytes(8) + ByteArray(8)
        val hashedFlow = bytes.toByteArrayFlow()
            .encryptAes256Ctr(key, iv)
            .sha256()
        val encryptedBytes = hashedFlow.toByteArray()
        val sha256 = hashedFlow.hash.value ?: error("SHA-256 hash was not computed")
        val info = EncryptedFile(
            url = "",
            key = EncryptedFile.JWK(key = com.matrix.messenger.platform.encodeUnpaddedBase64Url(key)),
            initialisationVector = com.matrix.messenger.platform.encodeUnpaddedBase64Url(iv),
            hashes = mapOf("sha256" to sha256)
        )
        return info to encryptedBytes
    }

    override suspend fun sendVoiceMessage(roomId: String, filePath: String, durationMs: Long?, waveform: List<Int>, referenceEventId: String?) {
        val c = requireClient()
        val rId = RoomId(roomId)
        var bytes = readFileBytes(filePath)
        val mime = when {
            filePath.endsWith(".ogg", true) || filePath.endsWith(".opus", true) -> "audio/ogg"
            filePath.endsWith(".wav", true) -> "audio/wav"
            else -> "audio/mp4"
        }
        val contentType = runCatching { ContentType.parse(mime) }
            .getOrElse { ContentType.Application.OctetStream }
        val isEncryptedRoom = requireJoinedRoom(c, rId).encrypted
        var fileInfo: EncryptedFile? = null
        if (isEncryptedRoom) {
            val (info, encryptedBytes) = encryptMediaBytes(bytes)
            bytes = encryptedBytes
            fileInfo = info
        }
        val mxc = uploadBytes(c, bytes, contentType)
        fileInfo = fileInfo?.copy(url = mxc)
        val audio = RoomMessageEventContent.FileBased.Audio(
            body = currentStrings.voiceMessage,
            info = AudioInfo(mimeType = mime, size = bytes.size.toLong(), duration = durationMs),
            url = if (fileInfo == null) mxc else null,
            file = fileInfo,
            relatesTo = referenceEventId?.let { RelatesTo.Reference(EventId(it)) }
        )
        sendRoomEvent(c, rId, com.matrix.messenger.data.voice.VoiceAudioContent.fromAudio(audio, durationMs, waveform))
    }

    override suspend fun sendEmoteMessage(roomId: String, text: String) {
        requireClient().room.sendMessage(RoomId(roomId)) { emote(text) }
    }

    override suspend fun sendFileMessage(roomId: String, filePath: String, mimeType: String, caption: String?) {
        val c = requireClient()
        val rId = RoomId(roomId)
        var bytes = readFileBytes(filePath)
        val isEncryptedRoom = requireJoinedRoom(c, rId).encrypted
        var fileInfo: EncryptedFile? = null
        if (isEncryptedRoom) {
            val (info, encryptedBytes) = encryptMediaBytes(bytes)
            bytes = encryptedBytes
            fileInfo = info
        }
        val mediaType = mimeType.ifBlank { "application/octet-stream" }
        val contentType = runCatching { ContentType.parse(mediaType) }
            .getOrElse { ContentType.Application.OctetStream }
        val mxc = uploadBytes(c, bytes, contentType)
        fileInfo = fileInfo?.copy(url = mxc)
        val fileName = caption ?: filePath.substringAfterLast('/').substringAfterLast('\\')
        val infoMime = mediaType
        val size = bytes.size.toLong()
        val messageContent: RoomMessageEventContent = when {
            mediaType.startsWith("image/") ->
                RoomMessageEventContent.FileBased.Image(
                    body = fileName,
                    info = ImageInfo(mimeType = infoMime, size = size),
                    url = if (fileInfo == null) mxc else null,
                    file = fileInfo
                )

            mediaType.startsWith("video/") ->
                RoomMessageEventContent.FileBased.Video(
                    body = fileName,
                    info = VideoInfo(mimeType = infoMime, size = size),
                    url = if (fileInfo == null) mxc else null,
                    file = fileInfo
                )

            mediaType.startsWith("audio/") ->
                RoomMessageEventContent.FileBased.Audio(
                    body = fileName,
                    info = AudioInfo(mimeType = infoMime, size = size),
                    url = if (fileInfo == null) mxc else null,
                    file = fileInfo
                )

            else ->
                RoomMessageEventContent.FileBased.File(
                    body = fileName,
                    info = FileInfo(mimeType = infoMime, size = size),
                    url = if (fileInfo == null) mxc else null,
                    file = fileInfo
                )
        }
        // Sent via the API directly, bypassing the outbox: Trixnity 4.9.2's outbox
        // media uploader unconditionally re-uploads the content url (even an already
        // valid mxc://) and crashes its retry loop on it, silently stalling every
        // later message in the queue. The media is already uploaded above, so a
        // straight send is both correct and observable (errors reach the snackbar).
        sendRoomEvent(c, rId, messageContent)
    }

    private fun TopicEventContent.topicText(): String? =
        topic?.text?.plain ?: legacy.topic

    override suspend fun getRoomInfo(roomId: String): ChatRoom? {
        val c = client ?: return null
        val rId = RoomId(roomId)
        val room = c.room.getById(rId).firstOrNull() ?: return null
        if (room.membership != Membership.JOIN) return null
        val topic = withTimeoutOrNull(STATE_FETCH_TIMEOUT_MS) {
            c.room.getState<TopicEventContent>(rId).firstOrNull()?.content?.topicText()
        }
        return room.toChatRoom(c).copy(topic = topic)
    }

    override suspend fun createRoom(
        name: String?,
        topic: String?,
        isDirect: Boolean,
        userIds: List<String>,
        isEncrypted: Boolean
    ): String {
        // Encryption is applied at creation time via initial_state (m.room.encryption,
        // Megolm) — same as Element's "encryption enabled" room creation.
        val initialState = if (isEncrypted) {
            listOf(InitialStateEvent(content = EncryptionEventContent(), stateKey = ""))
        } else null
        return requireClient().api.room.createRoom(
            name = name,
            topic = topic,
            invite = userIds.map { UserId(it) }.toSet(),
            isDirect = isDirect,
            initialState = initialState
        ).getOrThrow().full
    }

    override suspend fun joinRoom(aliasOrId: String): String {
        val c = requireClient()
        val trimmed = aliasOrId.trim()
        return if (trimmed.startsWith("#")) {
            c.api.room.joinRoom(RoomAliasId(trimmed)).getOrThrow().full
        } else {
            c.api.room.joinRoom(RoomId(trimmed)).getOrThrow().full
        }
    }

    override suspend fun setRoomMarkedUnread(roomId: String, unread: Boolean) {
        val c = requireClient()
        c.api.room.setAccountData(
            MarkedUnreadEventContent(unread = unread),
            roomId = RoomId(roomId),
            userId = c.userId
        ).getOrThrow()
    }

    override suspend fun leaveRoom(roomId: String) {
        requireClient().api.room.leaveRoom(RoomId(roomId)).getOrThrow()
    }

    override suspend fun markRoomAsRead(roomId: String) {
        val c = requireClient()
        val rId = RoomId(roomId)
        val lastEventId = c.room.getById(rId).firstOrNull()?.lastRelevantEventId ?: return
        if (DeviceSettings.sendReadReceipts.value) {
            c.api.room.setReadMarkers(rId, fullyRead = lastEventId, read = lastEventId).getOrThrow()
        } else {
            // Without public receipts the room is still marked read, but only privately (MSC2285).
            c.api.room.setReadMarkers(rId, fullyRead = lastEventId, privateRead = lastEventId).getOrThrow()
        }
    }

    override suspend fun sendReadReceipt(roomId: String, eventId: String) {
        if (!DeviceSettings.sendReadReceipts.value) return
        val c = requireClient()
        c.api.room.setReceipt(
            RoomId(roomId),
            EventId(eventId),
            de.connect2x.trixnity.core.model.events.m.ReceiptType.Read,
        ).getOrThrow()
    }

    override fun getPinnedMessagesFlow(roomId: String): Flow<List<Message>> = _clientState.flatMapLatest { c ->
        if (c == null) {
            flowOf(emptyList())
        } else {
            val rId = RoomId(roomId)
            c.room.getState<PinnedEventsEventContent>(rId).mapLatest { stateEvent ->
                val pinnedIds = stateEvent?.content?.pinned ?: return@mapLatest emptyList()
                pinnedIds.mapNotNull { pinnedId ->
                    withTimeoutOrNull(PINNED_RESOLVE_TIMEOUT_MS) {
                        c.room.getTimelineEvent(rId, pinnedId).firstOrNull()
                    }?.toMessageOrNull(c)
                }
            }
        }
    }

    override fun getRoomSettingsFlow(roomId: String): Flow<RoomSettingsInfo> = _clientState.flatMapLatest { c ->
        if (c == null) {
            flowOf(RoomSettingsInfo(roomId, null, null, null, false, 0, canEdit = false))
        } else {
            val rId = RoomId(roomId)
            c.room.getById(rId).flatMapLatest { room ->
                if (room == null) {
                    flowOf(RoomSettingsInfo(roomId, null, null, null, false, 0, canEdit = false))
                } else {
                    val nameFlow: Flow<String?> = c.room.getState<NameEventContent>(rId).map { it?.content?.name }
                    val topicFlow: Flow<String?> = c.room.getState<TopicEventContent>(rId)
                        .map { it?.content?.topicText() }
                    val avatarFlow: Flow<String?> = c.room.getState<AvatarEventContent>(rId).map { it?.content?.url }
                    val plsFlow: Flow<ClientEvent.StateBaseEvent<PowerLevelsEventContent>?> =
                        c.room.getState<PowerLevelsEventContent>(rId)
                    // The state of the bridge and the message timer are custom types:
                    // they are read like the other state events, and a broken read
                    // must not take the settings of the room down with it.
                    val bridgeFlow: Flow<com.matrix.messenger.data.bridge.BridgeEventContent?> = c.room
                        .getState<com.matrix.messenger.data.bridge.BridgeEventContent>(rId)
                        .map { it?.content }
                        .catch { emit(null) }
                    val retentionFlow: Flow<Long?> = c.room
                        .getState<com.matrix.messenger.data.retention.RoomRetentionEventContent>(rId)
                        .map { it?.content?.maxLifetimeMs }
                        .catch { emit(null) }
                    combine(
                        nameFlow,
                        topicFlow,
                        avatarFlow,
                        plsFlow,
                        bridgeFlow
                    ) { name: String?, topic: String?, avatarMxc: String?, pls: ClientEvent.StateBaseEvent<PowerLevelsEventContent>?, bridge: com.matrix.messenger.data.bridge.BridgeEventContent? ->
                        val content = pls?.content
                        val myPl = content?.users?.get(c.userId) ?: content?.usersDefault ?: 0
                        fun requiredFor(contentClass: KClass<out StateEventContent>, typeName: String): Long =
                            content?.events?.get(EventType(contentClass, typeName))
                                ?: content?.stateDefault ?: 50
                        val requiredEdit = maxOf(
                            requiredFor(NameEventContent::class, "m.room.name"),
                            requiredFor(TopicEventContent::class, "m.room.topic"),
                            requiredFor(AvatarEventContent::class, "m.room.avatar")
                        )
                        val requiredKick = content?.kick ?: 50
                        val requiredBan = content?.ban ?: 50
                        val requiredInvite = content?.invite ?: 0
                        val plKey = EventType(PowerLevelsEventContent::class, "m.room.power_levels")
                        val requiredPl = content?.events?.get(plKey) ?: content?.stateDefault ?: 50
                        RoomSettingsInfo(
                            roomId = roomId,
                            name = name ?: room.name?.explicitName ?: room.name?.heroes
                                ?.joinToString(", ") { it.full.substringBefore(":").removePrefix("@") }
                                ?: roomId,
                            topic = topic,
                            avatarUrl = avatarMxc,
                            isEncrypted = room.encrypted,
                            memberCount = (room.name?.heroes?.size ?: 0) + (room.name?.otherUsersCount ?: 0) + 1,
                            canEdit = myPl >= requiredEdit,
                            myPowerLevel = myPl,
                            canInvite = myPl >= requiredInvite,
                            canKick = myPl >= requiredKick,
                            canBan = myPl >= requiredBan,
                            canChangePowerLevels = myPl >= requiredPl,
                            bridgeNetwork = bridge?.displayName,
                            bridgeBot = bridge?.bridgeBot,
                        )
                    }
                        .combine(retentionFlow) { info, retention ->
                            info.copy(retentionMaxLifetimeMs = retention)
                        }
                }
                // The settings of the room are a convenience: a failing read of the
                // state must never close the screen of the room.
                .catch { emit(RoomSettingsInfo(roomId, null, null, null, false, 0, canEdit = false)) }
            }
        }
    }

    override fun getRoomMembersFlow(roomId: String): Flow<List<RoomMemberInfo>> = _clientState.flatMapLatest { c ->
        if (c == null) {
            flowOf(emptyList())
        } else {
            val rId = RoomId(roomId)
            c.user.loadMembers(rId, wait = false)
            val powerLevelsFlow = c.room.getState<PowerLevelsEventContent>(rId)
            c.user.getAll(rId).flatMapLatest { members: Map<UserId, Flow<RoomUser?>> ->
                powerLevelsFlow.flatMapLatest { pls: ClientEvent.StateBaseEvent<PowerLevelsEventContent>? ->
                    val entries: List<Flow<RoomMemberInfo>> = members.entries.map { entry ->
                        val userId = entry.key
                        entry.value.map { user: RoomUser? ->
                            val member = user?.event?.content
                            val botRule = botRulesState.value.ruleFor(userId.full, user?.name)
                            RoomMemberInfo(
                                userId = userId.full,
                                name = user?.name,
                                avatarUrl = member?.avatarUrl,
                                powerLevel = pls?.content?.users?.get(userId) ?: pls?.content?.usersDefault ?: 0,
                                isSelf = userId == c.userId,
                                membership = member?.membership?.name?.lowercase() ?: "join",
                                isBot = botRule.isBot,
                                showBotBadge = botRule.isBot && botRule.showBadge
                            )
                        }.filter { memberInfo: RoomMemberInfo -> memberInfo.name != null }
                    }
                    if (entries.isEmpty()) {
                        flowOf(emptyList<RoomMemberInfo>())
                    } else {
                        combine(entries) { list ->
                            list.sortedWith(compareByDescending<RoomMemberInfo> { it.powerLevel }.thenBy { it.name?.lowercase() })
                        }
                    }
                }
            }
        }
    }

    override suspend fun getKeyBackupStatus(): KeyBackupStatus? {
        val c = requireClient()
        return runCatching {
            val version = c.di.get<KeyBackupService>(named<KeyBackupService>()).version.value
            version?.let { KeyBackupStatus(version = it.version, algorithm = it.algorithm::class.simpleName) }
        }.getOrNull()
    }

    override suspend fun getPresence(userId: String): PresenceInfo? {
        val content = requireClient().api.user.getPresence(UserId(userId)).getOrNull() ?: return null
        return PresenceInfo(
            presence = content.presence.value,
            lastActiveAgoMinutes = content.lastActiveAgo?.let { it / 60000 },
            statusMessage = content.statusMessage
        )
    }

    override suspend fun setOwnPresence(online: Boolean) {
        val c = requireClient()
        runCatching {
            c.api.user.setPresence(c.userId, if (online) Presence.ONLINE else Presence.OFFLINE)
        }
    }

    override suspend fun sendSticker(roomId: String, filePath: String, mimeType: String) {
        val c = requireClient()
        val rId = RoomId(roomId)
        var bytes = readFileBytes(filePath)
        require(bytes.isNotEmpty()) { currentStrings.selectedFileEmpty }
        val contentType = runCatching { ContentType.parse(mimeType) }
            .getOrElse { ContentType.Application.OctetStream }
        val isEncryptedRoom = requireJoinedRoom(c, rId).encrypted
        var fileInfo: EncryptedFile? = null
        if (isEncryptedRoom) {
            val (info, encryptedBytes) = encryptMediaBytes(bytes)
            bytes = encryptedBytes
            fileInfo = info
        }
        val mxc = uploadBytes(c, bytes, contentType)
        fileInfo = fileInfo?.copy(url = mxc)
        sendRoomEvent(
            c, rId,
            StickerEventContent(
                body = filePath.substringAfterLast('/').substringAfterLast("\\"),
                url = if (fileInfo == null) mxc else null,
                file = fileInfo,
                info = ImageInfo(mimeType = mimeType, size = bytes.size.toLong()),
            )
        )
    }

    override suspend fun sendLocation(roomId: String, latitude: Double, longitude: Double, accuracyMeters: Double?) {
        val c = requireClient()
        val location = com.matrix.messenger.data.model.GeoLocation(latitude, longitude, accuracyMeters)
        require(latitude.isFinite() && latitude in -90.0..90.0 && longitude.isFinite() && longitude in -180.0..180.0)
        sendRoomEvent(
            c, RoomId(roomId),
            PinLocationEventContent(
                body = com.matrix.messenger.data.model.GeoUri.format(location),
                geoUri = com.matrix.messenger.data.model.GeoUri.toGeoUri(location),
                asset = PinLocationEventContent.Asset("m.pin"),
            )
        )
    }

    override suspend fun sendStickerUrl(roomId: String, mxcUrl: String, body: String, mimeType: String?, width: Int?, height: Int?) {
        val c = requireClient()
        val rId = RoomId(roomId)
        require(mxcUrl.startsWith("mxc://")) { currentStrings.invalidStickerUrl }
        val content = if (requireJoinedRoom(c, rId).encrypted) {
            // The pack media is unencrypted: re-encrypt and re-upload for this room's key.
            val sourceBytes = c.media.getMedia(mxcUrl, maxSize = MAX_MEDIA_BYTES).getOrThrow().toRequiredByteArray()
            require(sourceBytes.isNotEmpty()) { currentStrings.failedToLoadSticker }
            val (fileInfo, encryptedBytes) = encryptMediaBytes(sourceBytes)
            val newMxc = uploadBytes(
                c, encryptedBytes,
                runCatching { ContentType.parse(mimeType ?: "image/png") }.getOrElse { ContentType.Application.OctetStream }
            )
            StickerEventContent(
                body = body, file = fileInfo.copy(url = newMxc),
                info = ImageInfo(mimeType = mimeType, width = width, height = height, size = encryptedBytes.size.toLong()),
            )
        } else {
            StickerEventContent(
                body = body, url = mxcUrl,
                info = ImageInfo(mimeType = mimeType, width = width, height = height),
            )
        }
        sendRoomEvent(c, rId, content)
    }

    override suspend fun sendMediaMessage(roomId: String, mxcUrl: String, body: String, mimeType: String) {
        val c = requireClient()
        val rId = RoomId(roomId)
        require(mxcUrl.startsWith("mxc://")) { currentStrings.invalidStickerUrl }
        val encryptedRoom = requireJoinedRoom(c, rId).encrypted
        var url = mxcUrl
        var fileInfo: EncryptedFile? = null
        if (encryptedRoom) {
            // The media of the bot is not encrypted for this room: it is
            // re-encrypted and uploaded again with the key of the room.
            val sourceBytes = c.media.getMedia(mxcUrl, maxSize = MAX_MEDIA_BYTES).getOrThrow().toRequiredByteArray()
            val (info, encryptedBytes) = encryptMediaBytes(sourceBytes)
            url = uploadBytes(
                c,
                encryptedBytes,
                runCatching { ContentType.parse(mimeType) }
                    .getOrElse { ContentType.Application.OctetStream }
            )
            fileInfo = info.copy(url = url)
        }
        val infoMime = mimeType.ifBlank { "application/octet-stream" }
        val plainUrl = if (fileInfo == null) url else null
        val content: RoomMessageEventContent = when {
            infoMime.startsWith("image/") -> RoomMessageEventContent.FileBased.Image(
                body = body,
                info = ImageInfo(mimeType = infoMime),
                url = plainUrl,
                file = fileInfo,
            )

            infoMime.startsWith("video/") -> RoomMessageEventContent.FileBased.Video(
                body = body,
                info = VideoInfo(mimeType = infoMime),
                url = plainUrl,
                file = fileInfo,
            )

            infoMime.startsWith("audio/") -> RoomMessageEventContent.FileBased.Audio(
                body = body,
                info = AudioInfo(mimeType = infoMime),
                url = plainUrl,
                file = fileInfo,
            )

            else -> RoomMessageEventContent.FileBased.File(
                body = body,
                info = FileInfo(mimeType = infoMime),
                url = plainUrl,
                file = fileInfo,
            )
        }
        sendRoomEvent(c, rId, content)
    }

    override suspend fun sendReactionInRoom(roomId: String, eventId: String, reaction: String) {
        val c = requireClient()
        c.room.sendMessage(RoomId(roomId)) { react(EventId(eventId), reaction) }
        eventRoomMap[eventId] = roomId
    }

    override suspend fun getStickerPacks(roomId: String): List<com.matrix.messenger.data.model.StickerPack> {
        val c = requireClient()
        val packs = mutableListOf<com.matrix.messenger.data.model.StickerPack>()
        fun packFromEntries(
            id: String, name: String, avatarUrl: String?,
            entries: Map<String, com.matrix.messenger.data.emote.EmotePackEntry>,
        ): com.matrix.messenger.data.model.StickerPack? {
            val items = entries.mapNotNull { (shortcode, entry) ->
                val url = entry.url ?: return@mapNotNull null
                val usage = entry.usage
                com.matrix.messenger.data.model.StickerItem(
                    shortcode = shortcode,
                    url = url,
                    body = entry.body ?: shortcode,
                    isSticker = usage == null || "sticker" in usage,
                    isEmoticon = usage == null || "emoticon" in usage,
                )
            }
            if (items.isEmpty()) return null
            return com.matrix.messenger.data.model.StickerPack(id = id, name = name, avatarUrl = avatarUrl, stickers = items)
        }
        val userEmotes = runCatching {
            c.api.user.getAccountData<UserEmotesEventContent>(userId = c.userId).getOrNull()
        }.getOrNull()
        if (userEmotes != null) {
            packFromEntries("user", userEmotes.pack?.displayName ?: currentStrings.myStickers, userEmotes.pack?.avatarUrl, userEmotes.entries)
                ?.let(packs::add)
        }
        val subscribedRooms = runCatching {
            c.api.user.getAccountData<EmoteRoomsEventContent>(userId = c.userId).getOrNull()?.roomIds
        }.getOrNull().orEmpty() + roomId
        subscribedRooms.distinct().forEach { rid ->
            runCatching {
                val states = c.room.getAllState(RoomId(rid), RoomEmotesEventContent::class)
                    .firstOrNull().orEmpty()
                states.forEach { (stateKey, flow) ->
                    val content = flow.filterNotNull().firstOrNull()?.content ?: return@forEach
                    val name = content.pack?.displayName?.takeIf { it.isNotBlank() }
                        ?: (if (stateKey.isBlank()) currentStrings.roomPack else currentStrings.packName(stateKey))
                    packFromEntries("$rid#$stateKey", name, content.pack?.avatarUrl, content.entries)?.let(packs::add)
                }
            }
        }
        return packs
    }

    override suspend fun addStickerPackRoom(roomIdToAdd: String) {
        val c = requireClient()
        val ue = c.api.user.getAccountData<UserEmotesEventContent>(userId = c.userId).getOrNull() ?: UserEmotesEventContent()
        c.api.user.setAccountData(
            ue.copy(packs = (ue.packs.orEmpty() + roomIdToAdd).distinct()),
            userId = c.userId,
        ).getOrThrow()
        val er = c.api.user.getAccountData<EmoteRoomsEventContent>(userId = c.userId).getOrNull() ?: EmoteRoomsEventContent()
        val rooms = er.rooms.orEmpty().toMutableMap()
        rooms.putIfAbsent(roomIdToAdd, emptyMap())
        c.api.user.setAccountData(er.copy(rooms = rooms), userId = c.userId).getOrThrow()
    }

    override suspend fun removeStickerPackRoom(roomIdToRemove: String) {
        val c = requireClient()
        val ue = c.api.user.getAccountData<UserEmotesEventContent>(userId = c.userId).getOrNull() ?: UserEmotesEventContent()
        c.api.user.setAccountData(
            ue.copy(packs = ue.packs.orEmpty().filterNot { it == roomIdToRemove }),
            userId = c.userId,
        ).getOrThrow()
        val er = c.api.user.getAccountData<EmoteRoomsEventContent>(userId = c.userId).getOrNull() ?: EmoteRoomsEventContent()
        c.api.user.setAccountData(
            er.copy(rooms = er.rooms.orEmpty().filterKeys { it != roomIdToRemove }),
            userId = c.userId,
        ).getOrThrow()
    }

    override suspend fun getStickerPackRooms(): List<String> {
        val c = requireClient()
        val emoteRooms = runCatching {
            c.api.user.getAccountData<EmoteRoomsEventContent>(userId = c.userId).getOrNull()?.roomIds
        }.getOrNull().orEmpty()
        val legacyPacks = runCatching {
            c.api.user.getAccountData<UserEmotesEventContent>(userId = c.userId).getOrNull()?.packs
        }.getOrNull().orEmpty()
        return (emoteRooms + legacyPacks).distinct()
    }

    override suspend fun addStickerPackByReference(reference: String): String {
        val c = requireClient()
        val trimmed = reference.trim()
            .removePrefix("https://matrix.to/#/")
            .removePrefix("http://matrix.to/#/")
            .substringBefore('?')
        require(trimmed.isNotEmpty()) { currentStrings.invalidRoomReference }
        // Percent-decode matrix.to fragments (%23 -> '#', %3A -> ':', %2F -> '/').
        val rawId = trimmed
            .replace("%23", "#")
            .replace("%3A", ":")
            .replace("%3a", ":")
            .replace("%2F", "/")
            .replace("%2f", "/")
        val roomId: RoomId = when {
            rawId.startsWith("#") -> {
                val alias = RoomAliasId(rawId)
                c.api.room.getRoomAlias(alias).getOrThrow().roomId
            }
            rawId.startsWith("!") -> RoomId(rawId)
            else -> throw IllegalArgumentException(currentStrings.notRoomLink)
        }
        val joined = runCatching { requireJoinedRoom(c, roomId) }.isSuccess
        if (!joined) {
            // Explicit user action on a pack share link: join, then read the pack.
            c.api.room.joinRoom(roomId).getOrThrow()
        }
        val hasPack = runCatching {
            c.room.getAllState(roomId, RoomEmotesEventContent::class)
                .first().values.any { it.firstOrNull()?.content != null }
        }.getOrDefault(false)
        require(hasPack) { currentStrings.noStickerPacksInRoom }
        addStickerPackRoom(roomId.full)
        return roomId.full
    }

    override suspend fun reportMessage(roomId: String, eventId: String, reason: String?, score: Int?) {
        val c = requireClient()
        if (score == null) {
            c.api.room.reportEvent(RoomId(roomId), EventId(eventId), reason).getOrThrow()
        } else {
            // The 5.x typed endpoint no longer exposes score; keep the app's existing API.
            val response = c.api.baseClient.baseClient.post(
                "/_matrix/client/v3/rooms/${roomId.encodeURLPathPart()}/report/${eventId.encodeURLPathPart()}"
            ) {
                contentType(ContentType.Application.Json)
                setBody(buildJsonObject {
                    put("reason", reason)
                    put("score", score)
                }.toString())
            }
            if (!response.status.isSuccess()) error("Event report failed (${response.status.value})")
        }
    }

    override suspend fun reportUser(userId: String, reason: String?) {
        val c = requireClient()
        val response = c.api.baseClient.baseClient.post(
            "/_matrix/client/v3/users/${userId.encodeURLPathPart()}/report"
        ) {
            contentType(ContentType.Application.Json)
            setBody(apiJson.encodeToString(ReportUserEndpoint.Request(score = null, reason = reason)))
        }
        if (!response.status.isSuccess()) error("User report failed (${response.status.value})")
    }

    override suspend fun setOwnStatus(status: String?) {
        val c = requireClient()
        c.api.user.setPresence(c.userId, Presence.ONLINE, status?.takeIf { it.isNotBlank() }).getOrThrow()
    }

    override suspend fun exportRoomHistory(roomId: String, html: Boolean): ByteArray {
        val c = requireClient()
        val rId = RoomId(roomId)
        val lastEventId = runCatching { c.room.getById(rId).firstOrNull()?.lastRelevantEventId }.getOrNull()
            ?: error(currentStrings.failedToDetermineHistoryStart)
        var from = runCatching { c.api.room.getEventContext(rId, lastEventId, limit = 1L).getOrThrow().start }
            .getOrElse { error(currentStrings.serverNoHistoryToken) }
        data class Entry(val sender: String, val ts: Long, val text: String)
        val entries = mutableListOf<Entry>()
        var pages = 0
        while (from != null && entries.size < 10000 && pages < 200) {
            val response = runCatching {
                c.api.room.getEvents(rId, from, dir = GetEvents.Direction.BACKWARDS, limit = 200L).getOrThrow()
            }.getOrNull() ?: break
            response.chunk.orEmpty().forEach { event ->
                val content = event.content
                val text = when (content) {
                    is RoomMessageEventContent.TextBased -> content.body
                    is RoomMessageEventContent.FileBased -> currentStrings.attachmentPrefix(content.body)
                    is RoomMessageEventContent.Location -> currentStrings.locationPrefix(content.body)
                    is StickerEventContent -> currentStrings.stickerPrefix(content.body)
                    is com.matrix.messenger.data.voice.VoiceAudioContent -> currentStrings.voiceMessagePrefix
                    is UnknownEventContent -> when (content.eventType) {
                        "m.poll.start", "org.matrix.msc3381.poll.start" -> currentStrings.pollPrefix
                        "m.beacon" -> currentStrings.liveLocationPrefix
                        else -> null
                    }
                    else -> null
                } ?: return@forEach
                entries += Entry(event.sender.full, event.originTimestamp, text)
            }
            pages++
            from = response.end
            if (response.chunk.isNullOrEmpty()) break
        }
        return if (html) {
            val rows = entries.joinToString("\n") { e ->
                val time = java.time.Instant.ofEpochMilli(e.ts).toString().replace("T", " ").substringBefore(".")
                val safeSender = e.sender.replace("<", "&lt;")
                val safeText = e.text.replace("&", "&amp;").replace("<", "&lt;").replace("\n", "<br/>")
                "<p><b>$safeSender</b> <span style=\"color:#888\">$time</span><br/>$safeText</p>"
            }
            ("<html><head><meta charset=\"utf-8\"><title>${currentStrings.exportHtmlTitle(roomId)}</title></head>" +
                "<body style=\"font-family:sans-serif;max-width:720px;margin:24px auto\"><h2>${currentStrings.exportHtmlHeading}</h2>" +
                "<p>${currentStrings.exportHtmlRoomLine(roomId)}</p><hr/>$rows</body></html>").encodeToByteArray()
        } else {
            val list = entries.joinToString(",\n") { e ->
                val safeBody = e.text.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\n")
                "{\"sender\":\"${e.sender}\",\"ts\":${e.ts},\"body\":\"$safeBody\"}"
            }
            "{\"room\":\"$roomId\",\"events\":[$list]}".encodeToByteArray()
        }
    }

    override suspend fun startVoiceBroadcast(roomId: String, chunkMs: Long) {
        val c = requireClient()
        val rId = RoomId(roomId)
        requireJoinedRoom(c, rId)
        if (broadcastJob?.isActive == true) error(currentStrings.broadcastAlreadyRunning)
        val deviceId = runCatching { c.api.device.getDevice(c.deviceId).getOrNull()?.deviceId }
            .getOrNull() ?: c.deviceId
        val infoId = c.api.room.sendStateEvent(
            rId,
            VoiceBroadcastInfoEventContent(deviceId = deviceId, live = true),
            stateKey = c.userId.full,
        ).getOrThrow().full
        broadcastChunkIndex = 0
        broadcastRoomId = roomId
        startVoiceBroadcastForeground(roomId = roomId)
        broadcastJob = repositoryScope.launch {
            try {
                while (isActive) {
                    val recorder = createVoiceRecorder()
                    if (!recorder.start()) {
                        logError("VoiceBroadcast", "recorder failed to start", null)
                        break
                    }
                    broadcastRecorder = recorder
                    delay(chunkMs)
                    broadcastRecorder = null
                    val path = recorder.stop()
                    if (path == null) {
                        logError("VoiceBroadcast", "chunk " + (broadcastChunkIndex + 1) + " empty", null)
                        continue
                    }
                    val wave = recorder.waveform
                    runCatching {
                        sendVoiceMessage(roomId, path, chunkMs, wave, referenceEventId = infoId)
                    }.onFailure { logError("VoiceBroadcast", "chunk " + (broadcastChunkIndex + 1) + " send failed", it) }
                    broadcastChunkIndex++
                    runCatching { com.matrix.messenger.platform.deleteFileIfExists(path) }
                }
            } finally {
                broadcastRecorder?.cancel()
                broadcastRecorder = null
                stopVoiceBroadcastForeground()
            }
        }
    }

    override suspend fun stopVoiceBroadcast(roomId: String) {
        broadcastJob?.cancel()
        broadcastJob = null
        broadcastRoomId = null
        val c = requireClient()
        val rId = RoomId(roomId)
        val current = runCatching {
            c.room.getState<VoiceBroadcastInfoEventContent>(rId, c.userId.full)
                .firstOrNull()?.content
        }.getOrNull() ?: return
        if (current.live) {
            c.api.room.sendStateEvent(
                rId,
                current.copy(
                    live = false,
                    lastChunkTs = kotlin.time.Clock.System.now().toEpochMilliseconds()
                ),
                stateKey = c.userId.full,
            ).getOrThrow()
        }
    }

    override suspend fun ignoreUser(userId: String) = setIgnoredUser(userId, true)

    override suspend fun unignoreUser(userId: String) = setIgnoredUser(userId, false)

    private suspend fun setIgnoredUser(userId: String, ignored: Boolean) {
        val c = requireClient()
        val target = UserId(userId)
        val current = c.api.user.getAccountData<IgnoredUserListEventContent>(userId = c.userId).getOrNull()
            ?: IgnoredUserListEventContent(emptyMap())
        val users = current.ignoredUsers.toMutableMap()
        if (ignored) users[target] = kotlinx.serialization.json.JsonObject(emptyMap())
        else users.keys.removeAll { it == target }
        c.api.user.setAccountData(IgnoredUserListEventContent(users), userId = c.userId).getOrThrow()
    }

    override fun getIgnoredUsersFlow(): Flow<Set<String>> = ignoredUsers

    override suspend fun changePassword(newPassword: String, currentPasswordProvider: suspend () -> String?, logoutDevices: Boolean) {
        val c = requireClient()
        // UIA carries the CURRENT password; the new one is the request body.
        val initial = c.api.authentication.changePassword(newPassword, logoutDevices).getOrThrow()
        completeUia(initial, currentPasswordProvider)
        if (logoutDevices) {
            // The other sessions are gone; this app ends its own session the same way.
            signOutActiveAfterServerChange("Logout after password change failed")
        }
    }

    /** The server already invalidated (or will not miss) the session: end it locally like a logout. */
    private suspend fun signOutActiveAfterServerChange(logMessage: String) {
        lifecycleMutex.withLock {
            val account = activeAccount ?: return@withLock
            forgetPushAccount(account)
            runCatching { client?.logout() }
                .onFailure { logError("MatrixRepository", logMessage, it) }
            finishSignOut(account.id)
            com.matrix.messenger.ui.settings.AppLockManager.resetAfterLogout()
            if (activeAccount == null) {
                _connectionState.value = ConnectionState.Disconnected("Logged out")
            } else {
                publishConnectionState()
            }
            reconcilePushRegistration()
        }
    }

    override suspend fun getThirdPartyIdentifiers(): List<com.matrix.messenger.data.model.ThirdPartyId> {
        val c = requireClient()
        return c.api.authentication.getThirdPartyIdentifiers().getOrThrow()
            .map {
                com.matrix.messenger.data.model.ThirdPartyId(
                    address = it.address,
                    isEmail = it.medium == Medium.EMAIL,
                    addedAt = it.addedAt,
                    validatedAt = it.validatedAt,
                )
            }
    }

    override suspend fun removeThirdPartyIdentifier(address: String): Boolean {
        val c = requireClient()
        val tpid = c.api.authentication.getThirdPartyIdentifiers().getOrThrow()
            .firstOrNull { it.address == address } ?: return false
        c.api.authentication.deleteThirdPartyIdentifiers(address, medium = tpid.medium).getOrThrow()
        return true
    }

    override suspend fun getRoomMediaPage(roomId: String, from: String?): com.matrix.messenger.data.model.RoomMediaPage {
        val c = requireClient()
        val rId = RoomId(roomId)
        val startToken: String = from ?: run {
            val lastEventId = runCatching { c.room.getById(rId).firstOrNull()?.lastRelevantEventId }.getOrNull()
                ?: return com.matrix.messenger.data.model.RoomMediaPage(emptyList(), null)
            runCatching { c.api.room.getEventContext(rId, lastEventId, limit = 1L).getOrThrow().start }.getOrNull()
                ?: return com.matrix.messenger.data.model.RoomMediaPage(emptyList(), null)
        }
        val response = runCatching {
            c.api.room.getEvents(
                rId, startToken,
                dir = GetEvents.Direction.BACKWARDS,
                limit = 50L,
                filter = """{"contains_url":true}""",
            ).getOrThrow()
        }.getOrElse {
            if (from != null) return com.matrix.messenger.data.model.RoomMediaPage(emptyList(), null)
            throw it
        }
        val items = response.chunk.orEmpty().mapNotNull { event ->
            val content = event.content
            val media = content.mediaReference() ?: return@mapNotNull null
            val url = media.file?.url ?: media.url ?: return@mapNotNull null
            val isVoice = content is com.matrix.messenger.data.voice.VoiceAudioContent ||
                (content is UnknownEventContent && content.eventType == "m.audio")
            com.matrix.messenger.data.model.RoomMediaItem(
                eventId = event.id.full,
                senderId = event.sender.full,
                senderName = c.resolveSenderName(rId, event.sender),
                body = when (content) {
                    is RoomMessageEventContent.FileBased -> content.body
                    is com.matrix.messenger.data.voice.VoiceAudioContent -> content.stockAudio.body
                    is StickerEventContent -> content.body
                    else -> currentStrings.attachmentFallback
                },
                timestamp = event.originTimestamp,
                url = url,
                encryptedFile = media.file,
                mimeType = media.mimeType,
                isVoice = isVoice,
            )
        }
        return com.matrix.messenger.data.model.RoomMediaPage(items, response.end)
    }

    override suspend fun getSpaceChildStates(spaceId: String): List<com.matrix.messenger.data.model.SpaceChildState> {
        val c = requireClient()
        val states = runCatching {
            c.room.getAllState(RoomId(spaceId), ChildEventContent::class).firstOrNull().orEmpty()
        }.getOrNull().orEmpty()
        return states.mapNotNull { (childRoomId, flow) ->
            val content = flow.filterNotNull().firstOrNull()?.content ?: return@mapNotNull null
            com.matrix.messenger.data.model.SpaceChildState(childRoomId, content.order, content.suggested)
        }
    }

    override suspend fun updateSpaceChild(spaceId: String, childRoomId: String, order: String?, suggested: Boolean) {
        val c = requireClient()
        val existing = runCatching {
            c.room.getState<ChildEventContent>(RoomId(spaceId), childRoomId).firstOrNull()?.content
        }.getOrNull()
        val via = existing?.via?.takeIf { it.isNotEmpty() } ?: setOf(c.userId.full.substringAfter(':'))
        c.api.room.sendStateEvent(
            RoomId(spaceId),
            ChildEventContent(order = order, suggested = suggested, via = via),
            stateKey = childRoomId,
        ).getOrThrow()
    }

    override suspend fun removeSpaceChild(spaceId: String, childRoomId: String) {
        val c = requireClient()
        // Removal per spec: empty m.space.child content (no via servers).
        c.api.room.sendStateEvent(
            RoomId(spaceId),
            ChildEventContent(via = emptySet()),
            stateKey = childRoomId,
        ).getOrThrow()
    }

    override suspend fun reorderSpaceChildren(spaceId: String, orderedChildRoomIds: List<String>) {
        val states = getSpaceChildStates(spaceId).associateBy { it.roomId }
        orderedChildRoomIds.forEachIndexed { index, childRoomId ->
            val current = states[childRoomId]
            val normalized = index.toString().padStart(10, '0')
            if (current?.order != normalized) {
                updateSpaceChild(spaceId, childRoomId, normalized, current?.suggested ?: false)
            }
        }
    }

    override suspend fun deleteMessages(roomId: String, eventIds: List<String>) {
        eventIds.forEach { deleteMessage(it, roomId) }
    }

    override suspend fun forwardMessages(targetRoomId: String, messages: List<com.matrix.messenger.data.model.Message>): Int {
        var forwarded = 0
        messages.forEach { message ->
            when {
                // Polls are recreated as a fresh poll in the target room (votes do not carry).
                message.poll != null -> sendPoll(
                    targetRoomId,
                    message.poll.question,
                    message.poll.answers.map { it.text },
                    disclosed = message.poll.disclosed,
                    maxSelections = message.poll.maxSelections,
                )
                message.messageType == com.matrix.messenger.data.model.MessageType.TEXT ->
                    sendTextMessage(targetRoomId, message.body)
                message.messageType == com.matrix.messenger.data.model.MessageType.EMOTE ->
                    sendEmoteMessage(targetRoomId, message.body)
                message.messageType == com.matrix.messenger.data.model.MessageType.STICKER -> {
                    val mxc = message.mediaUrl ?: return@forEach
                    sendStickerUrl(targetRoomId, mxc, message.body, "image/png")
                }
                else -> {
                    // Media: download (decrypt if needed), park in a temp file, resend per type.
                    val bytes = withContext(Dispatchers.IO) {
                        message.encryptedFile?.let { requireClient().media.getEncryptedMedia(it, maxSize = MAX_MEDIA_BYTES).getOrThrow().toRequiredByteArray() }
                            ?: message.mediaUrl?.let { requireClient().media.getMedia(it, maxSize = MAX_MEDIA_BYTES).getOrThrow().toRequiredByteArray() }
                    } ?: return@forEach
                    val mime = mediaMimeCache[message.eventId] ?: "application/octet-stream"
                    val suffix = com.matrix.messenger.data.repository.mediaSuffix(mime) ?: "bin"
                    val tempPath = "${attachmentsDir()}/forward-${kotlin.random.Random.nextLong(1_000_000_000L)}.$suffix"
                    writeFileBytes(tempPath, bytes)
                    try {
                        sendFileMessage(targetRoomId, tempPath, mime, null)
                    } finally {
                        deleteFileIfExists(tempPath)
                    }
                }
            }
            forwarded++
        }
        return forwarded
    }

    override suspend fun deactivateAccount(eraseData: Boolean, passwordProvider: suspend () -> String?) {
        val c = requireClient()
        val initial = c.api.authentication.deactivateAccount(erase = eraseData).getOrThrow()
        completeUia(initial, passwordProvider)
        // The account no longer exists on the server; leave no local session behind either.
        signOutActiveAfterServerChange("Store cleanup after deactivation failed")
    }

    override suspend fun startLiveLocationShare(roomId: String, durationMs: Long, description: String?) {
        val c = requireClient()
        val rId = RoomId(roomId)
        requireJoinedRoom(c, rId)
        val now = kotlin.time.Clock.System.now().toEpochMilliseconds()
        val infoId = c.api.room.sendStateEvent(
            rId,
            BeaconInfoEventContent(description = description, timeout = durationMs, live = true, ts = now),
            stateKey = c.userId.full,
        ).getOrThrow().full
        liveLocationRoomId = roomId
        startLiveLocationForeground(durationMs, description, roomId)
        liveLocationJob?.cancel()
        liveLocationJob = repositoryScope.launch {
            val deadline = now + durationMs
            try {
                while (isActive && kotlin.time.Clock.System.now().toEpochMilliseconds() < deadline) {
                    getCurrentLocation()?.let { loc ->
                        runCatching {
                            sendRoomEvent(
                                c, rId,
                                BeaconEventContent(
                                    location = BeaconEventContent.BeaconLocation(com.matrix.messenger.data.model.GeoUri.toGeoUri(loc)),
                                    ts = kotlin.time.Clock.System.now().toEpochMilliseconds(),
                                    relatesTo = RelatesTo.Reference(EventId(infoId)),
                                )
                            )
                        }.onFailure { logError("LiveLocation", "beacon send failed", it) }
                    }
                    delay(LIVE_LOCATION_BEACON_INTERVAL_MS)
                }
            } finally {
                // Share expired on its own: drop the foreground service too.
                stopLiveLocationForeground()
            }
        }
    }

    override suspend fun stopLiveLocationShare(roomId: String) {
        liveLocationJob?.cancel()
        liveLocationJob = null
        liveLocationRoomId = null
        stopLiveLocationForeground()
        val c = requireClient()
        val rId = RoomId(roomId)
        val current = runCatching {
            c.room.getState<BeaconInfoEventContent>(rId, c.userId.full)
                .firstOrNull()?.content
        }.getOrNull() ?: return
        if (current.live) {
            c.api.room.sendStateEvent(
                rId,
                current.copy(live = false),
                stateKey = c.userId.full,
            ).getOrThrow()
        }
    }

    override fun getReadReceiptsFlow(roomId: String): Flow<Map<String, List<ReadReceipt>>> = _clientState.flatMapLatest { c ->
        if (c == null) {
            flowOf(emptyMap())
        } else {
            val rId = RoomId(roomId)
            c.user.loadMembers(rId, wait = false)
            c.user.getAllReceipts(rId).flatMapLatest { byUser ->
                val entries = byUser.filterKeys { it != c.userId }.map { (userId, receiptFlow) ->
                    receiptFlow.map { userReceipts ->
                        val eventId = userReceipts?.receipts
                            ?.get(de.connect2x.trixnity.core.model.events.m.ReceiptType.Read)
                            ?.eventId?.full
                        userId to eventId
                    }
                }
                if (entries.isEmpty()) {
                    flowOf(emptyMap())
                } else {
                    combine(entries) { pairs: Array<Pair<UserId, String?>> ->
                        val byEvent = mutableMapOf<String, MutableList<UserId>>()
                        pairs.forEach { (userId, eventId) ->
                            if (eventId != null) byEvent.getOrPut(eventId) { mutableListOf() }.add(userId)
                        }
                        byEvent
                    }.flatMapLatest { byEvent ->
                        c.user.getAll(rId).flatMapLatest { members ->
                            flowOf(byEvent.mapValues { (_, userIds) ->
                                userIds.mapNotNull { userId ->
                                    val member = members[userId]?.firstOrNull()
                                    ReadReceipt(
                                        userId = userId.full,
                                        name = member?.name,
                                        avatarUrl = member?.event?.content?.avatarUrl
                                    )
                                }
                            })
                        }
                    }
                }
            }
        }
    }

    override suspend fun setRoomName(roomId: String, name: String) {
        requireClient().api.room.sendStateEvent(RoomId(roomId), NameEventContent(name = name)).getOrThrow()
    }

    override suspend fun setRoomTopic(roomId: String, topic: String) {
        requireClient().api.room.sendStateEvent(RoomId(roomId), TopicEventContent(topic = topic)).getOrThrow()
    }

    override suspend fun setRoomAvatar(roomId: String, filePath: String) {
        val c = requireClient()
        val bytes = readFileBytes(filePath)
        require(bytes.isNotEmpty()) { currentStrings.selectedFileEmpty }
        val contentType = runCatching { ContentType.parse(mimeTypeForFile(filePath)) }
            .getOrElse { ContentType.Application.OctetStream }
        val mxc = uploadBytes(c, bytes, contentType)
        c.api.room.sendStateEvent(RoomId(roomId), AvatarEventContent(url = mxc)).getOrThrow()
    }

    override suspend fun setRoomRetention(roomId: String, maxLifetimeMs: Long?) {
        requireClient().api.room.sendStateEvent(
            RoomId(roomId),
            com.matrix.messenger.data.retention.RoomRetentionEventContent(maxLifetimeMs = maxLifetimeMs)
        ).getOrThrow()
    }

    override suspend fun enableRoomEncryption(roomId: String) {
        requireClient().api.room.sendStateEvent(RoomId(roomId), EncryptionEventContent()).getOrThrow()
    }

    override suspend fun kickUser(roomId: String, userId: String) {
        requireClient().api.room.kickUser(RoomId(roomId), UserId(userId)).getOrThrow()
    }

    override suspend fun banUser(roomId: String, userId: String, reason: String?) {
        requireClient().api.room.banUser(RoomId(roomId), UserId(userId), reason).getOrThrow()
    }

    override suspend fun unbanUser(roomId: String, userId: String) {
        requireClient().api.room.unbanUser(RoomId(roomId), UserId(userId)).getOrThrow()
    }

    override suspend fun setUserPowerLevel(roomId: String, userId: String, level: Long) {
        val c = requireClient()
        val rId = RoomId(roomId)
        val current = c.room.getState<PowerLevelsEventContent>(rId).firstOrNull()?.content
            ?: PowerLevelsEventContent()
        val updated = current.copy(users = current.users + (UserId(userId) to level))
        c.api.room.sendStateEvent(rId, updated).getOrThrow()
    }

    private val _mutedRooms = MutableStateFlow<Set<String>>(emptySet())

    override fun mutedRoomsFlow(): StateFlow<Set<String>> = _mutedRooms.asStateFlow()

    override suspend fun isRoomMuted(roomId: String): Boolean = _mutedRooms.value.contains(roomId)

    override suspend fun setRoomMuted(roomId: String, muted: Boolean) {
        setRoomNotificationLevel(roomId, if (muted) RoomNotificationLevel.MUTE else RoomNotificationLevel.ALL_MESSAGES)
    }

    private var defaultLevelApplied = false
    private val knownRoomIds = mutableSetOf<String>()

    /** Applies the default notification level to rooms that appeared after startup. */
    private suspend fun applyDefaultLevelForNewRooms(rooms: List<ChatRoom>) {
        if (!defaultLevelApplied) {
            knownRoomIds.addAll(rooms.map { it.roomId })
            defaultLevelApplied = true
            return
        }
        val fresh = rooms.filter { it.roomId !in knownRoomIds }
        knownRoomIds.addAll(rooms.map { it.roomId })
        if (fresh.isEmpty()) return
        val stored = runCatching { accountPrefs().readRoomNotificationLevels() }.getOrDefault(emptyMap())
        val default = runCatching { accountPrefs().readDefaultNotificationLevel() }.getOrNull() ?: return
        if (default == RoomNotificationLevel.ALL_MESSAGES.name) return
        fresh.filter { !stored.containsKey(it.roomId) }.forEach { room ->
            runCatching {
                setRoomNotificationLevel(room.roomId, RoomNotificationLevel.valueOf(default))
            }
        }
    }

    override suspend fun setDefaultNotificationLevel(level: RoomNotificationLevel) {
        accountPrefs().saveDefaultNotificationLevel(level.name)
    }

    override suspend fun getDefaultNotificationLevel(): RoomNotificationLevel =
        RoomNotificationLevel.fromStored(accountPrefs().readDefaultNotificationLevel())

    override suspend fun getRoomNotificationLevel(roomId: String): RoomNotificationLevel {
        val api = requireClient().api.push
        val rule = api.getPushRules().getOrThrow().global.room.orEmpty().firstOrNull { it.ruleId == roomId && it.enabled }
        val level = when {
            rule == null -> RoomNotificationLevel.ALL_MESSAGES
            rule.actions.isEmpty() -> RoomNotificationLevel.MUTE
            rule.actions.any { it is PushAction.Notify } -> RoomNotificationLevel.ALL_MESSAGES
            else -> RoomNotificationLevel.MENTIONS_ONLY
        }
        persistNotificationLevel(roomId, level)
        return level
    }

    private suspend fun persistNotificationLevel(roomId: String, level: RoomNotificationLevel) {
        val prefs = accountPrefs()
        val levels = prefs.readRoomNotificationLevels().toMutableMap()
        if (level == RoomNotificationLevel.ALL_MESSAGES) levels.remove(roomId) else levels[roomId] = level.name
        prefs.saveRoomNotificationLevels(levels)
    }

    override suspend fun setRoomNotificationLevel(roomId: String, level: RoomNotificationLevel) {
        val c = requireClient()
        val ruleId = RoomId(roomId).full
        when (level) {
            RoomNotificationLevel.ALL_MESSAGES -> {
                val exists = c.api.push.getPushRules().getOrThrow().global.room.orEmpty().any { it.ruleId == ruleId }
                if (exists) c.api.push.deletePushRule(scope = "global", kind = PushRuleKind.ROOM, ruleId = ruleId).getOrThrow()
            }
            RoomNotificationLevel.MENTIONS_ONLY -> {
                c.api.push.setPushRule(
                    scope = "global",
                    kind = PushRuleKind.ROOM,
                    ruleId = ruleId,
                    pushRule = SetPushRule.Request(
                        actions = setOf(PushAction.Unknown("dont_notify", JsonPrimitive("dont_notify")))
                    )
                ).getOrThrow()
            }
            RoomNotificationLevel.MUTE -> {
                c.api.push.setPushRule(
                    scope = "global",
                    kind = PushRuleKind.ROOM,
                    ruleId = ruleId,
                    pushRule = SetPushRule.Request(actions = emptySet())
                ).getOrThrow()
            }
        }
        persistNotificationLevel(roomId, level)
        _mutedRooms.value = mutedRoomsFrom(accountPrefs())
    }

    override fun getRoomTrustFlow(roomId: String): Flow<RoomTrust> = _clientState.flatMapLatest { c ->
        if (c == null) {
            flowOf(RoomTrust(isEncrypted = false, verified = null))
        } else {
            val rId = RoomId(roomId)
            val keyService = c.di.get<KeyService>()
            val userService = c.di.get<UserService>()
            c.room.getById(rId).flatMapLatest { room ->
                if (room == null || !room.encrypted) {
                    flowOf(RoomTrust(isEncrypted = false, verified = null))
                } else {
                    // Fetch the full member list (store keeps updating it via sync).
                    c.user.loadMembers(rId, wait = false)
                    c.user.getAll(rId).flatMapLatest { members ->
                        val userIds = members.keys.toList()
                        if (userIds.isEmpty() || userIds.size > TRUST_MAX_MEMBERS) {
                            flowOf(RoomTrust(isEncrypted = true, verified = null))
                        } else {
                            combine(userIds.map { userId -> keyService.getTrustLevel(userId) }) { levels ->
                                RoomTrust(
                                    isEncrypted = true,
                                    // Element-style strictness: every member's identity must
                                    // be cross-signed AND verified; anything else = warning.
                                    verified = levels.all { it is UserTrustLevel.CrossSigned && it.verified }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    override fun getOwnSessionVerifiedFlow(): Flow<Boolean?> = _clientState.flatMapLatest { c ->
        if (c == null) {
            flowOf(null)
        } else {
            c.di.get<KeyService>().getTrustLevel(c.userId, c.deviceId).map { level ->
                when (level) {
                    is DeviceTrustLevel.CrossSigned -> level.verified
                    is DeviceTrustLevel.Valid -> level.verified
                    else -> null
                }
            }
        }
    }

    override val selfVerification: Flow<SelfVerificationInfo> = _clientState.flatMapLatest { c ->
        if (c == null) {
            flowOf(SelfVerificationInfo(verified = null))
        } else {
            val service = c.di.get<VerificationService>()
            service.getSelfVerificationMethods().map { methods ->
                when (methods) {
                    is VerificationService.SelfVerificationMethods.AlreadyCrossSigned ->
                        SelfVerificationInfo(verified = true)
                    is VerificationService.SelfVerificationMethods.CrossSigningEnabled -> SelfVerificationInfo(
                        verified = false,
                        canVerifyWithRecoveryKey = methods.methods.any { it is SelfVerificationMethod.AesHmacSha2RecoveryKey },
                        canVerifyWithPassphrase = methods.methods.any { it is SelfVerificationMethod.AesHmacSha2RecoveryKeyWithPbkdf2Passphrase },
                    )
                    is VerificationService.SelfVerificationMethods.NoCrossSigningEnabled ->
                        SelfVerificationInfo(verified = false)
                    is VerificationService.SelfVerificationMethods.PreconditionsNotMet ->
                        SelfVerificationInfo(verified = null)
                }
            }
        }
    }

    override suspend fun verifySelfWithSecret(secret: String): Result<Unit> {
        val service = requireClient().di.get<VerificationService>()
        val methods = service.getSelfVerificationMethods().first()
        if (methods !is VerificationService.SelfVerificationMethods.CrossSigningEnabled) {
            return Result.failure(IllegalStateException(currentStrings.crossSigningNotConfigured))
        }
        val recoveryKeyMethod = methods.methods
            .filterIsInstance<SelfVerificationMethod.AesHmacSha2RecoveryKey>().firstOrNull()
        val passphraseMethod = methods.methods
            .filterIsInstance<SelfVerificationMethod.AesHmacSha2RecoveryKeyWithPbkdf2Passphrase>().firstOrNull()
        val result = recoveryKeyMethod?.verify(secret)
            ?: passphraseMethod?.verify(secret)
            ?: return Result.failure(IllegalStateException(currentStrings.verificationMethodUnavailable))
        return result
    }

    override suspend fun exportRoomKeys(passphrase: String): ByteArray {
        val c = requireClient()
        val pickleKey = checkNotNull(c.di.get<AccountStore>().getAccount()?.olmPickleKey) {
            currentStrings.encryptionKeysUnavailable
        }
        val transactionManager = c.di.get<StoreTransactionManager>()
        val inboundSessionRepository = c.di.get<InboundMegolmSessionRepository>()
        val backupService = c.di.get<KeyBackupService>(named<KeyBackupService>())
        val driver = c.di.get<CryptoDriver>()

        // All known sessions: server key backup + every local session, including left rooms.
        val sessionIds = mutableSetOf<Pair<RoomId, String>>()
        val serverSessionIds = mutableSetOf<Pair<RoomId, String>>()
        val backupVersion = backupService.version.value
        if (backupVersion != null) {
            val serverRooms = try {
                c.api.key.getRoomKeys(backupVersion.version).getOrThrow().rooms
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                // Offline export still contains every readable local key. If the server
                // enumeration succeeded but a known session is missing, the check below fails.
                logError("KeyBackup", "Server key enumeration unavailable; exporting local keys", e)
                null
            }
            serverRooms?.forEach { (roomId, roomBackup) ->
                roomBackup.sessions.keys.forEach { sessionId ->
                    sessionIds += roomId to sessionId
                    serverSessionIds += roomId to sessionId
                }
            }
        }
        // Pull only server-backed sessions into the local store. Calling loadMegolmSession for
        // local-only ids can wait forever when no backup version is active.
        serverSessionIds.forEach { (roomId, sessionId) ->
            try {
                withTimeoutOrNull(10.seconds) { backupService.loadMegolmSession(roomId, sessionId) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                // The final missing-session check turns this into an explicit incomplete export.
                logError("KeyBackup", "Could not load a session for export", e)
            }
        }
        // Read the repository directly: enumerating only current rooms would omit keys
        // of left/archived rooms, and notBackedUpInboundMegolmSessions omits backed-up keys.
        val localKeys = transactionManager.readTransaction { inboundSessionRepository.getAll() }
            .filterIsInstance<StoredInboundMegolmSession.Key>()
        val localSessionIds = localKeys.mapTo(mutableSetOf()) { it.roomId to it.sessionId }
        sessionIds.addAll(localSessionIds)
        val missingSessions = sessionIds - localSessionIds
        check(missingSessions.isEmpty()) { currentStrings.keyExportIncomplete }

        val exported = localKeys.map { stored ->
            val exportedSessionKey = useAll(
                {
                    driver.megolm.inboundGroupSession.fromPickle(
                        stored.pickled,
                        driver.key.pickleKey(pickleKey),
                    )
                },
                { inbound ->
                    runCatching { inbound.exportAt(stored.firstKnownIndex.toInt()) }.getOrNull()
                        ?: inbound.exportAtFirstKnownIndex()
                },
            ) { _, exportedKey -> exportedKey.base64 }
            val forwardingKeyChain = when (val source = stored.source) {
                is InboundMegolmSessionSource.UnauthenticatedBackup -> source.forwardingKeyChain.orEmpty()
                is InboundMegolmSessionSource.KeyRequest -> source.forwardingKeyChain
                else -> emptyList()
            }
            ExportedSession(
                roomId = stored.roomId.full,
                sessionId = stored.sessionId,
                sessionKey = exportedSessionKey,
                senderKey = stored.senderKey.value,
                senderClaimedKeys = mapOf(KeyAlgorithm.Ed25519.name to stored.senderSigningKey.value),
                forwardingCurve25519KeyChain = forwardingKeyChain.map { it.value },
            )
        }
        return encodeRoomKeysExport(exported, passphrase)
    }

    override suspend fun importRoomKeys(bytes: ByteArray, passphrase: String): Int {
        val c = requireClient()
        val pickleKey = checkNotNull(c.di.get<AccountStore>().getAccount()?.olmPickleKey) {
            currentStrings.encryptionKeysUnavailable
        }
        val olmCryptoStore = c.di.get<OlmCryptoStore>()
        val transactionManager = c.di.get<StoreTransactionManager>()
        val driver = c.di.get<CryptoDriver>()
        val sessions = decodeRoomKeysExport(bytes, passphrase)
        var imported = 0
        sessions.forEach { session ->
            val roomId = RoomId(session.roomId)
            val senderSigningKey = checkNotNull(session.senderClaimedKeys[KeyAlgorithm.Ed25519.name]) {
                "Missing ed25519 sender_claimed_keys for session ${session.sessionId}"
            }
            val forwardingKeyChain = session.forwardingCurve25519KeyChain.map {
                KeyValue.Curve25519KeyValue(it)
            }
            val (firstKnownIndex, pickled) = useAll(
                { driver.megolm.exportedSessionKey(session.sessionKey) },
                { exportedKey -> driver.megolm.inboundGroupSession.import(exportedKey) },
            ) { _, importedSession ->
                importedSession.firstKnownIndex to importedSession.pickle(driver.key.pickleKey(pickleKey))
            }
            transactionManager.writeTransaction {
                olmCryptoStore.updateInboundMegolmSession(
                    sessionId = session.sessionId,
                    roomId = roomId,
                ) { old ->
                    if (old is StoredInboundMegolmSession.Key &&
                        old.firstKnownIndex <= firstKnownIndex.toLong()
                    ) {
                        old
                    } else {
                        StoredInboundMegolmSession.Key(
                            senderKey = KeyValue.Curve25519KeyValue(session.senderKey),
                            senderSigningKey = KeyValue.Ed25519KeyValue(senderSigningKey),
                            sessionId = session.sessionId,
                            roomId = roomId,
                            firstKnownIndex = firstKnownIndex.toLong(),
                            source = InboundMegolmSessionSource.UnauthenticatedBackup(
                                forwardingKeyChain = forwardingKeyChain.takeIf { it.isNotEmpty() },
                            ),
                            hasBeenBackedUp = false,
                            sharedHistory = false,
                            pickled = pickled,
                        )
                    }
                }
            }
            imported++
        }
        return imported
    }

    override suspend fun setPinnedMessage(roomId: String, eventId: String, pinned: Boolean) {
        val c = requireClient()
        val rId = RoomId(roomId)
        val current = c.room.getState<PinnedEventsEventContent>(rId).firstOrNull()?.content?.pinned
            ?: emptyList()
        val eId = EventId(eventId)
        val updated = if (pinned) (current + eId).distinct() else current - eId
        c.api.room.sendStateEvent(rId, PinnedEventsEventContent(updated), stateKey = "").getOrThrow()
    }

    override suspend fun sendTypingNotification(roomId: String, isTyping: Boolean) {
        val c = requireClient()
        c.api.room.setTyping(RoomId(roomId), c.userId, isTyping).getOrThrow()
    }

    override fun getTypingUsersFlow(roomId: String): Flow<List<String>> = _clientState.flatMapLatest { c ->
        if (c == null) {
            flowOf(emptyList())
        } else {
            c.room.usersTyping.transformLatest { typing ->
                val rId = RoomId(roomId)
                val users = typing[rId]?.users?.filter { it != c.userId }.orEmpty()
                if (users.isEmpty()) {
                    emit(emptyList())
                    return@transformLatest
                }
                emit(users.map { userId ->
                    c.resolveSenderName(rId, userId)
                        ?: userId.full.substringBefore(":").removePrefix("@")
                })
                // Fallback expiry: show the indicator for a bounded time after the last update.
                delay(TYPING_DISPLAY_TIMEOUT_MS)
                emit(emptyList())
            }
        }
    }

    override suspend fun unreact(roomId: String, eventId: String, reaction: String) {
        val c = requireClient()
        val rId = RoomId(roomId)
        val target = EventId(eventId)
        val events = c.room.getLastTimelineEvents(rId)
            .toFlowList(pageSizeFor(roomId)).firstOrNull().orEmpty()
            .mapNotNull { it.firstOrNull() }
        val mine = events.lastOrNull { timelineEvent ->
            val content = timelineEvent.content?.getOrNull() as? ReactionEventContent ?: return@lastOrNull false
            val annotation = content.relatesTo as? RelatesTo.Annotation ?: return@lastOrNull false
            annotation.eventId == target && annotation.key == reaction && timelineEvent.sender == c.userId
        }
        val reactionEventId = mine?.event?.id ?: return
        c.api.room.redactEvent(rId, reactionEventId).getOrThrow()
    }

    override suspend fun sendReaction(eventId: String, reaction: String) {
        val c = requireClient()
        val roomId = eventRoomMap[eventId] ?: error(currentStrings.roomForEventNotFound)
        c.room.sendMessage(RoomId(roomId)) { react(EventId(eventId), reaction) }
    }

    override suspend fun editMessage(eventId: String, roomId: String, newText: String) {
        requireClient().room.sendMessage(RoomId(roomId)) {
            replace(EventId(eventId))
            text(newText)
        }
    }

    override suspend fun deleteMessage(eventId: String, roomId: String) {
        requireClient().api.room.redactEvent(RoomId(roomId), EventId(eventId), reason = currentStrings.redactionReason).getOrThrow()
    }

    override suspend fun uploadAvatar(filePath: String, mimeType: String) {
        val c = requireClient()
        val bytes = readFileBytes(filePath)
        require(bytes.isNotEmpty()) { currentStrings.selectedFileEmpty }
        require(mimeType.startsWith("image/")) { currentStrings.chooseImageFile }
        val contentType = ContentType.parse(mimeType)
        val mxc = uploadBytes(c, bytes, contentType)
        c.setProfileField(ProfileField.AvatarUrl(mxc)).getOrThrow()
        _currentUser.value = _currentUser.value?.copy(avatarUrl = mxc)
    }

    override suspend fun setDisplayName(name: String) {
        requireClient().setProfileField(ProfileField.DisplayName(name)).getOrThrow()
        _currentUser.value = _currentUser.value?.copy(displayName = name)
    }

    override suspend fun getDevices(): List<DeviceInfo> =
        requireClient().api.device.getDevices().getOrThrow().map {
            DeviceInfo(
                deviceId = it.deviceId,
                displayName = it.displayName,
                lastSeenIp = it.lastSeenIp,
                lastSeenTs = it.lastSeenTs
            )
        }

    override suspend fun renameDevice(deviceId: String, newName: String) {
        requireClient().api.device.updateDevice(deviceId, displayName = newName).getOrThrow()
    }

    override suspend fun deleteDevice(deviceId: String, passwordProvider: suspend () -> String?) {
        val uia = requireClient().api.device.deleteDevice(deviceId).getOrThrow()
        completeUia(uia, passwordProvider)
    }

    override suspend fun currentDeviceId(): String? = client?.deviceId

    override suspend fun currentUserId(): String? = client?.userId?.full

    override fun getKeyBackupVersionFlow(): Flow<String?> = _clientState.flatMapLatest { c ->
        if (c == null) flowOf(null)
        // Trixnity binds KeyBackupService with a named qualifier: a plain get()
        // throws NoDefinitionFoundException (seen in error.log on the devices screen).
        else c.di.get<KeyBackupService>(named<KeyBackupService>()).version.map { it?.version }
    }

    override suspend fun bootstrapKeyBackup(passwordProvider: suspend () -> String?): String {
        val keyService = requireClient().di.get<KeyService>()
        val bootstrap = keyService.bootstrapCrossSigning()
        completeUia(bootstrap.result.getOrThrow(), passwordProvider)
        return bootstrap.recoveryKey
    }

    /**
     * Walks a UIA (user interactive auth) session to completion: if the server
     * asks for a password-only flow, [passwordProvider] is queried; null cancels.
     */
    private suspend fun <T> completeUia(initial: UIA<T>, passwordProvider: suspend () -> String?): T {
        var current = initial
        var attempts = 0
        while (true) {
            current = when (val uia = current) {
                is UIA.Success -> return uia.value
                is UIA.Step -> authenticateUia(uia, passwordProvider, ++attempts)
                is UIA.Error -> authenticateUia(uia, passwordProvider, ++attempts)
            }
        }
    }

    private suspend fun <T> authenticateUia(
        uia: UIA<T>,
        passwordProvider: suspend () -> String?,
        attempt: Int
    ): UIA<T> {
        if (attempt > 3) throw IllegalStateException(currentStrings.tooManyConfirmAttempts)
        val state = when (uia) {
            is UIA.Step -> uia.state
            is UIA.Error -> uia.state
            else -> throw IllegalStateException("Unexpected UIA state")
        }
        val passwordOnlyFlow = state.flows.any { flow -> flow.stages.all { it == AuthenticationType.Password } }
        if (!passwordOnlyFlow) {
            throw IllegalStateException(currentStrings.unsupportedAuthType)
        }
        val password = passwordProvider() ?: throw kotlinx.coroutines.CancellationException("uia cancelled")
        val userId = client?.userId ?: throw IllegalStateException(currentStrings.notSignedIn)
        val localpart = userId.full.removePrefix("@").substringBefore(":")
        val request = AuthenticationRequest.Password(IdentifierType.User(localpart), password)
        val next = when (uia) {
            is UIA.Step -> uia.authenticate(request)
            is UIA.Error -> uia.authenticate(request)
            else -> error("unreachable")
        }
        return next.getOrElse { throw IllegalStateException(currentStrings.wrongPasswordOrServerRefusal) }
    }

    // --- Interactive device verification (emoji SAS) ---

    private var lastActiveVerification: de.connect2x.trixnity.client.verification.ActiveDeviceVerification? = null
    private var currentComparison: ActiveSasVerificationState.ComparisonByUser? = null
    private val verificationRefresh = MutableStateFlow(0)
    private var activeUserVerification: ActiveUserVerification? = null
    private val userVerificationState = MutableStateFlow<VerificationUiState>(VerificationUiState.Idle)

    override val verificationState: Flow<VerificationUiState> =
        userVerificationState.flatMapLatest { userState ->
            if (userState != VerificationUiState.Idle) {
                // an in-room verification started from the chat drives the UI
                flowOf(userState)
            } else {
                combine(_clientState, verificationRefresh) { c, _ -> c }
                    .flatMapLatest { c ->
                        val service = c?.di?.get<VerificationService>()
                            ?: return@flatMapLatest flowOf(VerificationUiState.Idle)
                        service.activeDeviceVerification.flatMapLatest { active ->
                            if (active == null) {
                                lastActiveVerification = null
                                currentComparison = null
                                flowOf(VerificationUiState.Idle)
                            } else {
                                lastActiveVerification = active
                                active.state.flatMapLatest { state -> handleVerificationState(state) }
                            }
                        }
                    }
            }
        }

    override suspend fun startDeviceVerification(deviceId: String) {
        val c = requireClient()
        val service = c.di.get<VerificationService>()
        // A stale active verification (e.g. a request nobody accepted within the
        // 10-minute window) makes trixnity auto-cancel every new request.
        runCatching { service.activeDeviceVerification.value?.cancel() }
        service.createDeviceVerificationRequest(c.userId, setOf(deviceId))
            .getOrThrow()
        verificationRefresh.value++
    }



    override suspend fun confirmVerification(matches: Boolean) {
        val comparison = currentComparison ?: return
        currentComparison = null
        if (matches) comparison.match() else comparison.noMatch()
    }

    override suspend fun cancelVerification() {
        activeUserVerification?.cancel("cancelled by user")
        userVerificationState.value = VerificationUiState.Idle
        lastActiveVerification?.cancel("cancelled by user")
        currentComparison = null
    }

    private fun handleVerificationState(state: ActiveVerificationState): Flow<VerificationUiState> =
        when (state) {
            is ActiveVerificationState.TheirRequest -> {
                repositoryScope.launch {
                    runCatching { state.ready() }
                        .onFailure { e -> logError("Verification", "sending ready failed", e) }
                        .onSuccess { logError("Verification", "ready sent", null) }
                }
                flowOf(VerificationUiState.Waiting)
            }
            is ActiveVerificationState.Ready -> {
                repositoryScope.launch {
                    runCatching {
                        if (state.methods.any { it is VerificationMethod.Sas }) {
                            state.start(VerificationMethod.Sas)
                        } else {
                            error("Element ready methods do not include SAS: ${state.methods}")
                        }
                    }
                        .onSuccess { logError("Verification", "SAS start sent", null) }
                        .onFailure { e -> logError("Verification", "sending SAS start failed", e) }
                }
                flowOf(VerificationUiState.Waiting)
            }
            is ActiveVerificationState.Start -> when (val method = state.method) {
                is ActiveSasVerificationMethod -> method.state.mapLatest { sas -> handleSasState(sas) }
                else -> flowOf(VerificationUiState.Waiting)
            }
            ActiveVerificationState.Done -> {
                currentComparison = null
                flowOf(VerificationUiState.Done)
            }
            is ActiveVerificationState.Cancel -> {
                currentComparison = null
                logError(
                    "Verification",
                    "Verification cancelled by peer: code=${state.content.code::class.simpleName} " +
                        "(${state.content.code.value}) reason=${state.content.reason}",
                    null
                )
                flowOf(VerificationUiState.Cancelled(state.content.reason))
            }
            else -> flowOf(VerificationUiState.Waiting)
        }

    private fun handleSasState(sas: ActiveSasVerificationState): VerificationUiState = when (sas) {
        is ActiveSasVerificationState.TheirSasStart -> {
            repositoryScope.launch {
                runCatching { sas.accept() }
                    .onFailure { e -> logError("Verification", "sending accept failed", e) }
                    .onSuccess { logError("Verification", "accept sent", null) }
            }
            VerificationUiState.Waiting
        }
        is ActiveSasVerificationState.ComparisonByUser -> {
            logError("Verification", "SAS comparison reached - emojis ready", null)
            currentComparison = sas
            VerificationUiState.Compare(
                theirUserId = lastActiveVerification?.theirUserId?.full ?: "",
                theirDeviceId = lastActiveVerification?.theirDeviceId,
                emojis = sas.emojis,
                decimal = sas.decimal
            )
        }
        else -> VerificationUiState.Waiting
    }

    private suspend fun requireJoinedRoom(c: MatrixClient, roomId: RoomId): Room =
        withTimeout(STATE_FETCH_TIMEOUT_MS) {
            c.room.getById(roomId).filterNotNull().first().also {
                check(it.membership == Membership.JOIN) { "You must join the room before sending" }
            }
        }

    private suspend fun sendRoomEvent(c: MatrixClient, roomId: RoomId, content: MessageEventContent) {
        val room = requireJoinedRoom(c, roomId)
        withTimeout(60_000) {
            sendUploadedRoomEvent(
                roomId, content, room.encrypted,
                encrypt = { body, id -> c.roomEventEncryptionServices.encrypt(body, id) },
                send = { id, body -> c.api.room.sendMessageEvent(id, body).getOrThrow() }
            )
        }
    }

    private fun requireClient(): MatrixClient = client ?: error(currentStrings.notSignedIn)

    private fun mimeTypeForFile(filePath: String): String =
        when (filePath.substringAfterLast('.').lowercase()) {
            "png" -> "image/png"
            "jpg", "jpeg" -> "image/jpeg"
            "gif" -> "image/gif"
            "webp" -> "image/webp"
            "svg" -> "image/svg+xml"
            else -> "application/octet-stream"
        }

    /**
     * Drops file/image/video/audio rows from the outbox. Trixnity 4.9.2's outbox
     * sender re-"uploads" the content url of ANY FileBased row unconditionally
     * (fileRoomMessageEventContentMediaUploader calls upload() even for a plain
     * mxc:// url), which throws and crashes its retry loop forever — silently
     * blocking ALL later messages (texts included) behind it. File messages are
     * therefore sent via the API directly (see sendFileMessage) and any file row
     * found in the persistent outbox is poison from an older run: remove it.
     */
    private fun purgeUnsendableOutbox(c: MatrixClient) {
        repositoryScope.launch {
            runCatching {
                val outbox = c.room.getOutbox().first()
                outbox.forEach { entryFlow ->
                    val message = runCatching { entryFlow.first() }.getOrNull() ?: return@forEach
                    if (message?.sentAt == null) {
                        runCatching {
                            c.room.cancelSendMessage(message.roomId, message.transactionId)
                        }.onSuccess {
                            logError(
                                "Chat",
                                "Purged stale outbox message ${message.transactionId}",
                                null
                            )
                        }
                    }
                }
            }.onFailure { t ->
                logError("Chat", "Outbox purge failed", t)
            }
        }
    }

    /** Binds [c] as the running client of [account]; any previous client is released first. */
    private suspend fun attachClient(c: MatrixClient, account: StoredAccount) {
        if (client != null) detachClient()
        resetAccountState()
        activeAccount = account
        val prefs = AccountStorage.preferences(account.id)
        accountPrefsField = prefs
        baseUrl = account.homeServer.trimEnd('/')
        client = c
        _mutedRooms.value = mutedRoomsFrom(prefs)
        botRulesState.value = runCatching { prefs.readBotRules() }.getOrDefault(BotRules())
        // The local API of the bot lives as long as the session does.
        startBotService(prefs)
        // Keep sendable messages: routine startup must not discard the outbox.
        MediaBytesProvider.resolver = { file ->
            c.media.getEncryptedMedia(file, maxSize = MAX_MEDIA_BYTES).getOrThrow().toRequiredByteArray()
        }
        // Plain mxc media downloads through the authenticated client (the legacy
        // unauthenticated endpoint 404s on enforcing homeservers like matrix.org).
        MediaBytesProvider.mxcResolver = { mxc ->
            c.media.getMedia(mxc, maxSize = MAX_MEDIA_BYTES).getOrThrow().toRequiredByteArray()
        }
        _currentUser.value = MatrixUser(
            userId = c.userId.full,
            displayName = c.profileDisplayName(),
            avatarUrl = c.profileAvatarUrl()
        )
        clientJobs += repositoryScope.launch {
            c.profile.collect { profile ->
                val name = profile?.get(ProfileField.DisplayName.Key)?.value
                val avatar = profile?.get(ProfileField.AvatarUrl.Key)?.value
                _currentUser.value = _currentUser.value?.copy(
                    displayName = name,
                    avatarUrl = avatar
                )
                cacheProfile(name, avatar)
            }
        }
        clientJobs += repositoryScope.launch {
            c.syncState.collect { state -> _connectionState.value = connectionStateOf(state) }
        }
        clientJobs += repositoryScope.launch {
            c.loginState.collect { state ->
                if (state == LoginState.LOGGED_OUT || state == LoginState.LOGGED_OUT_SOFT) {
                    // detachClient() inside forceLogout cancels this very job: the handover
                    // must still be completed, so it runs uncancellable. The client identity
                    // check inside forceLogout prevents a stale event logging out another account.
                    withContext(NonCancellable) {
                        forceLogout(currentStrings.sessionExpiredTokenRejected, c)
                    }
                }
            }
        }
        clientJobs += repositoryScope.launch {
            // m.ignored_user_list: hide ignored senders everywhere (Element parity).
            c.user.getAccountData(IgnoredUserListEventContent::class).collect { content ->
                ignoredUsers.value = content?.ignoredUsers?.keys?.map { it.full }?.toSet().orEmpty()
            }
        }
        clientJobs += repositoryScope.launch {
            // Element shows "Неизвестное устройство" for sessions without a display name.
            runCatching {
                val device = c.api.device.getDevice(c.deviceId).getOrNull()
                if (device?.displayName.isNullOrBlank()) {
                    c.api.device.updateDevice(
                        c.deviceId,
                        "MatrixTalk · ${com.matrix.messenger.platform.platformLabel()}"
                    ).getOrThrow()
                }
            }
        }
        clientJobs += repositoryScope.launch {
            // Persist refreshed access/refresh tokens for raw requests and fallback restoration.
            c.di.get<AuthenticationStore>().getAuthenticationAsFlow().collect {
                syncStoredAccount(account, c)
            }
        }
        // A sign-in is not successful until its latest credentials are durable for raw requests.
        check(syncStoredAccount(account, c)) { ACCOUNT_DATA_UNREADABLE }
        currentCoroutineContext().ensureActive()
        c.startSync()
        clientJobs += repositoryScope.launch { reconcilePushRegistration() }
    }

    /** Switcher entry stays current for the time the account is not running. */
    private fun cacheProfile(name: String?, avatarUrl: String?) {
        val account = activeAccount ?: return
        if (account.displayName == name && account.avatarUrl == avatarUrl) return
        activeAccount = account.copy(displayName = name, avatarUrl = avatarUrl)
        repositoryScope.launch {
            runCatching {
                AccountRegistry.update(account.id) { it.copy(displayName = name, avatarUrl = avatarUrl) }
            }
        }
    }

    /**
     * The store owns the session (token refresh, device id), so the registry copy of the
     * credentials — used by requests made without a client — is refreshed from the client.
     */
    private suspend fun syncStoredAccount(account: StoredAccount, c: MatrixClient): Boolean {
        val auth = c.classicAuthProviderData() ?: return false
        val snapshot = try {
            AccountRegistry.update(account.id) {
                it.copy(
                    deviceId = c.deviceId,
                    accessToken = auth.accessToken,
                    refreshToken = auth.refreshToken,
                    accessTokenExpiresInMs = auth.accessTokenExpiresInMs,
                    displayName = c.profileDisplayName() ?: it.displayName,
                    avatarUrl = c.profileAvatarUrl() ?: it.avatarUrl,
                )
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            logError("Accounts", "Could not persist refreshed account credentials", e)
            return false
        }
        snapshot.account(account.id)?.let { if (activeAccount?.id == account.id) activeAccount = it }
        return true
    }

    /** Stops everything bound to the running client. Session and store stay intact. */
    private suspend fun detachClient() = withContext(NonCancellable) {
        var firstFailure: Throwable? = null
        fun record(t: Throwable) {
            val previous = firstFailure
            if (previous == null) firstFailure = t else if (previous !== t) previous.addSuppressed(t)
            logError("MatrixRepository", "Client detach step failed", t)
        }
        suspend fun attempt(block: suspend () -> Unit) {
            try {
                block()
            } catch (t: Throwable) {
                // Preliminary cleanup must never skip the mandatory release below.
                record(t)
            }
        }
        val pendingAccount = activeAccount
        val pendingClient = client
        if (pendingAccount != null && pendingClient != null) {
            attempt { syncStoredAccount(pendingAccount, pendingClient) }
        }
        attempt { stopAccountActivity() }
        clientJobs.forEach { it.cancel() }
        clientJobs.clear()
        MediaBytesProvider.resolver = null
        MediaBytesProvider.mxcResolver = null
        attempt { com.matrix.messenger.platform.VoicePlayback.stop() }
        _currentUser.value = null
        val old = client
        client = null
        attempt { resetAccountState() }
        activeAccount = null
        accountPrefsField = null
        attempt { stopBotService() }
        var releaseConfirmed = old == null
        try {
            if (old != null) {
                releaseClient(old)
                releaseConfirmed = true
            }
        } catch (t: Throwable) {
            releaseConfirmed = false
            pendingAccount?.id?.let { quarantinedAccountIds += it }
            record(t)
        }
        firstFailure?.let { throw ClientDetachException(it, releaseConfirmed) }
    }

    private suspend fun releaseClient(c: MatrixClient) = releaseMatrixClient(c)

    /** Per-account state that must never leak into the next account. */
    private fun resetAccountState() {
        eventRoomMap.clear()
        encryptedFiles.clear()
        mediaMxcCache.clear()
        mediaMimeCache.clear()
        userNameCache.clear()
        userAvatarCache.clear()
        pageSizes.clear()
        historyHasMore.clear()
        roomTagsCache.clear()
        knownRoomIds.clear()
        defaultLevelApplied = false
        ignoredUsers.value = emptySet()
        rtc.clearCaches()
        userVerificationState.value = VerificationUiState.Idle
        activeUserVerification = null
        lastActiveVerification = null
        currentComparison = null
    }

    /** Broadcast and live location belong to the running account: end them while its client still exists. */
    private suspend fun stopAccountActivity() {
        val running = client
        if (running != null) {
            broadcastRoomId?.let { roomId ->
                withTimeoutOrNull(ACTIVITY_STOP_TIMEOUT_MS) { runCatching { stopVoiceBroadcast(roomId) } }
            }
            liveLocationRoomId?.let { roomId ->
                withTimeoutOrNull(ACTIVITY_STOP_TIMEOUT_MS) { runCatching { stopLiveLocationShare(roomId) } }
            }
            rtcSessionRoomId?.let { roomId ->
                withTimeoutOrNull(ACTIVITY_STOP_TIMEOUT_MS) { runCatching { leaveRtcSession(roomId) } }
            }
        }
        runCatching {
            stopGroupCall?.let { stop ->
                withTimeoutOrNull(ACTIVITY_STOP_TIMEOUT_MS) { stop() }
            }
        }
        broadcastJob?.cancel()
        broadcastJob = null
        broadcastRecorder?.cancel()
        broadcastRecorder = null
        liveLocationJob?.cancel()
        liveLocationJob = null
        stopVoiceBroadcastForeground()
        stopLiveLocationForeground()
    }

    /** Switcher badge while the account is not running: rooms with unread or marked-unread chats. */
    private suspend fun rememberUnread(account: StoredAccount, c: MatrixClient?) {
        if (c == null) return
        val unread = runCatching { unreadRoomCount(c) }.getOrDefault(account.unreadRooms)
        activeAccount?.takeIf { it.id == account.id }?.let { activeAccount = it.copy(unreadRooms = unread) }
        if (unread != account.unreadRooms) runCatching {
            AccountRegistry.update(account.id) { it.copy(unreadRooms = unread) }
        }
    }

    private suspend fun unreadRoomCount(c: MatrixClient): Int {
        val joinedRooms = c.room.getAll().flattenValues().first()
            .filter { it.membership == Membership.JOIN }
        var count = 0
        for (room in joinedRooms) {
            if (c.notification.isUnread(room.roomId).first()) count++
        }
        return count
    }

    private suspend fun mutedRoomsFrom(prefs: AccountPreferencesStore): Set<String> = runCatching {
        val levels = prefs.readRoomNotificationLevels()
        if (levels.isEmpty()) prefs.readMutedRooms().toSet()
        else levels.filterValues { it == RoomNotificationLevel.MUTE.name }.keys
    }.getOrDefault(emptySet())

    /** Notification preferences of the attached account. */
    private fun accountPrefs(): AccountPreferencesStore =
        accountPrefsField ?: error(currentStrings.notSignedIn)

    /** The bot rules of the attached account; the chat and the badge read them. */
    private val botRulesState = MutableStateFlow(BotRules())

    /** The settings of the local Matrix API of the bot. */
    private val botServiceSettingsState = MutableStateFlow(BotServiceSettings())

    /** The local API of the bot; it lives as long as the client does. */
    private var botService: BotService? = null

    override val botServiceSettings: Flow<BotServiceSettings> = botServiceSettingsState.asStateFlow()

    override suspend fun setBotServiceEnabled(enabled: Boolean) {
        val current = botServiceSettingsState.value
        val token = current.token.ifEmpty { BotServiceSettings.newToken() }
        saveBotServiceSettings(current.copy(enabled = enabled, token = token))
    }

    override suspend fun setBotServicePort(port: Int) {
        val current = botServiceSettingsState.value
        saveBotServiceSettings(current.copy(port = port.coerceIn(BotServiceSettings.PORT_RANGE)))
    }

    override suspend fun regenerateBotServiceToken() {
        val current = botServiceSettingsState.value
        saveBotServiceSettings(current.copy(token = BotServiceSettings.newToken()))
    }

    /** Saves the settings of the local API and restarts it with them. */
    private suspend fun saveBotServiceSettings(settings: BotServiceSettings) {
        accountPrefs().saveBotServiceSettings(settings)
        botServiceSettingsState.value = settings
        botService?.stop()
        botService = null
        if (!settings.enabled) return
        val service = BotService(this, settings) { message, problem -> logError("Bot", message, problem) }
        botService = service
        service.start()
    }

    /** Starts the local API of the bot with the settings of the account. */
    private suspend fun startBotService(prefs: AccountPreferencesStore) {
        val settings = runCatching { prefs.readBotServiceSettings() }.getOrDefault(BotServiceSettings())
        botServiceSettingsState.value = settings
        if (!settings.enabled) return
        val service = BotService(this, settings) { message, problem -> logError("Bot", message, problem) }
        botService = service
        service.start()
    }

    /** Stops the local API of the bot. */
    private fun stopBotService() {
        botService?.stop()
        botService = null
    }

    override val botRules: Flow<BotRules> = botRulesState.asStateFlow()

    /**
     * The bots of the account: the bots of the bridges its rooms are connected to
     * and the ones the user added by hand.
     */
    override val knownBots: Flow<List<BotInfo>> =
        combine(getRoomsFlow(), botRulesState) { rooms, rules ->
            val bridgeBots = rooms.mapNotNull { room ->
                room.bridgeBot?.let {
                    BotInfo(userId = it, name = room.bridge, network = room.bridge, isBridgeBot = true)
                }
            }.distinctBy { it.userId }
            val added = rules.byUser.keys.mapNotNull { userId ->
                if (bridgeBots.any { it.userId == userId }) null else BotInfo(userId = userId)
            }
            (bridgeBots + added).sortedBy { it.userId.lowercase() }
        }

    override suspend fun saveBotRules(rules: BotRules) {
        accountPrefs().saveBotRules(rules)
        botRulesState.value = rules
    }

    private suspend fun PlatformMedia.toRequiredByteArray(): ByteArray =
        checkNotNull(toByteArray(maxSize = MAX_MEDIA_BYTES)) { currentStrings.mediaTooLarge }

    private suspend fun uploadBytes(c: MatrixClient, bytes: ByteArray, contentType: ContentType): String {
        val cacheUri = c.media.prepareUploadMedia(bytes.toByteArrayFlow(), contentType)
        return c.media.uploadMedia(cacheUri).getOrThrow()
    }

    private val roomTagsCache = mutableMapOf<String, Pair<Long, Set<String>>>()

    private suspend fun tagsFor(c: MatrixClient, roomId: String): Set<String> {
        val now = kotlin.time.Clock.System.now().toEpochMilliseconds()
        roomTagsCache[roomId]?.let { (ts, tags) ->
            if (now - ts < ROOM_TAGS_CACHE_MS) return tags
        }
        val tags = runCatching {
            c.api.room.getTags(c.userId, RoomId(roomId)).getOrNull()?.tags?.keys?.map { it.name }?.toSet()
        }.getOrNull() ?: emptySet()
        roomTagsCache[roomId] = now to tags
        return tags
    }

    override suspend fun getRoomTags(roomId: String): Set<String> {
        val c = client ?: return emptySet()
        return tagsFor(c, roomId)
    }

    override suspend fun toggleFavorite(roomId: String): Boolean {
        val c = requireClient()
        val rId = RoomId(roomId)
        val current = tagsFor(c, roomId)
        val now = kotlin.time.Clock.System.now().toEpochMilliseconds()
        return if (current.contains(FAVORITE_TAG)) {
            c.api.room.deleteTag(c.userId, rId, FAVORITE_TAG).getOrThrow()
            roomTagsCache[roomId] = now to (current - FAVORITE_TAG)
            false
        } else {
            c.api.room.setTag(
                c.userId, rId, FAVORITE_TAG,
                de.connect2x.trixnity.core.model.events.m.TagEventContent.Tag(order = 0.0)
            ).getOrThrow()
            roomTagsCache[roomId] = now to (current + FAVORITE_TAG)
            true
        }
    }

    override suspend fun inviteUserToRoom(roomId: String, userId: String) {
        requireClient().api.room.inviteUser(RoomId(roomId), UserId(userId)).getOrThrow()
    }

    override suspend fun sendPoll(roomId: String, question: String, answers: List<String>, disclosed: Boolean, maxSelections: Int) {
        if (answers.size < 2) error(currentStrings.pollTooFewOptions)
        // m.poll.* is UnknownEventContent -> same outbox limitation as call signaling.
        sendRoomEvent(
            requireClient(), RoomId(roomId),
            com.matrix.messenger.data.poll.buildPollStartContent(question, answers, disclosed, maxSelections)
        )
    }

    override suspend fun sendPollVote(roomId: String, pollEventId: String, answerIds: List<String>) {
        sendRoomEvent(
            requireClient(), RoomId(roomId),
            com.matrix.messenger.data.poll.buildPollResponseContent(pollEventId, answerIds)
        )
    }

    override suspend fun sendPollEnd(roomId: String, pollEventId: String) {
        sendRoomEvent(
            requireClient(), RoomId(roomId),
            com.matrix.messenger.data.poll.buildPollEndContent(pollEventId)
        )
    }

    override suspend fun getRoomShareLink(roomId: String): String? {
        val c = requireClient()
        val rId = RoomId(roomId)
        val alias = runCatching {
            c.room.getState<CanonicalAliasEventContent>(rId).firstOrNull()?.content?.alias
        }.getOrNull()
        return "https://matrix.to/#/${alias?.full ?: roomId}"
    }

    override suspend fun getRoomWidgets(roomId: String): List<com.matrix.messenger.data.widget.RoomWidget> {
        val c = requireClient()
        val rId = RoomId(roomId)
        val content = runCatching {
            c.api.room.getAccountData<com.matrix.messenger.data.widget.RoomWidgetsEventContent>(
                roomId = rId,
                userId = c.userId,
            ).getOrNull()
        }.getOrNull() ?: runCatching {
            c.api.room.getAccountData(
                type = com.matrix.messenger.data.widget.WIDGETS_EVENT_TYPE_LEGACY,
                roomId = rId,
                userId = c.userId,
            ).getOrNull() as? com.matrix.messenger.data.widget.RoomWidgetsEventContent
        }.getOrNull() ?: return emptyList()
        return com.matrix.messenger.data.widget.parseRoomWidgets(content.widgets)
    }

    private suspend fun Room.toChatRoom(c: MatrixClient): ChatRoom {
        val lastMsg = lastRelevantEventId?.let { eventId ->
            withTimeoutOrNull(LAST_EVENT_TIMEOUT_MS) {
                c.room.getTimelineEvent(roomId, eventId).firstOrNull()
            }?.toLastMessage(c)
        }
        val tags = tagsFor(c, roomId.full)
        // DM rooms usually have no m.room.avatar: fall back to the peer's avatar.
        val roomAvatar = avatarUrl
            ?: if (isDirect) {
                name?.heroes?.firstOrNull { it != c.userId }?.let { hero ->
                    withTimeoutOrNull(RESOLVE_TIMEOUT_MS) {
                        c.user.getById(roomId, hero).filterNotNull().first()
                            .event.content.avatarUrl
                    }
                }
            } else null
        val bridge = bridgeState(c, roomId)
        val notificationCount = c.notification.getCount(roomId).first()
        val markedUnread = c.room.getAccountData(roomId, MarkedUnreadEventContent::class)
            .first()?.unread == true
        return ChatRoom(
            roomId = roomId.full,
            name = computeDisplayName(),
            topic = null,
            avatarUrl = roomAvatar,
            lastMessage = lastMsg,
            unreadCount = notificationCount,
            isDirect = isDirect,
            membersCount = (name?.heroes?.size ?: 0) + (name?.otherUsersCount ?: 0) + 1,
            isFavorite = FAVORITE_TAG in tags,
            isLowPriority = LOW_PRIORITY_TAG in tags,
            isEncrypted = encrypted,
            isMarkedUnread = markedUnread,
            bridge = bridge?.displayName,
            bridgeBot = bridge?.bridgeBot,
        )
    }

    /** The m.bridge state of the room: the network and the bot of the bridge. */
    private suspend fun bridgeState(
        c: MatrixClient,
        roomId: de.connect2x.trixnity.core.model.RoomId,
    ): com.matrix.messenger.data.bridge.BridgeEventContent? = withTimeoutOrNull(STATE_FETCH_TIMEOUT_MS) {
        val modern = c.room.getAllState(roomId, com.matrix.messenger.data.bridge.BridgeEventContent::class).first()
        modern.values.firstNotNullOfOrNull { it.first()?.content }
            ?: c.room.getAllState(roomId, com.matrix.messenger.data.bridge.LegacyBridgeEventContent::class).first()
                .values.firstNotNullOfOrNull { it.first()?.content?.toBridgeEventContent() }
    }

    private fun Room.computeDisplayName(): String {
        val holder = name
        val base = holder?.explicitName
            ?: holder?.heroes?.takeIf { it.isNotEmpty() }
                ?.joinToString(", ") { it.full.substringBefore(":").removePrefix("@") }
            ?: roomId.full
        val others = holder?.otherUsersCount ?: 0
        return if (others > 0) "$base (+$others)" else base
    }

    private suspend fun TimelineEvent.toLastMessage(c: MatrixClient): LastMessage? {
        val eventContent = content?.getOrNull() ?: return null
        val body = when (eventContent) {
            is RedactedEventContent -> currentStrings.messageDeleted
            is RoomMessageEventContent.VerificationRequest -> currentStrings.keyVerificationRequest
            is RoomMessageEventContent -> eventContent.body
            else -> return null
        }
        return LastMessage(
            senderId = sender.full,
            senderName = c.resolveSenderName(roomId, sender),
            body = body,
            timestamp = originTimestamp,
            messageType = eventContent.toMessageType()
        )
    }

    /** [ignored] is the ignore list of the account [c] belongs to (a temporary client has its own). */
    private suspend fun TimelineEvent.toMessageOrNull(
        c: MatrixClient,
        ignored: Set<String> = ignoredUsers.value,
    ): Message? {
        val rawContent = content ?: return null
        val originalContent = rawContent.getOrNull() ?: return null
        val voice = originalContent as? com.matrix.messenger.data.voice.VoiceAudioContent
        val eventContent = voice?.stockAudio ?: originalContent
        if (sender != c.userId && sender.full in ignored) return null
        eventRoomMap[eventId.full] = roomId.full
        originalContent.mediaReference()?.let { media ->
            media.file?.let { encryptedFiles[eventId.full] = it }
            media.url?.let { mediaMxcCache[eventId.full] = it }
            media.mimeType?.let { mediaMimeCache[eventId.full] = it }
        }
        if (eventContent is CallInviteEventContent) {
            val isMine = sender == c.userId
            val isVideo = eventContent.offer.sdp.lines().any { it.startsWith("m=video") }
            return Message(
                eventId = eventId.full,
                senderId = sender.full,
                senderName = c.resolveSenderName(roomId, sender),
                senderAvatarUrl = c.resolveSenderAvatar(roomId, sender),
                body = when {
                    isMine && isVideo -> currentStrings.outgoingVideoCall
                    isMine -> currentStrings.outgoingVoiceCall
                    isVideo -> currentStrings.callIncomingVideo
                    else -> currentStrings.incomingVoiceCall
                },
                timestamp = originTimestamp,
                messageType = MessageType.CALL,
                isMine = isMine,
                isEdited = false,
                isDeleted = false,
                callIsVideo = isVideo
            )
        }
        if (eventContent is BeaconEventContent) {
            val geo = com.matrix.messenger.data.model.GeoUri.parse(eventContent.location.geoUri) ?: return null
            val refId = (eventContent.relatesTo as? RelatesTo.Reference)?.eventId?.full
            var info: BeaconInfoEventContent? = null
            var infoTs: Long? = null
            if (refId != null) {
                val infoEvent = runCatching {
                    withTimeoutOrNull(STATE_FETCH_TIMEOUT_MS) {
                        c.room.getTimelineEvent(roomId, EventId(refId)).firstOrNull()
                    }
                }.getOrNull()
                info = infoEvent?.content?.getOrNull() as? BeaconInfoEventContent
                infoTs = infoEvent?.originTimestamp
            }
            return Message(
                eventId = eventId.full,
                senderId = sender.full,
                senderName = c.resolveSenderName(roomId, sender),
                senderAvatarUrl = c.resolveSenderAvatar(roomId, sender),
                body = info?.description ?: currentStrings.liveLocation,
                timestamp = originTimestamp,
                messageType = MessageType.LOCATION,
                isMine = sender == c.userId,
                isEdited = false,
                isDeleted = false,
                location = geo,
                liveBeacon = com.matrix.messenger.data.model.LiveLocationBeacon(
                    infoEventId = refId.orEmpty(),
                    location = geo,
                    endTimestamp = info?.let { (it.ts ?: infoTs)?.plus(it.timeout) },
                    live = info?.live ?: true,
                    description = info?.description,
                ),
            )
        }
        if (eventContent is BeaconInfoEventContent) {
            // beacon_info state updates are service events: surfaced through beacons only.
            return null
        }
        if (eventContent is VoiceBroadcastInfoEventContent) {
            val infoId = eventId.full
            return Message(
                eventId = infoId,
                senderId = sender.full,
                senderName = c.resolveSenderName(roomId, sender),
                senderAvatarUrl = c.resolveSenderAvatar(roomId, sender),
                body = if (eventContent.live) currentStrings.voiceBroadcastStarted else currentStrings.voiceBroadcastEnded,
                timestamp = originTimestamp,
                messageType = MessageType.VOICE_BROADCAST,
                isMine = sender == c.userId,
                isEdited = false,
                isDeleted = false,
                broadcastInfo = com.matrix.messenger.data.model.VoiceBroadcastInfo(
                    infoEventId = infoId,
                    live = eventContent.live,
                    timeoutMs = eventContent.timeout,
                    isMine = sender == c.userId
                )
            )
        }
        if (eventContent is StickerEventContent) {
            val mxc = eventContent.url ?: eventContent.file?.url ?: return null
            return Message(
                eventId = eventId.full,
                senderId = sender.full,
                senderName = c.resolveSenderName(roomId, sender),
                senderAvatarUrl = c.resolveSenderAvatar(roomId, sender),
                body = eventContent.body.ifBlank { currentStrings.sticker },
                timestamp = originTimestamp,
                messageType = MessageType.STICKER,
                isMine = sender == c.userId,
                isEdited = false,
                isDeleted = false,
                mediaUrl = mxc,
                encryptedFile = eventContent.file
            )
        }
        if (eventContent is UnknownEventContent) {
            // Polls and call invites surface as dedicated message types;
            // other unknown events stay hidden.
            val poll = com.matrix.messenger.data.poll.parsePollStart(eventContent.raw)
            if (poll != null) {
                return Message(
                    eventId = eventId.full,
                    senderId = sender.full,
                    senderName = c.resolveSenderName(roomId, sender),
                    senderAvatarUrl = c.resolveSenderAvatar(roomId, sender),
                    body = poll.question,
                    timestamp = originTimestamp,
                    messageType = MessageType.POLL,
                    isMine = sender == c.userId,
                    isEdited = false,
                    isDeleted = false,
                    poll = poll
                )
            }
            if (eventContent.eventType == "m.audio") {
                fun str(key: String): String? =
                    (eventContent.raw[key] as? kotlinx.serialization.json.JsonPrimitive)?.content
                val url = str("url")
                val fileJson = eventContent.raw["file"] as? kotlinx.serialization.json.JsonObject
                val waveform = (eventContent.raw["org.matrix.msc3245.waveform"] as? kotlinx.serialization.json.JsonArray)
                    ?.mapNotNull { (it as? kotlinx.serialization.json.JsonPrimitive)?.content?.toIntOrNull() }
                val info = eventContent.raw["info"] as? kotlinx.serialization.json.JsonObject
                val duration = info?.get("duration")?.let { (it as? kotlinx.serialization.json.JsonPrimitive)?.content?.toLongOrNull() }
                val effectiveUrl = url ?: fileJson?.get("url")?.let { (it as? kotlinx.serialization.json.JsonPrimitive)?.content }
                if (effectiveUrl != null) {
                    return Message(
                        eventId = eventId.full,
                        senderId = sender.full,
                        senderName = c.resolveSenderName(roomId, sender),
                        senderAvatarUrl = c.resolveSenderAvatar(roomId, sender),
                        body = str("body") ?: currentStrings.voiceMessage,
                        timestamp = originTimestamp,
                        messageType = MessageType.AUDIO,
                        isMine = sender == c.userId,
                        isEdited = false,
                        isDeleted = false,
                        mediaUrl = effectiveUrl,
                        encryptedFile = fileJson?.let {
                            kotlinx.serialization.json.Json.decodeFromJsonElement(
                                EncryptedFile.serializer(), it
                            )
                        },
                        mediaDurationMs = duration,
                        voiceWaveform = waveform
                    )
                }
                return null
            }
            if (eventContent.eventType == "m.sticker") {
                val url = (eventContent.raw["url"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                    ?: (eventContent.raw["file"] as? kotlinx.serialization.json.JsonObject)
                        ?.get("url")?.let { (it as? kotlinx.serialization.json.JsonPrimitive)?.content }
                if (url != null) {
                    return Message(
                        eventId = eventId.full,
                        senderId = sender.full,
                        senderName = c.resolveSenderName(roomId, sender),
                        senderAvatarUrl = c.resolveSenderAvatar(roomId, sender),
                        body = (eventContent.raw["body"] as? kotlinx.serialization.json.JsonPrimitive)?.content ?: currentStrings.sticker,
                        timestamp = originTimestamp,
                        messageType = MessageType.STICKER,
                        isMine = sender == c.userId,
                        isEdited = false,
                        isDeleted = false,
                        mediaUrl = url,
                        encryptedFile = (eventContent.raw["file"] as? kotlinx.serialization.json.JsonObject)?.let {
                            kotlinx.serialization.json.Json.decodeFromJsonElement(EncryptedFile.serializer(), it)
                        }
                    )
                }
                return null
            }
            if (eventContent.eventType == "m.call.invite") {
                val callEvent = com.matrix.messenger.data.call.parseCallEvent(
                    eventContent.eventType, eventContent.raw, roomId.full, sender.full
                ) as? com.matrix.messenger.data.call.CallSignalingEvent.Incoming
                val isVideo = callEvent?.isVideo == true
                val isMine = sender == c.userId
                return Message(
                    eventId = eventId.full,
                    senderId = sender.full,
                    senderName = c.resolveSenderName(roomId, sender),
                    senderAvatarUrl = c.resolveSenderAvatar(roomId, sender),
                    body = when {
                        isMine && isVideo -> currentStrings.outgoingVideoCall
                        isMine -> currentStrings.outgoingVoiceCall
                        isVideo -> currentStrings.callIncomingVideo
                        else -> currentStrings.incomingVoiceCall
                    },
                    timestamp = originTimestamp,
                    messageType = MessageType.CALL,
                    isMine = isMine,
                    isEdited = false,
                    isDeleted = false,
                    callIsVideo = isVideo
                )
            }
            return null
        }
        val isDeleted = eventContent is RedactedEventContent
        val messageContent = eventContent as? RoomMessageEventContent
        if (messageContent?.relatesTo is RelatesTo.Replace) return null

        if (eventContent is TombstoneEventContent) {
            return Message(
                eventId = eventId.full,
                senderId = sender.full,
                senderName = c.resolveSenderName(roomId, sender),
                senderAvatarUrl = null,
                body = currentStrings.roomUpdatedNewVersion,
                timestamp = originTimestamp,
                messageType = MessageType.SYSTEM,
                isMine = false,
                isEdited = false,
                isDeleted = false
            )
        }

        // Room state events render as centered system rows (Element style).
        val stateKey = (event as? ClientEvent.RoomEvent.StateEvent<*>)?.stateKey
        val systemText: String? = when (eventContent) {
            is MemberEventContent -> {
                val subject = stateKey ?: return null
                val subjectName = c.resolveSenderName(roomId, UserId(subject))
                com.matrix.messenger.data.model.EventDescriptions.member(
                    membership = eventContent.membership.name.lowercase(),
                    sender = c.resolveSenderName(roomId, sender) ?: sender.full,
                    subject = subjectName ?: subject,
                    newDisplayName = eventContent.displayName
                )
            }
            is TopicEventContent -> com.matrix.messenger.data.model.EventDescriptions.topic(
                c.resolveSenderName(roomId, sender) ?: sender.full,
                eventContent.topicText()
            )
            is NameEventContent -> com.matrix.messenger.data.model.EventDescriptions.roomName(
                c.resolveSenderName(roomId, sender) ?: sender.full,
                eventContent.name
            )
            is EncryptionEventContent -> currentStrings.encryptionEnabledInRoom
            else -> null
        }
        if (systemText != null && !isDeleted) {
            return Message(
                eventId = eventId.full,
                senderId = sender.full,
                senderName = c.resolveSenderName(roomId, sender),
                senderAvatarUrl = null,
                body = systemText,
                timestamp = originTimestamp,
                messageType = MessageType.SYSTEM,
                isMine = false,
                isEdited = false,
                isDeleted = false
            )
        }
        // In-room key verification request (Element sends these into the DM):
        // render as an actionable verification bubble instead of the English fallback text.
        if (messageContent is RoomMessageEventContent.VerificationRequest && !isDeleted) {
            return Message(
                eventId = eventId.full,
                senderId = sender.full,
                senderName = c.resolveSenderName(roomId, sender),
                senderAvatarUrl = c.resolveSenderAvatar(roomId, sender),
                body = currentStrings.keyVerificationRequest,
                timestamp = originTimestamp,
                messageType = MessageType.VERIFICATION_REQUEST,
                isMine = sender == c.userId,
                isEdited = false,
                isDeleted = false,
                verificationDeviceId = messageContent.fromDevice
            )
        }
        val location = (messageContent as? RoomMessageEventContent.Location)
            ?.let { com.matrix.messenger.data.model.GeoUri.parse(it.geoUri) }
        val body = when {
            isDeleted -> ""
            messageContent is RoomMessageEventContent.Location ->
                messageContent.body

            messageContent is RoomMessageEventContent.FileBased ->
                messageContent.fileName ?: messageContent.body

            messageContent != null -> messageContent.body.stripReplyFallback()
            else -> return null
        }
        val replyTo = resolveReplyInfo(c, messageContent?.relatesTo)
        val mediaUrl = (messageContent as? RoomMessageEventContent.FileBased)
            ?.url?.takeIf { messageContent.file == null }
        val encryptedFile = (messageContent as? RoomMessageEventContent.FileBased)?.file
        if (encryptedFile != null) encryptedFiles[eventId.full] = encryptedFile
        if (mediaUrl != null) mediaMxcCache[eventId.full] = mediaUrl
        val videoInfo = (messageContent as? RoomMessageEventContent.FileBased.Video)?.info
        val audioInfo = (messageContent as? RoomMessageEventContent.FileBased.Audio)?.info
        eventRoomMap[eventId.full] = roomId.full
        if (eventRoomMap.size > EVENT_ROOM_MAP_MAX) {
            eventRoomMap.entries.take(EVENT_ROOM_MAP_MAX / 2).forEach { eventRoomMap.remove(it.key) }
        }
        val senderName = c.resolveSenderName(roomId, sender)
        val botRule = botRulesState.value.ruleFor(sender.full, senderName)
        return Message(
            eventId = eventId.full,
            senderId = sender.full,
            senderName = senderName,
            senderAvatarUrl = c.resolveSenderAvatar(roomId, sender),
            isBot = botRule.isBot,
            showBotBadge = botRule.isBot && botRule.showBadge,
            body = body,
            timestamp = originTimestamp,
            messageType = if (isDeleted) MessageType.TEXT else eventContent.toMessageType(),
            isMine = sender == c.userId,
            isEdited = !isDeleted && isReplaced,
            isDeleted = isDeleted,
            mediaUrl = mediaUrl,
            encryptedFile = encryptedFile,
            location = location,
            videoThumbnailUrl = videoInfo?.thumbnailUrl,
            videoThumbnailFile = videoInfo?.thumbnailFile,
            mediaDurationMs = voice?.duration ?: videoInfo?.duration ?: audioInfo?.duration,
            voiceWaveform = voice?.waveform,
            broadcastChunkRef = (voice?.stockAudio?.relatesTo as? RelatesTo.Reference)?.eventId?.full,
            replyTo = replyTo,
            formattedBody = (messageContent as? RoomMessageEventContent.TextBased)?.formattedBody,
            threadRootId = (messageContent?.relatesTo as? RelatesTo.Thread)?.eventId?.full
        )
    }

    /** Resolves the quoted original of a reply from the local timeline (null if unavailable). */
    private suspend fun TimelineEvent.resolveReplyInfo(
        c: MatrixClient,
        relatesTo: RelatesTo?
    ): ReplyInfo? {
        val replyToEventId = (relatesTo as? RelatesTo.Reply)?.replyTo?.eventId ?: return null
        val original = withTimeoutOrNull(REPLY_RESOLVE_TIMEOUT_MS) {
            c.room.getTimelineEvent(roomId, replyToEventId).firstOrNull()
        } ?: return null
        val originalName = c.resolveSenderName(roomId, original.sender)
        val originalContent = original.content?.getOrNull() as? RoomMessageEventContent
        return if (originalContent != null) {
            ReplyInfo(
                eventId = replyToEventId.full,
                senderName = originalName,
                body = originalContent.body.stripReplyFallback().take(REPLY_PREVIEW_MAX),
                messageType = originalContent.toMessageType()
            )
        } else {
            ReplyInfo(replyToEventId.full, originalName, currentStrings.replyFallbackMessage, MessageType.TEXT)
        }
    }

    private suspend fun MatrixClient.resolveSenderName(roomId: RoomId, userId: UserId): String? {
        val key = "${roomId.full}|${userId.full}"
        userNameCache[key]?.let { return it }
        val resolved = withTimeoutOrNull(RESOLVE_TIMEOUT_MS) {
            user.getById(roomId, userId).filterNotNull().first().name
        } ?: return null
        userNameCache[key] = resolved
        return resolved
    }

    private suspend fun MatrixClient.resolveSenderAvatar(roomId: RoomId, userId: UserId): String? {
        val key = "${roomId.full}|${userId.full}"
        userAvatarCache[key]?.let { return it }
        val mxc = withTimeoutOrNull(RESOLVE_TIMEOUT_MS) {
            user.getById(roomId, userId).filterNotNull().first().event.content.avatarUrl
        } ?: return null
        userAvatarCache[key] = mxc
        return mxc
    }

    override suspend fun getAccountNotificationMode(): AccountNotificationMode {
    val rules = requireClient().api.push.getPushRules().getOrThrow().global
    return AccountNotificationMode.fromRules(rules)
}

    override suspend fun setAccountNotificationMode(mode: AccountNotificationMode) {
        val api = requireClient().api.push
        val available = api.getPushRules().getOrThrow().global.underride.orEmpty().map { it.ruleId }.toSet()
        if (mode != AccountNotificationMode.OFF) {
            PushRulesConstants.MESSAGE_RULE_IDS.filter { it in available }.forEach { id ->
                api.setPushRuleEnabled("global", PushRuleKind.UNDERRIDE, id, mode == AccountNotificationMode.ALL_MESSAGES).getOrThrow()
            }
        }
        api.setPushRuleEnabled("global", PushRuleKind.OVERRIDE, PushRulesConstants.MASTER_RULE_ID, mode == AccountNotificationMode.OFF).getOrThrow()
    }

    override suspend fun getKeywords(): List<PushRule.Content> =
    requireClient().api.push.getPushRules().getOrThrow().global.content
        .orEmpty().filter { !it.default }

    override suspend fun addKeyword(keyword: String) {
    val api = requireClient().api.push
    val ruleId = "matrixtalk_keyword_" + java.security.MessageDigest.getInstance("SHA-256").digest(keyword.trim().lowercase().encodeToByteArray()).joinToString("") { "%02x".format(it) }
    api.setPushRule(
        scope = "global",
        kind = PushRuleKind.CONTENT,
        ruleId = ruleId,
        pushRule = de.connect2x.trixnity.clientserverapi.model.push.SetPushRule.Request(
            actions = setOf(
                PushAction.Notify,
                PushAction.SetSoundTweak("default"),
                PushAction.SetHighlightTweak(false)
            ),
            pattern = keyword.trim()
        )
    ).getOrThrow()
}

    override suspend fun removeKeyword(ruleId: String) {
    requireClient().api.push.deletePushRule(
        scope = "global", kind = PushRuleKind.CONTENT, ruleId = ruleId
    ).getOrThrow()
}

    override suspend fun getPushRulesDebug(): List<PushRuleView> {
    val rules = requireClient().api.push.getPushRules().getOrThrow().global
    val out = mutableListOf<PushRuleView>()
    fun add(kind: PushRuleKind, list: List<PushRule>?) {
        list.orEmpty().forEach { rule ->
            out += PushRuleView(
                kind = kind,
                ruleId = rule.ruleId,
                default = rule.default,
                enabled = rule.enabled,
                notify = rule.actions.any { it is PushAction.Notify },
                highlight = rule.actions.any { it is PushAction.SetHighlightTweak && it.value }
            )
        }
    }
    add(PushRuleKind.OVERRIDE, rules.override)
    add(PushRuleKind.CONTENT, rules.content)
    add(PushRuleKind.ROOM, rules.room)
    add(PushRuleKind.SENDER, rules.sender)
    add(PushRuleKind.UNDERRIDE, rules.underride)
    return out
}

    override suspend fun setRuleEnabled(kind: PushRuleKind, ruleId: String, enabled: Boolean) {
    requireClient().api.push.setPushRuleEnabled(
        scope = "global", kind = kind, ruleId = ruleId, enabled = enabled
    ).getOrThrow()
}

    override suspend fun getPushersDebug(): List<PushersView> =
    requireClient().api.push.getPushers().getOrThrow().devices.map { pusher ->
        PushersView(
            appDisplayName = pusher.appDisplayName,
            deviceDisplayName = pusher.deviceDisplayName,
            pushkeyTail = pusher.pushkey.takeLast(12)
        )
    }

    private companion object {
        const val MESSAGE_PAGE_SIZE = 50
        const val LAST_EVENT_TIMEOUT_MS = 400L
        const val RESOLVE_TIMEOUT_MS = 300L
        const val STATE_FETCH_TIMEOUT_MS = 500L
        const val EVENT_ROOM_MAP_MAX = 1000
        const val DEFAULT_TURN_TTL_SECONDS = 300L
        /** Maximum media size loaded into memory at once (100 MiB). */
        const val MAX_MEDIA_BYTES = 100L * 1024L * 1024L

        /** How often the members of a call are read again, in case an event is missed. */
        const val RTC_MEMBERS_POLL_MS = 15_000L

        /** Beacon broadcast cadence for live location shares (MSC3488). */
        const val LIVE_LOCATION_BEACON_INTERVAL_MS = 10_000L
        const val REPLY_RESOLVE_TIMEOUT_MS = 300L
        const val REPLY_PREVIEW_MAX = 120
        const val TYPING_DISPLAY_TIMEOUT_MS = 6_000L
        const val PINNED_RESOLVE_TIMEOUT_MS = 400L
        const val SEARCH_SNIPPET_MAX = 200
        const val ROOM_TAGS_CACHE_MS = 120_000L
        const val FAVORITE_TAG = "m.favourite"
        /** The migration did not finish: local data is kept, but no account can be used yet. */
        val ACCOUNT_DATA_UNREADABLE: String
            get() = currentStrings.localAccountReadFailed
        /** Background pass: fixed budget plus this amount for every additional account. */
        const val BACKGROUND_PASS_TIMEOUT_MS = 45_000L
        const val BACKGROUND_ACCOUNT_TIMEOUT_MS = 30_000L
        /** Long-poll for accounts without a running client: their sync must not hold the worker. */
        val BACKGROUND_IDLE_SYNC = 2.seconds
        /** Sending "broadcast/location stopped" before an account switch may not block it. */
        const val ACTIVITY_STOP_TIMEOUT_MS = 8_000L
        /** Above this member count the trust shield shows "unknown" (cost guard). */
        const val TRUST_MAX_MEMBERS = 50
        const val LOW_PRIORITY_TAG = "m.lowpriority"
    }
}

/** Account-wide notification mode derived from the default server rules. */
enum class AccountNotificationMode {
    ALL_MESSAGES,
    MENTIONS_ONLY,
    OFF;

    companion object {
        fun fromRules(rules: PushRuleSet): AccountNotificationMode {
            val master = rules.override.orEmpty().firstOrNull { it.ruleId == PushRulesConstants.MASTER_RULE_ID }
            if (master?.enabled == true) return OFF
            val messageRules = rules.underride.orEmpty().filter { it.ruleId in PushRulesConstants.MESSAGE_RULE_IDS }
            if (messageRules.isNotEmpty() && messageRules.none { it.enabled }) return MENTIONS_ONLY
            return ALL_MESSAGES
        }
    }
}

object PushRulesConstants {
    const val MASTER_RULE_ID = ".m.rule.master"
    const val ROOM_MESSAGE_RULE_ID = ".m.rule.message"
    val MESSAGE_RULE_IDS = setOf(".m.rule.message", ".m.rule.room_one_to_one", ".m.rule.encrypted", ".m.rule.encrypted_room_one_to_one")
}

/** Flattened rule for the debug list. */
data class PushRuleView(
    val kind: PushRuleKind,
    val ruleId: String,
    val default: Boolean,
    val enabled: Boolean,
    val notify: Boolean,
    val highlight: Boolean
)

data class PushersView(
    val appDisplayName: String,
    val deviceDisplayName: String,
    val pushkeyTail: String
)

/** Server-side push rules & pushers management (Element "notification settings"). */

/** A member of a MatrixRTC session, as the app sees it. */
private fun RtcMember.toInfo() = RtcMemberInfo(
    userId = userId,
    deviceId = deviceId,
    memberId = memberId,
    intent = intent,
    expiresAt = expiresAt,
    isSticky = isSticky,
)
