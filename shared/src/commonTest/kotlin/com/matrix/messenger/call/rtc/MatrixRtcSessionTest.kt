package com.matrix.messenger.call.rtc

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MatrixRtcSessionTest {

    // ---- the state key ----

    @Test
    fun membershipStateKeyIsPrefixedForOlderRoomVersions() {
        assertEquals(
            "_@alice:example.org_DEVICE_m.call",
            MatrixRtcSession.membershipStateKey("@alice:example.org", "DEVICE", "10"),
        )
    }

    @Test
    fun membershipStateKeyHasNoPrefixForTheNewRoomVersions() {
        assertEquals(
            "@alice:example.org_DEVICE_m.call",
            MatrixRtcSession.membershipStateKey("@alice:example.org", "DEVICE", "org.matrix.msc3757"),
        )
        assertEquals(
            "@alice:example.org_DEVICE_m.call",
            MatrixRtcSession.membershipStateKey("@alice:example.org", "DEVICE", "org.matrix.msc3779"),
        )
    }

    @Test
    fun theRoomCallSlotIsTheRoomSlot() {
        assertEquals("m.call#ROOM", MatrixRtcSession.slotIdOf("m.call", ""))
        assertEquals("m.call#other", MatrixRtcSession.slotIdOf("m.call", "other"))
        // Only the room call replaces the empty call id; another application keeps it.
        assertEquals("m.presence#", MatrixRtcSession.slotIdOf("m.presence", ""))
    }

    // ---- the membership ----

    @Test
    fun aMembershipOfTheRoomCallIsRead() {
        val member = MatrixRtcSession.parseMembership(membershipEvent())
        assertNotNull(member)
        assertEquals("@alice:example.org", member.userId)
        assertEquals("DEVICE", member.deviceId)
        assertEquals("@alice:example.org:DEVICE", member.memberId)
        assertEquals("m.call#ROOM", member.slotId)
        assertEquals("audio", member.intent)
        assertEquals(1_000_000L, member.createdTs)
        // The membership lives for its own expiry, counted from its creation.
        assertEquals(1_000_000L + 3_600_000L, member.expiresAt)
        assertEquals("livekit", member.transports.single().type)
    }

    @Test
    fun aMembershipWithoutItsIdFallsBackToTheSenderAndTheDevice() {
        val event = membershipEvent(membershipID = null)
        val member = MatrixRtcSession.parseMembership(event)
        assertEquals("@alice:example.org:DEVICE", member?.memberId)
    }

    @Test
    fun anEmptyMembershipIsALeave() {
        val leave = buildJsonObject {
            put("type", EVENT_MEMBERSHIP)
            put("state_key", "_@alice:example.org_DEVICE_m.call")
            put("sender", "@alice:example.org")
            put("origin_server_ts", 1_000_000L)
            put("content", buildJsonObject { })
        }
        assertNull(MatrixRtcSession.parseMembership(leave))
    }

    @Test
    fun aMembershipWithoutTheRequiredFieldsIsNotAMembership() {
        val broken = buildJsonObject {
            put("type", EVENT_MEMBERSHIP)
            put("sender", "@alice:example.org")
            put("origin_server_ts", 1_000_000L)
            put("content", buildJsonObject {
                put("call_id", "")
                put("scope", "m.room")
            })
        }
        assertNull(MatrixRtcSession.parseMembership(broken))
    }

    @Test
    fun aMembershipWithoutATransportListIsStillAMembership() {
        val event = buildJsonObject {
            put("type", EVENT_MEMBERSHIP)
            put("state_key", "_@alice:example.org_DEVICE_m.call")
            put("sender", "@alice:example.org")
            put("origin_server_ts", 1_000_000L)
            put("content", buildJsonObject {
                put("application", "m.call")
                put("call_id", "")
                put("scope", "m.room")
                put("device_id", "DEVICE")
                put("focus_active", buildJsonObject {
                    put("type", "livekit")
                    put("focus_selection", "multi_sfu")
                })
            })
        }
        val member = MatrixRtcSession.parseMembership(event)
        assertNotNull(member)
        assertTrue(member.transports.isEmpty())
    }

    @Test
    fun onlyTheMembersOfTheRoomCallThatAreStillThereCount() {
        val now = 1_000_000L
        val events = listOf(
            membershipEvent(userId = "@alice:example.org", deviceId = "A", createdTs = now, expires = 3_600_000L),
            membershipEvent(userId = "@bob:example.org", deviceId = "B", createdTs = now, expires = 1_000L),
            membershipEvent(userId = "@carol:example.org", deviceId = "C", createdTs = now, expires = 3_600_000L, callId = "other"),
        )
        val members = MatrixRtcSession.collectMembers(
            events = events,
            joinedUserIds = setOf("@alice:example.org", "@bob:example.org", "@carol:example.org"),
            now = now + 2_000L,
        )
        assertEquals(listOf("@alice:example.org"), members.map { it.userId })
    }

    @Test
    fun aMemberWhoLeftTheRoomDoesNotCount() {
        val now = 1_000_000L
        val members = MatrixRtcSession.collectMembers(
            events = listOf(membershipEvent(createdTs = now)),
            joinedUserIds = emptySet(),
            now = now,
        )
        assertTrue(members.isEmpty())
    }

    // ---- the notification ----

    @Test
    fun theLifetimeIsMeasuredFromTheSenderClock() {
        val notification = notification(senderTs = 5_000L, lifetime = 60_000L)
        // The sender clock is only a little ahead: its own clock counts.
        assertEquals(65_000L, MatrixRtcSession.notificationExpiry(notification, originServerTs = 4_000L, now = 0L))
    }

    @Test
    fun aSenderClockFarAheadMakesTheServerClockCount() {
        val notification = notification(senderTs = 100_000L, lifetime = 60_000L)
        assertEquals(64_000L, MatrixRtcSession.notificationExpiry(notification, originServerTs = 4_000L, now = 0L))
    }

    @Test
    fun aNotificationLivesAtMostTwoMinutes() {
        val notification = notification(senderTs = 1_000L, lifetime = 600_000L)
        assertEquals(120_000L, MatrixRtcSession.notificationExpiry(notification, originServerTs = 1_000L, now = 0L))
    }

    @Test
    fun aNotificationThatMentionsUsIsActionable() {
        val verdict = MatrixRtcSession.judgeNotification(
            notification = notification(mentionsRoom = true),
            sender = "@bob:example.org",
            context = context(),
        )
        assertEquals(MatrixRtcSession.NotificationVerdict.ACTIONABLE, verdict)
    }

    @Test
    fun ourOwnNotificationIsIgnored() {
        val verdict = MatrixRtcSession.judgeNotification(
            notification = notification(),
            sender = "@alice:example.org",
            context = context(),
        )
        assertEquals(MatrixRtcSession.NotificationVerdict.OWN_NOTIFICATION, verdict)
    }

    @Test
    fun anExpiredNotificationIsIgnored() {
        val verdict = MatrixRtcSession.judgeNotification(
            notification = notification(senderTs = 0L, lifetime = 1_000L),
            sender = "@bob:example.org",
            context = context(now = 60_000L),
        )
        assertEquals(MatrixRtcSession.NotificationVerdict.EXPIRED, verdict)
    }

    @Test
    fun aNotificationWeAlreadyAnsweredIsIgnored() {
        val declined = MatrixRtcSession.judgeNotification(
            notification = notification(),
            sender = "@bob:example.org",
            context = context(declined = true),
        )
        assertEquals(MatrixRtcSession.NotificationVerdict.DECLINED, declined)
        val joined = MatrixRtcSession.judgeNotification(
            notification = notification(),
            sender = "@bob:example.org",
            context = context(alreadyJoined = true),
        )
        assertEquals(MatrixRtcSession.NotificationVerdict.ALREADY_JOINED, joined)
    }

    @Test
    fun aNotificationOfAClosedSlotIsIgnored() {
        val verdict = MatrixRtcSession.judgeNotification(
            notification = notification(),
            sender = "@bob:example.org",
            context = context(slotClosed = true),
        )
        assertEquals(MatrixRtcSession.NotificationVerdict.SLOT_CLOSED, verdict)
    }

    @Test
    fun aNotificationThatDoesNotMentionUsIsIgnored() {
        val verdict = MatrixRtcSession.judgeNotification(
            notification = notification(mentionsRoom = false),
            sender = "@bob:example.org",
            context = context(),
        )
        assertEquals(MatrixRtcSession.NotificationVerdict.NOT_MENTIONED, verdict)
    }

    // ---- the transport ----

    @Test
    fun theFocusOfTheNewFormIsPreferred() {
        val legacy = RtcTransport(type = TRANSPORT_LIVEKIT, livekitServiceUrl = "https://focus.example.org")
        val modern = RtcTransport(type = TRANSPORT_M_LIVEKIT, url = "wss://livekit.example.org", serverName = "example.org")
        assertEquals(modern, MatrixRtcSession.preferredTransport(listOf(legacy, modern)))
        assertEquals(legacy, MatrixRtcSession.preferredTransport(listOf(legacy)))
    }

    @Test
    fun aTransportWithoutAnAddressIsNoTransport() {
        assertNull(MatrixRtcSession.preferredTransport(listOf(RtcTransport(type = TRANSPORT_LIVEKIT))))
    }

    // ---- the media identities ----

    @Test
    fun aMemberHasTheLegacyIdentityOnTheFocus() {
        val identities = MatrixRtcSession.mediaIdentities(
            userId = "@alice:example.org",
            deviceId = "DEVICE",
            memberId = "@alice:example.org:DEVICE",
        )
        assertTrue("@alice:example.org:DEVICE" in identities)
    }

    @Test
    fun theNewFocusNamesTheParticipantAfterTheHash() {
        val identities = MatrixRtcSession.mediaIdentities(
            userId = "@alice:example.org",
            deviceId = "DEVICE",
            memberId = "@alice:example.org:DEVICE",
        )
        // The hash of ["@alice:example.org","@alice:example.org:DEVICE"], unpadded base64.
        val hashed = identities.first { it != "@alice:example.org:DEVICE" }
        assertEquals(43, hashed.length)
        assertFalse(hashed.contains("="))
    }

    // ---- the content we write ----

    @Test
    fun ourMembershipCarriesWhatTheOtherClientsRead() {
        val content = MembershipContent(
            deviceId = "DEVICE",
            membershipId = "@alice:example.org:DEVICE",
            expires = 3_600_000L,
            intent = "audio",
            createdTs = 1_000_000L,
            transports = listOf(RtcTransport(type = TRANSPORT_LIVEKIT, livekitServiceUrl = "https://focus.example.org")),
        ).toJson()
        assertEquals("m.call", content["application"]?.let { (it as kotlinx.serialization.json.JsonPrimitive).content })
        assertEquals("", content["call_id"]?.let { (it as kotlinx.serialization.json.JsonPrimitive).content })
        assertEquals("m.room", content["scope"]?.let { (it as kotlinx.serialization.json.JsonPrimitive).content })
        assertEquals("DEVICE", content["device_id"]?.let { (it as kotlinx.serialization.json.JsonPrimitive).content })
        assertEquals("@alice:example.org:DEVICE", content["membershipID"]?.let { (it as kotlinx.serialization.json.JsonPrimitive).content })
        assertEquals("livekit", content["focus_active"]?.let { (it as JsonObject)["type"]?.let { t -> (t as kotlinx.serialization.json.JsonPrimitive).content } })
        val foci = content["foci_preferred"] as kotlinx.serialization.json.JsonArray
        assertEquals("https://focus.example.org", (foci.single() as JsonObject)["livekit_service_url"]?.let { (it as kotlinx.serialization.json.JsonPrimitive).content })
    }

    @Test
    fun theNotificationCarriesTheSlotAndTheLifetime() {
        val content = NotificationContent(
            slotId = SLOT_ID_ROOM,
            senderTs = 1_000L,
            lifetime = 90_000L,
            notificationType = "ring",
            intent = "video",
            mentionsRoom = true,
            relatesToEventId = "\$event",
        ).toJson()
        assertEquals(SLOT_ID_ROOM, content["slot_id"]?.let { (it as kotlinx.serialization.json.JsonPrimitive).content })
        assertEquals(90_000L, content["lifetime"]?.let { (it as kotlinx.serialization.json.JsonPrimitive).content.toLong() })
        val mentions = content["m.mentions"] as JsonObject
        assertEquals(true, mentions["room"]?.let { (it as kotlinx.serialization.json.JsonPrimitive).content.toBoolean() })
        val relates = content["m.relates_to"] as JsonObject
        assertEquals("m.reference", relates["rel_type"]?.let { (it as kotlinx.serialization.json.JsonPrimitive).content })
    }

    @Test
    fun aNotificationIsReadBack() {
        val content = NotificationContent(
            slotId = SLOT_ID_ROOM,
            senderTs = 1_000L,
            lifetime = 90_000L,
            notificationType = "ring",
            mentionsRoom = true,
            mentionedUserIds = listOf("@alice:example.org"),
            relatesToEventId = "\$event",
        ).toJson()
        val parsed = NotificationContent.fromJson(content)
        assertNotNull(parsed)
        assertEquals(SLOT_ID_ROOM, parsed.slotId)
        assertEquals("ring", parsed.notificationType)
        assertEquals(listOf("@alice:example.org"), parsed.mentionedUserIds)
        assertEquals("\$event", parsed.relatesToEventId)
    }

    // ---- helpers ----

    private fun context(
        now: Long = 1_000L,
        alreadyJoined: Boolean = false,
        declined: Boolean = false,
        slotClosed: Boolean? = null,
    ) = MatrixRtcSession.NotificationContext(
        ourUserId = "@alice:example.org",
        now = now,
        originServerTs = 1_000L,
        alreadyJoined = alreadyJoined,
        leftAfter = false,
        declined = declined,
        slotClosed = slotClosed,
    )

    private fun notification(
        senderTs: Long = 1_000L,
        lifetime: Long = 60_000L,
        mentionsRoom: Boolean = true,
    ) = NotificationContent(
        slotId = SLOT_ID_ROOM,
        senderTs = senderTs,
        lifetime = lifetime,
        mentionsRoom = mentionsRoom,
    )

    private fun membershipEvent(
        userId: String = "@alice:example.org",
        deviceId: String = "DEVICE",
        createdTs: Long = 1_000_000L,
        expires: Long = 3_600_000L,
        callId: String = "",
        membershipID: String? = "@alice:example.org:DEVICE",
    ): JsonObject = buildJsonObject {
        put("type", EVENT_MEMBERSHIP)
        put("state_key", "_${userId}_${deviceId}_m.call")
        put("sender", userId)
        put("origin_server_ts", createdTs)
        put("event_id", "\$event")
        put("content", buildJsonObject {
            put("application", "m.call")
            put("call_id", callId)
            put("scope", "m.room")
            put("device_id", deviceId)
            membershipID?.let { put("membershipID", it) }
            put("expires", expires)
            put("m.call.intent", "audio")
            put("created_ts", createdTs)
            put("focus_active", buildJsonObject {
                put("type", "livekit")
                put("focus_selection", "multi_sfu")
            })
            put("foci_preferred", kotlinx.serialization.json.JsonArray(listOf(buildJsonObject {
                put("type", "livekit")
                put("livekit_service_url", "https://focus.example.org")
            })))
        })
    }
}
