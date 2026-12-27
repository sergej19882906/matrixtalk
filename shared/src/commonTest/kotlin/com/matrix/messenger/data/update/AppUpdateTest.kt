package com.matrix.messenger.data.update

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AppUpdateTest {

    @Test
    fun theVersionsAreComparedByTheirNumbers() {
        assertTrue(isNewerVersion("1.64.1", "1.64.0"))
        assertTrue(isNewerVersion("1.65.0", "1.64.9"))
        assertTrue(isNewerVersion("2.0.0", "1.99.99"))
        assertFalse(isNewerVersion("1.64.0", "1.64.0"))
        assertFalse(isNewerVersion("1.63.9", "1.64.0"))
        assertFalse(isNewerVersion("1.64.0", "1.64.1"))
        // The pre-release suffix does not change the order of the versions.
        assertTrue(isNewerVersion("1.64.1-beta", "1.64.0"))
        assertFalse(isNewerVersion("1.64.1-beta", "1.64.1"))
    }

    @Test
    fun theReleaseOfGitHubIsRead() {
        val checker = UpdateChecker("1.64.0")
        val release = checker.parseRelease(
            """
            {
              "tag_name": "v1.65.0",
              "name": "MatrixTalk v1.65.0",
              "body": "The notes of the release.",
              "html_url": "https://github.com/sergej19882906/matrixtalk/releases/tag/v1.65.0",
              "published_at": "2026-12-27T09:00:00Z",
              "assets": [
                {"name": "MatrixTalk-v1.65.0.apk", "browser_download_url": "https://example/apk", "size": 10485760},
                {"name": "MatrixTalk-1.65.0.msi", "browser_download_url": "https://example/msi", "size": 20971520}
              ]
            }
            """.trimIndent()
        )

        assertNotNull(release)
        assertEquals("v1.65.0", release.tag)
        assertEquals("1.65.0", release.version)
        assertEquals("The notes of the release.", release.notes)
        assertEquals(2, release.assets.size)
        assertEquals("https://example/apk", release.assetFor(listOf(".apk"))?.url)
        assertEquals(20971520L, release.assetFor(listOf(".msi"))?.size)
        assertTrue(checker.isNewer(release))
    }

    @Test
    fun anOldReleaseIsNotAnUpdate() {
        val checker = UpdateChecker("1.65.0")
        val release = checker.parseRelease("""{"tag_name": "v1.64.1", "assets": []}""")

        assertNotNull(release)
        assertFalse(checker.isNewer(release))
    }

    @Test
    fun anAnswerWithoutAReleaseIsNoUpdate() {
        assertNull(UpdateChecker("1.64.0").parseRelease("{}"))
        assertNull(UpdateChecker("1.64.0").parseRelease("not json"))
    }
}
