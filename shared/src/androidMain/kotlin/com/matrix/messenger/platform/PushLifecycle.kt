package com.matrix.messenger.platform

import android.content.Context
import android.content.pm.PackageManager
import com.matrix.messenger.data.push.AndroidPushState
import com.matrix.messenger.data.push.AndroidPushStateStore
import com.matrix.messenger.data.push.MATRIX_PUSH_APP_ID
import com.matrix.messenger.data.push.MATRIX_PUSH_INSTANCE
import com.matrix.messenger.data.push.NTFY_DISTRIBUTOR
import com.matrix.messenger.data.push.PushRegistrationSnapshot
import com.matrix.messenger.data.push.PushRegistrationStatus
import com.matrix.messenger.data.push.ntfyGateway
import com.matrix.messenger.data.repository.AccountsDisk
import com.matrix.messenger.data.repository.MatrixRepository
import com.matrix.messenger.data.repository.StoredAccount
import com.matrix.messenger.service.REGISTER_PUSHER_WORK
import com.matrix.messenger.service.RegisterPusherWorker
import com.matrix.messenger.service.cancelMessageNotifications
import com.matrix.messenger.service.enqueueMessageNotifications
import com.matrix.messenger.service.enqueuePusherRegistration
import com.matrix.messenger.service.notificationsAllowed
import com.matrix.messenger.service.removePusherEndpoint
import androidx.work.WorkManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import org.koin.core.context.GlobalContext
import org.unifiedpush.android.connector.UnifiedPush

fun configuredNtfyBaseUrl(context: Context): String = runCatching {
    context.packageManager.getApplicationInfo(context.packageName, PackageManager.GET_META_DATA)
        .metaData?.getString("com.matrix.messenger.NTFY_BASE_URL").orEmpty()
}.getOrDefault("")

fun validPushInstance(context: Context, instance: String): Boolean =
    instance == MATRIX_PUSH_INSTANCE && UnifiedPush.getSavedDistributor(context) == NTFY_DISTRIBUTOR &&
        NTFY_DISTRIBUTOR in UnifiedPush.getDistributors(context)

actual fun observePushRegistration(): Flow<PushRegistrationSnapshot> = AndroidPushStateStore.observe(requireNotNull(appContext))

/**
 * Accounts push may act for. Workers and the Application can run before the UI, so the
 * one-time migration is ensured here first: an unmigrated registry would read as "no accounts".
 */
