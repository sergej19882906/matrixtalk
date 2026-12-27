package com.matrix.messenger.data.call

import com.matrix.messenger.call.e2ee.RtcEncryptionKeyMessage
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonObject
import de.connect2x.trixnity.core.model.events.ToDeviceEventContent
import de.connect2x.trixnity.core.serialization.events.EventContentSerializerMapping
import de.connect2x.trixnity.core.serialization.events.EventContentSerializerMappingImpl

/**
 * The stable `m.rtc.encryption_key` to-device event (MSC4143).
 *
 * The content is kept as the raw JSON object: the wire shape differs between
 * clients (the stable form and the legacy `io.element.call.encryption_keys`),
 * and [RtcEncryptionKeyMessage.fromJson] reads both.
 */
@Serializable(with = RtcEncryptionKeyEventContentSerializer::class)
data class RtcEncryptionKeyEventContent(val raw: JsonObject) : ToDeviceEventContent {
    val message: RtcEncryptionKeyMessage? get() = RtcEncryptionKeyMessage.fromJson(raw)
}

/** The serializer of [RtcEncryptionKeyEventContent]; the content is the JSON object itself. */
object RtcEncryptionKeyEventContentSerializer : KSerializer<RtcEncryptionKeyEventContent> {
    override val descriptor: SerialDescriptor = JsonObject.serializer().descriptor

    override fun deserialize(decoder: Decoder): RtcEncryptionKeyEventContent =
        RtcEncryptionKeyEventContent(decoder.decodeSerializableValue(JsonObject.serializer()))

    override fun serialize(encoder: Encoder, value: RtcEncryptionKeyEventContent) =
        encoder.encodeSerializableValue(JsonObject.serializer(), value.raw)
}

/**
 * The legacy `io.element.call.encryption_keys` to-device event.
 */
@Serializable(with = RtcEncryptionKeysEventContentSerializer::class)
data class RtcEncryptionKeysEventContent(val raw: JsonObject) : ToDeviceEventContent {
    val message: RtcEncryptionKeyMessage? get() = RtcEncryptionKeyMessage.fromJson(raw)
}

/** The serializer of [RtcEncryptionKeysEventContent]. */
object RtcEncryptionKeysEventContentSerializer : KSerializer<RtcEncryptionKeysEventContent> {
    override val descriptor: SerialDescriptor = JsonObject.serializer().descriptor

    override fun deserialize(decoder: Decoder): RtcEncryptionKeysEventContent =
        RtcEncryptionKeysEventContent(decoder.decodeSerializableValue(JsonObject.serializer()))

    override fun serialize(encoder: Encoder, value: RtcEncryptionKeysEventContent) =
        encoder.encodeSerializableValue(JsonObject.serializer(), value.raw)
}

/**
 * The mappings that read the MSC4143 key messages as to-device event contents.
 */
internal val rtcEncryptionKeyMappings: Set<EventContentSerializerMapping<ToDeviceEventContent>> = linkedSetOf(
    EventContentSerializerMappingImpl(
        RtcEncryptionKeyMessage.EVENT_TYPE,
        RtcEncryptionKeyEventContent::class,
        RtcEncryptionKeyEventContentSerializer,
    ),
    EventContentSerializerMappingImpl(
        RtcEncryptionKeyMessage.EVENT_TYPE_UNSTABLE,
        RtcEncryptionKeysEventContent::class,
        RtcEncryptionKeysEventContentSerializer,
    ),
)
