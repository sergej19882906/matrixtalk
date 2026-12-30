package com.matrix.messenger.ui.theme

import androidx.compose.ui.graphics.Color

/*
 * Element X (Compound) inspired palette.
 * The brand green 0xFF0DBD8B is Element's own brand green.
 */

// Brand
val MatrixGreen = Color(0xFF0DBD8B)
val MatrixGreenDark = Color(0xFF08996E)
val MatrixBlack = Color(0xFF000000)

// Dark theme: deep graphite with a cool blue undertone.
val ElementDarkBackground = Color(0xFF0F141A)
val ElementDarkSurfaceLowest = Color(0xFF0B0F14)
val ElementDarkSurfaceLow = Color(0xFF151B22)
val ElementDarkSurface = Color(0xFF1C232C)
val ElementDarkSurfaceHigh = Color(0xFF242D38)
val ElementDarkSurfaceHighest = Color(0xFF2D3743)
val ElementDarkOnSurface = Color(0xFFECF1F6)
val ElementDarkOnSurfaceVariant = Color(0xFFA3AFBD)
val ElementDarkOutline = Color(0xFF435060)
val ElementDarkOutlineVariant = Color(0xFF2B3541)
val ElementDarkPrimaryContainer = Color(0xFF0E3B2F)
val ElementDarkSecondaryContainer = Color(0xFF242D38)
val ElementDarkError = Color(0xFFFF6B6B)
val ElementDarkErrorContainer = Color(0xFF4A1F24)

// Light theme: airy neutral surfaces with a teal accent.
val ElementLightBackground = Color(0xFFF4F7F8)
val ElementLightSurfaceLowest = Color(0xFFFFFFFF)
val ElementLightSurfaceLow = Color(0xFFF5F8F9)
val ElementLightSurface = Color(0xFFEDF2F4)
val ElementLightSurfaceHigh = Color(0xFFE2E9EC)
val ElementLightSurfaceHighest = Color(0xFFD6DFE4)
val ElementLightOnSurface = Color(0xFF11181D)
val ElementLightOnSurfaceVariant = Color(0xFF5F6B76)
val ElementLightOutline = Color(0xFFBFCAD2)
val ElementLightOutlineVariant = Color(0xFFDCE4E9)
val ElementLightPrimary = Color(0xFF0B8F6C)
val ElementLightPrimaryContainer = Color(0xFFC8F4E5)
val ElementLightSecondaryContainer = Color(0xFFE2E9EC)
val ElementLightError = Color(0xFFD62F45)
val ElementLightErrorContainer = Color(0xFFFCE4E6)

// Kept for compatibility with existing screens (window backdrop etc.)
val MatrixDarkGray = Color(0xFF15191E)
val MatrixLightGray = Color(0xFFEDF0F3)

/** Warning amber for the "unverified devices" trust shield (Element X global.warning). */
val ElementAmber = Color(0xFFFF812D)

// Deterministic letter-avatar colors (Element's avatar palette)
val AvatarColors = listOf(
    Color(0xFF368BD6), // blue
    Color(0xFFAC3BA8), // purple
    Color(0xFF03B381), // green
    Color(0xFFE64F7A), // pink
    Color(0xFFFF812D), // orange
    Color(0xFF2DC2C5), // cyan
    Color(0xFF5C56F5), // indigo
    Color(0xFF74D12C)  // yellow
)


/*
 * Telegram-inspired palette.
 * Brand blue 0xFF2AABEE is Telegram's brand blue; the list accent
 * 0xFF3390EC follows Telegram Desktop / Telegram Web (Day).
 */

// Brand
val TelegramBlue = Color(0xFF2AABEE)
val TelegramBlueDeep = Color(0xFF229ED9)
val TelegramAccent = Color(0xFF3390EC)      // light theme interactive accent
val TelegramAccentDark = Color(0xFF5288C1)  // dark theme interactive accent

// Dark theme (Telegram Desktop "Night"): deep blue-slate surfaces.
val TelegramDarkBackground = Color(0xFF17212B)
val TelegramDarkPanel = Color(0xFF0E1621)
val TelegramDarkSurfaceLow = Color(0xFF18222C)
val TelegramDarkSurface = Color(0xFF1C2733)
val TelegramDarkSurfaceHigh = Color(0xFF202B36)
val TelegramDarkOnSurface = Color(0xFFF5F5F5)
val TelegramDarkOnSurfaceVariant = Color(0xFF7F91A4)
val TelegramDarkOutline = Color(0xFF101921)
val TelegramDarkBubbleIn = Color(0xFF182533)
val TelegramDarkBubbleOut = Color(0xFF2B5278)
val TelegramDarkError = Color(0xFFFF595E)

// Light theme (Telegram Day): airy whites with a cool blue tint.
val TelegramLightBackground = Color(0xFFFFFFFF)
val TelegramLightPanel = Color(0xFFF4F4F5)
val TelegramLightSurfaceLow = Color(0xFFFAFAFB)
val TelegramLightSurface = Color(0xFFF4F4F5)
val TelegramLightSurfaceHigh = Color(0xFFE9EBEC)
val TelegramLightOnSurface = Color(0xFF000000)
val TelegramLightOnSurfaceVariant = Color(0xFF707579)
val TelegramLightOutline = Color(0xFFE9EBEC)
val TelegramLightBubbleIn = Color(0xFFFFFFFF)
val TelegramLightBubbleOut = Color(0xFFEEFFDE)
val TelegramLightError = Color(0xFFE53935)

// Semantic
val TelegramOnline = Color(0xFF4DCE5D)
val TelegramChecksLight = Color(0xFF4FAE58)  // checkmarks on outgoing light bubbles
val TelegramChecksDark = Color(0xFF8AC1F5)
