package com.matrix.messenger.data.repository

import de.connect2x.trixnity.client.store.RootStore
import de.connect2x.trixnity.client.store.Store
import de.connect2x.trixnity.client.store.StoreWriteTransaction
import de.connect2x.trixnity.client.store.cache.CacheTransaction
import de.connect2x.trixnity.client.store.cache.CacheTransactionImpl
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class PreservingRootStoreModuleTest {
    @Test
    fun hardLogoutDeletionIsIgnoredButInitializationAndCacheClearingContinue() = runTest {
        val delegate = FakeStore()
        val root = RootStore(listOf(PreserveLocalDataStore(delegate)))

        root.init(this)
        with(TestTransaction) { root.deleteAll() }
        assertEquals(1, delegate.initializations)
        assertEquals(0, delegate.deletions)

        with(TestTransaction) { root.clearCache() }
        assertEquals(1, delegate.cacheClears)
    }

    private class FakeStore : Store {
        var initializations = 0
        var cacheClears = 0
        var deletions = 0

        override suspend fun init(coroutineScope: kotlinx.coroutines.CoroutineScope) {
            initializations++
        }

        context(transaction: StoreWriteTransaction)
        override suspend fun clearCache() {
            cacheClears++
        }

        context(transaction: StoreWriteTransaction)
        override suspend fun deleteAll() {
            deletions++
        }
    }

    private object TestTransaction : StoreWriteTransaction, CacheTransaction by CacheTransactionImpl()
}
