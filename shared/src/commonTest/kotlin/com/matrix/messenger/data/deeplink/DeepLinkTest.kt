package com.matrix.messenger.data.deeplink

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DeepLinkTest {
    @Test
    fun parsesMatrixToRoomEventAndUserLinks() {
        assertEquals(
            DeepLink.Room("!room:example.org"),
            parseDeepLink("https://matrix.to/#/!room:example.org"),
        )
        assertEquals(
            DeepLink.Room("!room:example.org", "\$event"),
            parseDeepLink("https://matrix.to/#/!room:example.org/\$event"),
        )
        assertEquals(
            DeepLink.Room("!room:example.org", "\$event"),
            parseDeepLink("https://matrix.to/#/%21room%3Aexample.org/%24event?via=example.org"),
        )
        assertEquals(
            DeepLink.Room("#alias:example.org"),
            parseDeepLink("https://matrix.to/#/#alias:example.org"),
        )
        assertEquals(
            DeepLink.User("@alice:example.org"),
            parseDeepLink("https://matrix.to/#/@alice:example.org"),
        )
    }

    @Test
    fun parsesMatrixSchemeLinks() {
        assertEquals(
            DeepLink.Room("#alias:example.org"),
            parseDeepLink("matrix:r/alias:example.org?action=join"),
        )
        assertEquals(
            DeepLink.Room("!room:example.org", "\$event"),
            parseDeepLink("matrix:roomid/room:example.org/e/event"),
        )
        assertEquals(
            DeepLink.Room("!room:example.org", "\$event"),
            parseDeepLink("matrix://roomid/%21room:example.org/e/%24event"),
        )
        assertEquals(
            DeepLink.User("@alice:example.org"),
            parseDeepLink("matrix:u/alice:example.org"),
        )
    }

    @Test
    fun rejectsMalformedOrUnsafeLinks() {
        assertNull(parseDeepLink(null))
        assertNull(parseDeepLink(""))
        assertNull(parseDeepLink("https://example.org/#/!room:example.org"))
        assertNull(parseDeepLink("https://matrix.to/#/"))
        assertNull(parseDeepLink("https://matrix.to/#/plain"))
        assertNull(parseDeepLink("https://matrix.to/#/!room"))
        assertNull(parseDeepLink("https://matrix.to/#/!room:example.org/bad"))
        assertNull(parseDeepLink("matrix:r/"))
        assertNull(parseDeepLink("matrix:u/user"))
        assertNull(parseDeepLink("https://matrix.to/#/" + "!room:example.org".repeat(200)))
    }
}
