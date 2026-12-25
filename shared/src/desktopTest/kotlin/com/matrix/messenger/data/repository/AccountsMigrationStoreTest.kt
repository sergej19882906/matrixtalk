package com.matrix.messenger.data.repository

import com.matrix.messenger.platform.createTrixnityRepositoriesModule
import com.matrix.messenger.platform.deleteDirectory
import com.matrix.messenger.platform.legacyRealmDirectory
import com.matrix.messenger.platform.readFileBytesIfExists
import com.matrix.messenger.platform.sessionStorePath
import com.matrix.messenger.platform.writeFileBytesAtomic
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.http.Url
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import net.folivo.trixnity.client.MatrixClient
import net.folivo.trixnity.client.createDefaultTrixnityModules
import net.folivo.trixnity.client.loginWith
import net.folivo.trixnity.client.media.InMemoryMediaStore
import net.folivo.trixnity.core.model.UserId
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import java.io.File
import java.io.IOException
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The migration and the client lifecycle against real stores on disk, with the production
 * [AccountsDisk.layout]. Everything happens in a temporary home directory, which the app
 * data directory is derived from; no request leaves the process.
 */
class AccountsMigrationStoreTest {
    init {
        // The migration message is localized; pin the default language.
        com.matrix.messenger.i18n.Localization.setLanguageForTests(
            com.matrix.messenger.i18n.AppLanguage.RU,
        )
    }

    private val realHome = System.getProperty("user.home")
    private lateinit var home: File

    @BeforeTest
    fun temporaryHome() {
        home =
            File(System.getProperty("java.io.tmpdir"), "matrixtalk-accounts-${System.nanoTime()}")
                .apply { mkdirs() }
        System.setProperty("user.home", home.absolutePath)
    }

    @AfterTest
    fun restoreHome() {
        System.setProperty("user.home", realHome)
        home.deleteRecursively()
    }

    @Test
    fun signedInStoreWithoutASettingsSessionIsMigrated() =
        runBlocking {
            val client = legacySignIn()
            val userId = client.userId.full
            releaseMatrixClient(client)
            // The single-account app restored from the store first, so settings.json of a real
            // installation holds preferences but no session at all.
            legacySettings().writeText("""{"themeMode":"dark"}""")

            val snapshot = migration().run()

            val account = assertNotNull(snapshot.activeAccount)
            assertEquals(listOf(account), snapshot.accounts)
            assertEquals(userId, account.userId)
            assertEquals(DEVICE, account.deviceId)
            assertEquals(TOKEN, account.accessToken)
            assertEquals(AccountsMigration.legacyAccountId(userId, DEVICE), account.id)
            assertFalse(File(legacyRealmDirectory()).exists(), "the legacy store was not moved")
            assertTrue(File(AccountStorage.realmDirectory(account.id), "default.realm").length() > 0)
            assertTrue(File(legacySettings().path + ".pre-accounts").exists(), "settings.json was not backed up")
            assertTrue(legacySettings().readText().contains("\"dark\""), "preferences were lost")

            assertEquals(snapshot, migration().run(), "the migration is not idempotent")

            // The moved store is still the working store of that account, and its files are free.
            val reread = assertNotNull(AccountStorage.readStoreAccount(AccountStorage.realmDirectory(account.id)))
            assertEquals(userId, reread.userId)
            assertEquals(TOKEN, reread.accessToken)
            assertTrue(AccountStorage.deleteAccountData(account.id), "store files were still in use")
            assertFalse(File(AccountStorage.accountDirectory(account.id)).exists())
        }

    @Test
    fun storeWithoutASessionStaysSignedOutAndKeepsItsData() =
        runBlocking {
            assertNull(AccountStorage.readStoreAccount(legacyRealmDirectory()), "an empty store holds no session")
            legacySettings().writeText("""{"themeMode":"dark"}""")

            val snapshot = migration().run()

            assertEquals(AccountsSnapshot(), snapshot)
            assertTrue(File(AccountStorage.registryPath()).exists(), "the migration marker is missing")
            assertTrue(File(legacyRealmDirectory(), "default.realm").exists(), "data of a signed-out store was removed")
            assertTrue(legacySettings().readText().contains("\"dark\""), "preferences were lost")
            assertNull(AccountStorage.readStoreAccount(legacyRealmDirectory()))
        }

    @Test
    fun unreadableStoreIsRetriedBeforeItIsKeptAside() =
        runBlocking {
            // A directory where the store file has to be: no version can open it.
            File(legacyRealmDirectory(), "default.realm").mkdirs()
            legacySettings().writeText("""{"themeMode":"dark"}""")

            // The failure may be temporary (a scanner holding the file): nothing is decided yet.
            repeat(2) {
                val failure = assertFailsWith<IllegalStateException> { migration().run() }
                assertEquals(UNREADABLE_MESSAGE, failure.message)
            }
            assertFalse(File(AccountStorage.registryPath()).exists(), "the marker would end the migration for good")
            assertTrue(File(legacyRealmDirectory(), "default.realm").isDirectory, "the store was touched")

            // Three starts in a row: a working app beats a blocked one, and nothing is deleted.
            assertEquals(AccountsSnapshot(), migration().run())
            assertTrue(File(AccountStorage.registryPath()).exists())
            assertTrue(File(legacyRealmDirectory() + ".unreadable", "default.realm").isDirectory, "the store was not kept aside")
            assertFalse(File(legacyRealmDirectory()).exists())
            assertTrue(File(legacySettings().path + ".pre-accounts").exists(), "settings.json was not backed up")
            assertTrue(legacySettings().readText().contains("\"dark\""), "preferences were lost")
            assertEquals(AccountsSnapshot(), migration().run())
        }

