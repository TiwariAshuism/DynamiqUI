package com.example.sdui.feature.home.mvi

import com.example.sdui.models.ScreenResponse

data class HomeState(
    val contentState: ContentState = ContentState.Loading,
    val isRefreshing: Boolean = false,
    val isStale: Boolean = false,
    val paginationState: Map<String, PaginationInfo> = emptyMap(),
    val watchlistIds: Set<String> = emptySet(),
    val activeExperiments: Map<String, String> = emptyMap(),
    val errorBanner: String? = null,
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
        val cachedScreen: ScreenResponse? = null,
    ) : ContentState()
}

data class PaginationInfo(
    val listId: String,
    val nextPageUrl: String?,
    val isLoading: Boolean = false,
    val hasMore: Boolean = nextPageUrl != null,
)
