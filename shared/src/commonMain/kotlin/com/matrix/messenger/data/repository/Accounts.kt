package com.matrix.messenger.data.repository

import com.matrix.messenger.call.bots.BotServiceSettings
import com.matrix.messenger.data.model.AccountNotificationSettings
import com.matrix.messenger.data.model.BotRules
import com.matrix.messenger.i18n.currentStrings
import com.matrix.messenger.platform.pathExists
import com.matrix.messenger.platform.randomBytes
import com.matrix.messenger.platform.readFileBytesIfExists
import com.matrix.messenger.platform.writeFileBytesAtomic
import com.matrix.messenger.platform.joinPath
import com.matrix.messenger.platform.ensureDirectory
import com.matrix.messenger.platform.moveDirectory
import com.matrix.messenger.platform.openTrixnityRepositoriesModule
import com.matrix.messenger.platform.deleteDirectory
import com.matrix.messenger.platform.deleteFileIfExists
import com.matrix.messenger.platform.accountsRootDirectory
import com.matrix.messenger.platform.legacyRealmDirectory
import com.matrix.messenger.platform.logError
import com.matrix.messenger.platform.sessionStorePath
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import net.folivo.trixnity.client.MatrixClient
import net.folivo.trixnity.client.createDefaultTrixnityModules
import net.folivo.trixnity.client.fromStore
import net.folivo.trixnity.client.media.InMemoryMediaStore
import net.folivo.trixnity.client.store.AccountStore
import java.security.MessageDigest

/**
 * One signed-in account as kept in accounts.json. [id] is a filesystem-safe key of every
 * per-account file, so it is validated before it is ever used in a path.
 */
@Serializable
data class StoredAccount(
    val id: String,
    val userId: String,
    val deviceId: String,
    val homeServer: String,
    val accessToken: String,
    /** Cached for the account switcher while the account is not running. */
    val displayName: String? = null,
    val avatarUrl: String? = null,
    /** Rooms with unread messages when the account was last seen (switcher badge). */
    val unreadRooms: Int = 0,
    /** The homeserver rejected the access token: sign in again or remove. No client is created. */
    val needsAuth: Boolean = false,
)

/** Registry view: [activeAccountId] is null while no account can be used. */
data class AccountsSnapshot(
    val activeAccountId: String? = null,
    val accounts: List<StoredAccount> = emptyList(),
) {
    fun account(accountId: String): StoredAccount? = accounts.firstOrNull { it.id == accountId }

    /** Accounts whose session is valid and which may be synced. */
    val signedIn: List<StoredAccount> get() = accounts.filter { !it.needsAuth }

    val activeAccount: StoredAccount? get() = activeAccountId?.let(::account)?.takeIf { !it.needsAuth }
}

/** Outcome of [AccountRegistryStore.upsert]. */
data class AccountUpsert(
    val snapshot: AccountsSnapshot,
    /** Entry replaced because the same user signed in with another session; its data is obsolete. */
    val replaced: StoredAccount?,
)

@Serializable
private data class AccountsFile(
    val version: Int = 1,
    val activeAccountId: String? = null,
    val accounts: List<StoredAccount> = emptyList(),
) {
    fun snapshot() = AccountsSnapshot(activeAccountId, accounts)

    fun account(accountId: String) = accounts.firstOrNull { it.id == accountId }
}

/**
 * Persisted list of signed-in accounts (accounts.json). Read-modify-writes share one mutex
 * and commit by atomic replacement; the flow is published only after a successful write.
 * A corrupt file is an error, never an empty account list.
 */
