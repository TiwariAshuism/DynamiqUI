package com.example.sdui.models

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNames
import kotlinx.serialization.json.JsonObject

// ─────────────────────────────────────────────
// SCREEN ENVELOPE
// ─────────────────────────────────────────────

@Serializable
data class ScreenResponse(
    @SerialName("schema_version") val schemaVersion: String,
    @SerialName("request_id") val requestId: String,
    @SerialName("screen_id") val screenId: String,
    @SerialName("ttl_seconds") val ttlSeconds: Int,
    val metadata: ScreenMetadata,
    val screen: UIComponent,
    /** Present on BFF v2 / cinema responses; optional on legacy v1. */
    @SerialName("design_system") val designSystem: com.example.sdui.designsystem.models.DesignSystem? = null,
    val navbar: com.example.sdui.designsystem.models.NavbarConfig? = null,
)

@Serializable
data class ScreenMetadata(
    @SerialName("user_id") val userId: String,
    @SerialName("ab_experiment") val abExperiment: String? = null,
    @SerialName("generated_at") val generatedAt: String,
    @SerialName("cache_key") val cacheKey: String? = null,
)

// ─────────────────────────────────────────────
// UNIVERSAL UI COMPONENT
// ─────────────────────────────────────────────

/**
 * UIComponent is the universal tree node. Every component in the schema
 * maps to an instance of this class, discriminated by [type].
 * Props are kept as [JsonElement] for maximum flexibility — each renderer
 * function decodes props into a typed Props data class lazily.
 */
@Serializable
data class UIComponent(
    val type: String,
    val id: String,
    val version: Int = 1,
    val style: StyleProps? = null,
    val props: JsonObject? = null,
    val children: List<UIComponent> = emptyList(),
    val action: UIAction? = null,
    val fallback: UIComponent? = null,
    val visibility: Visibility? = null,
    val analytics: Analytics? = null,
)

// ─────────────────────────────────────────────
// COMPONENT-SPECIFIC PROPS (decoded on demand)
// ─────────────────────────────────────────────

@Serializable
data class TextProps(
    val content: String,
    @SerialName("text_style") val textStyle: String = "body",
    @SerialName("max_lines") val maxLines: Int = Int.MAX_VALUE,
    val color: String? = null,
)

@Serializable
data class ImageProps(
    /** Also accepts `image_url` (common in cinema / ad-hoc payloads); primary JSON key is `url`. */
    @JsonNames("image_url")
    val url: String,
    @SerialName("content_desc") val contentDesc: String = "",
    @SerialName("aspect_ratio") val aspectRatio: Float = 1.777f,
    val placeholder: String = "shimmer",
    @SerialName("blur_hash") val blurHash: String? = null,
    @SerialName("fade_in") val fadeIn: Boolean = false,
)

@Serializable
data class BannerProps(
    @SerialName("background_url")
    @JsonNames("image_url", "bg_url")
    val backgroundUrl: String,
    @SerialName("content_desc") val contentDesc: String = "",
    @SerialName("gradient_type") val gradientType: String = "bottom_fade",
    val overlay: List<UIComponent> = emptyList(),
)

@Serializable
data class ButtonProps(
    val label: String,
    val variant: String = "primary", // primary|secondary|ghost|text
    val icon: String? = null,
    val loading: Boolean = false,
)

@Serializable
data class ListProps(
    val paginated: Boolean = false,
    @SerialName("page_size") val pageSize: Int = 20,
    @SerialName("next_page_url") val nextPageUrl: String? = null,
    @SerialName("initial_index") val initialIndex: Int = 0,
    @SerialName("item_spacing_dp") val itemSpacingDp: Int = 8,
    @SerialName("content_padding_dp") val contentPaddingDp: Int = 16,
)

@Serializable
data class GridProps(
    val columns: Int = 2,
    @SerialName("item_spacing_dp") val itemSpacingDp: Int = 8,
)

