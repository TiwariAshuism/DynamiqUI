package com.example.sdui.designsystem

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.googlefonts.Font
import androidx.compose.ui.text.googlefonts.GoogleFont
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.sdui.designsystem.models.ColorTokens
import com.example.sdui.designsystem.models.ComponentTokens
import com.example.sdui.designsystem.models.DesignSystem
import com.example.sdui.designsystem.models.ElevationTokens
import com.example.sdui.designsystem.models.NavbarConfig
import com.example.sdui.designsystem.models.RadiusTokens
import com.example.sdui.designsystem.models.SpacingTokens
import com.example.sdui.designsystem.models.TypographyTokens
import android.graphics.Color as AndroidColor

// ─────────────────────────────────────────────
// GOOGLE FONTS PROVIDER
// ─────────────────────────────────────────────

@OptIn(ExperimentalTextApi::class)
private val googleFontsProvider = GoogleFont.Provider(
    providerAuthority = "com.google.android.gms.fonts",
    providerPackage = "com.google.android.gms",
    certificates = com.example.frontend.R.array.com_google_android_gms_fonts_certs,
)

@OptIn(ExperimentalTextApi::class)
val BeVietnamProFamily = FontFamily(
    Font(GoogleFont("Be Vietnam Pro"), googleFontsProvider, weight = FontWeight.Normal),
    Font(GoogleFont("Be Vietnam Pro"), googleFontsProvider, weight = FontWeight.Medium),
    Font(GoogleFont("Be Vietnam Pro"), googleFontsProvider, weight = FontWeight.Bold),
    Font(GoogleFont("Be Vietnam Pro"), googleFontsProvider, weight = FontWeight.ExtraBold),
    Font(GoogleFont("Be Vietnam Pro"), googleFontsProvider, weight = FontWeight.Black),
)

@OptIn(ExperimentalTextApi::class)
val InterFamily = FontFamily(
    Font(GoogleFont("Inter"), googleFontsProvider, weight = FontWeight.Normal),
    Font(GoogleFont("Inter"), googleFontsProvider, weight = FontWeight.Medium),
    Font(GoogleFont("Inter"), googleFontsProvider, weight = FontWeight.SemiBold),
    Font(GoogleFont("Inter"), googleFontsProvider, weight = FontWeight.Bold),
)

// ─────────────────────────────────────────────
// COMPOSITION LOCALS
// ─────────────────────────────────────────────

/**
 * LocalDesignTokens provides the full raw token set down the Compose tree.
 * Components that need something beyond MaterialTheme (e.g., shimmer color,
 * card portrait width, chip selected color) read from this local.
 */
val LocalDesignTokens = compositionLocalOf<DesignSystem?> { null }

/**
 * LocalNavbarConfig provides the server-driven navbar config.
 */
val LocalNavbarConfig = compositionLocalOf<NavbarConfig?> { null }

// ─────────────────────────────────────────────
// RESOLVED TOKENS (compiled from raw tokens for fast access)
// ─────────────────────────────────────────────

/**
 * ResolvedTokens pre-computes the Compose types (Color, Dp, TextStyle)
 * from the raw token strings/floats once, rather than on every recomposition.
 *
 * Access via: val tokens = LocalDesignTokens.current?.resolve() ?: ResolvedTokens.defaults()
 */
