package com.example.sdui.feature.home.mvi

import com.example.sdui.models.ScreenResponse
import com.example.sdui.models.UIComponent
import kotlinx.serialization.json.JsonPrimitive

object HomeReducer {

    fun reduce(state: HomeState, intent: HomeIntent): HomeState = when (intent) {

        is HomeIntent.LoadScreen,
        is HomeIntent.NavDestinationChanged,
            -> state.copy(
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
                "hero_banner_experiment" to (intent.screen.metadata.abExperiment ?: "control"),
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

        is HomeIntent.ComponentActionTriggered,
        is HomeIntent.SectionSeeAllTapped,
            -> state
    }

    private fun buildPaginationState(screen: ScreenResponse): Map<String, PaginationInfo> {
        val result = mutableMapOf<String, PaginationInfo>()
        fun walk(comp: UIComponent) {
            val props = comp.props
            val paginated = props?.get("paginated")
                ?.let { (it as? JsonPrimitive)?.content == "true" }
                ?: false
            if (paginated) {
                val nextUrl =
                    (props?.get("next_page_url") as? JsonPrimitive)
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