open class AccountRegistryStore(
    private val path: () -> String,
    private val reader: (String) -> ByteArray?,
    private val atomicWriter: (String, ByteArray) -> Unit,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val mutex = Mutex()
    private var cache: AccountsFile? = null
    private val _snapshot = MutableStateFlow<AccountsSnapshot?>(null)

    /** null until the first successful read. */
    val snapshot: StateFlow<AccountsSnapshot?> = _snapshot.asStateFlow()

    // Called with the mutex held. Credentials in a hand-edited file never reach a path.
    private suspend fun load(): AccountsFile {
        cache?.let { return it }
        val bytes = withContext(ioDispatcher) { reader(path()) }
        val file = bytes?.let { json.decodeFromString<AccountsFile>(it.decodeToString()) } ?: AccountsFile()
        require(file.accounts.all { ACCOUNT_ID.matches(it.id) }) { "Invalid account id" }
        require(file.accounts.map { it.id }.toSet().size == file.accounts.size) { "Duplicate account id" }
        require(file.activeAccountId == null || file.account(file.activeAccountId) != null) { "Active account is missing" }
        cache = file
        _snapshot.value = file.snapshot()
        return file
    }

    private suspend fun save(file: AccountsFile) {
        val bytes = json.encodeToString(AccountsFile.serializer(), file).encodeToByteArray()
        // Finish the commit and the publication even when the caller is cancelled,
        // otherwise disk and the in-process view diverge.
        withContext(ioDispatcher + NonCancellable) {
            atomicWriter(path(), bytes)
            cache = file
            _snapshot.value = file.snapshot()
        }
    }

    private fun AccountsFile.withActive(accountId: String?): AccountsFile =
        copy(activeAccountId = accountId ?: accounts.firstOrNull { !it.needsAuth }?.id)

    suspend fun read(): AccountsSnapshot = mutex.withLock { load().snapshot() }

    /** Writes the file when absent, which is the durable marker that the migration is done. */
    suspend fun ensureCreated(): AccountsSnapshot = mutex.withLock {
        if (cache == null && withContext(ioDispatcher) { reader(path()) } == null) save(AccountsFile())
        load().snapshot()
    }

    /** Only a signed-in account may be active. */
    suspend fun setActive(accountId: String): AccountsSnapshot = mutex.withLock {
        val file = load()
        requireNotNull(file.account(accountId)) { currentStrings.accountNotFound }.also {
            require(!it.needsAuth) { currentStrings.accountSessionExpiredLong }
        }
        val next = file.copy(activeAccountId = accountId)
        save(next)
        next.snapshot()
    }

    /**
     * Adds an account or updates it by [StoredAccount.id]. A user is listed once: a new
     * session of a known user replaces the old entry, whose local data the caller removes.
     */
    suspend fun upsert(account: StoredAccount, makeActive: Boolean): AccountUpsert = mutex.withLock {
        require(ACCOUNT_ID.matches(account.id)) { "Invalid account id" }
        val file = load()
        val replaced = file.accounts.firstOrNull { it.userId == account.userId && it.id != account.id }
        val next = AccountsFile(
            activeAccountId = file.activeAccountId,
            accounts = file.accounts.filterNot { it.id == account.id || it.userId == account.userId } + account,
        ).withActive(if (makeActive) account.id else file.activeAccountId)
        save(next)
        AccountUpsert(next.snapshot(), replaced)
    }

    /** Read-modify-write of one entry under the registry lock: concurrent writers keep each other's fields. */
    suspend fun update(accountId: String, transform: (StoredAccount) -> StoredAccount): AccountsSnapshot =
        mutex.withLock {
            val file = load()
            requireNotNull(file.account(accountId)) { currentStrings.accountNotFound }
            val next = file.copy(accounts = file.accounts.map { if (it.id == accountId) transform(it) else it })
            save(next)
            next.snapshot()
        }

    /** Marks the session dead; the next signed-in account becomes active when this one was. */
    suspend fun markNeedsAuth(accountId: String): AccountsSnapshot = mutex.withLock {
        val file = load()
        require(file.account(accountId) != null) { currentStrings.accountNotFound }
        val next = AccountsFile(
            activeAccountId = file.activeAccountId,
            accounts = file.accounts.map { if (it.id == accountId) it.copy(needsAuth = true) else it },
        ).withActive(file.activeAccountId.takeIf { it != accountId })
        save(next)
        next.snapshot()
    }

    /** Removes the entry and re-homes the active role; the caller deletes the account data. */
    suspend fun remove(accountId: String): AccountsSnapshot = mutex.withLock {
        val file = load()
        val next = AccountsFile(
            activeAccountId = file.activeAccountId,
            accounts = file.accounts.filterNot { it.id == accountId },
        ).withActive(file.activeAccountId.takeIf { it != accountId })
        save(next)
        next.snapshot()
    }

    companion object {
        /** 32 lowercase hex characters: usable as a directory name on every platform. */
        val ACCOUNT_ID = Regex("[a-f0-9]{32}")

        fun newAccountId(): String = randomBytes(16).joinToString("") {
            (it.toInt() and 0xff).toString(16).padStart(2, '0')
        }
    }
}