@Immutable
data class ResolvedTokens(
    // Colors
    val primary: Color,
    val primaryVariant: Color,
    val onPrimary: Color,
    val background: Color,
    val surface: Color,
    val surfaceAlt: Color,
    val onBackground: Color,
    val onSurface: Color,
    val onSurfaceMuted: Color,
    val error: Color,
    val success: Color,
    val warning: Color,
    val matchScore: Color,
    val progress: Color,
    val shimmer: Color,
    val navbarBackground: Color,
    val navbarActive: Color,
    val navbarInactive: Color,
    val navbarBadge: Color,

    // Spacing
    val spacingXs: Dp,
    val spacingSm: Dp,
    val spacingMd: Dp,
    val spacingLg: Dp,
    val spacingXl: Dp,
    val spacingXxl: Dp,
    val cardPaddingH: Dp,
    val cardPaddingV: Dp,
    val sectionPaddingH: Dp,
    val sectionHeaderV: Dp,
    val itemGap: Dp,

    // Radius
    val radiusSm: Dp,
    val radiusMd: Dp,
    val radiusLg: Dp,
    val radiusXl: Dp,
    val radiusFull: Dp,
    val radiusCard: Dp,
    val radiusButton: Dp,
    val radiusBadge: Dp,
    val radiusChip: Dp,

    // Elevation
    val elevationCard: Dp,
    val elevationNavbar: Dp,
    val elevationTopBar: Dp,

    // Text styles (compiled from typography tokens)
    val textStyles: Map<String, TextStyle>,

    // Button tokens
    val buttonPrimaryBg: Color,
    val buttonPrimaryFg: Color,
    val buttonSecondaryBg: Color,
    val buttonSecondaryFg: Color,
    val buttonSecondaryBorder: Color,
    val buttonGhostFg: Color,
    val buttonTextFg: Color,
    val buttonHeight: Dp,
    val buttonPaddingH: Dp,
    val buttonRadius: Dp,
    val buttonDisabledAlpha: Float,

    // Card tokens
    val cardBackground: Color,
    val cardRadius: Dp,
    val cardElevation: Dp,
    val cardPortraitWidth: Dp,
    val cardLandscapeWidth: Dp,

    // Chip tokens
    val chipBackground: Color,
    val chipForeground: Color,
    val chipSelectedBackground: Color,
    val chipSelectedForeground: Color,
    val chipBorder: Color,
    val chipRadius: Dp,
    val chipPaddingH: Dp,

    // Badge tokens
    val badgeBackground: Color,
    val badgeForeground: Color,

    // Divider tokens
    val dividerColor: Color,
    val dividerThickness: Dp,
) {
    companion object {
        fun defaults() = DesignSystem(
            version = "default",
            mode = "dark",
            colors = ColorTokens(),
            typography = TypographyTokens(),
            spacing = SpacingTokens(),
            radius = RadiusTokens(),
            elevation = ElevationTokens(),
            components = ComponentTokens(),
        ).resolve()
    }
}

// ─────────────────────────────────────────────
// TOKEN RESOLUTION
// ─────────────────────────────────────────────

