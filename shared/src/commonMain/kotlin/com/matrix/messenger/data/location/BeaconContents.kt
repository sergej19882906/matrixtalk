package com.matrix.messenger.data.location

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import de.connect2x.trixnity.core.model.events.MessageEventContent
import de.connect2x.trixnity.core.model.events.StateEventContent
import de.connect2x.trixnity.core.model.events.m.Mentions
import de.connect2x.trixnity.core.model.events.m.RelatesTo
import de.connect2x.trixnity.core.serialization.events.EventContentSerializerMappings
import de.connect2x.trixnity.core.serialization.events.MessageEventContentSerializerMapping
import de.connect2x.trixnity.core.serialization.events.StateEventContentSerializerMapping
import de.connect2x.trixnity.core.serialization.events.EventContentSerializerMappingsBuilder

/**
 * MSC3488 live location. `m.beacon_info` is room state with the sender id as state key;
 * `m.beacon` messages reference their beacon_info event via m.relates_to m.reference.
 */
@Serializable
data class BeaconInfoEventContent(
    @SerialName("description") val description: String? = null,
    /** Broadcast duration in milliseconds from [ts]. */
    @SerialName("timeout") val timeout: Long,
    @SerialName("live") val live: Boolean,
    @SerialName("ts") val ts: Long? = null,
    @SerialName("asset") val asset: BeaconAsset? = null,
    @SerialName("external_url") override val externalUrl: String? = null,
) : StateEventContent {
    @Serializable
    data class BeaconAsset(@SerialName("type") val type: String = "m.self")

    companion object {
        const val TYPE = "m.beacon_info"
    }
}

/** `m.beacon` message: an m.location payload bound to its beacon_info state event. */
@Serializable
data class BeaconEventContent(
    @SerialName("m.location") val location: BeaconLocation,
    @SerialName("m.ts") val ts: Long? = null,
    @SerialName("m.relates_to") override val relatesTo: RelatesTo? = null,
    @SerialName("m.mentions") override val mentions: Mentions? = null,
    @SerialName("external_url") override val externalUrl: String? = null,
) : MessageEventContent {
    override fun copyWith(relatesTo: RelatesTo?): MessageEventContent = copy(relatesTo = relatesTo)

    @Serializable
    data class BeaconLocation(@SerialName("geo_uri") val geoUri: String)

    companion object {
        const val TYPE = "m.beacon"
    }
}

val beaconEventContentSerializerMappings: EventContentSerializerMappings =
    EventContentSerializerMappingsBuilder().apply {
        state.add(
            StateEventContentSerializerMapping(
                BeaconInfoEventContent.TYPE, BeaconInfoEventContent::class, BeaconInfoEventContent.serializer(),
            ),
        )
        message.add(
            MessageEventContentSerializerMapping(
                BeaconEventContent.TYPE, BeaconEventContent::class, BeaconEventContent.serializer(),
            ),
        )
    }.build()