/** Production registry: accounts.json under the app data directory. */
object AccountRegistry : AccountRegistryStore(
    path = { AccountStorage.registryPath() },
    reader = ::readFileBytesIfExists,
    atomicWriter = ::writeFileBytesAtomic,
)

@Serializable
private data class StoredAccountPrefs(
    val mutedRooms: List<String>? = null,
    val roomNotificationLevels: Map<String, String>? = null,
    val defaultNotificationLevel: String? = null,
    val botRules: BotRules? = null,
    val botService: BotServiceSettings? = null,
    /** The notification settings of this account (quiet hours and the like). */
    val notifications: AccountNotificationSettings? = null,
)

/**
 * Notification preferences of one account (accounts/<id>/settings.json). Same guarantees as
 * [SessionPreferencesStore]: serialized access, atomic replacement, publish after write.
 */
open class AccountPreferencesStore(
    private val path: () -> String,
    private val reader: (String) -> ByteArray?,
    private val atomicWriter: (String, ByteArray) -> Unit,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val mutex = Mutex()
    private var cache: StoredAccountPrefs? = null

    private suspend fun load(): StoredAccountPrefs {
        cache?.let { return it }
        val bytes = withContext(ioDispatcher) { reader(path()) }
        val prefs = bytes?.let { json.decodeFromString<StoredAccountPrefs>(it.decodeToString()) }
            ?: StoredAccountPrefs()
        cache = prefs
        return prefs
    }

    private suspend fun save(prefs: StoredAccountPrefs) {
        val bytes = json.encodeToString(StoredAccountPrefs.serializer(), prefs).encodeToByteArray()
        withContext(ioDispatcher + NonCancellable) {
            atomicWriter(path(), bytes)
            cache = prefs
        }
    }

    suspend fun readMutedRooms(): List<String> = mutex.withLock { load().mutedRooms.orEmpty() }
    suspend fun saveMutedRooms(rooms: List<String>) = mutex.withLock { save(load().copy(mutedRooms = rooms)) }
    suspend fun readRoomNotificationLevels(): Map<String, String> =
        mutex.withLock { load().roomNotificationLevels.orEmpty() }
    suspend fun saveRoomNotificationLevels(levels: Map<String, String>) = mutex.withLock {
        save(load().copy(roomNotificationLevels = levels))
    }
    /** null = never configured (all messages). */
    suspend fun readDefaultNotificationLevel(): String? = mutex.withLock { load().defaultNotificationLevel }
    suspend fun saveDefaultNotificationLevel(level: String?) = mutex.withLock {
        save(load().copy(defaultNotificationLevel = level))
    }

    /** The bot rules of the account; the defaults apply when there are none yet. */
    suspend fun readBotRules(): BotRules = mutex.withLock { load().botRules ?: BotRules() }
    suspend fun saveBotRules(rules: BotRules) = mutex.withLock {
        save(load().copy(botRules = rules))
    }

    /** The settings of the local Matrix API of the bot. */
    suspend fun readBotServiceSettings(): BotServiceSettings =
        mutex.withLock { load().botService ?: BotServiceSettings() }
    suspend fun saveBotServiceSettings(settings: BotServiceSettings) = mutex.withLock {
        save(load().copy(botService = settings))
    }

    /** The notification settings of this account (quiet hours and the like). */
    suspend fun readNotificationSettings(): AccountNotificationSettings =
        mutex.withLock { load().notifications ?: AccountNotificationSettings() }
    suspend fun saveNotificationSettings(settings: AccountNotificationSettings) = mutex.withLock {
        save(load().copy(notifications = settings))
    }
}

