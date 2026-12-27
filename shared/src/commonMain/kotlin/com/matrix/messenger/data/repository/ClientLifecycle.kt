package com.matrix.messenger.data.repository

import com.matrix.messenger.platform.logError
import com.matrix.messenger.data.model.ProxySettings
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import de.connect2x.trixnity.client.MatrixClient
import io.ktor.client.engine.HttpClientEngine
import org.koin.dsl.module

/** How long a client may take to stop its sync and its stores before it is left to itself. */
private const val CLIENT_RELEASE_TIMEOUT_MS = 10_000L

/**
 * The client scope did not stop, so its Room database may still be open. Account data
 * must not be deleted in this state; the removal is remembered and retried later.
 */
class ClientScopeNotStoppedException(
    message: String,
    cause: Throwable? = null,
) : IllegalStateException(message, cause)

/**
 * The coroutines of one Trixnity client. The scope has a Job so sync, stores and the
 * Room database can be stopped and closed when an account is switched or removed.
 *
 * Registered as the client's scope (this module comes last, so it wins over Trixnity's
 * definition), it makes the client fully releasable through [releaseMatrixClient].
 */
class ClientScope {
    private val job = SupervisorJob()
    private var engine: HttpClientEngine? = null

    /** Trixnity uses an external engine, so this scope owns and closes it. */
    fun httpEngine(proxy: ProxySettings?): HttpClientEngine =
        engine ?: createProxyHttpClientEngine(proxy).also { engine = it }

    val coroutineContext: CoroutineContext =
        job + Dispatchers.Default +
            CoroutineName("MatrixTalk client") +
            CoroutineExceptionHandler { _, throwable ->
                logError("MatrixClient", "Unhandled exception in a client coroutine", throwable)
            }

    val koinModule = module {
        single { this@ClientScope }
        single<CoroutineScope> { CoroutineScope(coroutineContext) }
    }

    /** True once every coroutine of the client has stopped. */
    internal val isStopped: Boolean get() = job.isCompleted

    /** Stops the stores and caches; their completion is what closes Room. */
    suspend fun close() {
        try {
            job.cancelAndJoin()
        } finally {
            engine?.close()
            engine = null
        }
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
    val built = try {
        build(scope)
    } catch (t: Throwable) {
        closeScopeOrFail(scope, t)
        throw t
    }
    if (built == null) closeScopeOrFail(scope, null)
    return built
}

/** Closes the scope and proves that nothing of the client is running anymore. */
private suspend fun closeScopeOrFail(scope: ClientScope, cause: Throwable?) {
    val closed = withContext(NonCancellable) {
        withTimeoutOrNull(CLIENT_RELEASE_TIMEOUT_MS) { runCatching { scope.close() } }
    }
    val closeFailure = closed?.exceptionOrNull()
    if (closed == null || !scope.isStopped) {
        throw ClientScopeNotStoppedException("The client scope did not stop", cause ?: closeFailure)
    }
    closeFailure?.let { logError("MatrixClient", "The client scope close reported an error", it) }
}

/**
 * Stops a client for good and releases the files of its store: sync, HTTP, the account's
 * Koin application (which hooks Room to the scope's completion) and finally the scope.
 * Session and store content stay intact.
 */
suspend fun releaseMatrixClient(client: MatrixClient): Unit = withContext(NonCancellable) {
    val scope = runCatching { client.di.getOrNull<ClientScope>() }.getOrNull()
    var failure: Throwable? = null
    fun record(problem: Throwable?) {
        if (problem == null) return
        failure = failure?.apply { addSuppressed(problem) } ?: problem
        logError("MatrixClient", "Client release reported an error", problem)
    }
    val stopped = withTimeoutOrNull(CLIENT_RELEASE_TIMEOUT_MS) {
        runCatching { client.stopSync() }
    }
    if (stopped == null) {
        record(IllegalStateException("stopSync did not finish in time"))
    } else {
        record(stopped.exceptionOrNull())
    }
    val closed = withTimeoutOrNull(CLIENT_RELEASE_TIMEOUT_MS) {
        runCatching { client.closeSuspending() }
    }
    if (closed == null) {
        record(IllegalStateException("The client did not close in time"))
    } else {
        record(closed.exceptionOrNull())
    }
    record(runCatching { client.di.close() }.exceptionOrNull())
    if (scope == null) {
        throw ClientScopeNotStoppedException("The client has no scope of this app", failure)
    }
    val scopeClosed = withTimeoutOrNull(CLIENT_RELEASE_TIMEOUT_MS) {
        runCatching { scope.close() }
    }
    if (scopeClosed == null) {
        record(IllegalStateException("The client scope did not close in time"))
    } else {
        record(scopeClosed.exceptionOrNull())
    }
    // Room closes when the scope completes. Other close errors are logged, but only an
    // unfinished scope makes deletion unsafe and must abort the caller.
    if (!scope.isStopped) {
        throw ClientScopeNotStoppedException("The client scope did not stop", failure)
    }
}
