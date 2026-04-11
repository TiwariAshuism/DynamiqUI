package com.example.sdui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavBackStackEntry
import com.example.frontend.SDUIRepository
import com.example.frontend.util.UserContext
import com.example.sdui.models.APICallPayload
import com.example.sdui.models.UIAction
import com.example.sdui.models.UIComponent
import com.example.sdui.navigation.Screen
import com.example.sdui.parser.SDUIParser
import com.example.sdui.renderer.AnalyticsLogger
import com.example.sdui.renderer.SDUIApiClient
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

sealed class ScreenUiState {
    data object Loading : ScreenUiState()
    data class Success(val screen: com.example.sdui.models.ScreenResponse) : ScreenUiState()
    data class Error(val message: String, val retryable: Boolean = true) : ScreenUiState()
}

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val repository: SDUIRepository,
    val apiClient: SDUIApiClient,
    val analyticsLogger: AnalyticsLogger,
) : ViewModel() {

    private val _uiState = MutableStateFlow<ScreenUiState>(ScreenUiState.Loading)
    val uiState: StateFlow<ScreenUiState> = _uiState

    val userContext: UserContext = UserContext(
        platform = "android",
        appVersion = "1.0.0",
        userTier = "premium",
        enabledFeatureFlags = setOf("downloads_row_enabled", "new_card_design_v2"),
    )

    private val _paginationState = MutableStateFlow<Map<String, String>>(emptyMap())

    private data class LoadTarget(
        val routePattern: String,
        val detailContentId: String? = null,
    )

    private var lastTarget = LoadTarget(Screen.Home.route)

    /**
     * Loads SDUI for the current navigation destination. Call from a
     * `LaunchedEffect(navBackStackEntry)` so all main tabs share one ViewModel
     * (activity-scoped) and each tab fetches its own BFF screen.
     */
    fun loadForNavBackStackEntry(entry: NavBackStackEntry?) {
        val route = entry?.destination?.route ?: Screen.Home.route
        val detailId = entry?.arguments?.getString(Screen.Detail.ARG_CONTENT_ID)
        lastTarget = LoadTarget(route, detailId)
        startLoad(lastTarget)
    }

    /** Pull-to-refresh: reload whatever tab is active. */
    fun loadHomeScreen() = startLoad(lastTarget)

    fun retry() = startLoad(lastTarget)

    private fun startLoad(target: LoadTarget) {
        viewModelScope.launch {
            _uiState.value = ScreenUiState.Loading
            val result = when {
                target.detailContentId != null ->
                    repository.getDetailScreen(target.detailContentId)
                target.routePattern == Screen.ContinueWatching.route ->
                    repository.getLibraryScreen()
                target.routePattern == Screen.Trending.route ->
                    repository.getBrowseScreen()
                target.routePattern == Screen.Home.route ->
                    repository.getHomeScreen()
                else ->
                    repository.getHomeScreen()
            }
            result
                .onSuccess { screenResponse ->
                    _uiState.value = ScreenUiState.Success(screenResponse)
                    indexPaginatedLists(screenResponse.screen)
                }
                .onFailure { error ->
                    _uiState.value = ScreenUiState.Error(
                        message = error.message ?: "Unable to load screen",
                        retryable = true,
                    )
                }
        }
    }

    fun loadNextPage(listId: String) {
        val nextUrl = _paginationState.value[listId] ?: return

        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                apiClient.execute(
                    APICallPayload(
                        method = "GET",
                        url = nextUrl,
                    ),
                )
            }

            if (result.statusCode == 200 && result.body != null) {
                appendPageToList(listId, result.body)
            }
        }
    }

    private fun appendPageToList(listId: String, json: String) {
        @kotlinx.serialization.Serializable
        data class PageResponse(
            val items: List<UIComponent>,
            @kotlinx.serialization.SerialName("next_page_url") val nextPageUrl: String?,
        )

        val page = runCatching {
            SDUIParser.json.decodeFromString<PageResponse>(json)
        }.getOrNull() ?: return

        _paginationState.update { current ->
            if (page.nextPageUrl != null) {
                current + (listId to page.nextPageUrl)
            } else {
                current - listId
            }
        }

        _uiState.update { state ->
            if (state !is ScreenUiState.Success) return@update state
            val updatedScreen = appendChildrenToComponent(
                root = state.screen.screen,
                targetId = listId,
                newChildren = page.items,
            )
            ScreenUiState.Success(state.screen.copy(screen = updatedScreen))
        }
    }

    private fun appendChildrenToComponent(
        root: UIComponent,
        targetId: String,
        newChildren: List<UIComponent>,
    ): UIComponent {
        if (root.id == targetId) {
            return root.copy(children = root.children + newChildren)
        }
        return root.copy(
            children = root.children.map {
                appendChildrenToComponent(it, targetId, newChildren)
            },
        )
    }

    private fun indexPaginatedLists(root: UIComponent) {
        val urls = mutableMapOf<String, String>()
        fun walk(component: UIComponent) {
            val nextUrl =
                (component.props?.get("next_page_url") as? kotlinx.serialization.json.JsonPrimitive)
                    ?.content
            if (component.props?.get("paginated")?.toString() == "true" && nextUrl != null) {
                urls[component.id] = nextUrl
            }
            component.children.forEach(::walk)
        }
        walk(root)
        _paginationState.value = urls
    }

    fun addToWatchlist(action: UIAction) {
        val contentId = SDUIParser.decodeActionPayload<Map<String, String>>(action.payload)
            ?.get("content_id") ?: return
        viewModelScope.launch {
            apiClient.execute(
                APICallPayload(
                    method = "POST",
                    url = "/v1/watchlist",
                    body = kotlinx.serialization.json.buildJsonObject {
                        put("content_id", kotlinx.serialization.json.JsonPrimitive(contentId))
                    },
                ),
            )
            analyticsLogger.logAction(action)
        }
    }

    fun rateContent(action: UIAction) {
        viewModelScope.launch {
            val payload =
                SDUIParser.decodeActionPayload<Map<String, String>>(action.payload) ?: return@launch
            val contentId = payload["content_id"] ?: return@launch
            val rating = payload["rating"] ?: return@launch
            apiClient.execute(
                APICallPayload(
                    method = "POST",
                    url = "/v1/ratings",
                    body = kotlinx.serialization.json.buildJsonObject {
                        put("content_id", kotlinx.serialization.json.JsonPrimitive(contentId))
                        put("rating", kotlinx.serialization.json.JsonPrimitive(rating))
                    },
                ),
            )
        }
    }
}
