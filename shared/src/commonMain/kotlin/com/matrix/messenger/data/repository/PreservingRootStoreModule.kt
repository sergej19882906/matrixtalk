@file:OptIn(MSC4354::class)

package com.matrix.messenger.data.repository

import de.connect2x.trixnity.client.store.AccountStore
import de.connect2x.trixnity.client.store.AuthenticationStore
import de.connect2x.trixnity.client.store.GlobalAccountDataStore
import de.connect2x.trixnity.client.store.KeyStore
import de.connect2x.trixnity.client.store.MediaCacheMappingStore
import de.connect2x.trixnity.client.store.NotificationStore
import de.connect2x.trixnity.client.store.OlmCryptoStore
import de.connect2x.trixnity.client.store.RootStore
import de.connect2x.trixnity.client.store.RoomAccountDataStore
import de.connect2x.trixnity.client.store.RoomOutboxMessageStore
import de.connect2x.trixnity.client.store.RoomStateStore
import de.connect2x.trixnity.client.store.RoomStore
import de.connect2x.trixnity.client.store.RoomTimelineStore
import de.connect2x.trixnity.client.store.RoomUserStore
import de.connect2x.trixnity.client.store.ServerDataStore
import de.connect2x.trixnity.client.store.Store
import de.connect2x.trixnity.client.store.StoreWriteTransaction
import de.connect2x.trixnity.client.store.StickyEventStore
import de.connect2x.trixnity.client.store.UserPresenceStore
import de.connect2x.trixnity.core.MSC4354
import kotlinx.coroutines.CoroutineScope
import org.koin.dsl.module

/**
 * Keeps the SDK's store graph, but leaves destructive deletion to the app.
 *
 * Trixnity calls RootStore.deleteAll() after a hard token rejection. MatrixTalk's
 * reauthentication contract instead keeps local history/keys and marks only the registry
 * entry as needsAuth. Explicit logout/removal still deletes the whole account directory.
 */
fun createPreservingRootStoreModule() = module {
    single<RootStore> {
        RootStore(
            listOfNotNull(
                getOrNull<AccountStore>(),
                getOrNull<AuthenticationStore>(),
                getOrNull<ServerDataStore>(),
                getOrNull<GlobalAccountDataStore>(),
                getOrNull<KeyStore>(),
                getOrNull<MediaCacheMappingStore>(),
                getOrNull<OlmCryptoStore>(),
                getOrNull<RoomAccountDataStore>(),
                getOrNull<RoomOutboxMessageStore>(),
                getOrNull<RoomStateStore>(),
                getOrNull<RoomStore>(),
                getOrNull<RoomTimelineStore>(),
                getOrNull<StickyEventStore>(),
                getOrNull<RoomUserStore>(),
                getOrNull<UserPresenceStore>(),
                getOrNull<NotificationStore>(),
            ).map(::PreserveLocalDataStore)
        )
    }
}

/** Delegates initialization/cache clearing, but never erases persistent account data. */
internal class PreserveLocalDataStore(
    private val delegate: Store,
) : Store {
    override suspend fun init(coroutineScope: CoroutineScope) = delegate.init(coroutineScope)

    context(transaction: StoreWriteTransaction)
    override suspend fun clearCache() = delegate.clearCache()

    context(transaction: StoreWriteTransaction)
    override suspend fun deleteAll() = Unit
}