/** Identity and credentials as kept inside a Trixnity store (its single account record). */
data class StoreAccount(
    val homeServer: String,
    val userId: String,
    val deviceId: String,
    val accessToken: String,
    val displayName: String? = null,
    val avatarUrl: String? = null,
)

/** Where the pre-multi-account installation kept its single store and session. */
object AccountStorage {
    private const val REGISTRY_FILE = "accounts.json"
    private const val PREFERENCES_FILE = "settings.json"
    private const val REALM_DIRECTORY = "realm"
    private const val UNREADABLE_FILE = "legacy-store-unreadable"

    fun registryPath(): String = joinPath(accountsRootDirectory(), REGISTRY_FILE)
    fun accountDirectory(accountId: String): String = joinPath(accountsRootDirectory(), accountId)
    fun realmDirectory(accountId: String): String = joinPath(accountDirectory(accountId), REALM_DIRECTORY)
    fun preferencesPath(accountId: String): String = joinPath(accountDirectory(accountId), PREFERENCES_FILE)

    fun preferences(accountId: String): AccountPreferencesStore = AccountPreferencesStore(
        path = { preferencesPath(accountId) },
        reader = ::readFileBytesIfExists,
        atomicWriter = ::writeFileBytesAtomic,
    )

    /** Removes every local trace of an account: store, room keys and preferences. */
    fun deleteAccountData(accountId: String): Boolean {
        require(AccountRegistryStore.ACCOUNT_ID.matches(accountId)) { "Invalid account id" }
        return deleteDirectory(accountDirectory(accountId))
    }

    /**
     * Opens a store directory only to read its account record. This is the very call the
     * single-account app made on every start: [MatrixClient.fromStore] answers with a client
     * exactly when that version treated the installation as signed in. (Querying the Realm
     * record directly is not reliable: a freshly opened Realm reports "no such object" for
     * the first query outside a transaction, which silently lost a signed-in installation.)
     * A store that cannot be opened is an error, never "no session": the regular module
     * factory would quietly continue with an empty in-memory store.
     * The store is closed again before returning, so the directory can be moved afterwards.
     */
    suspend fun readStoreAccount(directory: String): StoreAccount? {
        val client = withClientScope { scope ->
            MatrixClient.fromStore(
                repositoriesModule = openTrixnityRepositoriesModule(directory),
                mediaStore = InMemoryMediaStore(),
                // Never syncs and has no network: the migration only reads what is already on disk.
                configuration = {
                    httpClientFactory = offlineHttpClientFactory()
                    modulesFactory = { createDefaultTrixnityModules() + listOf(scope.koinModule) }
                },
            ).getOrThrow()
        } ?: return null
        return try {
            val account = client.di.get<AccountStore>().getAccount()
            // Without a token the session cannot be used by anything, client included.
            account?.accessToken?.let { token ->
                StoreAccount(
                    homeServer = account.baseUrl,
                    userId = account.userId.full,
                    deviceId = account.deviceId,
                    accessToken = token,
                    displayName = account.displayName,
                    avatarUrl = account.avatarUrl,
                )
            }
        } finally {
            releaseMatrixClient(client)
        }
    }

    private fun legacySettingsPath(): String =
        sessionStorePath().removeSuffix("session.preferences_pb") + PREFERENCES_FILE

    /** Written once, before anything is moved, so the original file always stays recoverable. */
    fun backupLegacySettings() {
        val source = legacySettingsPath()
        val target = "$source.pre-accounts"
        if (!pathExists(source) || pathExists(target)) return
        readFileBytesIfExists(source)?.let { writeFileBytesAtomic(target, it) }
    }

    private fun unreadableLegacyMarkerPath(): String = joinPath(accountsRootDirectory(), UNREADABLE_FILE)

    /**
     * Counts consecutive app starts on which the legacy store could not be opened; the
     * number survives restarts, so a store that stays unreadable is recognised as such.
     */
    fun noteUnreadableLegacyStore(): Int {
        val before = readFileBytesIfExists(unreadableLegacyMarkerPath())
            ?.decodeToString()?.trim()?.toIntOrNull() ?: 0
        val attempts = (before + 1).coerceAtMost(999)
        runCatching { writeFileBytesAtomic(unreadableLegacyMarkerPath(), attempts.toString().encodeToByteArray()) }
            .onFailure { logError("Accounts", "cannot record the unreadable store", it) }
        return attempts
    }