@Serializable
data class CardProps(
    @SerialName("elevation_dp") val elevationDp: Int = 4,
    @SerialName("corner_radius_dp") val cornerRadiusDp: Int = 8,
    @SerialName("content_type") val contentType: String = "portrait",
)

@Serializable
data class SectionProps(
    val title: String? = null,
    val subtitle: String? = null,
    @SerialName("see_all_action") val seeAllAction: UIAction? = null,
)

@Serializable
data class ProgressBarProps(
    val progress: Int = 0,
    val max: Int = 100,
)

// ─────────────────────────────────────────────
// ACTIONS
// ─────────────────────────────────────────────

@Serializable
data class UIAction(
    val type: String,
    val payload: JsonElement? = null,
)

@Serializable
data class NavigatePayload(
    val route: String,
    val params: Map<String, String> = emptyMap(),
    val transition: String = "none",
)

@Serializable
data class APICallPayload(
    val method: String,
    val url: String,
    val body: JsonObject? = null,
    val headers: Map<String, String> = emptyMap(),
)

@Serializable
data class DeepLinkPayload(
    val uri: String,
    @SerialName("fallback_url") val fallbackUrl: String? = null,
)

// ─────────────────────────────────────────────
// CROSS-CUTTING
// ─────────────────────────────────────────────

@Serializable
data class StyleProps(
    @SerialName("padding_top") val paddingTop: Int = 0,
    @SerialName("padding_bottom") val paddingBottom: Int = 0,
    @SerialName("padding_start") val paddingStart: Int = 0,
    @SerialName("padding_end") val paddingEnd: Int = 0,
    @SerialName("margin_top") val marginTop: Int = 0,
    @SerialName("margin_bottom") val marginBottom: Int = 0,
    @SerialName("background_color") val backgroundColor: String? = null,
    @SerialName("corner_radius") val cornerRadius: Int = 0,
    val width: String? = null,
    val height: String? = null,
)

@Serializable
data class ThemeData(
    val primary: String? = null,
    val onPrimary: String? = null,
    val background: String? = null,
    val surface: String? = null,
    val onSurface: String? = null,
    val surfaceVariant: String? = null,
    val onSurfaceVariant: String? = null,
    val surfaceContainerLowest: String? = null,
    val surfaceContainerLow: String? = null,
    val surfaceContainerHigh: String? = null,
    val surfaceContainerHighest: String? = null,
    val primaryContainer: String? = null,
    val onPrimaryContainer: String? = null,
    val outlineVariant: String? = null,
)

@Serializable
data class Visibility(
    val platforms: List<String> = emptyList(),
    @SerialName("min_version") val minVersion: String? = null,
    @SerialName("feature_flag") val featureFlag: String? = null,
    @SerialName("user_tiers") val userTiers: List<String> = emptyList(),
)

@Serializable
data class Analytics(
    @SerialName("component_name") val componentName: String,
    @SerialName("content_id") val contentId: String? = null,
    @SerialName("section_index") val sectionIndex: Int = 0,
    @SerialName("item_index") val itemIndex: Int = 0,
    @SerialName("extra_data") val extraData: Map<String, String> = emptyMap(),
)

// ─────────────────────────────────────────────
// COMPONENT TYPE CONSTANTS
// ─────────────────────────────────────────────

object ComponentType {
    const val CONTAINER = "container"
    const val SECTION = "section"
    const val TEXT = "text"
    const val IMAGE = "image"
    const val BANNER = "banner"
    const val BUTTON = "button"
    const val CARD = "card"
    const val VERTICAL_LIST = "vertical_list"
    const val HORIZONTAL_CAROUSEL = "horizontal_carousel"
    const val GRID = "grid"
    const val PROGRESS_BAR = "progress_bar"
    const val DIVIDER = "divider"
    const val SPACER = "spacer"
    const val UNKNOWN = "unknown"
}
