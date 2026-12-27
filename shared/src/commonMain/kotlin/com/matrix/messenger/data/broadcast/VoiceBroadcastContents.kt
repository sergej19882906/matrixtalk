package com.matrix.messenger.data.broadcast

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import de.connect2x.trixnity.core.model.events.StateEventContent
import de.connect2x.trixnity.core.serialization.events.EventContentSerializerMappings
import de.connect2x.trixnity.core.serialization.events.StateEventContentSerializerMapping
import de.connect2x.trixnity.core.serialization.events.EventContentSerializerMappingsBuilder

/**
 * MSC3401 voice broadcast (Element-compatible layout): state event with the
 * sender id as state key; audio chunks are voice messages with an
 * m.relates_to m.reference pointing at this event.
 */
@Serializable
data class VoiceBroadcastInfoEventContent(
    @SerialName("device_id") val deviceId: String,
    @SerialName("live") val live: Boolean,
    /** Broadcast duration cap in milliseconds. */
    @SerialName("timeout") val timeout: Long = 4 * 3600_000L,
    @SerialName("last_chunk_ts") val lastChunkTs: Long? = null,
    @SerialName("external_url") override val externalUrl: String? = null,
) : StateEventContent {
    companion object {
        const val TYPE = "m.voice_broadcast_info"
    }
}

val voiceBroadcastEventContentSerializerMappings: EventContentSerializerMappings =
    EventContentSerializerMappingsBuilder().apply {
        state.add(
            StateEventContentSerializerMapping(
                VoiceBroadcastInfoEventContent.TYPE, VoiceBroadcastInfoEventContent::class, VoiceBroadcastInfoEventContent.serializer(),
            ),
        )
    }.build()