    fun forgetUnreadableLegacyStore() {
        deleteFileIfExists(unreadableLegacyMarkerPath())
    }

    /**
     * Moves the unreadable legacy store next to itself under a new name. Nothing is deleted;
     * false leaves everything in place for another attempt.
     */
    fun setAsideLegacyStore(): Boolean {
        val source = legacyRealmDirectory()
        if (!pathExists(source)) return true
        val keptAside = (listOf("unreadable") + (2..20).map { "unreadable-$it" }).any { suffix ->
            val target = "$source.$suffix"
            !pathExists(target) && moveDirectory(source, target)
        }
        if (!keptAside) logError("Accounts", "unreadable legacy store could not be set aside", null)
        return keptAside
    }
}

/** One-time move of the single-account installation into accounts/. Restart-safe and idempotent. */
class AccountsMigration(
    private val registry: AccountRegistryStore,
    private val settings: SessionPreferencesStore,
    private val preferences: (accountId: String) -> AccountPreferencesStore,
    private val layout: Layout,
) {
    /** Filesystem and store side; the production wiring is [AccountsDisk.migration]. */
    interface Layout {
        /** True once accounts.json exists: the migration never runs again. */
        fun registryFileExists(): Boolean
        /** Copies settings.json aside before anything is changed. */
        fun backupLegacySettings()
        /** Creates accounts/<id>/realm and moves the legacy store there; false leaves data in place. */
        fun moveLegacyStore(accountId: String): Boolean
        /** Account record of the legacy store: absent when there is no store or no session in it. */
        suspend fun readLegacyStoreAccount(): StoreLookup

        /**
         * The legacy store could not be opened. Keeps its files and clears the way for a
         * fresh start; false means "not now" because the failure may be temporary.
         */
        fun setAsideUnreadableStore(): Boolean
    }

    sealed interface StoreLookup {
        /** The store was read; [account] is null when it holds no session. */
        data class Read(val account: StoreAccount?) : StoreLookup

        /** A store exists but could not be opened: whether its owner is signed in is unknown. */
        data object Unreadable : StoreLookup
    }

    /**
     * A session lives in two places: the store's account record and, right after a fresh
     * sign-in, settings.json. The client always restored from the store first, so an
     * installation can be signed in with empty session fields in settings.json (token
     * invalidation, older versions). The store therefore decides who is signed in.
     */
    suspend fun run(): AccountsSnapshot {
        if (layout.registryFileExists()) return registry.read()
        var lookup = layout.readLegacyStoreAccount()
        // Read before anything is moved: an unreadable settings file aborts the migration here.
        val session = settings.readLegacySession()
        if (lookup == StoreLookup.Unreadable && session == null) {
            // Deciding "signed out" now would write the marker and end the migration for
            // good. The store is left untouched and the next start tries again, until the
            // failure proves permanent: then the store is kept aside, never deleted.
            if (!layout.setAsideUnreadableStore()) {
                error(currentStrings.localStoreUnreadable)
            }
            layout.backupLegacySettings()
            lookup = StoreLookup.Read(null)
        }
        val stored = (lookup as? StoreLookup.Read)?.account
        val userId = stored?.userId ?: session?.userId
        val deviceId = stored?.deviceId ?: session?.deviceId
        if (userId != null && deviceId != null) {
            layout.backupLegacySettings()
            val accountId = legacyAccountId(userId, deviceId)
            // A failed move keeps everything in place, so the next start simply retries.
            check(layout.moveLegacyStore(accountId)) { currentStrings.failedToMoveLocalAccount }
            val prefs = preferences(accountId)
            settings.readLegacyMutedRooms().takeIf { it.isNotEmpty() }?.let { prefs.saveMutedRooms(it) }
            settings.readLegacyRoomNotificationLevels().takeIf { it.isNotEmpty() }
                ?.let { prefs.saveRoomNotificationLevels(it) }
            settings.readLegacyDefaultNotificationLevel()?.let { prefs.saveDefaultNotificationLevel(it) }
            registry.upsert(
                if (stored != null) {
                    StoredAccount(
                        id = accountId, userId = stored.userId, deviceId = stored.deviceId,
                        homeServer = stored.homeServer, accessToken = stored.accessToken,
                        displayName = stored.displayName, avatarUrl = stored.avatarUrl,
                    )
                } else {
                    val fromSettings = checkNotNull(session)
                    StoredAccount(
                        id = accountId, userId = fromSettings.userId, deviceId = fromSettings.deviceId,
                        homeServer = fromSettings.homeServer, accessToken = fromSettings.accessToken,
                    )
                },
                makeActive = true,
            )
        }
        registry.ensureCreated()
        // The registry is the only owner of the session now; the backup keeps the old state.
        settings.clearLegacyAccountData()
        return registry.read()
    }

    companion object {
        /** Deterministic: an interrupted migration finds the same directory on restart. */
        fun legacyAccountId(userId: String, deviceId: String): String =
            MessageDigest.getInstance("SHA-256").digest("$userId\n$deviceId".encodeToByteArray())
                .joinToString("") { "%02x".format(it) }.take(32)
    }
}

