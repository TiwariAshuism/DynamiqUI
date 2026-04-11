package com.example.sdui.designsystem.models

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// ─────────────────────────────────────────────
// UPDATED SCREEN RESPONSE V2
// ─────────────────────────────────────────────

@Serializable
data class ScreenResponseV2(
    @SerialName("schema_version") val schemaVersion: String,
    @SerialName("request_id") val requestId: String,
    @SerialName("screen_id") val screenId: String,
    @SerialName("ttl_seconds") val ttlSeconds: Int,
    val metadata: com.example.sdui.models.ScreenMetadata,
    @SerialName("design_system") val designSystem: DesignSystem,
    val screen: com.example.sdui.models.UIComponent,
    val navbar: NavbarConfig? = null,
)

// ─────────────────────────────────────────────
// DESIGN SYSTEM ROOT
// ─────────────────────────────────────────────

@Serializable
data class DesignSystem(
    val version: String,
    val mode: String = "dark", // "light" | "dark"
    val colors: ColorTokens,
    val typography: TypographyTokens,
    val spacing: SpacingTokens,
    val radius: RadiusTokens,
    val elevation: ElevationTokens,
    val components: ComponentTokens,
)

// ─────────────────────────────────────────────
// COLOR TOKENS
// ─────────────────────────────────────────────

@Serializable
data class ColorTokens(
    val primary: String = "#E50914",
    @SerialName("primary_variant") val primaryVariant: String = "#B81D24",
    @SerialName("on_primary") val onPrimary: String = "#FFFFFF",
    val secondary: String = "#FFFFFF",
    @SerialName("on_secondary") val onSecondary: String = "#000000",
    val background: String = "#141414",
    val surface: String = "#1F1F1F",
    @SerialName("surface_alt") val surfaceAlt: String = "#2D2D2D",
    @SerialName("on_background") val onBackground: String = "#E5E5E5",
    @SerialName("on_surface") val onSurface: String = "#E5E5E5",
    @SerialName("on_surface_muted") val onSurfaceMuted: String = "#9A9A9A",
    val error: String = "#CF6679",
    @SerialName("on_error") val onError: String = "#FFFFFF",
    val success: String = "#46D369",
    val warning: String = "#F5A623",
    @SerialName("match_score") val matchScore: String = "#46D369",
    val progress: String = "#E50914",
    val overlay: String = "rgba(0,0,0,0.85)",
    val shimmer: String = "#2D2D2D",
    @SerialName("navbar_background") val navbarBackground: String = "#000000",
    @SerialName("navbar_active") val navbarActive: String = "#FFFFFF",
    @SerialName("navbar_inactive") val navbarInactive: String = "#6B6B6B",
    @SerialName("navbar_badge") val navbarBadge: String = "#E50914",
)

// ─────────────────────────────────────────────
// TYPOGRAPHY TOKENS
// ─────────────────────────────────────────────

@Serializable
data class TypographyTokens(
    @SerialName("font_family_sans") val fontFamilySans: String = "Roboto",
    @SerialName("font_family_serif") val fontFamilySerif: String = "Georgia",
    @SerialName("font_family_mono") val fontFamilyMono: String = "Roboto Mono",
    val styles: Map<String, TextStyleToken> = emptyMap(),
)

@Serializable
data class TextStyleToken(
    @SerialName("font_family") val fontFamily: String? = null,
    @SerialName("font_size") val fontSize: Float = 14f,
    @SerialName("font_weight") val fontWeight: Int = 400,
    @SerialName("line_height") val lineHeight: Float = 0f, // 0 = auto
    @SerialName("letter_spacing") val letterSpacing: Float = 0f,
    @SerialName("all_caps") val allCaps: Boolean = false,
)

// ─────────────────────────────────────────────
// SPACING TOKENS
// ─────────────────────────────────────────────

@Serializable
data class SpacingTokens(
    val xs: Float = 4f,
    val sm: Float = 8f,
    val md: Float = 16f,
    val lg: Float = 24f,
    val xl: Float = 32f,
    val xxl: Float = 48f,
    @SerialName("card_padding_h") val cardPaddingH: Float = 8f,
    @SerialName("card_padding_v") val cardPaddingV: Float = 8f,
    @SerialName("section_padding_h") val sectionPaddingH: Float = 16f,
    @SerialName("section_header_v") val sectionHeaderV: Float = 12f,
    @SerialName("item_gap") val itemGap: Float = 8f,
)

// ─────────────────────────────────────────────
// RADIUS TOKENS
// ─────────────────────────────────────────────

@Serializable
data class RadiusTokens(
    val none: Float = 0f,
    val sm: Float = 4f,
    val md: Float = 8f,
    val lg: Float = 12f,
    val xl: Float = 16f,
    val full: Float = 999f,
    val card: Float = 8f,
    val button: Float = 4f,
    val badge: Float = 999f,
    val avatar: Float = 999f,
    val chip: Float = 999f,
)

// ─────────────────────────────────────────────
// ELEVATION TOKENS
// ─────────────────────────────────────────────

@Serializable
data class ElevationTokens(
    val flat: Float = 0f,
    val low: Float = 2f,
    val mid: Float = 4f,
    val high: Float = 8f,
    val modal: Float = 16f,
    val card: Float = 4f,
    val navbar: Float = 8f,
    @SerialName("top_bar") val topBar: Float = 0f,
    val dialog: Float = 16f,
)

