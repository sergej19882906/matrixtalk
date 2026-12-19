package com.matrix.messenger.platform

import com.matrix.messenger.data.push.PushRegistrationSnapshot
import com.matrix.messenger.data.push.PushRegistrationStatus
import com.matrix.messenger.data.repository.StoredAccount
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

actual suspend fun reconcilePushRegistration() = Unit
actual suspend fun stopPushNotifications() = Unit
// Desktop has no push; account registration state only exists on Android.
actual suspend fun forgetPushAccount(account: StoredAccount) = Unit
actual fun observePushRegistration(): Flow<PushRegistrationSnapshot> = flowOf(
    PushRegistrationSnapshot(PushRegistrationStatus.UNAVAILABLE, reason = "android_ntfy_only"))
