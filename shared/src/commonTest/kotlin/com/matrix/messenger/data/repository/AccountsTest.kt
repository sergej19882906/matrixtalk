package com.matrix.messenger.data.repository

import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val USER_A = "@alice:example.org"
private const val USER_B = "@bob:example.org"

private fun newId() = AccountRegistryStore.newAccountId()

private fun account(id: String, userId: String) = StoredAccount(
    id = id, userId = userId, deviceId = "DEVICE", homeServer = "https://example.org", accessToken = "token"
)

/** settings.json of a signed-in installation from before multi-account. */
private const val LEGACY_SETTINGS =
    """{"homeServer":"https://example.org","userId":"@alice:example.org","deviceId":"DEVICE",""" +
        """"accessToken":"TOKEN","themeMode":"dark","mutedRooms":["!muted"],""" +
        """"roomNotificationLevels":{"!room":"MENTIONS_ONLY"},"defaultNotificationLevel":"MENTIONS_ONLY"}"""

/** In-memory stand-in for the app data directory: accounts.json and the legacy store directory. */
private class FakeLayout(private val registry: TempStore) : AccountsMigration.Layout {
    var legacyStorePresent = true
    var failMove = false
    var storeUnreadable = false
    /** Whether the layout decides the failure is permanent and keeps the store aside. */
    var setAsideUnreadable = false
    var backups = 0
    val moves = mutableListOf<String>()

    /** Account record inside the legacy store; null = the store holds no session. */
    var storeAccount: StoreAccount? = null

    override fun registryFileExists(): Boolean = registry.committed != null
    override fun backupLegacySettings() { backups++ }

    override suspend fun readLegacyStoreAccount(): AccountsMigration.StoreLookup =
        if (storeUnreadable) AccountsMigration.StoreLookup.Unreadable
        else AccountsMigration.StoreLookup.Read(storeAccount)

    override fun setAsideUnreadableStore(): Boolean {
        if (!setAsideUnreadable) return false
        legacyStorePresent = false
        return true
    }

    override fun moveLegacyStore(accountId: String): Boolean {
        if (failMove) return false
        if (legacyStorePresent) {
            moves += accountId
            legacyStorePresent = false
        }
        return true
    }
}

private class Installation(scope: TestScope) {
    val dispatcher = StandardTestDispatcher(scope.testScheduler)
    val settings = TempStore(dispatcher)
    val registry = TempStore(dispatcher)
    val accountPrefs = mutableMapOf<String, TempStore>()
    val layout = FakeLayout(registry)

    fun prefsOf(accountId: String) = accountPrefs.getOrPut(accountId) { TempStore(dispatcher) }

    fun migration() = AccountsMigration(
        registry = registry.openRegistry(),
        settings = settings.open(),
        preferences = { prefsOf(it).openAccountPrefs() },
        layout = layout,
    )
}

class AccountRegistryStoreTest {
    @Test
    fun newAccountIdsAreUniqueAndUsableAsDirectoryNames() = runTest {
        val ids = (1..200).map { AccountRegistryStore.newAccountId() }
        assertEquals(200, ids.toSet().size)
        assertTrue(ids.all { AccountRegistryStore.ACCOUNT_ID.matches(it) })
    }

    @Test
    fun firstAccountBecomesActiveAndLaterOnesDoNotStealTheRole() = runTest {
        val disk = TempStore(StandardTestDispatcher(testScheduler))
        val registry = disk.openRegistry()
        assertEquals(AccountsSnapshot(), registry.read())
        registry.upsert(account(newId(), USER_A), makeActive = true)
        registry.upsert(account(newId(), USER_B), makeActive = false)
        val snapshot = registry.read()
        assertEquals(USER_A, snapshot.activeAccount?.userId)
        assertEquals(listOf(USER_A, USER_B), snapshot.accounts.map { it.userId })
    }

