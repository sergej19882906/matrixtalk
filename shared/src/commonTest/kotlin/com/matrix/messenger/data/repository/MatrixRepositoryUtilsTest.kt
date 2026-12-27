package com.matrix.messenger.data.repository

import com.matrix.messenger.data.model.MessageType
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import de.connect2x.trixnity.core.model.EventId
import de.connect2x.trixnity.clientserverapi.client.LogoutInfo
import de.connect2x.trixnity.core.model.events.m.room.MemberEventContent
import de.connect2x.trixnity.core.model.events.m.room.Membership
import de.connect2x.trixnity.core.model.events.m.room.RoomMessageEventContent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/**
 * Unit tests for the pure helpers extracted from [MatrixRepositoryImpl] into
 * `MatrixRepositoryUtils.kt` during the god-class decomposition. These helpers
 * carry no repository state, so they are testable without a Trixnity client.
 */
class MatrixRepositoryUtilsTest {
    // ---------- stripReplyFallback ----------

    @Test
    fun `plain text is untouched`() {
        assertEquals("hello", "hello".stripReplyFallback())
    }

    @Test
    fun `quoted fallback prefix is removed up to blank line`() {
        val quoted = "> <@alice:example.org> original\n\nmy reply"
        assertEquals("my reply", quoted.stripReplyFallback())
    }

    @Test
    fun `quoted text without blank-line delimiter keeps whole body`() {
        val quoted = "> <@alice:example.org> original without separator"
        assertEquals(quoted, quoted.stripReplyFallback())
    }

    // ---------- randomMemberId / rtcTxnId ----------

    @Test
    fun `random member ids are hex and unique`() {
        val ids = List(64) { randomMemberId() }
        assertTrue(ids.all { it.length == 32 && it.all { c -> c in "0123456789abcdef" } })
        assertEquals(64, ids.distinct().size)
    }

    @Test
    fun `rtc txn ids carry mtx prefix and are unique`() {
        val ids = List(64) { rtcTxnId() }
        assertTrue(ids.all { it.startsWith("mtx") && it.length == 3 + 24 })
        assertEquals(64, ids.distinct().size)
    }

    // ---------- toMessageType ----------

    @Test
    fun `text content maps to TEXT`() {
        val content: RoomMessageEventContent.TextBased.Text =
            RoomMessageEventContent.TextBased.Text(body = "hi")
        assertEquals(MessageType.TEXT, content.toMessageType())
    }

    @Test
    fun `emote content maps to EMOTE`() {
        val content = RoomMessageEventContent.TextBased.Emote(body = "waves")
        assertEquals(MessageType.EMOTE, content.toMessageType())
    }

    @Test
    fun `image content maps to IMAGE`() {
        val content =
            RoomMessageEventContent.FileBased.Image(
                body = "photo.png",
                url = "mxc://example.org/abc",
            )
        assertEquals(MessageType.IMAGE, content.toMessageType())
    }

    @Test
    fun `audio content maps to AUDIO and not VIDEO`() {
        val audio =
            RoomMessageEventContent.FileBased.Audio(
                body = "note.ogg",
                url = "mxc://example.org/a",
            )
        assertEquals(MessageType.AUDIO, audio.toMessageType())
        assertNotEquals(MessageType.VIDEO, audio.toMessageType())
    }

    // ---------- PublicRoomsChunk mappings ----------
    // The two `toPublicRoomItem()` extension functions over the raw Trixnity
    // DTOs (GetHierarchy / GetPublicRoomsResponse chunks) are exercised by the
    // room-directory integration paths; constructing those DTOs here would
    // couple this unit test to SDK internals whose field lists change between
    // Trixnity versions. The mapping itself is a straight field copy.

    // ---------- raw DTOs (unmodeled endpoints) ----------

    @Test
    fun `turn server response decodes from spec json`() {
        val json =
            buildJsonObject {
                put("username", "user:example.org")
                put("password", "secret")
                put("ttl", 1800)
            }
        val dto =
            kotlinx.serialization.json.Json.Default.decodeFromJsonElement(
                TurnServerResponse.serializer(),
                json,
            )
        assertEquals("user:example.org", dto.username)
        assertEquals("secret", dto.password)
        assertEquals(1800L, dto.ttl)
        assertEquals(emptyList(), dto.uris)
    }

    @Test
    fun `user directory search round-trips snake_case keys`() {
        val json =
            buildJsonObject {
                put(
                    "results",
                    kotlinx.serialization.json.buildJsonArray {
                        add(
                            buildJsonObject {
                                put("user_id", "@bob:example.org")
                                put("display_name", "Bob")
                            },
                        )
                    },
                )
            }
        val dto =
            kotlinx.serialization.json.Json.Default.decodeFromJsonElement(
                UserDirectorySearchResponse.serializer(),
                json,
            )
        assertEquals(1, dto.results.size)
        assertEquals("@bob:example.org", dto.results.first().user_id)
        assertEquals("Bob", dto.results.first().display_name)
    }

    // ---------- LogoutInfo.isTerminalLogout ----------

    @Test
    fun `terminal logout predicate mirrors the SDK`() {
        assertFalse(LogoutInfo(isSoft = false, isLocked = true).isTerminalLogout())
        assertTrue(LogoutInfo(isSoft = true, isLocked = true).isTerminalLogout())
        assertTrue(LogoutInfo(isSoft = true, isLocked = false).isTerminalLogout())
        assertTrue(LogoutInfo(isSoft = false, isLocked = false).isTerminalLogout())
    }

    // ---------- unknownTokenProvesRevoked ----------

    @Test
    fun `only a non-refreshable unknown token proves revocation`() {
        assertTrue(unknownTokenProvesRevoked("""{"errcode":"M_UNKNOWN_TOKEN"}""", false))
        assertTrue(unknownTokenProvesRevoked("token is not active", false))
        assertFalse(unknownTokenProvesRevoked("""{"errcode":"M_UNKNOWN_TOKEN","soft_logout":true}""", false))
        assertFalse(unknownTokenProvesRevoked("""{"errcode":"M_UNKNOWN_TOKEN"}""", true))
        assertFalse(unknownTokenProvesRevoked("""{"errcode":"M_FORBIDDEN"}""", false))
    }

    // ---------- matrixServerDomain ----------

    @Test
    fun `matrix user id yields its server domain`() {
        assertEquals("example.org", matrixServerDomain("@alice:example.org"))
        assertEquals("example.org:8448", matrixServerDomain("@alice:example.org:8448"))
    }

    @Test
    fun `bare server name and port are preserved`() {
        assertEquals("example.org", matrixServerDomain("example.org"))
        assertEquals("example.org:8448", matrixServerDomain("example.org:8448"))
    }

    // sanity: EventId import used by neighboring domain code compiles here too
    @Test
    fun `membership event content is constructible for domain mapping`() {
        val membership = MemberEventContent(membership = Membership.JOIN)
        assertEquals(Membership.JOIN, membership.membership)
        // touch EventId so the import stays meaningful for future extensions
        assertEquals("\$e", EventId("\$e").full)
    }
}
