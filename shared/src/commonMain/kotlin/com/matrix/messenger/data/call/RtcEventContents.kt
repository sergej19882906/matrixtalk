package com.matrix.messenger.data.call

import com.matrix.messenger.call.rtc.EVENT_DECLINE
import com.matrix.messenger.call.rtc.EVENT_MEMBERSHIP
import com.matrix.messenger.call.rtc.EVENT_NOTIFICATION
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.serializer
import net.folivo.trixnity.core.model.events.MessageEventContent
import net.folivo.trixnity.core.model.events.StateEventContent
import net.folivo.trixnity.core.model.events.m.Mentions
import net.folivo.trixnity.core.model.events.m.RelatesTo
import net.folivo.trixnity.core.serialization.events.EventContentSerializerMapping
import net.folivo.trixnity.core.serialization.events.EventContentSerializerMappings
import net.folivo.trixnity.core.serialization.events.MessageEventContentSerializerMapping
import net.folivo.trixnity.core.serialization.events.StateEventContentSerializerMapping

/**
 * Typed contents of the MatrixRTC events.
 *
 * Registering them makes the events of the other clients readable: without the
 * mappings they arrive as unknown events, whose content is only a blob of JSON.
 */
@Serializable
data class CallMembershipEventContent(
    @SerialName("application") val application: String? = null,
    @SerialName("call_id") val callId: String? = null,
    @SerialName("scope") val scope: String? = null,
    @SerialName("device_id") val deviceId: String? = null,
    @SerialName("membershipID") val membershipId: String? = null,
    @SerialName("expires") val expires: Long? = null,
    @SerialName("created_ts") val createdTs: Long? = null,
    @SerialName("m.call.intent") val intent: String? = null,
    @SerialName("focus_active") val focusActive: JsonObject? = null,
    @SerialName("foci_preferred") val fociPreferred: List<JsonObject> = emptyList(),
    override val externalUrl: String? = null,
) : StateEventContent

/** The notification that tells the members of a room that a call started (MSC4075). */
@Serializable
data class RtcNotificationEventContent(
    @SerialName("slot_id") val slotId: String? = null,
    @SerialName("notification_type") val notificationType: String? = null,
    @SerialName("m.call.intent") val intent: String? = null,
    @SerialName("sender_ts") val senderTs: Long = 0L,
    @SerialName("lifetime") val lifetime: Long = 0L,
    @SerialName("msc4354_sticky_key") val stickyKey: String? = null,
    @SerialName("m.relates_to") override val relatesTo: RelatesTo? = null,
    @SerialName("m.mentions") override val mentions: Mentions? = null,
    override val externalUrl: String? = null,
) : MessageEventContent

/** The decline of a call notification (MSC4310). */
@Serializable
data class RtcDeclineEventContent(
    @SerialName("msc4354_sticky_key") val stickyKey: String? = null,
    @SerialName("m.relates_to") override val relatesTo: RelatesTo? = null,
    @SerialName("m.mentions") override val mentions: Mentions? = null,
    override val externalUrl: String? = null,
) : MessageEventContent

@OptIn(kotlinx.serialization.InternalSerializationApi::class)
private inline fun <reified T : MessageEventContent> rtcMessageMapping(type: String): MessageEventContentSerializerMapping =
    MessageEventContentSerializerMapping(type, T::class, T::class.serializer())

@OptIn(kotlinx.serialization.InternalSerializationApi::class)
private inline fun <reified T : StateEventContent> rtcStateMapping(type: String): StateEventContentSerializerMapping =
    StateEventContentSerializerMapping(type, T::class, T::class.serializer())

internal val rtcMessageMappings: Set<MessageEventContentSerializerMapping> = setOf(
    rtcMessageMapping<RtcNotificationEventContent>(EVENT_NOTIFICATION),
    rtcMessageMapping<RtcDeclineEventContent>(EVENT_DECLINE),
)

internal val rtcStateMappings: Set<StateEventContentSerializerMapping> = setOf(
    rtcStateMapping<CallMembershipEventContent>(EVENT_MEMBERSHIP),
)

/** The mappings of the MatrixRTC events, added to the ones of the app. */
val rtcEventContentSerializerMappings = object : EventContentSerializerMappings {
    override val message = rtcMessageMappings
    override val state = rtcStateMappings
    override val ephemeral = emptySet<EventContentSerializerMapping<net.folivo.trixnity.core.model.events.EphemeralEventContent>>()
    override val ephemeralDataUnit =
        emptySet<EventContentSerializerMapping<net.folivo.trixnity.core.model.events.EphemeralDataUnitContent>>()
    override val toDevice = emptySet<EventContentSerializerMapping<net.folivo.trixnity.core.model.events.ToDeviceEventContent>>()
    override val globalAccountData =
        emptySet<EventContentSerializerMapping<net.folivo.trixnity.core.model.events.GlobalAccountDataEventContent>>()
    override val roomAccountData =
        emptySet<EventContentSerializerMapping<net.folivo.trixnity.core.model.events.RoomAccountDataEventContent>>()
}