    @Test
    fun aUserIsListedOnceAndTheReplacedSessionIsReported() = runTest {
        val disk = TempStore(StandardTestDispatcher(testScheduler))
        val registry = disk.openRegistry()
        val first = account(newId(), USER_A)
        val other = account(newId(), USER_B)
        registry.upsert(first, makeActive = true)
        registry.upsert(other, makeActive = false)
        val again = account(newId(), USER_A).copy(deviceId = "NEW_DEVICE")
        val result = registry.upsert(again, makeActive = true)
        assertEquals(first, result.replaced)
        assertEquals(listOf(other, again), result.snapshot.accounts)
        assertEquals(again.id, result.snapshot.activeAccountId)
        // Updating the same entry (e.g. its profile) replaces nothing.
        assertNull(registry.upsert(again.copy(displayName = "Alice"), makeActive = false).replaced)
        assertEquals("Alice", registry.read().account(again.id)?.displayName)
    }

    @Test
    fun signedOutAccountHandsTheActiveRoleToTheNextSignedInOne() = runTest {
        val disk = TempStore(StandardTestDispatcher(testScheduler))
        val registry = disk.openRegistry()
        val a = account(newId(), USER_A)
        val b = account(newId(), USER_B)
        registry.upsert(a, makeActive = true)
        registry.upsert(b, makeActive = false)
        val snapshot = registry.markNeedsAuth(a.id)
        assertEquals(b.id, snapshot.activeAccountId)
        assertTrue(snapshot.account(a.id)?.needsAuth == true)
        assertEquals(listOf(b), snapshot.signedIn)
        assertFailsWith<IllegalArgumentException> { registry.setActive(a.id) }
        // The last account signing out leaves no active account, the entry is kept.
        val none = registry.markNeedsAuth(b.id)
        assertNull(none.activeAccountId)
        assertNull(none.activeAccount)
        assertEquals(2, none.accounts.size)
    }

    @Test
    fun removalRehomesTheActiveRoleAndUpdatesKeepOthers() = runTest {
        val disk = TempStore(StandardTestDispatcher(testScheduler))
        val registry = disk.openRegistry()
        val a = account(newId(), USER_A)
        val b = account(newId(), USER_B)
        registry.upsert(a, makeActive = true)
        registry.upsert(b, makeActive = false)
        registry.update(a.id) { it.copy(unreadRooms = 3) }
        assertEquals(3, registry.read().account(a.id)?.unreadRooms)
        assertEquals(b.id, registry.remove(a.id).activeAccountId)
        assertEquals(listOf(b), registry.read().accounts)
        assertNull(registry.remove(b.id).activeAccountId)
        assertEquals(AccountsSnapshot(), registry.read())
        assertFailsWith<IllegalArgumentException> { registry.update(a.id) { it } }
        assertFailsWith<IllegalArgumentException> { registry.setActive("missing") }
    }

    @Test
    fun snapshotSurvivesAReload() = runTest {
        val disk = TempStore(StandardTestDispatcher(testScheduler))
        val a = disk.openRegistry().let { registry ->
            val created = account(newId(), USER_A).copy(displayName = "Alice", unreadRooms = 2)
            registry.upsert(created, makeActive = true)
            created
        }
        // A new instance publishes nothing before its first successful read.
        val reloaded = disk.openRegistry()
        assertNull(reloaded.snapshot.value)
        assertEquals(a, reloaded.read().activeAccount)
        assertEquals(a, reloaded.snapshot.value?.activeAccount)
    }

    @Test
    fun corruptFileIsAnErrorAndNeverAnEmptyAccountList() = runTest {
        val disk = TempStore(StandardTestDispatcher(testScheduler))
        disk.committed = "not-json".encodeToByteArray()
        val registry = disk.openRegistry()
        assertFailsWith<Exception> { registry.read() }
        assertNull(registry.snapshot.value)
        assertEquals(0, disk.writes)
        assertEquals("not-json", disk.committed?.decodeToString())
    }