    @Test
    fun aStoreThatOpensAgainIsMigratedNormally() =
        runBlocking {
            File(legacyRealmDirectory(), "default.realm").mkdirs()
            assertFailsWith<IllegalStateException> { migration().run() }

            // Whatever blocked the store is gone and the user signs in with the old version once more.
            assertTrue(File(legacyRealmDirectory()).deleteRecursively())
            val client = legacySignIn()
            val userId = client.userId.full
            releaseMatrixClient(client)

            val snapshot = migration().run()

            val account = assertNotNull(snapshot.activeAccount)
            assertEquals(userId, account.userId)
            assertEquals(TOKEN, account.accessToken)
            assertFalse(File(legacyRealmDirectory()).exists(), "the legacy store was not moved")
        }

    @Test
    fun aFailedSignInStopsWhatItHadAlreadyStarted() =
        runBlocking {
            repeat(3) {
                // The server rejects the device key upload: Trixnity has opened the store and
                // started its crypto handlers by then, but never hands out a client.
                assertFailsWith<IOException> { legacySignIn(failKeyUpload = true) }

                // An abandoned half-built client would go on using these files (and crash on them
                // once they are gone), so nothing may be left running and the store must be free.
                assertNoClientCoroutine()
                assertTrue(deleteDirectory(legacyRealmDirectory()), "store files were still in use")

                // The same account directory is used by the next attempt, as the app does it.
                val client = legacySignIn()
                releaseMatrixClient(client)
                assertNoClientCoroutine()
            }
        }

    /** Fails while another thread is still running Trixnity code; gives stragglers a moment. */
    private suspend fun assertNoClientCoroutine() {
        var busy = threadsInTrixnityCode()
        var waits = 0
        while (busy.isNotEmpty() && waits < 10) {
            delay(200)
            busy = threadsInTrixnityCode()
            waits++
        }
        assertTrue(busy.isEmpty(), "client coroutines are still running: $busy")
    }

    private fun threadsInTrixnityCode(): List<String> {
        val busy = mutableListOf<String>()
        for ((thread, frames) in Thread.getAllStackTraces()) {
            if (thread === Thread.currentThread()) continue
            val inside =
                frames.any {
                    it.className.startsWith("net.folivo.trixnity.client.") || it.className.startsWith("io.realm.kotlin.")
                }
            // The library's own idle housekeeping threads are not part of any client.
            if (inside && !thread.name.startsWith("Realm")) busy += thread.name
        }
        return busy
    }

    /** The production files and stores, with fresh registry and settings files for every start. */
    private fun migration() =
        AccountsMigration(
            registry =
                AccountRegistryStore(
                    path = { AccountStorage.registryPath() },
                    reader = ::readFileBytesIfExists,
                    atomicWriter = ::writeFileBytesAtomic,
                ),
            settings =
                SessionPreferencesStore(
                    path = { legacySettings().absolutePath },
                    reader = ::readFileBytesIfExists,
                    atomicWriter = ::writeFileBytesAtomic,
                ),
            preferences = { AccountStorage.preferences(it) },
            layout = AccountsDisk.layout,
        )

    /** settings.json of the single-account versions, where [AccountStorage] expects it. */
    private fun legacySettings(): File = File(sessionStorePath().removeSuffix("session.preferences_pb") + "settings.json")

    /** A signed-in legacy store, created the way the single-account app created it. */
    private suspend fun legacySignIn(failKeyUpload: Boolean = false): MatrixClient =
        assertNotNull(
            withClientScope { scope ->
                MatrixClient.loginWith(
                    baseUrl = Url("https://legacy.invalid"),
                    repositoriesModuleFactory = { createTrixnityRepositoriesModule(legacyRealmDirectory()) },
                    mediaStoreFactory = { InMemoryMediaStore() },
                    getLoginInfo = { api ->
                        api.accessToken.value = TOKEN
                        Result.success(MatrixClient.LoginInfo(userId = USER, deviceId = DEVICE, accessToken = TOKEN))
                    },
                    configuration = {
                        // A sign-in waits for its first requests (own profile, device key
                        // upload); each is answered here without a network.
                        httpClientFactory = answeredLocally(failKeyUpload)
                        modulesFactory = { createDefaultTrixnityModules() + listOf(scope.koinModule) }
                    },
                ).getOrThrow()
            },
        )

    private fun answeredLocally(failKeyUpload: Boolean): (io.ktor.client.HttpClientConfig<*>.() -> Unit) -> HttpClient =
        { extraConfig ->
            HttpClient(OkHttp) {
                extraConfig(this)
                engine {
                    addInterceptor(
                        Interceptor { chain ->
                            val path = chain.request().url.encodedPath
                            val body =
                                when {
                                    path.contains("/profile/") -> """{"displayname":"Legacy User"}"""
                                    path.endsWith("/keys/upload") -> """{"one_time_key_counts":{}}"""
                                    else -> "{}"
                                }
                            if (failKeyUpload && path.endsWith("/keys/upload")) {
                                throw IOException("device key upload rejected")
                            }
                            Response.Builder()
                                .request(chain.request())
                                .protocol(Protocol.HTTP_1_1)
                                .code(200)
                                .message("OK")
                                .header("Content-Type", "application/json")
                                .body(body.toResponseBody(JSON))
                                .build()
                        },
                    )
                }
            }
        }

    private companion object {
        val USER = UserId("@legacy:legacy.invalid")
        const val DEVICE = "LEGACYDEVICE"
        const val TOKEN = "legacy-token-that-is-valid-nowhere"
        val JSON = "application/json".toMediaType()
        const val UNREADABLE_MESSAGE =
            "Локальное хранилище аккаунта не читается; миграция будет повторена при следующем запуске"
    }
}