fun DesignSystem.resolve(): ResolvedTokens {
    val c = colors
    val s = spacing
    val r = radius
    val e = elevation
    val b = components.button
    val card = components.card
    val chip = components.chip
    val badge = components.badge
    val div = components.divider

    return ResolvedTokens(
        primary = c.primary.toColor(),
        primaryVariant = c.primaryVariant.toColor(),
        onPrimary = c.onPrimary.toColor(),
        background = c.background.toColor(),
        surface = c.surface.toColor(),
        surfaceAlt = c.surfaceAlt.toColor(),
        onBackground = c.onBackground.toColor(),
        onSurface = c.onSurface.toColor(),
        onSurfaceMuted = c.onSurfaceMuted.toColor(),
        error = c.error.toColor(),
        success = c.success.toColor(),
        warning = c.warning.toColor(),
        matchScore = c.matchScore.toColor(),
        progress = c.progress.toColor(),
        shimmer = c.shimmer.toColor(),
        navbarBackground = c.navbarBackground.toColor(),
        navbarActive = c.navbarActive.toColor(),
        navbarInactive = c.navbarInactive.toColor(),
        navbarBadge = c.navbarBadge.toColor(),

        spacingXs = s.xs.dp,
        spacingSm = s.sm.dp,
        spacingMd = s.md.dp,
        spacingLg = s.lg.dp,
        spacingXl = s.xl.dp,
        spacingXxl = s.xxl.dp,
        cardPaddingH = s.cardPaddingH.dp,
        cardPaddingV = s.cardPaddingV.dp,
        sectionPaddingH = s.sectionPaddingH.dp,
        sectionHeaderV = s.sectionHeaderV.dp,
        itemGap = s.itemGap.dp,

        radiusSm = r.sm.dp,
        radiusMd = r.md.dp,
        radiusLg = r.lg.dp,
        radiusXl = r.xl.dp,
        radiusFull = r.full.dp,
        radiusCard = r.card.dp,
        radiusButton = r.button.dp,
        radiusBadge = r.badge.dp,
        radiusChip = r.chip.dp,

        elevationCard = e.card.dp,
        elevationNavbar = e.navbar.dp,
        elevationTopBar = e.topBar.dp,

        textStyles = typography.buildTextStyles(),

        buttonPrimaryBg = b.primaryBackground.toColor(),
        buttonPrimaryFg = b.primaryForeground.toColor(),
        buttonSecondaryBg = b.secondaryBackground.toColorOrTransparent(),
        buttonSecondaryFg = b.secondaryForeground.toColor(),
        buttonSecondaryBorder = b.secondaryBorder.toColor(),
        buttonGhostFg = b.ghostForeground.toColor(),
        buttonTextFg = b.textForeground.toColor(),
        buttonHeight = b.height.dp,
        buttonPaddingH = b.paddingH.dp,
        buttonRadius = b.radius.dp,
        buttonDisabledAlpha = b.disabledAlpha,

        cardBackground = card.background.toColor(),
        cardRadius = card.radius.dp,
        cardElevation = card.elevation.dp,
        cardPortraitWidth = card.portraitWidth.dp,
        cardLandscapeWidth = card.landscapeWidth.dp,

        chipBackground = chip.background.toColorOrTransparent(),
        chipForeground = chip.foreground.toColor(),
        chipSelectedBackground = chip.selectedBackground.toColor(),
        chipSelectedForeground = chip.selectedForeground.toColor(),
        chipBorder = chip.border.toColor(),
        chipRadius = chip.radius.dp,
        chipPaddingH = chip.paddingH.dp,

        badgeBackground = badge.background.toColor(),
        badgeForeground = badge.foreground.toColor(),

        dividerColor = div.color.toColor(),
        dividerThickness = div.thickness.dp,
    )
}

private fun TypographyTokens.buildTextStyles(): Map<String, TextStyle> {
    return styles.mapValues { (_, token) ->
        val family = when {
            token.fontFamily?.contains("Be Vietnam") == true -> BeVietnamProFamily
            token.fontFamily?.contains("Inter") == true -> InterFamily
            fontFamilySans.contains("Be Vietnam") -> BeVietnamProFamily
            else -> InterFamily
        }
        TextStyle(
            fontFamily = family,
            fontSize = token.fontSize.sp,
            fontWeight = FontWeight(token.fontWeight),
            lineHeight = if (token.lineHeight > 0) token.lineHeight.sp else (token.fontSize * 1.4f).sp,
            letterSpacing = token.letterSpacing.sp,
        )
    }
}

// ─────────────────────────────────────────────
// SERVER-DRIVEN THEME PROVIDER
// ─────────────────────────────────────────────

/**
 * ServerDrivenThemeProvider is the root of the SDUI rendering tree.
 * It converts the server's DesignSystem tokens into MaterialTheme,
 * and makes ResolvedTokens available via LocalDesignTokens.
 *
 * Usage:
 *   ServerDrivenThemeProvider(designSystem = response.designSystem, navbar = response.navbar) {
 *       SDUIRenderer(component = response.screen, ...)
 *   }
 */