    @Test
    fun inconsistentFileIsRejectedBeforeAnythingIsPublished() = runTest {
        val disk = TempStore(StandardTestDispatcher(testScheduler))
        val id = newId()
        // An id that is used in a path must never be able to leave accounts/.
        disk.committed = """{"activeAccountId":"..","accounts":[${jsonAccount("..", USER_A)}]}"""
            .encodeToByteArray()
        assertFailsWith<IllegalArgumentException> { disk.openRegistry().read() }
        // The active account has to exist.
        disk.committed = """{"activeAccountId":"${id}f","accounts":[${jsonAccount(id, USER_A)}]}"""
            .encodeToByteArray()
        assertFailsWith<IllegalArgumentException> { disk.openRegistry().read() }
        disk.committed = """{"accounts":[${jsonAccount(id, USER_A)},${jsonAccount(id, USER_B)}]}"""
            .encodeToByteArray()
        assertFailsWith<IllegalArgumentException> { disk.openRegistry().read() }
        assertFailsWith<IllegalArgumentException> {
            disk.openRegistry().upsert(account("../escape", USER_A), makeActive = true)
        }
    }

    @Test
    fun failedWriteKeepsThePublishedSnapshot() = runTest {
        val disk = TempStore(StandardTestDispatcher(testScheduler))
        val registry = disk.openRegistry()
        val a = account(newId(), USER_A)
        registry.upsert(a, makeActive = true)
        disk.failWrites = true
        assertFailsWith<IllegalStateException> { registry.upsert(account(newId(), USER_B), makeActive = true) }
        assertFailsWith<IllegalStateException> { registry.remove(a.id) }
        assertFailsWith<IllegalStateException> { registry.markNeedsAuth(a.id) }
        assertEquals(listOf(a), registry.snapshot.value?.accounts)
        assertEquals(a.id, registry.snapshot.value?.activeAccountId)
    }

    private fun jsonAccount(id: String, userId: String) =
        """{"id":"$id","userId":"$userId","deviceId":"D","homeServer":"https://example.org","accessToken":"t"}"""
}

class AccountPreferencesStoreTest {
    @Test
    fun preferencesRoundTripAndBelongToOneAccount() = runTest {
        val first = TempStore(StandardTestDispatcher(testScheduler))
        val second = TempStore(StandardTestDispatcher(testScheduler))
        val alice = first.openAccountPrefs()
        alice.saveMutedRooms(listOf("!muted"))
        alice.saveRoomNotificationLevels(mapOf("!room" to "MENTIONS_ONLY"))
        alice.saveDefaultNotificationLevel("MENTIONS_ONLY")
        // A write later in the file's life must not undo the earlier keys.
        alice.saveRoomNotificationLevels(mapOf("!room" to "MENTIONS_ONLY", "!other" to "MUTE"))
        assertEquals(listOf("!muted"), first.openAccountPrefs().readMutedRooms())
        assertEquals(mapOf("!room" to "MENTIONS_ONLY", "!other" to "MUTE"),
            first.openAccountPrefs().readRoomNotificationLevels())
        assertEquals("MENTIONS_ONLY", first.openAccountPrefs().readDefaultNotificationLevel())
        val bob = second.openAccountPrefs()
        assertEquals(emptyList(), bob.readMutedRooms())
        assertEquals(emptyMap(), bob.readRoomNotificationLevels())
        assertNull(bob.readDefaultNotificationLevel())
    }

    @Test
    fun failedWriteAndCorruptFileNeverLookLikeDefaults() = runTest {
        val disk = TempStore(StandardTestDispatcher(testScheduler))
        val prefs = disk.openAccountPrefs()
        prefs.saveDefaultNotificationLevel("MUTE")
        disk.failWrites = true
        assertFailsWith<IllegalStateException> { prefs.saveMutedRooms(listOf("!a")) }
        assertEquals("MUTE", disk.openAccountPrefs().readDefaultNotificationLevel())
        disk.failWrites = false
        disk.committed = "not-json".encodeToByteArray()
        assertFailsWith<Exception> { disk.openAccountPrefs().readDefaultNotificationLevel() }
    }
}

