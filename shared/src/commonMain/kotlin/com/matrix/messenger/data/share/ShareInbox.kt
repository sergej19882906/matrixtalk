package com.matrix.messenger.data.share

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** One file the user shared from another app (already copied into the app). */
data class SharedFile(
    /** Local path of the copy. */
    val path: String,
    /** Name of the file. */
    val name: String,
    /** Mime type of the file. */
    val mimeType: String,
)

/** The content the user shared from another app. */
data class SharedPayload(
    /** The shared text (empty when only files were shared). */
    val text: String = "",
    /** The shared files. */
    val files: List<SharedFile> = emptyList(),
) {
    /** Nothing to send. */
    val isEmpty: Boolean get() = text.isBlank() && files.isEmpty()
}

/**
 * The share inbox of the app.
 *
 * The Android share sheet hands the content to the activity, which copies the
 * files into the app directory and publishes them here. The share screen then
 * asks in which chat they belong and sends them.
 */
object ShareInbox {
    private val _payload = MutableStateFlow<SharedPayload?>(null)

    /** The content waiting to be sent; null when there is nothing to share. */
    val payload: StateFlow<SharedPayload?> = _payload.asStateFlow()

    /** Publishes the shared content (the newest one wins). */
    fun offer(payload: SharedPayload) {
        _payload.value = payload
    }

    /** Removes the shared content (it was sent or the user left the screen). */
    fun consume() {
        _payload.value = null
    }
}
