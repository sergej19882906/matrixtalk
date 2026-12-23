package com.matrix.messenger.data.push

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private val Context.pushDataStore by preferencesDataStore(name = "matrix_push")

@Serializable
data class StoredNotificationMessage(
    val eventId: String,
    val senderId: String,
    val senderName: String,
    val body: String,
    val timestamp: Long,
    /** Room name captured with the message for the account group summary. */
    val roomName: String? = null,
)

@Serializable
data class AndroidPushState(
    val generation: Long = 0,
    val status: PushRegistrationStatus = PushRegistrationStatus.UNAVAILABLE,
    val reason: String? = null,
    val endpoint: String? = null,
    val activeEndpoint: String? = null,
    /** Users whose homeserver holds a pusher for [activeEndpoint]: one pusher per account. */
    val registeredUserIds: List<String> = emptyList(),
    /** Pre-multi-account fields; only read to migrate a stored single-owner state. */
    val ownerUserId: String? = null,
    /** Endpoints whose pusher must be deleted on every signed-in account. */
    val removals: List<String> = emptyList(),
    val deferredRemovals: Map<String, List<String>> = emptyMap(),
    val delivered: List<String> = emptyList(),
    /** Per room message history for MessagingStyle, keyed by "<accountUserId>|<roomId>". */
    val roomMessages: Map<String, List<StoredNotificationMessage>> = emptyMap(),
) {
    /**
     * A single-owner state written by an older version: its owner had the active endpoint
     * registered. Deferred removals of long-gone accounts cannot be sent any more.
     */
    fun withAccounts(): AndroidPushState =
        if (registeredUserIds.isEmpty() && ownerUserId != null && activeEndpoint != null) {
            copy(registeredUserIds = listOf(ownerUserId), deferredRemovals = emptyMap())
        } else copy(deferredRemovals = emptyMap())
}

/** One process-wide DataStore and lock; endpoint secrets are never diagnostic text. */
object AndroidPushStateStore {
    val mutex = Mutex()
    private val key = stringPreferencesKey("registration")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private fun decode(value: String?): AndroidPushState = value?.let {
        runCatching { json.decodeFromString<AndroidPushState>(it).withAccounts() }.getOrNull()
    } ?: AndroidPushState()

    suspend fun read(context: Context): AndroidPushState = decode(context.pushDataStore.data.first()[key])

    suspend fun save(context: Context, state: AndroidPushState) {
        context.pushDataStore.edit { it[key] = json.encodeToString(AndroidPushState.serializer(), state) }
    }

    fun observe(context: Context): Flow<PushRegistrationSnapshot> = context.pushDataStore.data.map {
        decode(it[key]).let { state -> PushRegistrationSnapshot(state.status, state.generation, state.reason) }
    }
}
