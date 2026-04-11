package com.example.sdui.renderer

import androidx.compose.runtime.Composable
import com.example.sdui.models.ComponentType
import com.example.sdui.models.UIComponent

typealias ComponentRenderer =
        @Composable (component: UIComponent, actionHandler: ActionHandler) -> Unit

/**
 * ComponentRegistry is the open/closed extensibility hub.
 *
 * New component types are registered here — no modification to the renderer engine needed.
 * The registry pattern means:
 *   1. Core components ship with the app
 *   2. Feature teams register their own components
 *   3. Unknown types safely fall through to the fallback renderer
 *
 * Registration is done once at app startup (e.g., in Application.onCreate).
 */
object ComponentRegistry {

    private val registry = mutableMapOf<String, ComponentRenderer>()

    /**
     * Register a renderer for a component type.
     * Later registrations override earlier ones (allows runtime overrides for A/B testing).
     */
    fun register(type: String, renderer: ComponentRenderer) {
        registry[type] = renderer
    }

    /**
     * Retrieve renderer for a type. Returns fallback renderer for unknown types.
     */
    fun get(type: String): ComponentRenderer {
        return registry[type] ?: unknownComponentRenderer
    }

    /**
     * Returns true if the registry has an explicit renderer for this type.
     * Useful for defensive checks in the rendering engine.
     */
    fun isKnown(type: String): Boolean = registry.containsKey(type)

    // Default fallback: renders nothing but logs the unknown type
    // In production this could render a shimmer placeholder
    private val unknownComponentRenderer: ComponentRenderer = { component, _ ->
        // Log for observability — helps track when clients receive new component types
        android.util.Log.w(
            "SDUIRegistry",
            "Unknown component type: '${component.type}' id=${component.id}"
        )
        // Renders nothing; or could render component.fallback if present
    }

    /**
     * Register all built-in components. Called from Application.onCreate.
     * Renderers receive [ActionHandler] at composition time from [SDUIRenderer].
     */
    fun registerDefaults() {
        register(ComponentType.CONTAINER) { comp, handler ->
            ContainerComponent(component = comp, actionHandler = handler)
        }
        register(ComponentType.SECTION) { comp, handler ->
            SectionComponent(component = comp, actionHandler = handler)
        }
        register(ComponentType.TEXT) { comp, handler ->
            TextComponent(component = comp, actionHandler = handler)
        }
        register(ComponentType.IMAGE) { comp, _ ->
            ImageComponent(component = comp)
        }
        register(ComponentType.BANNER) { comp, handler ->
            BannerComponent(component = comp, actionHandler = handler)
        }
        register(ComponentType.BUTTON) { comp, handler ->
            ButtonComponent(component = comp, actionHandler = handler)
        }
        register(ComponentType.CARD) { comp, handler ->
            CardComponent(component = comp, actionHandler = handler)
        }
        register(ComponentType.VERTICAL_LIST) { comp, handler ->
            VerticalListComponent(component = comp, actionHandler = handler)
        }
        register(ComponentType.HORIZONTAL_CAROUSEL) { comp, handler ->
            HorizontalCarouselComponent(component = comp, actionHandler = handler)
        }
        register(ComponentType.GRID) { comp, handler ->
            GridComponent(component = comp, actionHandler = handler)
        }
        register(ComponentType.PROGRESS_BAR) { comp, _ ->
            ProgressBarComponent(component = comp)
        }
        register(ComponentType.DIVIDER) { _, _ ->
            DividerComponent()
        }
        register(ComponentType.SPACER) { comp, _ ->
            SpacerComponent(component = comp)
        }
    }
}
