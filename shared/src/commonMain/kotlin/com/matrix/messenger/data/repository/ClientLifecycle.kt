package com.matrix.messenger.data.repository

import com.matrix.messenger.platform.logError
import io.ktor.client.HttpClient
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import net.folivo.trixnity.client.MatrixClient
import org.koin.dsl.module

/** How long a client may take to stop its sync and its stores before it is left to itself. */
private const val CLIENT_RELEASE_TIMEOUT_MS = 10_000L

/**
 * The coroutines of one Trixnity client. Trixnity's own client scope has no Job: nothing can
 * stop it, and its store module — meant to close the Realm once the scope's job completes —
 * never gets that far, so the database file stays open until the process ends. That was
 * invisible while a store was never moved or deleted. With several accounts it is not:
 * Windows refuses to rename or delete an open file.
 *
 * Registered as the client's scope (this module comes last, so it wins over Trixnity's
 * definition), it makes the client fully releasable through [releaseMatrixClient].
 */
class ClientScope {
    private val job = SupervisorJob()

    val koinModule = module {
        single { this@ClientScope }
        single<CoroutineScope> {
            CoroutineScope(
                job + Dispatchers.Default +
                    CoroutineName("MatrixTalk client") +
                    CoroutineExceptionHandler { _, throwable ->
                        logError("MatrixClient", "Unhandled exception in a client coroutine", throwable)
                    }
            )
        }
    }

    /** True once every coroutine of the client has stopped. */
    internal val isStopped: Boolean get() = job.isCompleted

    /** Stops the stores and caches; their completion is what closes the Realm. */
    suspend fun close() {
        job.cancelAndJoin()
    }
}

/**
 * Builds a client with a [ClientScope] of its own and returns it, or null when there was
 * nothing to restore. A sign-in or a restore that fails has usually started coroutines and
 * opened a store already: the scope is stopped again, so nothing of that attempt outlives
 * it — a forgotten half-built client would keep its database files in use for good.
 * The scope of a client that is returned is stopped by [releaseMatrixClient].
 */
suspend fun <T : Any> withClientScope(build: suspend (scope: ClientScope) -> T?): T? {
    val scope = ClientScope()
    return try {
        build(scope) ?: run { scope.close(); null }
    } catch (t: Throwable) {
        withContext(NonCancellable) {
            withTimeoutOrNull(CLIENT_RELEASE_TIMEOUT_MS) { runCatching { scope.close() } }
        }
        throw t
    }
}

/**
 * Stops a client for good and releases the files of its store: sync, HTTP, the account's
 * Koin application (which hooks the Realm to the scope's completion) and finally the scope.
 * Session and store content stay intact.
 */
suspend fun releaseMatrixClient(client: MatrixClient) {
    val scope = runCatching { client.di.getOrNull<ClientScope>() }.getOrNull()
    withTimeoutOrNull(CLIENT_RELEASE_TIMEOUT_MS) { runCatching { client.stopSync(wait = true) } }
    runCatching { client.di.getOrNull<HttpClient>()?.close() }
    runCatching { client.di.close() }
    if (scope != null) {
        withTimeoutOrNull(CLIENT_RELEASE_TIMEOUT_MS) { runCatching { scope.close() } }
    }
}
