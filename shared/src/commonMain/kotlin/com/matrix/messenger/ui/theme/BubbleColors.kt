package com.matrix.messenger.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Telegram-style message-bubble tokens. [MatrixMessengerTheme] provides them
 * via [LocalBubbleColors] when the Telegram palette is active; null keeps the
 * base Element-style bubbles driven by the Material color scheme.
 */
data class BubbleColors(
    val outgoing: Color,
    val onOutgoing: Color,
    val outgoingMeta: Color,
    val incoming: Color,
    val onIncoming: Color,
    val incomingMeta: Color,
    val replyQuoteMine: Color,
    val replyQuoteOther: Color
)

val LocalBubbleColors = staticCompositionLocalOf<BubbleColors?> { null }

/** Telegram bubble tokens for the requested darkness. */
fun telegramBubbleColors(dark: Boolean): BubbleColors = if (dark) BubbleColors(
    outgoing = TelegramDarkBubbleOut,
    onOutgoing = TelegramDarkOnSurface,
    outgoingMeta = TelegramChecksDark,
    incoming = TelegramDarkBubbleIn,
    onIncoming = TelegramDarkOnSurface,
    incomingMeta = TelegramDarkOnSurfaceVariant,
    replyQuoteMine = Color.White.copy(alpha = 0.14f),
    replyQuoteOther = Color.White.copy(alpha = 0.08f)
) else BubbleColors(
    outgoing = TelegramLightBubbleOut,
    onOutgoing = TelegramLightOnSurface,
    outgoingMeta = TelegramChecksLight,
    incoming = TelegramLightBubbleIn,
    onIncoming = TelegramLightOnSurface,
    incomingMeta = TelegramLightOnSurfaceVariant,
    replyQuoteMine = TelegramAccent.copy(alpha = 0.12f),
    replyQuoteOther = TelegramAccent.copy(alpha = 0.10f)
)
