package com.matrix.messenger.data.widget

import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WidgetsTest {

    @Test
    fun parsesTheWidgetMap() {
        val widgets = parseRoomWidgets(
            buildJsonObject {
                put(
                    "jitsi-1",
                    buildJsonObject {
                        put("type", "m.jitsi")
                        put("name", "Jitsi")
                        put("url", "https://meet.element.io/room")
                    },
                )
                put(
                    "custom-2",
                    buildJsonObject {
                        put("name", "Board")
                        put("url", "https://board.example.org")
                        put("creatorUserId", "@alice:test")
                    },
                )
                // No url: not a usable widget.
                put("broken", buildJsonObject { put("name", "Broken") })
            },
        )
        assertEquals(2, widgets.size)
        val jitsi = widgets.first { it.id == "jitsi-1" }
        assertTrue(jitsi.isJitsi)
        val custom = widgets.first { it.id == "custom-2" }
        assertEquals("m.custom", custom.type)
        assertEquals("@alice:test", custom.creatorUserId)
    }

    @Test
    fun widgetUrlAddsTheMatrixParameters() {
        val widget = RoomWidget("w1", "m.custom", "W", "https://widget.example")
        val url = widgetUrl(
            widget = widget,
            parentUrl = "https://app.matrixtalk.local/",
            roomId = "!room:test",
            userId = "@alice:test",
            deviceId = "DEVICE",
            baseUrl = "https://matrix.org",
            theme = WidgetTheme.DARK,
            language = "ru",
        )
        assertTrue(url.startsWith("https://widget.example?"))
        // Parameter order is not the contract; the decoded values are.
        val parameters = io.ktor.http.Url(url).parameters
        assertEquals("w1", parameters["widgetId"])
        assertEquals("https://app.matrixtalk.local/", parameters["parentUrl"])
        assertEquals("!room:test", parameters["room_id"])
        assertEquals("@alice:test", parameters["userId"])
        assertEquals("DEVICE", parameters["deviceId"])
        assertEquals("https://matrix.org", parameters["baseUrl"])
        assertEquals("dark", parameters["theme"])
        assertEquals("ru", parameters["language"])
    }

    @Test
    fun widgetUrlKeepsAnExistingQuery() {
        val widget = RoomWidget("w1", "m.custom", "W", "https://widget.example?foo=bar")
        val url = widgetUrl(widget, "https://app/", "!r:t", "@a:t", null, "https://s", WidgetTheme.LIGHT, "en")
        assertTrue(url.startsWith("https://widget.example?foo=bar&"))
        assertTrue(url.contains("widgetId=w1"))
    }

    @Test
    fun widgetsAccountDataRoundTripsThroughItsSerializer() {
        val content = buildJsonObject {
            put(
                "w1",
                buildJsonObject {
                    put("type", "m.jitsi")
                    put("name", "Jitsi")
                    put("url", "https://meet.element.io/room")
                },
            )
        }
        val json = kotlinx.serialization.json.Json.encodeToString(
            RoomWidgetsEventContent.serializer(),
            RoomWidgetsEventContent(content),
        )
        assertEquals(content, kotlinx.serialization.json.Json.parseToJsonElement(json))
        val decoded = kotlinx.serialization.json.Json.decodeFromString(
            RoomWidgetsEventContent.serializer(),
            json,
        )
        assertEquals(1, parseRoomWidgets(decoded.widgets).size)
    }

    @Test
    fun parsesWidgetMessagesAndBuildsTheReply() {
        val request = parseWidgetMessage(
            """{"api":"fromWidget","widgetId":"w1","requestId":"42","action":"supported_api_versions"}"""
        )!!
        assertEquals("fromWidget", request.api)
        assertEquals("supported_api_versions", request.action)
        val reply = widgetReply(request, "w1", buildJsonObject {
            put("supported_versions", kotlinx.serialization.json.JsonArray(WIDGET_API_VERSIONS.map { kotlinx.serialization.json.JsonPrimitive(it) }))
        })
        assertEquals("toWidget", reply["api"]?.jsonPrimitive?.content)
        assertEquals("42", reply["requestId"]?.jsonPrimitive?.content)
        assertEquals("supported_api_versions", reply["action"]?.jsonPrimitive?.content)

        assertNull(parseWidgetMessage("not json"))
        assertNull(parseWidgetMessage("""[1,2]"""))
    }
}
