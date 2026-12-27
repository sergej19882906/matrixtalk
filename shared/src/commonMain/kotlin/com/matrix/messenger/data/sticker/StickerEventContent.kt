package com.matrix.messenger.data.sticker

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import de.connect2x.trixnity.core.model.events.MessageEventContent
import de.connect2x.trixnity.core.model.events.m.Mentions
import de.connect2x.trixnity.core.model.events.m.RelatesTo
import de.connect2x.trixnity.core.model.events.m.room.EncryptedFile
import de.connect2x.trixnity.core.model.events.m.room.ImageInfo
import de.connect2x.trixnity.core.serialization.events.EventContentSerializerMappings
import de.connect2x.trixnity.core.serialization.events.MessageEventContentSerializerMapping
import de.connect2x.trixnity.core.serialization.events.EventContentSerializerMappingsBuilder

/**
 * Typed `m.sticker` room message (a room message type, not a msgtype). Kept custom so
 * incoming stickers deserialize predictably on both platforms instead of UnknownEventContent.
 */
@Serializable
data class StickerEventContent(
    @SerialName("body") val body: String,
    @SerialName("url") val url: String? = null,
    @SerialName("file") val file: EncryptedFile? = null,
    @SerialName("info") val info: ImageInfo? = null,
    @SerialName("m.relates_to") override val relatesTo: RelatesTo? = null,
    @SerialName("m.mentions") override val mentions: Mentions? = null,
    @SerialName("external_url") override val externalUrl: String? = null,
) : MessageEventContent {
    override fun copyWith(relatesTo: RelatesTo?): MessageEventContent = copy(relatesTo = relatesTo)

    companion object {
        const val TYPE = "m.sticker"
    }
}

val stickerEventContentSerializerMappings: EventContentSerializerMappings =
    EventContentSerializerMappingsBuilder().apply {
        message.add(
            MessageEventContentSerializerMapping(
                StickerEventContent.TYPE, StickerEventContent::class, StickerEventContent.serializer(),
            ),
        )
    }.build()