// ─────────────────────────────────────────────
// COMPONENT TOKENS
// ─────────────────────────────────────────────

@Serializable
data class ComponentTokens(
    val button: ButtonTokens = ButtonTokens(),
    val card: CardTokens = CardTokens(),
    val badge: BadgeTokens = BadgeTokens(),
    val input: InputTokens = InputTokens(),
    val chip: ChipTokens = ChipTokens(),
    val divider: DividerTokens = DividerTokens(),
)

@Serializable
data class ButtonTokens(
    @SerialName("primary_background") val primaryBackground: String = "#E50914",
    @SerialName("primary_foreground") val primaryForeground: String = "#FFFFFF",
    @SerialName("primary_border") val primaryBorder: String? = null,
    @SerialName("secondary_background") val secondaryBackground: String = "transparent",
    @SerialName("secondary_foreground") val secondaryForeground: String = "#FFFFFF",
    @SerialName("secondary_border") val secondaryBorder: String = "#FFFFFF",
    @SerialName("ghost_background") val ghostBackground: String = "transparent",
    @SerialName("ghost_foreground") val ghostForeground: String = "#FFFFFF",
    @SerialName("ghost_border") val ghostBorder: String = "transparent",
    @SerialName("text_foreground") val textForeground: String = "#FFFFFF",
    val height: Float = 48f,
    @SerialName("padding_h") val paddingH: Float = 24f,
    @SerialName("font_style") val fontStyle: String = "label",
    val radius: Float = 4f,
    @SerialName("disabled_alpha") val disabledAlpha: Float = 0.38f,
    @SerialName("ripple_color") val rippleColor: String = "rgba(255,255,255,0.12)",
)

@Serializable
data class CardTokens(
    val background: String = "#1F1F1F",
    val border: String? = null,
    @SerialName("border_width") val borderWidth: Float = 0f,
    val radius: Float = 8f,
    val elevation: Float = 4f,
    @SerialName("padding_h") val paddingH: Float = 0f,
    @SerialName("padding_v") val paddingV: Float = 0f,
    @SerialName("portrait_width") val portraitWidth: Float = 120f,
    @SerialName("landscape_width") val landscapeWidth: Float = 240f,
)

@Serializable
data class BadgeTokens(
    val background: String = "#E50914",
    val foreground: String = "#FFFFFF",
    val radius: Float = 999f,
    @SerialName("font_style") val fontStyle: String = "badge",
)

@Serializable
data class InputTokens(
    val background: String = "#2D2D2D",
    val foreground: String = "#E5E5E5",
    @SerialName("placeholder_color") val placeholderColor: String = "#6B6B6B",
    @SerialName("border_color") val borderColor: String = "#4A4A4A",
    @SerialName("focused_border") val focusedBorder: String = "#FFFFFF",
    val radius: Float = 8f,
)

@Serializable
data class ChipTokens(
    val background: String = "transparent",
    val foreground: String = "#9A9A9A",
    @SerialName("selected_background") val selectedBackground: String = "#FFFFFF",
    @SerialName("selected_foreground") val selectedForeground: String = "#000000",
    val border: String = "#4A4A4A",
    val radius: Float = 999f,
    @SerialName("padding_h") val paddingH: Float = 12f,
    @SerialName("font_style") val fontStyle: String = "caption",
)

@Serializable
data class DividerTokens(
    val color: String = "#2D2D2D",
    val thickness: Float = 0.5f,
)

// ─────────────────────────────────────────────
// NAVBAR CONFIG
// ─────────────────────────────────────────────

@Serializable
data class NavbarConfig(
    @SerialName("bottom_nav") val bottomNav: BottomNavConfig? = null,
    @SerialName("top_bar") val topBar: TopBarConfig? = null,
)

@Serializable
data class BottomNavConfig(
    val items: List<NavItem> = emptyList(),
    @SerialName("show_labels") val showLabels: Boolean = true,
    @SerialName("label_style") val labelStyle: String = "badge",
    @SerialName("indicator_style") val indicatorStyle: String = "pill", // pill|dot|underline|none
    val background: String? = null,
    @SerialName("active_color") val activeColor: String? = null,
    @SerialName("inactive_color") val inactiveColor: String? = null,
)

@Serializable
data class NavItem(
    val id: String,
    val label: String,
    val icon: NavIcon,
    @SerialName("active_icon") val activeIcon: NavIcon,
    val route: String,
    val action: com.example.sdui.models.UIAction,
    val badge: NavBadge? = null,
)

@Serializable
data class NavIcon(
    val type: String = "material", // "material" | "url" | "vector"
    val value: String,
)

@Serializable
data class NavBadge(
    val text: String = "",
    val visible: Boolean = false,
)

@Serializable
data class TopBarConfig(
    @SerialName("title_component") val titleComponent: com.example.sdui.models.UIComponent? = null,
    val actions: List<TopBarAction> = emptyList(),
    @SerialName("show_back") val showBack: Boolean = false,
    val transparent: Boolean = false,
    val elevation: Float = 0f,
    val background: String? = null,
)

@Serializable
data class TopBarAction(
    val id: String,
    val icon: NavIcon,
    val label: String,
    val action: com.example.sdui.models.UIAction,
    val badge: NavBadge? = null,
)
