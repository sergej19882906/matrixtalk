package com.matrix.messenger.data.model

import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class UrlPreviewTest {

    @Test
    fun findsTheFirstUrlAndTrimsTrailingPunctuation() {
        assertEquals("https://example.org/a", firstHttpUrl("see https://example.org/a, then more"))
        assertEquals("https://example.org/b?x=1", firstHttpUrl("(https://example.org/b?x=1)"))
        assertEquals("https://example.org/c", firstHttpUrl("two https://example.org/c and https://other.org"))
        assertNull(firstHttpUrl("no link here"))
        assertNull(firstHttpUrl("ftp://example.org/file"))
    }

    @Test
    fun parsesTheOpenGraphFields() {
        val preview = parseUrlPreview(
            "https://example.org",
            buildJsonObject {
                put("og:title", "Title")
                put("og:description", "Description")
                put("og:image", "mxc://example.org/image")
                put("og:site_name", "Example")
            },
        )!!
        assertEquals("https://example.org", preview.url)
        assertEquals("Title", preview.title)
        assertEquals("Description", preview.description)
        assertEquals("mxc://example.org/image", preview.imageUrl)
        assertEquals("Example", preview.site)
    }

    @Test
    fun anImageObjectIsAccepted() {
        val preview = parseUrlPreview(
            "https://example.org",
            buildJsonObject { put("og:image", buildJsonObject { put("url", "https://example.org/i.png") }) },
        )
        assertEquals("https://example.org/i.png", preview?.imageUrl)
    }

    @Test
    fun anEmptyPreviewIsNull() {
        assertNull(parseUrlPreview("https://example.org", buildJsonObject { put("matrix:image:size", 12) }))
        assertNull(parseUrlPreview("https://example.org", buildJsonObject { put("og:title", " ") }))
    }

    @Test
    fun theSiteFallsBackToTheHost() {
        val preview = UrlPreview(url = "https://sub.example.org/path", title = "T")
        assertEquals("sub.example.org", preview.site)
    }
}