@Composable
fun ServerDrivenThemeProvider(
    designSystem: DesignSystem,
    navbar: NavbarConfig? = null,
    content: @Composable () -> Unit,
) {
    val tokens = designSystem.resolve()
    val colorScheme = designSystem.toColorScheme(tokens)
    val typography = designSystem.toTypography(tokens)
    val shapes = designSystem.toShapes(tokens)

    CompositionLocalProvider(
        LocalDesignTokens provides designSystem,
        LocalNavbarConfig provides navbar,
        LocalResolvedTokens provides tokens,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            shapes = shapes,
            content = content,
        )
    }
}

/**
 * LocalResolvedTokens provides pre-compiled Compose types for fast access.
 * Prefer this over reading LocalDesignTokens and calling .resolve() inline.
 */
val LocalResolvedTokens = compositionLocalOf { ResolvedTokens.defaults() }

// ─────────────────────────────────────────────
// MATERIALTHEM CONVERSION
// ─────────────────────────────────────────────

private fun DesignSystem.toColorScheme(t: ResolvedTokens): ColorScheme {
    return if (mode == "light") {
        lightColorScheme(
            primary = t.primary,
            onPrimary = t.onPrimary,
            secondary = t.primary,
            onSecondary = t.onPrimary,
            background = t.background,
            onBackground = t.onBackground,
            surface = t.surface,
            onSurface = t.onSurface,
            surfaceVariant = t.surfaceAlt,
            onSurfaceVariant = t.onSurfaceMuted,
            error = t.error,
            onError = Color.White,
        )
    } else {
        darkColorScheme(
            primary = t.primary,
            onPrimary = t.onPrimary,
            secondary = t.primary,
            onSecondary = t.onPrimary,
            background = t.background,
            onBackground = t.onBackground,
            surface = t.surface,
            onSurface = t.onSurface,
            surfaceVariant = t.surfaceAlt,
            onSurfaceVariant = t.onSurfaceMuted,
            error = t.error,
            onError = Color.White,
        )
    }
}

private fun DesignSystem.toTypography(t: ResolvedTokens): Typography {
    fun style(key: String) = t.textStyles[key] ?: TextStyle()
    return Typography(
        displayLarge = style("heading1"),
        displayMedium = style("heading1"),
        headlineLarge = style("heading1"),
        headlineMedium = style("heading2"),
        headlineSmall = style("heading3"),
        bodyLarge = style("body"),
        bodyMedium = style("body"),
        bodySmall = style("bodySmall"),
        labelLarge = style("label"),
        labelMedium = style("label"),
        labelSmall = style("caption"),
    )
}

private fun DesignSystem.toShapes(t: ResolvedTokens): Shapes {
    return Shapes(
        extraSmall = RoundedCornerShape(t.radiusSm),
        small = RoundedCornerShape(t.radiusMd),
        medium = RoundedCornerShape(t.radiusLg),
        large = RoundedCornerShape(t.radiusXl),
        extraLarge = RoundedCornerShape(t.radiusFull),
    )
}

// ─────────────────────────────────────────────
// COLOR PARSING
// ─────────────────────────────────────────────

private fun String.toColor(): Color {
    return runCatching {
        val hex = trim()
        when {
            hex.startsWith("#") -> Color(AndroidColor.parseColor(hex))
            hex.startsWith("rgba") -> parseRgba(hex)
            hex == "transparent" -> Color.Transparent
            else -> Color.Unspecified
        }
    }.getOrDefault(Color.Unspecified)
}

private fun String.toColorOrTransparent(): Color {
    return if (trim() == "transparent") Color.Transparent else toColor()
}

private fun parseRgba(rgba: String): Color {
    // "rgba(0,0,0,0.85)" → Color(r, g, b, a)
    val values = rgba.removePrefix("rgba(").removeSuffix(")")
        .split(",").map { it.trim() }
    if (values.size != 4) return Color.Transparent
    return Color(
        red = values[0].toInt() / 255f,
        green = values[1].toInt() / 255f,
        blue = values[2].toInt() / 255f,
        alpha = values[3].toFloat(),
    )
}
