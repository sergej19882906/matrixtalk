package com.matrix.messenger.call.rtc

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class StickyMemberMapTest {

    private fun event(
        id: String = "e1",
        sender: String = "@alice:test",
        type: String = "m.rtc.member",
        ts: Long = 1_000,
        durationMs: Long? = 10_000,
        ttl: Long? = null,
        stickyKey: String = "key",
        membership: String = "join",
        slotId: String = "m.call#ROOM",
        application: String = "m.call",
        transports: List<Pair<String, String>> = emptyList(),
    ): JsonObject = buildJsonObject {
        put("event_id", id)
        put("sender", sender)
        put("type", type)
        put("origin_server_ts", ts)
        put(
            "content",
            buildJsonObject {
                put(
                    "member",
                    buildJsonObject {
                        put("id", "member-$id")
                        put("membership", membership)
                        put("device_id", "DEVICE")
                    },
                )
                put("slot_id", slotId)
                put("application", buildJsonObject { put("type", application) })
                put("sticky_key", stickyKey)
                if (transports.isNotEmpty()) {
                    put(
                        "transports",
                        buildJsonObject {
                            put(
                                "published",
                                kotlinx.serialization.json.JsonArray(
                                    transports.map { (type, url) ->
                                        buildJsonObject {
                                            put("type", type)
                                            put("url", url)
                                        }
                                    },
                                ),
                            )
                        },
                    )
                }
            },
        )
        if (durationMs != null) put("sticky", buildJsonObject { put("duration_ms", durationMs) })
        if (ttl != null) put("unsigned", buildJsonObject { put("msc4354_sticky_duration_ttl_ms", ttl) })
    }

    @Test
    fun theNewestValueOfAKeyWins() {
        val reduced = StickyMemberMap.reduce(
            listOf(event(id = "a", ts = 1_000), event(id = "b", ts = 2_000)),
            now = 2_500,
        )
        assertEquals("b", reduced.values.single().eventId)
    }

    @Test
    fun equalExpiryIsBrokenByTheHigherEventId() {
        val reduced = StickyMemberMap.reduce(
            listOf(event(id = "aaa", ts = 1_000), event(id = "zzz", ts = 1_000)),
            now = 1_500,
        )
        assertEquals("zzz", reduced.values.single().eventId)
    }

    @Test
    fun expiredEventsAreDropped() {
        assertTrue(StickyMemberMap.reduce(listOf(event(ts = 1_000, durationMs = 1_000)), now = 3_000).isEmpty())
    }

    @Test
    fun theServerRemainingTtlWinsOverTheEventDuration() {
        // The event is old, but the server says it is still sticky for another second.
        val entry = StickyMemberMap.entryOf(event(ts = 0, durationMs = 1_000, ttl = 1_000), now = 5_000)
        assertEquals(6_000, entry?.expiresAt)
    }

    @Test
    fun leaveOverwritesTheJoinOfTheSameKey() {
        val events = listOf(
            event(id = "join", ts = 1_000, membership = "join"),
            event(id = "leave", ts = 2_000, membership = "leave"),
        )
        assertTrue(StickyMemberMap.members(events, setOf("@alice:test"), now = 2_500).isEmpty())
    }

    @Test
    fun membersCarryTheTransportAndTheMemberId() {
        val member = StickyMemberMap.members(
            listOf(event(id = "a", transports = listOf("m.livekit" to "wss://sfu.example"))),
            setOf("@alice:test"),
            now = 1_500,
        ).single()
        assertEquals("@alice:test", member.userId)
        assertEquals("member-a", member.memberId)
        assertEquals("DEVICE", member.deviceId)
        assertEquals("wss://sfu.example", member.transports.single().url)
        assertTrue(member.transports.single().isLivekit)
    }

    @Test
    fun onlyJoinedUsersOfTheCallSlotCount() {
        val events = listOf(
            event(id = "a", sender = "@alice:test"),
            event(id = "b", sender = "@bob:test"),
            event(id = "c", sender = "@carol:test", slotId = "other#slot"),
            event(id = "d", sender = "@dave:test", application = "m.other"),
        )
        val members = StickyMemberMap.members(
            events,
            joinedUserIds = setOf("@alice:test", "@bob:test", "@carol:test", "@dave:test"),
            now = 1_500,
        )
        assertEquals(setOf("@alice:test", "@bob:test"), members.map { it.userId }.toSet())
    }
}