class AccountsMigrationTest {
    @Test
    fun signedInInstallationMovesIntoItsOwnAccountDirectory() = runTest {
        val app = Installation(this)
        app.settings.committed = LEGACY_SETTINGS.encodeToByteArray()
        val snapshot = app.migration().run()
        val account = assertNotNull(snapshot.activeAccount)
        assertEquals(AccountsMigration.legacyAccountId(USER_A, "DEVICE"), account.id)
        assertEquals("TOKEN", account.accessToken)
        assertEquals("https://example.org", account.homeServer)
        assertEquals(listOf(account), snapshot.accounts)
        assertTrue(AccountRegistryStore.ACCOUNT_ID.matches(account.id))
        assertEquals(listOf(account.id), app.layout.moves)
        assertEquals(1, app.layout.backups)
        // Notification preferences follow the account.
        val prefs = app.prefsOf(account.id).openAccountPrefs()
        assertEquals(listOf("!muted"), prefs.readMutedRooms())
        assertEquals(mapOf("!room" to "MENTIONS_ONLY"), prefs.readRoomNotificationLevels())
        assertEquals("MENTIONS_ONLY", prefs.readDefaultNotificationLevel())
        // The registry is the only owner of the session now; app preferences stay.
        val settings = app.settings.open()
        assertNull(settings.readLegacySession())
        assertEquals("dark", settings.readThemeMode())
        assertNull(settings.readLegacyDefaultNotificationLevel())
    }

    @Test
    fun sessionKeptOnlyInTheStoreIsMigratedToo() = runTest {
        // Real installations reach this state: the client restores from the store while
        // settings.json no longer has any session field.
        val app = Installation(this)
        app.settings.committed = """{"themeMode":"dark","mutedRooms":["!muted"]}""".encodeToByteArray()
        app.layout.storeAccount = StoreAccount(
            homeServer = "https://example.org", userId = USER_A, deviceId = "DEVICE",
            accessToken = "STORE_TOKEN", displayName = "Alice",
        )
        val snapshot = app.migration().run()
        val account = assertNotNull(snapshot.activeAccount)
        assertEquals(AccountsMigration.legacyAccountId(USER_A, "DEVICE"), account.id)
        assertEquals("STORE_TOKEN", account.accessToken)
        assertEquals("Alice", account.displayName)
        assertEquals(listOf(account.id), app.layout.moves)
        assertEquals(listOf("!muted"), app.prefsOf(account.id).openAccountPrefs().readMutedRooms())
        assertEquals("dark", app.settings.open().readThemeMode())
    }

    @Test
    fun theStoreDecidesWhoIsSignedIn() = runTest {
        val app = Installation(this)
        app.settings.committed = LEGACY_SETTINGS.encodeToByteArray()
        app.layout.storeAccount = StoreAccount(
            homeServer = "https://other.org", userId = USER_B, deviceId = "DEV_B", accessToken = "STORE_TOKEN",
        )
        val snapshot = app.migration().run()
        // The client always restored from the store first; settings.json may be stale.
        assertEquals(USER_B, snapshot.activeAccount?.userId)
        assertEquals("STORE_TOKEN", snapshot.activeAccount?.accessToken)
        assertEquals(AccountsMigration.legacyAccountId(USER_B, "DEV_B"), app.layout.moves.single())
        assertNull(app.settings.open().readLegacySession())
    }

    @Test
    fun unreadableStoreWithAKnownSessionStillMigrates() = runTest {
        val app = Installation(this)
        app.settings.committed = LEGACY_SETTINGS.encodeToByteArray()
        app.layout.storeUnreadable = true
        val snapshot = app.migration().run()
        assertEquals(USER_A, snapshot.activeAccount?.userId)
        assertEquals("TOKEN", snapshot.activeAccount?.accessToken)
    }

    @Test
    fun unreadableStoreIsNeverDeclaredSignedOut() = runTest {
        val app = Installation(this)
        // The real "signed in only in the store" installation with a store that cannot be opened.
        app.settings.committed = """{"themeMode":"dark"}""".encodeToByteArray()
        app.layout.storeUnreadable = true
        assertFailsWith<IllegalStateException> { app.migration().run() }
        // No marker (the migration runs again), nothing moved, settings untouched.
        assertTrue(!app.layout.registryFileExists())
        assertEquals(0, app.registry.writes)
        assertTrue(app.layout.moves.isEmpty())
        assertEquals(0, app.layout.backups)
        assertEquals("dark", app.settings.open().readThemeMode())
    }

