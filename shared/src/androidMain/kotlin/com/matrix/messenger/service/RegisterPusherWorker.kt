package com.matrix.messenger.service

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.matrix.messenger.data.push.AndroidPushState
import com.matrix.messenger.data.push.AndroidPushStateStore
import com.matrix.messenger.data.push.MATRIX_PUSH_APP_ID
import com.matrix.messenger.data.push.PushRegistrationStatus
import com.matrix.messenger.data.push.ntfyGateway
import com.matrix.messenger.data.repository.MatrixRepository
import com.matrix.messenger.data.repository.StoredAccount
import com.matrix.messenger.platform.configuredNtfyBaseUrl
import com.matrix.messenger.platform.pushAccounts
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.withLock
import org.koin.core.context.GlobalContext

const val REGISTER_PUSHER_WORK = "register_pusher"

/**
 * Deletes the pusher of [endpoint] on every account that may hold it, then forgets the
 * endpoint. One failure keeps it queued: the next run repeats the whole set (a missing
 * pusher is a no-op on the server).
 */
internal suspend fun removePusherEndpoint(
    context: Context,
    repository: MatrixRepository,
    state: AndroidPushState,
    accounts: List<StoredAccount>,
    endpoint: String,
): AndroidPushState {
    accounts.forEach {
        repository.removeHttpPusherForAccount(it.id, endpoint, MATRIX_PUSH_APP_ID).getOrThrow()
    }
    val wasActive = state.activeEndpoint == endpoint
    val updated = state.copy(
        removals = state.removals - endpoint,
        activeEndpoint = state.activeEndpoint?.takeUnless { it == endpoint },
        // Registered users describe the pushers of the active endpoint only.
        registeredUserIds = if (wasActive) emptyList() else state.registeredUserIds,
    )
    AndroidPushStateStore.save(context, updated)
    return updated
}

/**
 * One pusher per signed-in account, all on the same UnifiedPush endpoint. Requests go
 * straight to each homeserver with the account's token, so no running client is needed
 * and stale generations can never re-enable push.
 */
class RegisterPusherWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = AndroidPushStateStore.mutex.withLock {
        var state = AndroidPushStateStore.read(applicationContext)
        if (state.generation != inputData.getLong(KEY_GENERATION, -1)) return@withLock Result.success()
        val accounts = pushAccounts()
        val repository = GlobalContext.get().get<MatrixRepository>()
        try {
            for (endpoint in state.removals) {
                state = removePusherEndpoint(applicationContext, repository, state, accounts, endpoint)
            }
            val endpoint = state.endpoint
            val gateway = endpoint?.let { ntfyGateway(it, configuredNtfyBaseUrl(applicationContext)) }
            val allowed = notificationsAllowed(applicationContext)
            if (!allowed || gateway == null || accounts.isEmpty()) {
                state.activeEndpoint?.let { active ->
                    state = state.copy(removals = (state.removals + active).distinct())
                    AndroidPushStateStore.save(applicationContext, state)
                    state = removePusherEndpoint(applicationContext, repository, state, accounts, active)
                }
                AndroidPushStateStore.save(applicationContext, state.copy(
                    status = if (!allowed) PushRegistrationStatus.DISABLED
                    else if (state.status == PushRegistrationStatus.PENDING || state.status == PushRegistrationStatus.ACTIVE)
                        PushRegistrationStatus.UNAVAILABLE else state.status))
                return@withLock Result.success()
            }
            // Registrations only count for the endpoint they were made on.
            if (state.activeEndpoint != endpoint) {
                state = state.copy(registeredUserIds = emptyList())
            }
            for (account in accounts) {
                if (account.userId in state.registeredUserIds) continue
                repository.setHttpPusherForAccount(
                    account.id, endpoint, gateway, MATRIX_PUSH_APP_ID, DEVICE_DISPLAY_NAME
                ).getOrThrow()
                state = state.copy(registeredUserIds = (state.registeredUserIds + account.userId).distinct())
                AndroidPushStateStore.save(applicationContext, state)
            }
            AndroidPushStateStore.save(applicationContext, state.copy(
                activeEndpoint = endpoint, status = PushRegistrationStatus.ACTIVE, reason = null))
            Result.success()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            AndroidPushStateStore.save(applicationContext, state.copy(
                status = PushRegistrationStatus.FAILED, reason = "server_registration_failed"))
            if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
    }

    companion object {
        const val KEY_GENERATION = "generation"
        const val DEVICE_DISPLAY_NAME = "MatrixTalk Android"
        // Compatibility for callers that previously read an unconfirmed endpoint.
        const val PREFS = "unified_push"
        const val KEY_ENDPOINT = "endpoint"
        fun endpoint(context: Context): String? = null
    }
}

fun enqueuePusherRegistration(context: Context, generation: Long) {
    val request = OneTimeWorkRequestBuilder<RegisterPusherWorker>()
        .setInputData(Data.Builder().putLong(RegisterPusherWorker.KEY_GENERATION, generation).build())
        .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build()
    WorkManager.getInstance(context).enqueueUniqueWork(REGISTER_PUSHER_WORK, ExistingWorkPolicy.REPLACE, request)
}
