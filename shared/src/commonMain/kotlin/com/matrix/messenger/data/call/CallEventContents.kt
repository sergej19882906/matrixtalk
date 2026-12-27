package com.matrix.messenger.data.call

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.serializer
import de.connect2x.trixnity.core.model.events.MessageEventContent
import de.connect2x.trixnity.core.model.events.m.Mentions
import de.connect2x.trixnity.core.model.events.m.RelatesTo
import de.connect2x.trixnity.core.serialization.events.EventContentSerializerMappings
import de.connect2x.trixnity.core.serialization.events.EventContentSerializerMappingsBuilder
import de.connect2x.trixnity.core.serialization.events.MessageEventContentSerializerMapping
import de.connect2x.trixnity.core.serialization.events.default
import org.koin.core.module.Module

/**
 * Typed m.call.* event contents (Matrix VoIP v0).
 *
 * Registering them in the event content serializer mappings does two things:
 * 1. megolm-encrypted m.call.* events from Element decrypt into typed contents
 *    (in encrypted rooms Element DROPS plaintext call signaling, so calls there
 *    must go through the encrypted pipeline);
 * 2. the Room outbox can persist call signaling, so it can be sent through
 *    room.sendMessage (outbox retry included).
 */
@Serializable
data class CallSessionDescription(
    @SerialName("type") val type: String,
    @SerialName("sdp") val sdp: String,
)

@Serializable
data class CallInviteEventContent(
    @SerialName("call_id") val callId: String,
    @SerialName("offer") val offer: CallSessionDescription,
    @SerialName("lifetime") val lifetime: Long = CALL_LIFETIME_MS.toLong(),
    @SerialName("version") val version: String = CALL_VERSION,
    @SerialName("party_id") val partyId: String? = null,
    @SerialName("invitee") val invitee: String? = null,
    @SerialName("m.relates_to") override val relatesTo: RelatesTo? = null,
    @SerialName("m.mentions") override val mentions: Mentions? = null,
    override val externalUrl: String? = null,
) : MessageEventContent {
    override fun copyWith(relatesTo: RelatesTo?): MessageEventContent = copy(relatesTo = relatesTo)
}

@Serializable
data class CallAnswerEventContent(
    @SerialName("call_id") val callId: String,
    @SerialName("answer") val answer: CallSessionDescription,
    @SerialName("version") val version: String = CALL_VERSION,
    @SerialName("party_id") val partyId: String? = null,
    @SerialName("m.relates_to") override val relatesTo: RelatesTo? = null,
    @SerialName("m.mentions") override val mentions: Mentions? = null,
    override val externalUrl: String? = null,
) : MessageEventContent {
    override fun copyWith(relatesTo: RelatesTo?): MessageEventContent = copy(relatesTo = relatesTo)
}

@Serializable
data class CallCandidatePayload(
    @SerialName("candidate") val candidate: String,
    @SerialName("sdpMid") val sdpMid: String? = null,
    @SerialName("sdpMLineIndex") val sdpMLineIndex: Int? = null,
)

@Serializable
data class CallCandidatesEventContent(
    @SerialName("call_id") val callId: String,
    @SerialName("candidates") val candidates: List<CallCandidatePayload>,
    @SerialName("version") val version: String = CALL_VERSION,
    @SerialName("party_id") val partyId: String? = null,
    @SerialName("m.relates_to") override val relatesTo: RelatesTo? = null,
    @SerialName("m.mentions") override val mentions: Mentions? = null,
    override val externalUrl: String? = null,
) : MessageEventContent {
    override fun copyWith(relatesTo: RelatesTo?): MessageEventContent = copy(relatesTo = relatesTo)
}

@Serializable
data class CallHangupEventContent(
    @SerialName("call_id") val callId: String,
    @SerialName("version") val version: String = CALL_VERSION,
    @SerialName("party_id") val partyId: String? = null,
    @SerialName("m.relates_to") override val relatesTo: RelatesTo? = null,
    @SerialName("m.mentions") override val mentions: Mentions? = null,
    override val externalUrl: String? = null,
) : MessageEventContent {
    override fun copyWith(relatesTo: RelatesTo?): MessageEventContent = copy(relatesTo = relatesTo)
}

@Serializable
data class CallRejectEventContent(
    @SerialName("call_id") val callId: String,
    @SerialName("version") val version: String = CALL_VERSION,
    @SerialName("party_id") val partyId: String? = null,
    @SerialName("m.relates_to") override val relatesTo: RelatesTo? = null,
    @SerialName("m.mentions") override val mentions: Mentions? = null,
    override val externalUrl: String? = null,
) : MessageEventContent {
    override fun copyWith(relatesTo: RelatesTo?): MessageEventContent = copy(relatesTo = relatesTo)
}

@OptIn(kotlinx.serialization.InternalSerializationApi::class)
private inline fun <reified T : MessageEventContent> callMapping(type: String): MessageEventContentSerializerMapping =
    MessageEventContentSerializerMapping(type, T::class, T::class.serializer())

internal val callMessageMappings: Set<MessageEventContentSerializerMapping> = setOf(
    callMapping<CallInviteEventContent>("m.call.invite"),
    callMapping<CallAnswerEventContent>("m.call.answer"),
    callMapping<CallCandidatesEventContent>("m.call.candidates"),
    callMapping<CallHangupEventContent>("m.call.hangup"),
    callMapping<CallRejectEventContent>("m.call.reject"),
)

val callEventContentSerializerMappings: EventContentSerializerMappings =
    EventContentSerializerMappingsBuilder().apply {
        message.addAll(callMessageMappings)
    }.build()

/** Injected via MatrixClientConfiguration.modules: adds typed m.call.* mappings. */
val callEventContentSerializerMappingsModule: Module = org.koin.dsl.module {
    single<EventContentSerializerMappings> {
        EventContentSerializerMappings.default + callEventContentSerializerMappings + rtcEventContentSerializerMappings
    }
}
