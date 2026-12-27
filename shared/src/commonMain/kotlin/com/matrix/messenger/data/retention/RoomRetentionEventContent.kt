package com.matrix.messenger.data.retention

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import de.connect2x.trixnity.core.model.events.StateEventContent
import de.connect2x.trixnity.core.serialization.events.StateEventContentSerializerMapping

/**
 * m.room.retention state event: how long the messages of a room live.
 *
 * Trixnity 4.9.2 has no class for it, so the content is decoded here and
 * registered in the serializer mappings of the client.
 */
@Serializable
data class RoomRetentionEventContent(
    /** How long a message may stay in the room (epoch millis); null = no limit. */
    @SerialName("max_lifetime") val maxLifetimeMs: Long? = null,
    /** The shortest lifetime a member may set (epoch millis). */
    @SerialName("min_lifetime") val minLifetimeMs: Long? = null,
    override val externalUrl: String? = null,
) : StateEventContent {
    companion object {
        const val TYPE = "m.room.retention"
    }
}

/** m.room.retention state mapping; merged into [com.matrix.messenger.data.bridge.customEventContentSerializerMappings]. */
val roomRetentionStateEventContentMappings: Set<StateEventContentSerializerMapping> = linkedSetOf(
    StateEventContentSerializerMapping(
        RoomRetentionEventContent.TYPE,
        RoomRetentionEventContent::class,
        RoomRetentionEventContent.serializer(),
    ),
)