/**
 * Production migration (app data directory on both platforms). Background workers may
 * start before the UI, so every reader of the registry goes through [ensureMigrated].
 */
object AccountsDisk {
    private const val UNREADABLE_STORE_STARTS = 3
    private val mutex = Mutex()

    /** The real files and stores: [AccountStorage] under the app data directory. */
    internal val layout: AccountsMigration.Layout = object : AccountsMigration.Layout {
        override fun registryFileExists(): Boolean = pathExists(AccountStorage.registryPath())
        override fun backupLegacySettings() {
            runCatching { AccountStorage.backupLegacySettings() }
                .onFailure { logError("Accounts", "settings backup failed", it) }
        }

        override fun moveLegacyStore(accountId: String): Boolean = runCatching {
            ensureDirectory(AccountStorage.accountDirectory(accountId)) &&
                moveDirectory(legacyRealmDirectory(), AccountStorage.realmDirectory(accountId))
        }.getOrDefault(false)

        override suspend fun readLegacyStoreAccount(): AccountsMigration.StoreLookup {
            if (!pathExists(legacyRealmDirectory())) return AccountsMigration.StoreLookup.Read(null)
            return try {
                val account = AccountStorage.readStoreAccount(legacyRealmDirectory())
                // The store opens again, so earlier failures were temporary.
                AccountStorage.forgetUnreadableLegacyStore()
                AccountsMigration.StoreLookup.Read(account)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (t: Throwable) {
                logError("Accounts", "Legacy store could not be read", t)
                AccountsMigration.StoreLookup.Unreadable
            }
        }

        /**
         * Two failed starts can be bad luck (a scanner holding the file, a full disk), so the
         * migration waits for them. A store that cannot be opened on [UNREADABLE_STORE_STARTS]
         * starts in a row is kept aside: the user gets a working app instead of a blocked one.
         */
        override fun setAsideUnreadableStore(): Boolean {
            if (AccountStorage.noteUnreadableLegacyStore() < UNREADABLE_STORE_STARTS) return false
            val keptAside = runCatching { AccountStorage.setAsideLegacyStore() }
                .onFailure { logError("Accounts", "unreadable legacy store could not be set aside", it) }
                .getOrDefault(false)
            if (keptAside) {
                logError(
                    "Accounts",
                    "The legacy store stayed unreadable; it was set aside and the app starts signed out",
                    null,
                )
                AccountStorage.forgetUnreadableLegacyStore()
            }
            return keptAside
        }
    }

    val migration: AccountsMigration = AccountsMigration(
        registry = AccountRegistry,
        settings = SessionStore,
        preferences = { AccountStorage.preferences(it) },
        layout = layout,
    )

    /** Idempotent; concurrent callers (app start, workers) run it one after another. */
    suspend fun ensureMigrated(): AccountsSnapshot = mutex.withLock { migration.run() }
}
