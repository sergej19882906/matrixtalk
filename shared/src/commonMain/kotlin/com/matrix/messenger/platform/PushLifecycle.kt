package com.matrix.messenger.platform

import com.matrix.messenger.data.push.PushRegistrationSnapshot
import com.matrix.messenger.data.repository.StoredAccount
import kotlinx.coroutines.flow.Flow

/** Reconcile after login, permission changes, and notification preference changes. */
expect suspend fun reconcilePushRegistration()
/** Call before logout discards the authenticated repository client. */
expect suspend fun stopPushNotifications()
expect fun observePushRegistration(): Flow<PushRegistrationSnapshot>
/**
 * The session of [account] ends now: its pusher is removed from its homeserver while the
 * token is still valid, and the account is dropped from the push state. A signed-out
 * account is only forgotten locally.
 */
expect suspend fun forgetPushAccount(account: StoredAccount)
