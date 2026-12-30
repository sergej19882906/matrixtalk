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
    // The bubbles join the same 250ms cross-fade as the scheme colors.
    val bubbleSpec = tween<Color>(250)
    val bubbleOut by animateColorAsState(bubbleColors?.outgoing ?: Color.Transparent, bubbleSpec)
    val bubbleOnOut by animateColorAsState(bubbleColors?.onOutgoing ?: Color.Transparent, bubbleSpec)
    val bubbleOutMeta by animateColorAsState(bubbleColors?.outgoingMeta ?: Color.Transparent, bubbleSpec)
    val bubbleIn by animateColorAsState(bubbleColors?.incoming ?: Color.Transparent, bubbleSpec)
    val bubbleOnIn by animateColorAsState(bubbleColors?.onIncoming ?: Color.Transparent, bubbleSpec)
    val bubbleInMeta by animateColorAsState(bubbleColors?.incomingMeta ?: Color.Transparent, bubbleSpec)
    val bubbleQuoteMine by animateColorAsState(bubbleColors?.replyQuoteMine ?: Color.Transparent, bubbleSpec)
    val bubbleQuoteOther by animateColorAsState(bubbleColors?.replyQuoteOther ?: Color.Transparent, bubbleSpec)
    val animatedBubbles = if (bubbleColors != null) BubbleColors(
        outgoing = bubbleOut,
        onOutgoing = bubbleOnOut,
        outgoingMeta = bubbleOutMeta,
        incoming = bubbleIn,
        onIncoming = bubbleOnIn,
        incomingMeta = bubbleInMeta,
        replyQuoteMine = bubbleQuoteMine,
        replyQuoteOther = bubbleQuoteOther
    ) else null
    val animatedScheme = animateSchemeColors(colorScheme)
    CompositionLocalProvider(LocalBubbleColors provides animatedBubbles) {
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
    val primary by animateColorAsState(scheme.primary, spec)
    val onPrimary by animateColorAsState(scheme.onPrimary, spec)
    val primaryContainer by animateColorAsState(scheme.primaryContainer, spec)
    val onPrimaryContainer by animateColorAsState(scheme.onPrimaryContainer, spec)
    val secondary by animateColorAsState(scheme.secondary, spec)
    val secondaryContainer by animateColorAsState(scheme.secondaryContainer, spec)
    val tertiary by animateColorAsState(scheme.tertiary, spec)
    val background by animateColorAsState(scheme.background, spec)
    val onBackground by animateColorAsState(scheme.onBackground, spec)
    val surface by animateColorAsState(scheme.surface, spec)
    val onSurface by animateColorAsState(scheme.onSurface, spec)
    val surfaceVariant by animateColorAsState(scheme.surfaceVariant, spec)
    val onSurfaceVariant by animateColorAsState(scheme.onSurfaceVariant, spec)
    val surfaceContainerLowest by animateColorAsState(scheme.surfaceContainerLowest, spec)
    val surfaceContainerLow by animateColorAsState(scheme.surfaceContainerLow, spec)
    val surfaceContainer by animateColorAsState(scheme.surfaceContainer, spec)
    val surfaceContainerHigh by animateColorAsState(scheme.surfaceContainerHigh, spec)
    val surfaceContainerHighest by animateColorAsState(scheme.surfaceContainerHighest, spec)
    val outline by animateColorAsState(scheme.outline, spec)
    val outlineVariant by animateColorAsState(scheme.outlineVariant, spec)
    val error by animateColorAsState(scheme.error, spec)
    val errorContainer by animateColorAsState(scheme.errorContainer, spec)
    return scheme.copy(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        secondary = secondary,
        secondaryContainer = secondaryContainer,
        tertiary = tertiary,
        background = background,
        onBackground = onBackground,
        surface = surface,
        onSurface = onSurface,
        surfaceVariant = surfaceVariant,
        onSurfaceVariant = onSurfaceVariant,
        surfaceContainerLowest = surfaceContainerLowest,
        surfaceContainerLow = surfaceContainerLow,
        surfaceContainer = surfaceContainer,
        surfaceContainerHigh = surfaceContainerHigh,
        surfaceContainerHighest = surfaceContainerHighest,
        outline = outline,
        outlineVariant = outlineVariant,
        error = error,
        errorContainer = errorContainer
    )
}
