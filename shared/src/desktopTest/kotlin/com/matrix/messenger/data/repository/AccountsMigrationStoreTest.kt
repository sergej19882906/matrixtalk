package com.matrix.messenger.data.repository

import com.matrix.messenger.platform.legacyRealmDirectory
import com.matrix.messenger.platform.readFileBytesIfExists
import com.matrix.messenger.platform.sessionStorePath
import com.matrix.messenger.platform.writeFileBytesAtomic
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Registry migration tests. Realm files are deliberately left untouched: 2.0 starts with
 * a fresh Room store and does not attempt to interpret the old database format.
 */
class AccountsMigrationStoreTest {
    init {
        com.matrix.messenger.i18n.Localization.setLanguageForTests(
            com.matrix.messenger.i18n.AppLanguage.RU,
        )
    }

    private val realHome = System.getProperty("user.home")
    private lateinit var home: File

    @BeforeTest
    fun temporaryHome() {
        home = File(System.getProperty("java.io.tmpdir"), "matrixtalk-accounts-${System.nanoTime()}")
            .apply { mkdirs() }
        System.setProperty("user.home", home.absolutePath)
    }

    @AfterTest
    fun restoreHome() {
        System.setProperty("user.home", realHome)
        home.deleteRecursively()
    }

    @Test
    fun legacySessionIsRegisteredWithoutMigratingRealmData() = runBlocking {
        val legacyRealm = File(legacyRealmDirectory(), "default.realm").apply {
            parentFile.mkdirs()
            writeText("old-realm-data")
        }
        legacySettings().writeText(
            """{
                "homeServer":"https://legacy.invalid",
                "userId":"@legacy:legacy.invalid",
                "deviceId":"LEGACYDEVICE",
                "accessToken":"legacy-token",
                "themeMode":"dark",
                "mutedRooms":["!muted:legacy.invalid"],
                "defaultNotificationLevel":"mentions"
            }""".trimIndent(),
        )

        val snapshot = migration().run()

        val account = assertNotNull(snapshot.activeAccount)
        assertEquals("@legacy:legacy.invalid", account.userId)
        assertEquals("LEGACYDEVICE", account.deviceId)
        assertEquals("legacy-token", account.accessToken)
        assertEquals(AccountsMigration.legacyAccountId(account.userId, account.deviceId), account.id)
        assertEquals(listOf(account), snapshot.accounts)

        assertEquals("old-realm-data", legacyRealm.readText(), "the old Realm file was changed")
        val storeDir = File(AccountStorage.storeDirectory(account.id))
        assertTrue(storeDir.isDirectory)
        assertEquals("store", storeDir.name)
        assertFalse(File(storeDir, "default.realm").exists(), "Realm data was copied into Room")
        assertTrue(File(legacySettings().path + ".pre-accounts").exists())
        assertTrue(legacySettings().readText().contains("\"dark\""), "preferences were lost")
        assertFalse(legacySettings().readText().contains("legacy-token"), "the legacy session was not cleared")

        val prefs = AccountStorage.preferences(account.id)
        assertEquals(listOf("!muted:legacy.invalid"), prefs.readMutedRooms())
        assertEquals("mentions", prefs.readDefaultNotificationLevel())
        assertEquals(snapshot, migration().run(), "the migration is not idempotent")
    }

    @Test
    fun missingLegacySessionStaysSignedOutAndKeepsRealmData() = runBlocking {
        val legacyRealm = File(legacyRealmDirectory(), "default.realm").apply {
            parentFile.mkdirs()
            writeText("old-realm-data")
        }
        legacySettings().writeText("""{"themeMode":"dark"}""")

        val snapshot = migration().run()

        assertEquals(AccountsSnapshot(), snapshot)
        assertTrue(File(AccountStorage.registryPath()).exists(), "the migration marker is missing")
        assertEquals("old-realm-data", legacyRealm.readText())
        assertTrue(legacySettings().readText().contains("\"dark\""))
    }

    /** Production files with fresh registry and settings stores for every migration attempt. */
    private fun migration() = AccountsMigration(
        registry = AccountRegistryStore(
            path = { AccountStorage.registryPath() },
            reader = ::readFileBytesIfExists,
            atomicWriter = ::writeFileBytesAtomic,
        ),
        settings = SessionPreferencesStore(
            path = { legacySettings().absolutePath },
            reader = ::readFileBytesIfExists,
            atomicWriter = ::writeFileBytesAtomic,
        ),
        preferences = { AccountStorage.preferences(it) },
        layout = AccountsDisk.layout,
    )

    private fun legacySettings(): File =
        File(sessionStorePath().removeSuffix("session.preferences_pb") + "settings.json")
}
