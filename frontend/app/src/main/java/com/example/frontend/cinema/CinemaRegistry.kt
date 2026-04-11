package com.example.sdui.cinema

import com.example.sdui.cinema.components.BentoGridComponent
import com.example.sdui.cinema.components.BentoIconCardComponent
import com.example.sdui.cinema.components.BentoWideTileComponent
import com.example.sdui.cinema.components.CinemaHeroComponent
import com.example.sdui.cinema.components.CinemaSectionComponent
import com.example.sdui.cinema.components.DownloadItemComponent
import com.example.sdui.cinema.components.HistoryCardComponent
import com.example.sdui.cinema.components.HistoryGridComponent
import com.example.sdui.cinema.components.LandscapeCardComponent
import com.example.sdui.cinema.components.PageHeaderComponent
import com.example.sdui.cinema.components.PortraitCardComponent
import com.example.sdui.renderer.ComponentRegistry

/**
 * CinemaRegistry registers all Cinema-specific component types.
 * Call CinemaRegistry.register() from Application.onCreate()
 * AFTER ComponentRegistryV2.registerAll() (or ComponentRegistry.registerDefaults()).
 *
 * Component type → Composable mapping:
 *
 *   "cinema_hero"       → CinemaHeroComponent       (fullscreen backdrop + content)
 *   "cinema_section"    → CinemaSectionComponent    (titled section with see-all)
 *   "portrait_card"     → PortraitCardComponent     (2:3 poster, hover scale)
 *   "landscape_card"    → LandscapeCardComponent    (16:9 card, title overlay)
 *   "bento_grid"        → BentoGridComponent        (2-col bento layout)
 *   "bento_wide_tile"   → BentoWideTileComponent    (col-span-2 image+text)
 *   "bento_icon_card"   → BentoIconCardComponent    (solid bg + icon + text)
 *   "download_item"     → DownloadItemComponent     (thumb + progress + icon)
 *   "history_grid"      → HistoryGridComponent      (2-col history grid)
 *   "history_card"      → HistoryCardComponent      (video card + progress + reveal)
 *   "page_header"       → PageHeaderComponent       (title + red accent bar)
 *   "cinema_logo"       → (inline in CinemaLogoComponent)
 */
object CinemaRegistry {

    fun register() {
        // ── Full-bleed hero ──────────────────────────────────────────────
        ComponentRegistry.register("cinema_hero") { comp, handler ->
            CinemaHeroComponent(component = comp, actionHandler = handler)
        }

        // ── Titled section wrapper ───────────────────────────────────────
        ComponentRegistry.register("cinema_section") { comp, handler ->
            CinemaSectionComponent(component = comp, actionHandler = handler)
        }

        // ── Portrait card (2:3) ──────────────────────────────────────────
        ComponentRegistry.register("portrait_card") { comp, handler ->
            // Stagger index is passed via analytics.item_index
            val idx = comp.analytics?.itemIndex ?: 0
            PortraitCardComponent(component = comp, actionHandler = handler, itemIndex = idx)
        }

        // ── Landscape card (16:9) ────────────────────────────────────────
        ComponentRegistry.register("landscape_card") { comp, handler ->
            val idx = comp.analytics?.itemIndex ?: 0
            LandscapeCardComponent(component = comp, actionHandler = handler, itemIndex = idx)
        }

        // ── Bento grid container ─────────────────────────────────────────
        ComponentRegistry.register("bento_grid") { comp, handler ->
            BentoGridComponent(component = comp, actionHandler = handler)
        }

        // ── Bento wide tile (col-span-2) ──────────────────────────────────
        ComponentRegistry.register("bento_wide_tile") { comp, handler ->
            BentoWideTileComponent(component = comp, actionHandler = handler)
        }

        // ── Bento icon card ──────────────────────────────────────────────
        ComponentRegistry.register("bento_icon_card") { comp, handler ->
            BentoIconCardComponent(component = comp, actionHandler = handler)
        }

        // ── Download list item ───────────────────────────────────────────
        ComponentRegistry.register("download_item") { comp, handler ->
            DownloadItemComponent(component = comp, actionHandler = handler)
        }

        // ── History 2x2 grid ────────────────────────────────────────────
        ComponentRegistry.register("history_grid") { comp, handler ->
            HistoryGridComponent(component = comp, actionHandler = handler)
        }

        // ── Individual history card ──────────────────────────────────────
        ComponentRegistry.register("history_card") { comp, handler ->
            val idx = comp.analytics?.itemIndex ?: 0
            HistoryCardComponent(component = comp, actionHandler = handler, itemIndex = idx)
        }

        // ── Library page header ──────────────────────────────────────────
        ComponentRegistry.register("page_header") { comp, _ ->
            PageHeaderComponent(component = comp)
        }

        // ── Cinema logo (standalone, for top bar) ────────────────────────
        ComponentRegistry.register("cinema_logo") { _, _ ->
            // Rendered directly by CinemaTopBar — this is a no-op fallback
        }

        // ── Search bar ──────────────────────────────────────────────────
        ComponentRegistry.register("search_bar") { comp, handler ->
            com.example.sdui.cinema.components.SearchBarComponent(
                component = comp,
                actionHandler = handler
            )
        }

        // ── Search suggestion row ────────────────────────────────────────
        ComponentRegistry.register("search_suggestion_row") { comp, handler ->
            com.example.sdui.cinema.components.SearchSuggestionRowComponent(
                component = comp,
                actionHandler = handler
            )
        }

        // ── Detail hero ──────────────────────────────────────────────────
        ComponentRegistry.register("detail_hero") { comp, handler ->
            com.example.sdui.cinema.components.DetailHeroComponent(
                component = comp,
                actionHandler = handler
            )
        }

        // ── Detail metadata ──────────────────────────────────────────────
        ComponentRegistry.register("detail_metadata") { comp, handler ->
            com.example.sdui.cinema.components.DetailMetadataComponent(
                component = comp,
                actionHandler = handler
            )
        }

        // ── Detail action row ────────────────────────────────────────────
        ComponentRegistry.register("detail_action_row") { comp, handler ->
            com.example.sdui.cinema.components.DetailActionRowComponent(
                component = comp,
                actionHandler = handler
            )
        }
    }
}
