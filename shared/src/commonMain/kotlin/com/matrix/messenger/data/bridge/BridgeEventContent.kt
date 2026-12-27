package com.matrix.messenger.data.bridge

import com.matrix.messenger.data.call.callEventContentSerializerMappings
import com.matrix.messenger.data.call.rtcEncryptionKeyMappings
import com.matrix.messenger.data.call.rtcEventContentSerializerMappings
import com.matrix.messenger.data.emote.emoteEventContentSerializerMappings
import com.matrix.messenger.data.location.PinLocationEventContent
import com.matrix.messenger.data.location.beaconEventContentSerializerMappings
import com.matrix.messenger.data.location.locationAssetEventContentSerializerMappings
import com.matrix.messenger.data.retention.roomRetentionStateEventContentMappings
import com.matrix.messenger.data.sticker.stickerEventContentSerializerMappings
import com.matrix.messenger.data.broadcast.voiceBroadcastEventContentSerializerMappings
import com.matrix.messenger.data.voice.voiceEventContentSerializerMappings
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import de.connect2x.trixnity.core.model.events.StateEventContent
import de.connect2x.trixnity.core.serialization.events.EventContentSerializerMappings
import de.connect2x.trixnity.core.serialization.events.StateEventContentSerializerMapping
import de.connect2x.trixnity.core.serialization.events.default

/** MSC2346 bridge room state, published by appservice bridges. */
@Serializable
data class BridgeEventContent(
    @SerialName("bridgebot") val bridgeBot: String? = null,
    @SerialName("protocol") val protocol: BridgeProtocol? = null,
    @SerialName("channel") val channel: BridgeChannel? = null,
    @SerialName("network") val network: BridgeNetwork? = null,
    @SerialName("external_url") override val externalUrl: String? = null,
) : StateEventContent {
    @Serializable
    data class BridgeProtocol(
        @SerialName("id") val id: String? = null,
        @SerialName("displayname") val displayName: String? = null,
        @SerialName("homepage") val homepage: String? = null,
    )

    @Serializable
    data class BridgeChannel(
        @SerialName("id") val id: String? = null,
        @SerialName("network") val network: String? = null,
        @SerialName("displayname") val displayName: String? = null,
    )

    @Serializable
    data class BridgeNetwork(
        @SerialName("id") val id: String? = null,
        @SerialName("displayname") val displayName: String? = null,
    )

    companion object {
        const val TYPE = "m.bridge"
    }
}

/** Legacy bridge state has its own class, so serialization preserves its wire type. */
@Serializable
data class LegacyBridgeEventContent(
    @SerialName("bridgebot") val bridgeBot: String? = null,
    @SerialName("protocol") val protocol: BridgeEventContent.BridgeProtocol? = null,
    @SerialName("channel") val channel: BridgeEventContent.BridgeChannel? = null,
    @SerialName("network") val network: BridgeEventContent.BridgeNetwork? = null,
    @SerialName("external_url") override val externalUrl: String? = null,
) : StateEventContent {
    fun toBridgeEventContent(): BridgeEventContent =
        BridgeEventContent(bridgeBot, protocol, channel, network, externalUrl)

    companion object {
        const val TYPE = "uk.half-shot.bridge"
    }
}

/** Human-readable network name: "Telegram", "WhatsApp", etc. */
val BridgeEventContent.displayName: String?
    get() = protocol?.displayName ?: network?.displayName
        ?: channel?.displayName ?: protocol?.id

val LegacyBridgeEventContent.displayName: String?
    get() = toBridgeEventContent().displayName

/** m.bridge state mappings (stable + legacy wire types); merged into [customEventContentSerializerMappings]. */
val bridgeStateEventContentMappings: Set<StateEventContentSerializerMapping> = linkedSetOf(
    StateEventContentSerializerMapping(BridgeEventContent.TYPE, BridgeEventContent::class, BridgeEventContent.serializer()),
    StateEventContentSerializerMapping(LegacyBridgeEventContent.TYPE, LegacyBridgeEventContent::class, LegacyBridgeEventContent.serializer()),
)

/** Keep every SDK category; custom wire serializers precede conflicting SDK mappings. */
val customEventContentSerializerMappings: EventContentSerializerMappings =
    object : EventContentSerializerMappings by EventContentSerializerMappings.default {
        override val message = (
            callEventContentSerializerMappings.message +
                rtcEventContentSerializerMappings.message +
                voiceEventContentSerializerMappings.message +
                stickerEventContentSerializerMappings.message.filter { it.type == "m.sticker" } +
                beaconEventContentSerializerMappings.message.filter { it.type == "m.beacon" } +
                locationAssetEventContentSerializerMappings.message.filter { it.kClass == PinLocationEventContent::class } +
                EventContentSerializerMappings.default.message.filterNot { it.type == "m.room.message" }
            ).toSet()
        override val state = (
            bridgeStateEventContentMappings +
                rtcEventContentSerializerMappings.state +
                emoteEventContentSerializerMappings.state.filter { it.type.startsWith("im.ponies.") } +
                beaconEventContentSerializerMappings.state.filter { it.type == "m.beacon_info" } +
                voiceBroadcastEventContentSerializerMappings.state.filter { it.type == "m.voice_broadcast_info" } +
                roomRetentionStateEventContentMappings +
                EventContentSerializerMappings.default.state
            ).toSet()
        override val globalAccountData = (
            emoteEventContentSerializerMappings.globalAccountData.filter { it.type.startsWith("im.ponies.") } +
                EventContentSerializerMappings.default.globalAccountData
            ).toSet()
        override val roomAccountData = (
            com.matrix.messenger.data.widget.widgetRoomAccountDataMappings +
                EventContentSerializerMappings.default.roomAccountData
            ).toSet()
        override val toDevice = (rtcEncryptionKeyMappings + EventContentSerializerMappings.default.toDevice).toSet()
    }

/** One Koin binding registers all content mappings used by MatrixClient and its stores. */
fun createCustomEventContentSerializerMappingsModule(): org.koin.core.module.Module = org.koin.dsl.module {
    single<EventContentSerializerMappings> { customEventContentSerializerMappings }
}
