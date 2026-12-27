package com.matrix.messenger.platform

import de.connect2x.trixnity.client.store.repository.room.RoomAccount
import de.connect2x.trixnity.client.store.repository.room.TrixnityRoomDatabase
import de.connect2x.trixnity.core.model.UserId
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.job
import kotlinx.coroutines.test.runTest
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RoomRepositoriesModuleTest {
    @Test
    fun roomModulePersistsAccountAcrossReopen() = runTest {
        val directory = Files.createTempDirectory("matrixtalk-room-test").toFile()
        try {
            withRoom(directory) { database ->
                assertNull(database.account().get(1))
                database.account().insert(
                    RoomAccount(id = 1, userId = UserId(USER), deviceId = DEVICE),
                )
            }

            assertTrue(File(directory, "trixnity.db").isFile)
            withRoom(directory) { database ->
                val account = database.account().get(1)
                assertEquals(USER, account?.userId?.full)
                assertEquals(DEVICE, account?.deviceId)
            }
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun damagedDatabaseFailsInsteadOfFallingBackToMemory() = runTest {
        val directory = Files.createTempDirectory("matrixtalk-room-damaged-test").toFile()
        try {
            val databaseFile = File(directory, "trixnity.db")
            databaseFile.writeBytes(byteArrayOf(1, 2, 3, 4, 5))

            assertFailsWith<Throwable> {
                withRoom(directory) { database -> database.account().get(1) }
            }
            assertTrue(databaseFile.isFile, "the damaged file was silently replaced")
        } finally {
            directory.deleteRecursively()
        }
    }

    private suspend fun <T> withRoom(
        directory: File,
        block: suspend (TrixnityRoomDatabase) -> T,
    ): T {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val repositories = createTrixnityRepositoriesModule(directory.absolutePath).create()
        val application = koinApplication {
            modules(module { single<CoroutineScope> { scope } })
            modules(repositories)
        }
        try {
            return block(application.koin.get<TrixnityRoomDatabase>())
        } finally {
            application.close()
            scope.coroutineContext.job.cancelAndJoin()
        }
    }

    private companion object {
        const val USER = "@alice:example.org"
        const val DEVICE = "TESTDEVICE"
    }
}
