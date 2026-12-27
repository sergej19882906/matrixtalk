package com.matrix.messenger.data.widget

import io.ktor.http.encodeURLParameter
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonEncoder
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import de.connect2x.trixnity.core.model.events.RoomAccountDataEventContent
import de.connect2x.trixnity.core.serialization.events.EventContentSerializerMapping
import de.connect2x.trixnity.core.serialization.events.EventContentSerializerMappingImpl

/** The account-data event type of the room widget list (MSC1236). */
const val WIDGETS_EVENT_TYPE = "m.widgets"

/** The legacy Element event type of the same list. */
const val WIDGETS_EVENT_TYPE_LEGACY = "im.vector.modular.widgets"

/**
 * Room account data `m.widgets`: the content itself is the map of widget id to
 * widget object, so it needs a root-object serializer rather than a data class field.
 */
@Serializable(with = RoomWidgetsEventContentSerializer::class)
data class RoomWidgetsEventContent(
    val widgets: JsonObject = JsonObject(emptyMap()),
) : RoomAccountDataEventContent {
    companion object {
        const val TYPE = WIDGETS_EVENT_TYPE
    }
}

object RoomWidgetsEventContentSerializer : KSerializer<RoomWidgetsEventContent> {
    override val descriptor = JsonObject.serializer().descriptor

    override fun deserialize(decoder: Decoder): RoomWidgetsEventContent {
        val jsonDecoder = decoder as? JsonDecoder
            ?: throw SerializationException("Widgets account data requires JSON")
        val raw = jsonDecoder.decodeJsonElement() as? JsonObject
            ?: throw SerializationException("Widgets account data must be an object")
        return RoomWidgetsEventContent(raw)
    }

    override fun serialize(encoder: Encoder, value: RoomWidgetsEventContent) {
        val jsonEncoder = encoder as? JsonEncoder
            ?: throw SerializationException("Widgets account data requires JSON")
        jsonEncoder.encodeJsonElement(value.widgets)
    }
}

/** Registered in [com.matrix.messenger.data.bridge.customEventContentSerializerMappings]. */
val widgetRoomAccountDataMappings: Set<EventContentSerializerMapping<RoomAccountDataEventContent>> = setOf(
    EventContentSerializerMappingImpl<RoomAccountDataEventContent>(
        RoomWidgetsEventContent.TYPE,
        RoomWidgetsEventContent::class,
        RoomWidgetsEventContent.serializer(),
    ),
    EventContentSerializerMappingImpl<RoomAccountDataEventContent>(
        WIDGETS_EVENT_TYPE_LEGACY,
        RoomWidgetsEventContent::class,
        RoomWidgetsEventContent.serializer(),
    ),
)

/** A widget of a room, as the room account data holds it. */
data class RoomWidget(
    val id: String,
    val type: String,
    val name: String,
    val url: String,
    val creatorUserId: String? = null,
    val data: JsonObject? = null,
) {
    /** Jitsi conferences are plain web pages: no widget API is needed to show them. */
    val isJitsi: Boolean get() = type == "m.jitsi"
}

/**
 * Reads the widget map of `m.widgets` (or the legacy `im.vector.modular.widgets`)
 * content: the keys are the widget ids.
 */
fun parseRoomWidgets(content: JsonObject): List<RoomWidget> =
    content.mapNotNull { (id, element) ->
        val widget = element as? JsonObject ?: return@mapNotNull null
        val url = widget.string("url") ?: return@mapNotNull null
        RoomWidget(
            id = id,
            type = widget.string("type") ?: "m.custom",
            name = widget.string("name") ?: id,
            url = url,
            creatorUserId = widget.string("creatorUserId"),
            data = widget["data"] as? JsonObject,
        )
    }

/** The theme a widget draws with. */
enum class WidgetTheme(val value: String) { LIGHT("light"), DARK("dark") }

/**
 * The widget url with the query parameters of MSC1236, which tell the widget
 * which client hosts it, in which room, for which account.
 */
fun widgetUrl(
    widget: RoomWidget,
    parentUrl: String,
    roomId: String,
    userId: String,
    deviceId: String?,
    baseUrl: String,
    theme: WidgetTheme,
    language: String,
): String {
    val parameters = buildList {
        add("widgetId" to widget.id)
        add("parentUrl" to parentUrl)
        add("room_id" to roomId)
        add("userId" to userId)
        deviceId?.let { add("deviceId" to it) }
        add("baseUrl" to baseUrl)
        add("isMatrixRtl" to "false")
        add("language" to language)
        add("theme" to theme.value)
    }
    val separator = if ('?' in widget.url) '&' else '?'
    return widget.url + separator + parameters.joinToString("&") { (key, value) ->
        "$key=${value.encodeURLParameter()}"
    }
}

/**
 * One postMessage payload of the widget API (MSC1236/MSC2762), kept generic:
 * widgets are third-party code, and only the requests the client understands
 * are answered.
 */
data class WidgetMessage(
    /** "fromWidget" (widget to client) or "toWidget" (client to widget). */
    val api: String? = null,
    val widgetId: String? = null,
    val requestId: String? = null,
    val action: String? = null,
    val data: JsonObject? = null,
)

private val widgetJson = Json { ignoreUnknownKeys = true; isLenient = true }

/** Reads a widget-to-client message; null when the payload is not a widget API object. */
fun parseWidgetMessage(raw: String): WidgetMessage? {
    val obj = runCatching { widgetJson.parseToJsonElement(raw) as? JsonObject }.getOrNull() ?: return null
    return WidgetMessage(
        api = obj.string("api"),
        widgetId = obj.string("widgetId"),
        requestId = obj.string("requestId"),
        action = obj.string("action"),
        data = obj["data"] as? JsonObject,
    )
}

/** The reply to a widget request: same requestId and action, `api = toWidget`. */
fun widgetReply(request: WidgetMessage, widgetId: String, data: JsonObject = JsonObject(emptyMap())): JsonObject =
    buildJsonObject {
        put("api", "toWidget")
        put("widgetId", widgetId)
        request.requestId?.let { put("requestId", it) }
        request.action?.let { put("action", it) }
        put("data", data)
    }

/** The widget API versions this client answers. */
val WIDGET_API_VERSIONS: List<String> = listOf("v1.1")

private fun JsonObject.string(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull
