package com.matrix.messenger.ui.chat

import com.matrix.messenger.data.repository.SessionStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The size of the text of the messages (Element: the font size). */
enum class MessageFontSize(val scale: Float) {
    SMALL(0.9f),
    NORMAL(1f),
    LARGE(1.15f),
}

/**
 * How the messages are shown in the chat.
 *
 * The size of the text and the layout (bubbles or plain text) are settings of
 * Element. They are kept next to the theme, because they belong to the device
 * and not to the account.
 */
object ChatDisplayManager {
    private val _fontSize = MutableStateFlow(MessageFontSize.NORMAL)
    val fontSize: StateFlow<MessageFontSize> = _fontSize.asStateFlow()

    private val _bubbles = MutableStateFlow(true)
    val bubbles: StateFlow<Boolean> = _bubbles.asStateFlow()

    /** Reads the settings of the device. */
    suspend fun load() {
        _fontSize.value = runCatching {
            MessageFontSize.entries.firstOrNull { it.name == SessionStore.readMessageFontSize() }
        }.getOrNull() ?: MessageFontSize.NORMAL
        _bubbles.value = runCatching { SessionStore.readMessageBubbles() ?: true }.getOrDefault(true)
    }

    /** Sets the size of the text of the messages. */
    suspend fun setFontSize(size: MessageFontSize) {
        SessionStore.saveMessageFontSize(size.name)
        _fontSize.value = size
    }

    /** Sets the layout of the messages: bubbles or plain text. */
    suspend fun setBubbles(enabled: Boolean) {
        SessionStore.saveMessageBubbles(enabled)
        _bubbles.value = enabled
    }
}
