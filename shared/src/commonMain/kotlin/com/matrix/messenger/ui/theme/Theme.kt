package com.matrix.messenger.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
    primary = MatrixGreen,
    onPrimary = MatrixBlack,
    primaryContainer = ElementDarkPrimaryContainer,
    onPrimaryContainer = Color(0xFF7FE8C6),
    secondary = ElementDarkOnSurfaceVariant,
    onSecondary = MatrixBlack,
    secondaryContainer = ElementDarkSecondaryContainer,
    onSecondaryContainer = ElementDarkOnSurface,
    tertiary = MatrixGreen,
    background = ElementDarkBackground,
    onBackground = ElementDarkOnSurface,
    surface = ElementDarkBackground,
    onSurface = ElementDarkOnSurface,
    surfaceVariant = ElementDarkSurface,
    onSurfaceVariant = ElementDarkOnSurfaceVariant,
    surfaceContainerLowest = ElementDarkSurfaceLowest,
    surfaceContainerLow = ElementDarkSurfaceLow,
    surfaceContainer = ElementDarkSurface,
    surfaceContainerHigh = ElementDarkSurfaceHigh,
    surfaceContainerHighest = ElementDarkSurfaceHighest,
    surfaceTint = Color.Transparent,
    inverseSurface = ElementDarkOnSurface,
    inverseOnSurface = ElementDarkBackground,
    inversePrimary = MatrixGreenDark,
    outline = ElementDarkOutline,
    outlineVariant = ElementDarkOutlineVariant,
    error = ElementDarkError,
    onError = MatrixBlack,
    errorContainer = ElementDarkErrorContainer,
    onErrorContainer = ElementDarkOnSurface,
    scrim = Color(0xFF000000)
)

private val LightColorScheme = lightColorScheme(
    primary = ElementLightPrimary,
    onPrimary = Color.White,
    primaryContainer = ElementLightPrimaryContainer,
    onPrimaryContainer = Color(0xFF002117),
    secondary = Color(0xFF5A655F),
    onSecondary = Color.White,
    secondaryContainer = ElementLightSecondaryContainer,
    onSecondaryContainer = ElementLightOnSurface,
    tertiary = Color(0xFF8A4A62),
    background = ElementLightBackground,
    onBackground = ElementLightOnSurface,
    surface = ElementLightBackground,
    onSurface = ElementLightOnSurface,
    surfaceVariant = ElementLightSurface,
    onSurfaceVariant = ElementLightOnSurfaceVariant,
    surfaceContainerLowest = ElementLightSurfaceLowest,
    surfaceContainerLow = ElementLightSurfaceLow,
    surfaceContainer = ElementLightSurface,
    surfaceContainerHigh = ElementLightSurfaceHigh,
    surfaceContainerHighest = ElementLightSurfaceHighest,
    surfaceTint = Color.Transparent,
    inverseSurface = ElementLightOnSurface,
    inverseOnSurface = ElementLightBackground,
    inversePrimary = MatrixGreen,
    outline = ElementLightOutline,
    outlineVariant = ElementLightOutlineVariant,
    error = ElementLightError,
    onError = Color.White,
    errorContainer = ElementLightErrorContainer,
    onErrorContainer = Color(0xFF4A0010),
    scrim = Color(0xFF000000)
)

// Telegram-style rounded scale: pill inputs, 14dp message bubbles, soft cards.
private val ElementShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),   // message bubbles
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun MatrixMessengerTheme(
    themeMode: ThemeMode? = null,
    content: @Composable () -> Unit
) {
    val mode = themeMode ?: ThemeManager.mode.collectAsState().value
    val palette = ThemeManager.palette.collectAsState().value
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val base = if (dark) DarkColorScheme else LightColorScheme
    val colorScheme = if (palette == ThemePalette.DEFAULT) base else run {
        val c = palette.colors(dark)
        base.copy(
            primary = c.primary,
            onPrimary = c.onPrimary,
            primaryContainer = c.primary,
            onPrimaryContainer = c.onPrimary,
            secondary = c.secondary,
            tertiary = c.tertiary,
            background = c.background,
            onBackground = c.onBackground,
            surface = c.background,
            onSurface = c.onBackground,
            surfaceContainerLowest = c.surfaceLow,
            surfaceContainerLow = c.surfaceLow,
            surfaceContainer = c.surface,
            surfaceContainerHigh = c.surfaceHigh,
            surfaceContainerHighest = c.surfaceHigh,
            surfaceVariant = c.surfaceVariant,
            onSurfaceVariant = c.onSurfaceVariant,
            outline = c.outline,
            surfaceTint = Color.Transparent
        )
    }
    val fontScale = com.matrix.messenger.ui.chat.ChatDisplayManager.fontSize.collectAsState().value.scale
    // Telegram palettes swap in dedicated message-bubble tokens; other palettes
    // keep the base Element-style bubbles from the Material color scheme.
    val bubbleColors = if (palette == ThemePalette.TELEGRAM || palette == ThemePalette.TELEGRAM_AMOLED) {
        telegramBubbleColors(dark)
    } else null
    val animatedScheme = animateSchemeColors(colorScheme)
    CompositionLocalProvider(LocalBubbleColors provides bubbleColors) {
        MaterialTheme(
            colorScheme = animatedScheme,
            typography = appTypography().scaled(fontScale),
            shapes = ElementShapes,
            content = content
        )
    }
}

/**
 * Smooth 250ms cross-fade of the key scheme colors when the theme mode or
 * palette changes (Telegram switches its dark mode with a soft fade).
 */
@Composable
private fun animateSchemeColors(scheme: ColorScheme): ColorScheme {
    val spec = tween<Color>(250)
    fun c(color: Color): Color {
        val state by animateColorAsState(color, spec)
        return state
    }
    return scheme.copy(
        primary = c(scheme.primary),
        onPrimary = c(scheme.onPrimary),
        primaryContainer = c(scheme.primaryContainer),
        onPrimaryContainer = c(scheme.onPrimaryContainer),
        secondary = c(scheme.secondary),
        secondaryContainer = c(scheme.secondaryContainer),
        tertiary = c(scheme.tertiary),
        background = c(scheme.background),
        onBackground = c(scheme.onBackground),
        surface = c(scheme.surface),
        onSurface = c(scheme.onSurface),
        surfaceVariant = c(scheme.surfaceVariant),
        onSurfaceVariant = c(scheme.onSurfaceVariant),
        surfaceContainerLowest = c(scheme.surfaceContainerLowest),
        surfaceContainerLow = c(scheme.surfaceContainerLow),
        surfaceContainer = c(scheme.surfaceContainer),
        surfaceContainerHigh = c(scheme.surfaceContainerHigh),
        surfaceContainerHighest = c(scheme.surfaceContainerHighest),
        outline = c(scheme.outline),
        outlineVariant = c(scheme.outlineVariant),
        error = c(scheme.error),
        errorContainer = c(scheme.errorContainer)
    )
}
