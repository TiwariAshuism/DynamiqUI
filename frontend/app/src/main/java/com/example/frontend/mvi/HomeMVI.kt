package com.example.sdui.mvi

import com.example.sdui.models.ScreenResponse
import com.example.sdui.models.UIAction
import com.example.sdui.models.UIComponent

// ─────────────────────────────────────────────
// MVI CONTRACT
// ─────────────────────────────────────────────
//
// Model-View-Intent enforces strict unidirectional data flow:
//
//   User gesture / system event
//        ↓ Intent
//   ViewModel.process(intent)
//        ↓ reduces to State
//   UI renders State
//        ↓ side-effects (navigation, snackbar) emitted as Effect
//   UI handles Effect once
//
// Why MVI over MVVM here?
//   - SDUI screens are state-heavy: loading, stale content, fresh content,
//     pagination per-list, error per-section — MVI captures this cleanly
//   - Intents are an explicit audit trail of everything that can happen to a screen
//   - State is a single sealed class snapshot — easy to test, diff, and replay
//   - Effects handle one-shot events (navigation) that must not be replayed on recomposition

// ─────────────────────────────────────────────
// INTENTS — every user/system event that can happen to the screen
// ─────────────────────────────────────────────

sealed class HomeIntent {
    // Lifecycle
    data object LoadScreen : HomeIntent()
    data object RefreshScreen : HomeIntent()
    data object RetryAfterError : HomeIntent()

    // User interactions
    data class ComponentActionTriggered(val action: UIAction, val componentId: String) :
        HomeIntent()

    data class SectionSeeAllTapped(val sectionId: String, val route: String) : HomeIntent()

    // Pagination
    data class LoadNextPage(val listId: String) : HomeIntent()

    // Watchlist
    data class AddToWatchlist(val contentId: String) : HomeIntent()
    data class RemoveFromWatchlist(val contentId: String) : HomeIntent()

    // Partial screen updates (SWR: stale-then-fresh)
    data class StaleScreenReceived(val screen: ScreenResponse) : HomeIntent()
    data class FreshScreenReceived(val screen: ScreenResponse) : HomeIntent()

    // A/B experiment exposure
    data class ExperimentExposed(val experimentName: String, val variant: String) : HomeIntent()
}

// ─────────────────────────────────────────────
// STATE — the complete, immutable snapshot of the screen
// ─────────────────────────────────────────────

data class HomeState(
    val contentState: ContentState = ContentState.Loading,
    val isRefreshing: Boolean = false,
    val isStale: Boolean = false, // showing cached content while refreshing
    val paginationState: Map<String, PaginationInfo> = emptyMap(),
    val watchlistIds: Set<String> = emptySet(),
    val activeExperiments: Map<String, String> = emptyMap(), // name → variant
    val errorBanner: String? = null, // non-fatal inline error message
) {
    val screen: ScreenResponse?
        get() = (contentState as? ContentState.Success)?.screen
}

sealed class ContentState {
    data object Loading : ContentState()
    data class Success(val screen: ScreenResponse) : ContentState()
    data class Error(
        val message: String,
        val retryable: Boolean = true,
        val cachedScreen: ScreenResponse? = null, // show stale under error
    ) : ContentState()
}

data class PaginationInfo(
    val listId: String,
    val nextPageUrl: String?,
    val isLoading: Boolean = false,
    val hasMore: Boolean = nextPageUrl != null,
)

// ─────────────────────────────────────────────
// EFFECTS — one-shot side effects (not state)
// ─────────────────────────────────────────────

sealed class HomeEffect {
    // Navigation
    data class Navigate(val route: String, val transition: String = "slide") : HomeEffect()
    data object NavigateBack : HomeEffect()
    data class OpenDeepLink(val uri: String, val fallbackUrl: String?) : HomeEffect()

    // UI feedback
    data class ShowSnackbar(val message: String, val action: SnackbarAction? = null) : HomeEffect()
    data class ShowToast(val message: String) : HomeEffect()

    // Analytics
    data class TrackExperimentExposure(val name: String, val variant: String) : HomeEffect()
    data class TrackConversion(val experimentName: String, val eventName: String) : HomeEffect()

    // System
    data class ShareContent(val title: String, val url: String) : HomeEffect()
    data class RefreshAccessibilityFocus(val targetId: String) : HomeEffect()
}

data class SnackbarAction(val label: String, val intent: HomeIntent)

// ─────────────────────────────────────────────
// REDUCER — pure function: (State, Intent) → State
// All state transitions are defined here. No side effects.
// ─────────────────────────────────────────────

object HomeReducer {

    fun reduce(state: HomeState, intent: HomeIntent): HomeState = when (intent) {

        is HomeIntent.LoadScreen -> state.copy(
            contentState = ContentState.Loading,
            isRefreshing = false,
            errorBanner = null,
        )

        is HomeIntent.RefreshScreen -> state.copy(
            isRefreshing = true,
            isStale = state.contentState is ContentState.Success,
            errorBanner = null,
        )

        is HomeIntent.RetryAfterError -> state.copy(
            contentState = ContentState.Loading,
            errorBanner = null,
        )

        is HomeIntent.StaleScreenReceived -> state.copy(
            contentState = ContentState.Success(intent.screen),
            isStale = true,
            isRefreshing = true,
            paginationState = buildPaginationState(intent.screen),
        )

        is HomeIntent.FreshScreenReceived -> state.copy(
            contentState = ContentState.Success(intent.screen),
            isStale = false,
            isRefreshing = false,
            paginationState = buildPaginationState(intent.screen),
            activeExperiments = state.activeExperiments + mapOf(
                "hero_banner_experiment" to (intent.screen.metadata.abExperiment ?: "control")
            ),
        )

        is HomeIntent.LoadNextPage -> {
            val current = state.paginationState[intent.listId]
            if (current == null || !current.hasMore) {
                state
            } else {
                state.copy(
                    paginationState = state.paginationState + (
                            intent.listId to current.copy(isLoading = true)
                            ),
                )
            }
        }

        is HomeIntent.AddToWatchlist -> state.copy(
            watchlistIds = state.watchlistIds + intent.contentId,
        )

        is HomeIntent.RemoveFromWatchlist -> state.copy(
            watchlistIds = state.watchlistIds - intent.contentId,
        )

        is HomeIntent.ExperimentExposed -> state.copy(
            activeExperiments = state.activeExperiments + (intent.experimentName to intent.variant),
        )

        // These intents produce effects, not state changes — handled in ViewModel
        is HomeIntent.ComponentActionTriggered,
        is HomeIntent.SectionSeeAllTapped -> state
    }

    // Builds the initial pagination index from a freshly received screen tree
    private fun buildPaginationState(screen: ScreenResponse): Map<String, PaginationInfo> {
        val result = mutableMapOf<String, PaginationInfo>()
        fun walk(comp: UIComponent) {
            val props = comp.props
            val paginated = props?.get("paginated")
                ?.let { (it as? kotlinx.serialization.json.JsonPrimitive)?.content == "true" }
                ?: false
            if (paginated) {
                val nextUrl =
                    (props?.get("next_page_url") as? kotlinx.serialization.json.JsonPrimitive)
                        ?.content?.takeIf { it.isNotBlank() }
                result[comp.id] = PaginationInfo(
                    listId = comp.id,
                    nextPageUrl = nextUrl,
                    hasMore = nextUrl != null,
                )
            }
            comp.children.forEach(::walk)
        }
        walk(screen.screen)
        return result
    }
}