private suspend fun signedInAccounts(): List<StoredAccount> = try {
    AccountsDisk.ensureMigrated().signedIn
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (_: Exception) {
    emptyList()
}

actual suspend fun reconcilePushRegistration() {
    val context = appContext ?: return
    val users = signedInAccounts().map { it.userId }
    if (users.isEmpty() || !notificationsAllowed(context)) {
        stopPushNotifications()
        return
    }
    enqueueMessageNotifications(context)
    AndroidPushStateStore.mutex.withLock {
        var state = AndroidPushStateStore.read(context)
        // Accounts that cannot sync any more have no pusher on this endpoint to keep.
        state = state.copy(registeredUserIds = if (state.activeEndpoint == null) emptyList()
            else state.registeredUserIds.filter { it in users })
        // Migrate the previous unconfirmed pusher key for deletion, never to ACTIVE.
        val legacyPrefs = context.getSharedPreferences(RegisterPusherWorker.PREFS, Context.MODE_PRIVATE)
        legacyPrefs.getString(RegisterPusherWorker.KEY_ENDPOINT, null)?.let { legacyEndpoint ->
            state = state.copy(removals = (state.removals + legacyEndpoint).distinct())
            AndroidPushStateStore.save(context, state)
            legacyPrefs.edit().remove(RegisterPusherWorker.KEY_ENDPOINT).apply()
            runCatching { UnifiedPush.unregisterApp(context) } // Old SDK default instance.
        }
        val configured = configuredNtfyBaseUrl(context)
        val supported = ntfyGateway("${configured.trimEnd('/')}/upconfiguration?up=1", configured) != null &&
            NTFY_DISTRIBUTOR in UnifiedPush.getDistributors(context)
        if (!supported) {
            state = state.copy(generation = state.generation + 1, endpoint = null,
                removals = (state.removals + listOfNotNull(state.activeEndpoint, state.endpoint)).distinct(),
                status = PushRegistrationStatus.UNAVAILABLE, reason = "configure_ntfy_gateway_and_distributor")
            AndroidPushStateStore.save(context, state)
            enqueuePusherRegistration(context, state.generation)
            return@withLock
        }
        if (UnifiedPush.getSavedDistributor(context) != NTFY_DISTRIBUTOR) {
            UnifiedPush.saveDistributor(context, NTFY_DISTRIBUTOR)
        }
        state = state.copy(generation = state.generation + 1,
            status = PushRegistrationStatus.PENDING, reason = null)
        AndroidPushStateStore.save(context, state)
        // The worker then registers the pusher on every account that lacks it.
        if (state.endpoint != null || state.removals.isNotEmpty()) enqueuePusherRegistration(context, state.generation)
        try {
            UnifiedPush.registerApp(context, instance = MATRIX_PUSH_INSTANCE)
        } catch (_: Exception) {
            AndroidPushStateStore.save(context, state.copy(
                status = PushRegistrationStatus.FAILED, reason = "distributor_registration_failed"))
        }
    }
}

/** Also handles a distributor unregistration; keep keys until removal is confirmed. */
suspend fun invalidatePushRegistration(context: Context, status: PushRegistrationStatus, reason: String?) {
    AndroidPushStateStore.mutex.withLock {
        val state = AndroidPushStateStore.read(context)
        val updated = state.copy(generation = state.generation + 1, endpoint = null,
            removals = (state.removals + listOfNotNull(state.activeEndpoint, state.endpoint)).distinct(),
            registeredUserIds = emptyList(),
            status = status, reason = reason)
        AndroidPushStateStore.save(context, updated)
        WorkManager.getInstance(context).cancelUniqueWork(REGISTER_PUSHER_WORK)
        enqueuePusherRegistration(context, updated.generation)
    }
}

actual suspend fun stopPushNotifications() {
    val context = appContext ?: return
    cancelMessageNotifications(context)
    // Invalidate first; an old registration job can never subsequently mark ACTIVE.
    invalidatePushRegistration(context, PushRegistrationStatus.DISABLED, "notifications_disabled")
    UnifiedPush.unregisterApp(context, instance = MATRIX_PUSH_INSTANCE)
    AndroidPushStateStore.mutex.withLock {
        var state = AndroidPushStateStore.read(context)
        if (state.removals.isEmpty()) return@withLock
        val accounts = signedInAccounts()
        if (accounts.isEmpty()) {
            // Pushers of removed accounts were removed when they were signed out.
            AndroidPushStateStore.save(context, state.copy(removals = emptyList(), activeEndpoint = null))
            return@withLock
        }
        try {
            val repository = GlobalContext.get().get<MatrixRepository>()
            val removed = withTimeoutOrNull(5_000L * accounts.size * state.removals.size) {
                for (endpoint in state.removals) {
                    state = removePusherEndpoint(context, repository, state, accounts, endpoint)
                }
                true
            } ?: false
            if (!removed) AndroidPushStateStore.save(context, state.copy(
                status = PushRegistrationStatus.FAILED, reason = "server_removal_pending"))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            AndroidPushStateStore.save(context, state.copy(
                status = PushRegistrationStatus.FAILED, reason = "server_removal_pending"))
            // Authenticated retries remain queued; no success status is fabricated.
        }
    }
}

actual suspend fun forgetPushAccount(account: StoredAccount) {
    val context = appContext ?: return
    AndroidPushStateStore.mutex.withLock {
        var state = AndroidPushStateStore.read(context)
        state = state.copy(
            registeredUserIds = state.registeredUserIds - account.userId,
            ownerUserId = state.ownerUserId?.takeUnless { it == account.userId }
        )
        if (!account.needsAuth && account.accessToken.isNotBlank()) {
            // Remove its pusher while the token is still valid; sign-out follows right away.
            val endpoints = (listOfNotNull(state.activeEndpoint, state.endpoint) + state.removals).distinct()
            val repository = GlobalContext.get().get<MatrixRepository>()
            val removed = withTimeoutOrNull(10_000L) {
                endpoints.forEach {
                    repository.removeHttpPusherForAccount(account.id, it, MATRIX_PUSH_APP_ID).getOrThrow()
                }
                true
            } ?: false
            if (!removed) {
                // Left in removals: a later worker retries it on the accounts that remain.
                state = state.copy(removals = (state.removals + endpoints).distinct())
            }
        }
        AndroidPushStateStore.save(context, state)
    }
}

/** Accounts push may act for; workers call it with no other push lock held. */
suspend fun pushAccounts(): List<StoredAccount> = signedInAccounts()
