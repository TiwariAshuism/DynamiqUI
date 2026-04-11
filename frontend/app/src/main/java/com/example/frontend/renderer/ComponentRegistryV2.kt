package com.example.sdui.renderer

import com.example.sdui.designsystem.components.ThemedButton
import com.example.sdui.designsystem.components.ThemedCard
import com.example.sdui.designsystem.components.ThemedDivider
import com.example.sdui.designsystem.components.ThemedText
import com.example.sdui.models.ComponentType
import com.example.sdui.models.TextProps
import com.example.sdui.parser.SDUIParser

/**
 * ComponentRegistryV2 — replaces hardcoded Compose styles with token-driven components.
 *
 * Every component now reads its visual properties from LocalResolvedTokens
 * (populated by ServerDrivenThemeProvider) rather than from hardcoded values.
 *
 * Migration from V1:
 *   text    → ThemedText (font size/weight/color from typography tokens)
 *   button  → ThemedButton (all variant styles from button tokens)
 *   card    → ThemedCard (elevation/radius/width/padding from card tokens)
 *   divider → ThemedDivider (color/thickness from divider tokens)
 *   spacer  → ThemedShimmer (shimmer color from color tokens)
 */
object ComponentRegistryV2 {

    /** Registers token-themed renderers; call from Application.onCreate. */
    fun registerAll() {
        ComponentRegistry.register(ComponentType.CONTAINER) { comp, handler ->
            ContainerComponent(component = comp, actionHandler = handler)
        }

        ComponentRegistry.register(ComponentType.SECTION) { comp, handler ->
            SectionComponent(component = comp, actionHandler = handler)
        }

        // TEXT — now uses typography tokens
        ComponentRegistry.register(ComponentType.TEXT) { comp, _ ->
            val props = SDUIParser.decodeProps<TextProps>(comp.props) ?: return@register
            val color = props.color?.let {
                runCatching {
                    androidx.compose.ui.graphics.Color(android.graphics.Color.parseColor(it))
                }.getOrNull() ?: androidx.compose.ui.graphics.Color.Unspecified
            } ?: androidx.compose.ui.graphics.Color.Unspecified

            ThemedText(
                text = props.content,
                styleKey = props.textStyle,
                color = color,
                maxLines = props.maxLines,
            )
        }

        ComponentRegistry.register(ComponentType.IMAGE) { comp, _ ->
            ImageComponent(component = comp)
        }

        ComponentRegistry.register(ComponentType.BANNER) { comp, handler ->
            BannerComponent(component = comp, actionHandler = handler)
        }

        // BUTTON — now uses button tokens for all variant styles
        ComponentRegistry.register(ComponentType.BUTTON) { comp, handler ->
            ThemedButton(
                component = comp,
                onClick = { comp.action?.let { handler.handle(it) } },
            )
        }

        // CARD — now uses card tokens for dimensions, radius, elevation, background
        ComponentRegistry.register(ComponentType.CARD) { comp, handler ->
            ThemedCard(
                component = comp,
                onClick = { comp.action?.let { handler.handle(it) } },
            ) {
                comp.children.forEach { child ->
                    SDUIRenderer(component = child, actionHandler = handler)
                }
            }
        }

        ComponentRegistry.register(ComponentType.VERTICAL_LIST) { comp, handler ->
            VerticalListComponent(component = comp, actionHandler = handler)
        }

        ComponentRegistry.register(ComponentType.HORIZONTAL_CAROUSEL) { comp, handler ->
            HorizontalCarouselComponent(component = comp, actionHandler = handler)
        }

        ComponentRegistry.register(ComponentType.GRID) { comp, handler ->
            GridComponent(component = comp, actionHandler = handler)
        }

        ComponentRegistry.register(ComponentType.PROGRESS_BAR) { comp, _ ->
            ProgressBarComponent(component = comp)
        }

        // DIVIDER — now uses divider tokens for color/thickness
        ComponentRegistry.register(ComponentType.DIVIDER) { _, _ ->
            ThemedDivider()
        }

        ComponentRegistry.register(ComponentType.SPACER) { comp, _ ->
            SpacerComponent(component = comp)
        }

        // BADGE — new component type using badge tokens
        ComponentRegistry.register("badge") { comp, _ ->
            val text =
                (comp.props?.get("text") as? kotlinx.serialization.json.JsonPrimitive)?.content
                    ?: ""
            com.example.sdui.designsystem.components.ThemedBadge(text = text)
        }

        // CHIP — new component type using chip tokens
        ComponentRegistry.register("chip") { comp, handler ->
            val label =
                (comp.props?.get("label") as? kotlinx.serialization.json.JsonPrimitive)?.content
                    ?: ""
            val selected =
                (comp.props?.get("selected") as? kotlinx.serialization.json.JsonPrimitive)?.content == "true"
            com.example.sdui.designsystem.components.ThemedChip(
                label = label,
                selected = selected,
                onClick = { comp.action?.let { handler.handle(it) } },
            )
        }
    }
}
