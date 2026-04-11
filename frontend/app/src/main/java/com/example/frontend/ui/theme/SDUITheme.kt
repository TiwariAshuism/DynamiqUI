package com.example.frontend.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import com.example.sdui.models.ThemeData

val LocalSDUITheme = compositionLocalOf<ThemeData?> { null }

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFFE50914),
    onPrimary = Color.White,
    secondary = Color(0xFFB81D24),
    onSecondary = Color.White,
    background = Color(0xFF131313),
    onBackground = Color(0xFFE2E2E2),
    surface = Color(0xFF131313),
    onSurface = Color(0xFFE2E2E2),
    surfaceVariant = Color(0xFF353535),
    onSurfaceVariant = Color(0xFFE9BCB6),
    surfaceContainerLow = Color(0xFF1B1B1B),
    surfaceContainerHigh = Color(0xFF2A2A2A),
    primaryContainer = Color(0xFFE50914),
)

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFFE50914),
    onPrimary = Color.White,
    secondary = Color(0xFFB81D24),
    onSecondary = Color.White,
    background = Color(0xFFFAFAFA),
    onBackground = Color(0xFF141414),
    surface = Color.White,
    onSurface = Color(0xFF141414),
    surfaceVariant = Color(0xFFF0F0F0),
    onSurfaceVariant = Color(0xFF6B6B6B),
    primaryContainer = Color(0xFFE50914),
)

// Helper to parse hex safely
fun safeParseColor(hex: String?): Color? {
    if (hex.isNullOrBlank()) return null
    return try {
        Color(android.graphics.Color.parseColor(hex))
    } catch (e: Exception) {
        null
    }
}

@Composable
fun SDUITheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    themeData: ThemeData? = null,
    content: @Composable () -> Unit,
) {
    val baseColorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    // Override base schema with incoming dynamic theme data
    val colorScheme = baseColorScheme.copy(
        primary = safeParseColor(themeData?.primary) ?: baseColorScheme.primary,
        onPrimary = safeParseColor(themeData?.onPrimary) ?: baseColorScheme.onPrimary,
        background = safeParseColor(themeData?.background) ?: baseColorScheme.background,
        onBackground = safeParseColor(themeData?.onSurface) ?: baseColorScheme.onBackground,
        surface = safeParseColor(themeData?.surface) ?: baseColorScheme.surface,
        onSurface = safeParseColor(themeData?.onSurface) ?: baseColorScheme.onSurface,
        surfaceVariant = safeParseColor(themeData?.surfaceVariant)
            ?: baseColorScheme.surfaceVariant,
        onSurfaceVariant = safeParseColor(themeData?.onSurfaceVariant)
            ?: baseColorScheme.onSurfaceVariant,
        surfaceContainerLowest = safeParseColor(themeData?.surfaceContainerLowest)
            ?: baseColorScheme.surfaceContainerLowest,
        surfaceContainerLow = safeParseColor(themeData?.surfaceContainerLow)
            ?: baseColorScheme.surfaceContainerLow,
        surfaceContainerHigh = safeParseColor(themeData?.surfaceContainerHigh)
            ?: baseColorScheme.surfaceContainerHigh,
        surfaceContainerHighest = safeParseColor(themeData?.surfaceContainerHighest)
            ?: baseColorScheme.surfaceContainerHighest,
        primaryContainer = safeParseColor(themeData?.primaryContainer)
            ?: baseColorScheme.primaryContainer,
        onPrimaryContainer = safeParseColor(themeData?.onPrimaryContainer)
            ?: baseColorScheme.onPrimaryContainer,
        outlineVariant = safeParseColor(themeData?.outlineVariant)
            ?: baseColorScheme.outlineVariant,
    )

    CompositionLocalProvider(LocalSDUITheme provides themeData) {
        MaterialTheme(
            colorScheme = colorScheme,
            content = content,
        )
    }
}
