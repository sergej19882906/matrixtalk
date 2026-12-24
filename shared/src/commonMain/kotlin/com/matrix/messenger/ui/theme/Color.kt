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
