package com.example.sdui.feature.home.domain

import com.example.frontend.SDUIRepository
import com.example.sdui.models.ScreenResponse
import com.example.sdui.navigation.Screen
import javax.inject.Inject

/**
 * Maps the current nav target to the correct repository call (home, library, browse, detail).
 */
class FetchScreenForNavTargetUseCase @Inject constructor(
    private val repository: SDUIRepository,
) {
    suspend operator fun invoke(target: NavLoadTarget): Result<ScreenResponse> {
        val t = target
        return when {
            t.detailContentId != null -> repository.getDetailScreen(t.detailContentId)
            t.routePattern == Screen.ContinueWatching.route -> repository.getLibraryScreen()
            t.routePattern == Screen.Trending.route -> repository.getBrowseScreen()
            else -> repository.getHomeScreen()
        }
    }
}
