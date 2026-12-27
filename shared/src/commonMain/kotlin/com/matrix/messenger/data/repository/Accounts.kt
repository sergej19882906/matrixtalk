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
import com.matrix.messenger.platform.deleteDirectory
import com.matrix.messenger.platform.accountsRootDirectory
import com.matrix.messenger.platform.logError
import com.matrix.messenger.platform.sessionStorePath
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
    /** Complete classic auth data for fallback restoration after an interrupted Room init. */
    val refreshToken: String? = null,
    val accessTokenExpiresInMs: Long? = null,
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

    private fun AccountsFile.validate() {
        require(accounts.all { ACCOUNT_ID.matches(it.id) }) { "Invalid account id" }
        require(accounts.map { it.id }.toSet().size == accounts.size) { "Duplicate account id" }
        require(activeAccountId == null || account(activeAccountId) != null) { "Active account is missing" }
    }

    // Called with the mutex held. Credentials in a hand-edited file never reach a path.
    private suspend fun load(): AccountsFile {
        cache?.let { return it }
        val bytes = withContext(ioDispatcher) { reader(path()) }
        val file = bytes?.let { json.decodeFromString<AccountsFile>(it.decodeToString()) } ?: AccountsFile()
        file.validate()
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

    /** Restores the exact pre-login snapshot when adopting a new client fails. */
    internal suspend fun restoreSnapshot(snapshot: AccountsSnapshot): AccountsSnapshot = mutex.withLock {
        val file = AccountsFile(activeAccountId = snapshot.activeAccountId, accounts = snapshot.accounts)
        file.validate()
        save(file)
        file.snapshot()
    }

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

/** Accounts whose local data could not be removed and must be deleted on the next start. */
@Serializable
private data class PendingDeletions(
    val version: Int = 1,
    val accountIds: List<String> = emptyList(),
)

/** Where the pre-multi-account installation kept its single store and session. */
object AccountStorage {
    private const val REGISTRY_FILE = "accounts.json"
    private const val PREFERENCES_FILE = "settings.json"
    private const val STORE_DIRECTORY = "store"
    private const val PENDING_DELETION_FILE = "pending-deletion.json"

    fun registryPath(): String = joinPath(accountsRootDirectory(), REGISTRY_FILE)
    fun accountDirectory(accountId: String): String = joinPath(accountsRootDirectory(), accountId)
    fun storeDirectory(accountId: String): String = joinPath(accountDirectory(accountId), STORE_DIRECTORY)

    fun preferencesPath(accountId: String): String = joinPath(accountDirectory(accountId), PREFERENCES_FILE)

    private val preferenceStores = mutableMapOf<String, AccountPreferencesStore>()
    private val pendingDeletionMutex = Mutex()
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    /** One store/lock/cache per file: independent instances must not overwrite each other's fields. */
    fun preferences(accountId: String): AccountPreferencesStore {
        val path = preferencesPath(accountId)
        return synchronized(preferenceStores) {
            preferenceStores.getOrPut(path) {
                AccountPreferencesStore(
                    path = { path },
                    reader = ::readFileBytesIfExists,
                    atomicWriter = ::writeFileBytesAtomic,
                )
            }
        }
    }

    /**
     * Removes every local trace of an account: store, room keys and preferences.
     *
     * A directory that could not be removed completely is remembered as pending deletion
     * and retried on the next start, so room keys are never silently left behind.
     */
    suspend fun deleteAccountData(accountId: String): Boolean {
        require(AccountRegistryStore.ACCOUNT_ID.matches(accountId)) { "Invalid account id" }
        // Persist intent before the first destructive operation. A process death or an
        // exception during a partial delete must still leave a retry record on disk.
        markPendingDeletion(accountId)
        val deleted = deleteDirectory(accountDirectory(accountId))
        // Even a partial deletion invalidates the old cache; the retained registry entry
        // can then be removed again without resurrecting stale preferences.
        synchronized(preferenceStores) { preferenceStores.remove(preferencesPath(accountId)) }
        if (deleted) clearPendingDeletion(accountId)
        return deleted
    }

    /** Remembers an account directory whose deletion must be retried later. */
    suspend fun deferAccountDataDeletion(accountId: String): Boolean {
        require(AccountRegistryStore.ACCOUNT_ID.matches(accountId)) { "Invalid account id" }
        return markPendingDeletion(accountId)
    }

    /** Deletes the directories of accounts whose removal was pending. */
    suspend fun retryPendingDeletions(): List<String> = pendingDeletionMutex.withLock {
        val pending = readPendingDeletions()
        if (pending.isEmpty()) return@withLock emptyList()
        val remaining = pending.filter { accountId ->
            val deleted = deleteDirectory(accountDirectory(accountId))
            if (deleted) {
                synchronized(preferenceStores) { preferenceStores.remove(preferencesPath(accountId)) }
            }
            !deleted
        }
        if (remaining.size != pending.size) writePendingDeletions(remaining.toSet())
        remaining
    }

    private suspend fun markPendingDeletion(accountId: String): Boolean = pendingDeletionMutex.withLock {
        val pending = readPendingDeletions()
        if (accountId in pending) return@withLock true
        writePendingDeletions(pending + accountId)
        true
    }

    private suspend fun clearPendingDeletion(accountId: String) = pendingDeletionMutex.withLock {
        val pending = readPendingDeletions()
        if (accountId !in pending) return@withLock
        writePendingDeletions(pending - accountId)
    }

    private suspend fun readPendingDeletions(): Set<String> {
        val bytes = readFileBytesIfExists(pendingDeletionPath()) ?: return emptySet()
        val file = json.decodeFromString<PendingDeletions>(bytes.decodeToString())
        require(file.accountIds.all { AccountRegistryStore.ACCOUNT_ID.matches(it) }) { "Invalid account id" }
        return file.accountIds.toSet()
    }

    private suspend fun writePendingDeletions(accountIds: Set<String>) {
        val bytes = json.encodeToString(
            PendingDeletions.serializer(),
            PendingDeletions(accountIds = accountIds.toList()),
        ).encodeToByteArray()
        writeFileBytesAtomic(pendingDeletionPath(), bytes)
    }

    private fun pendingDeletionPath(): String = joinPath(accountsRootDirectory(), PENDING_DELETION_FILE)


    private fun legacySettingsPath(): String =
        sessionStorePath().removeSuffix("session.preferences_pb") + PREFERENCES_FILE

    /** Written once before the registry changes, so the original file stays recoverable. */
    fun backupLegacySettings() {
        val source = legacySettingsPath()
        val target = "$source.pre-accounts"
        if (!pathExists(source) || pathExists(target)) return
        readFileBytesIfExists(source)?.let { writeFileBytesAtomic(target, it) }
    }
}

/**
 * One-time registration of the legacy JSON session. Restart-safe and idempotent.
 * Realm files are never opened, moved or deleted; Room starts empty and requires re-authentication.
 */
class AccountsMigration(
    private val registry: AccountRegistryStore,
    private val settings: SessionPreferencesStore,
    private val preferences: (accountId: String) -> AccountPreferencesStore,
    private val layout: Layout,
) {
    /** Filesystem side; the production wiring is [AccountsDisk.migration]. */
    interface Layout {
        /** True once accounts.json exists: the migration never runs again. */
        fun registryFileExists(): Boolean
        /** Copies settings.json aside before anything is changed. */
        fun backupLegacySettings()
    }

    suspend fun run(): AccountsSnapshot {
        if (layout.registryFileExists()) return registry.read()
        val session = settings.readLegacySession()
        if (session != null) {
            layout.backupLegacySettings()
            val accountId = legacyAccountId(session.userId, session.deviceId)
            val prefs = preferences(accountId)
            settings.readLegacyMutedRooms().takeIf { it.isNotEmpty() }?.let { prefs.saveMutedRooms(it) }
            settings.readLegacyRoomNotificationLevels().takeIf { it.isNotEmpty() }
                ?.let { prefs.saveRoomNotificationLevels(it) }
            settings.readLegacyDefaultNotificationLevel()?.let { prefs.saveDefaultNotificationLevel(it) }
            registry.upsert(
                StoredAccount(
                    id = accountId,
                    userId = session.userId,
                    deviceId = session.deviceId,
                    homeServer = session.homeServer,
                    accessToken = session.accessToken,
                ),
                makeActive = true,
            )
        }
        registry.ensureCreated()
        // The registry is the only owner of the session now; the backup keeps the old state.
        settings.clearLegacyAccountData()
        return registry.read()
    }

    companion object {
        /** Deterministic: an interrupted migration finds the same account on restart. */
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
    private val mutex = Mutex()

    /** The real files: [AccountStorage] under the app data directory. */
    internal val layout: AccountsMigration.Layout = object : AccountsMigration.Layout {
        override fun registryFileExists(): Boolean = pathExists(AccountStorage.registryPath())
        override fun backupLegacySettings() {
            runCatching { AccountStorage.backupLegacySettings() }
                .onFailure { logError("Accounts", "settings backup failed", it) }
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
