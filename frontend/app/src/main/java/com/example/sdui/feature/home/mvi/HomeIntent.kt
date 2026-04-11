package com.example.sdui.feature.home.mvi

import com.example.sdui.models.ScreenResponse
import com.example.sdui.models.UIAction

/**
 * Every user or system event that can change the main SDUI shell ([HomeState]).
 */
sealed class HomeIntent {
    // Lifecycle
    data object LoadScreen : HomeIntent()
    data object RefreshScreen : HomeIntent()
    data object RetryAfterError : HomeIntent()

    /**
     * Emitted when [androidx.navigation.NavController] destination changes so we load
     * the matching BFF screen (home, browse, library, detail, …).
     */
    data class NavDestinationChanged(
        val routePattern: String,
        val detailContentId: String?,
    ) : HomeIntent()

    // User interactions
    data class ComponentActionTriggered(val action: UIAction, val componentId: String) :
        HomeIntent()

    data class SectionSeeAllTapped(val sectionId: String, val route: String) : HomeIntent()

    data class LoadNextPage(val listId: String) : HomeIntent()

    data class AddToWatchlist(val contentId: String) : HomeIntent()
    data class RemoveFromWatchlist(val contentId: String) : HomeIntent()

    data class StaleScreenReceived(val screen: ScreenResponse) : HomeIntent()
    data class FreshScreenReceived(val screen: ScreenResponse) : HomeIntent()

    data class ExperimentExposed(val experimentName: String, val variant: String) : HomeIntent()
}