    @Test
    fun storeThatStaysUnreadableIsKeptAsideAndTheAppStartsSignedOut() = runTest {
        val app = Installation(this)
        app.settings.committed = """{"themeMode":"dark"}""".encodeToByteArray()
        app.layout.storeUnreadable = true
        app.layout.setAsideUnreadable = true
        // Blocked forever would be worse than signed out: the data stays on disk next to it.
        assertEquals(AccountsSnapshot(), app.migration().run())
        assertTrue(app.layout.registryFileExists())
        assertTrue(app.layout.moves.isEmpty())
        assertEquals(1, app.layout.backups)
        assertEquals("dark", app.settings.open().readThemeMode())
        // The next start is an ordinary one; the store that was set aside is never looked at.
        assertEquals(AccountsSnapshot(), app.migration().run())
    }

    @Test
    fun storeWithoutAnAccountIsLeftAlone() = runTest {
        val app = Installation(this)
        app.settings.committed = """{"themeMode":"dark"}""".encodeToByteArray()
        app.layout.storeAccount = null
        assertEquals(AccountsSnapshot(), app.migration().run())
        assertTrue(app.layout.registryFileExists())
        assertTrue(app.layout.legacyStorePresent)
        assertTrue(app.layout.moves.isEmpty())
    }

    @Test
    fun migrationNeverRunsTwice() = runTest {
        val app = Installation(this)
        app.settings.committed = LEGACY_SETTINGS.encodeToByteArray()
        app.migration().run()
        val writes = app.registry.writes
        val second = app.migration().run()
        assertEquals(writes, app.registry.writes)
        assertEquals(1, app.layout.backups)
        assertEquals(1, app.layout.moves.size)
        assertEquals(second, app.registry.openRegistry().read())
    }

    @Test
    fun signedOutInstallationOnlyGetsTheMarker() = runTest {
        val app = Installation(this)
        app.settings.committed = """{"themeMode":"dark"}""".encodeToByteArray()
        val snapshot = app.migration().run()
        assertEquals(AccountsSnapshot(), snapshot)
        assertTrue(app.layout.registryFileExists())
        assertEquals(0, app.layout.backups)
        assertTrue(app.layout.moves.isEmpty())
        assertTrue(app.layout.legacyStorePresent) // data nobody can use any more is not deleted
    }

    @Test
    fun failedMoveAbortsBeforeAnythingElseChanges() = runTest {
        val app = Installation(this)
        app.settings.committed = LEGACY_SETTINGS.encodeToByteArray()
        app.layout.failMove = true
        assertFailsWith<IllegalStateException> { app.migration().run() }
        // No marker, session still where it was: the next start retries.
        assertTrue(!app.layout.registryFileExists())
        assertNotNull(app.settings.open().readLegacySession())
        assertTrue(app.accountPrefs.isEmpty())
    }

    @Test
    fun interruptionAfterTheMoveResumesIntoTheSameDirectory() = runTest {
        val app = Installation(this)
        app.settings.committed = LEGACY_SETTINGS.encodeToByteArray()
        app.registry.failWrites = true
        // The store was moved, then writing accounts.json failed.
        assertFailsWith<IllegalStateException> { app.migration().run() }
        assertTrue(!app.layout.registryFileExists())
        assertEquals(1, app.layout.moves.size)
        assertNotNull(app.settings.open().readLegacySession())
        app.registry.failWrites = false
        val snapshot = app.migration().run()
        // Same deterministic id: the moved store is adopted, not duplicated.
        assertEquals(app.layout.moves.single(), snapshot.activeAccount?.id)
        assertEquals(1, app.layout.moves.size)
        assertTrue(snapshot.activeAccount?.needsAuth == false)
        assertEquals(listOf("!muted"),
            app.prefsOf(snapshot.activeAccount!!.id).openAccountPrefs().readMutedRooms())
        assertNull(app.settings.open().readLegacySession())
    }

    @Test
    fun legacyAccountIdIsDeterministicAndPathSafe() {
        val id = AccountsMigration.legacyAccountId(USER_A, "DEVICE")
        assertEquals(id, AccountsMigration.legacyAccountId(USER_A, "DEVICE"))
        assertNotEquals(id, AccountsMigration.legacyAccountId(USER_A, "OTHER"))
        assertNotEquals(id, AccountsMigration.legacyAccountId(USER_B, "DEVICE"))
        assertTrue(AccountRegistryStore.ACCOUNT_ID.matches(id))
    }
}
