package com.example.sdui.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavBackStackEntry
import com.example.frontend.SDUIRepository
import com.example.frontend.util.UserContext
import com.example.sdui.feature.home.mvi.ContentState
import com.example.sdui.feature.home.mvi.HomeEffect
import com.example.sdui.feature.home.mvi.HomeIntent
import com.example.sdui.feature.home.mvi.HomeReducer
import com.example.sdui.feature.home.mvi.HomeState
import com.example.sdui.feature.home.mvi.PaginationInfo
import com.example.sdui.feature.home.mvi.SnackbarAction
import com.example.sdui.models.APICallPayload
import com.example.sdui.models.DeepLinkPayload
import com.example.sdui.models.NavigatePayload
import com.example.sdui.models.UIAction
import com.example.sdui.models.UIComponent
import com.example.sdui.navigation.Screen
import com.example.sdui.offline.DiskScreenCache
import com.example.sdui.parser.SDUIParser
import com.example.sdui.realtime.SSEBridge
import com.example.sdui.realtime.SSEClient
import com.example.sdui.renderer.AnalyticsLogger
import com.example.sdui.renderer.SDUIApiClient
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val repository: SDUIRepository,
    private val diskCache: DiskScreenCache,
    val apiClient: SDUIApiClient,
    val analyticsLogger: AnalyticsLogger,
    private val sseClient: SSEClient,
) : ViewModel() {

    private val _state = MutableStateFlow(HomeState())
    val state: StateFlow<HomeState> = _state.asStateFlow()

    private val _effects = Channel<HomeEffect>(capacity = Channel.BUFFERED)
    val effects = _effects.receiveAsFlow()

    val userContext: UserContext = UserContext(
        platform = "android",
        appVersion = "1.0.0",
        userTier = "premium",
        enabledFeatureFlags = setOf("downloads_row_enabled", "new_card_design_v2"),
    )

    private data class LoadTarget(
        val routePattern: String,
        val detailContentId: String?,
    )

    private var navTarget = LoadTarget(Screen.Home.route, null)

    init {
        SSEBridge(sseClient, this).start(viewModelScope)
        sseClient.connect()
    }

    override fun onCleared() {
        super.onCleared()
        sseClient.disconnect()
    }

    fun loadForNavBackStackEntry(entry: NavBackStackEntry?) {
        val route = entry?.destination?.route ?: Screen.Home.route
        val detailId = entry?.arguments?.getString(Screen.Detail.ARG_CONTENT_ID)
        process(HomeIntent.NavDestinationChanged(route, detailId))
    }

    fun loadHomeScreen() = process(HomeIntent.RefreshScreen)

    fun retry() = process(HomeIntent.RetryAfterError)

    fun loadNextPage(listId: String) = process(HomeIntent.LoadNextPage(listId))

    fun process(intent: HomeIntent) {
        _state.update { current -> HomeReducer.reduce(current, intent) }
        viewModelScope.launch {
            handleSideEffects(intent)
        }
    }

    private suspend fun handleSideEffects(intent: HomeIntent) {
        when (intent) {

            is HomeIntent.NavDestinationChanged -> {
                navTarget = LoadTarget(intent.routePattern, intent.detailContentId)
                loadWithSWR(forceRefresh = false)
            }

            is HomeIntent.LoadScreen -> loadWithSWR(forceRefresh = false)

            is HomeIntent.RefreshScreen -> loadWithSWR(forceRefresh = true)

            is HomeIntent.RetryAfterError -> loadWithSWR(forceRefresh = false)

            is HomeIntent.ComponentActionTriggered -> handleAction(intent.action, intent.componentId)

            is HomeIntent.SectionSeeAllTapped -> emit(HomeEffect.Navigate(route = intent.route))

            is HomeIntent.LoadNextPage -> paginate(intent.listId)

            is HomeIntent.AddToWatchlist -> {
                runCatching {
                    apiClient.execute(
                        APICallPayload(
                            method = "POST",
                            url = "/v1/watchlist",
                            body = kotlinx.serialization.json.buildJsonObject {
                                put(
                                    "content_id",
                                    kotlinx.serialization.json.JsonPrimitive(intent.contentId),
                                )
                            },
                        ),
                    )
                    emit(
                        HomeEffect.ShowSnackbar(
                            message = "Added to watchlist",
                            action = SnackbarAction(
                                "Undo",
                                HomeIntent.RemoveFromWatchlist(intent.contentId),
                            ),
                        ),
                    )
                }.onFailure {
                    _state.update { it.copy(watchlistIds = it.watchlistIds - intent.contentId) }
                    emit(HomeEffect.ShowToast("Failed to add to watchlist"))
                }
            }

            is HomeIntent.RemoveFromWatchlist -> {
                runCatching {
                    apiClient.execute(
                        APICallPayload(
                            method = "DELETE",
                            url = "/v1/watchlist/${intent.contentId}",
                        ),
                    )
                }.onFailure {
                    _state.update { it.copy(watchlistIds = it.watchlistIds + intent.contentId) }
                }
            }

            is HomeIntent.ExperimentExposed -> {
                emit(HomeEffect.TrackExperimentExposure(intent.experimentName, intent.variant))
                analyticsLogger.logAction(
                    UIAction(
                        type = "experiment_exposure",
                        payload = kotlinx.serialization.json.buildJsonObject {
                            put(
                                "experiment",
                                kotlinx.serialization.json.JsonPrimitive(intent.experimentName),
                            )
                            put("variant", kotlinx.serialization.json.JsonPrimitive(intent.variant))
                        },
                    ),
                )
            }

            is HomeIntent.StaleScreenReceived -> Unit

            is HomeIntent.FreshScreenReceived -> {
                emit(HomeEffect.RefreshAccessibilityFocus("home_screen"))
                intent.screen.metadata.abExperiment?.let { variant ->
                    process(HomeIntent.ExperimentExposed("hero_banner_experiment", variant))
                }
            }

            else -> Unit
        }
    }

    private suspend fun loadWithSWR(forceRefresh: Boolean = false) {
        val isHomeTab = navTarget.detailContentId == null &&
            navTarget.routePattern == Screen.Home.route

        if (!forceRefresh && isHomeTab) {
            diskCache.get("home")?.let { cachedJson ->
                SDUIParser.parseScreen(cachedJson).getOrNull()?.let { stale ->
                    process(HomeIntent.StaleScreenReceived(stale))
                }
            }
        }

        fetchScreen()
            .onSuccess { fresh ->
                if (isHomeTab) {
                    val json = kotlinx.serialization.json.Json.encodeToString(
                        com.example.sdui.models.ScreenResponse.serializer(),
                        fresh,
                    )
                    diskCache.put(
                        screenId = "home",
                        json = json,
                        schemaVersion = fresh.schemaVersion,
                        cacheKey = fresh.metadata.cacheKey ?: "",
                    )
                }
                process(HomeIntent.FreshScreenReceived(fresh))
            }
            .onFailure { error ->
                val currentScreen = _state.value.screen
                _state.update { current ->
                    current.copy(
                        contentState = if (currentScreen != null) {
                            ContentState.Success(currentScreen)
                        } else {
                            ContentState.Error(
                                message = error.message ?: "Unable to load",
                                retryable = true,
                            )
                        },
                        isRefreshing = false,
                        isStale = currentScreen != null,
                        errorBanner = if (currentScreen != null) {
                            "Showing cached content"
                        } else {
                            null
                        },
                    )
                }
            }
    }

    private suspend fun fetchScreen(): Result<com.example.sdui.models.ScreenResponse> {
        val t = navTarget
        return when {
            t.detailContentId != null -> repository.getDetailScreen(t.detailContentId)
            t.routePattern == Screen.ContinueWatching.route -> repository.getLibraryScreen()
            t.routePattern == Screen.Trending.route -> repository.getBrowseScreen()
            else -> repository.getHomeScreen()
        }
    }

    private suspend fun handleAction(action: UIAction, @Suppress("UNUSED_PARAMETER") componentId: String) {
        analyticsLogger.logAction(action)

        when (action.type) {
            "navigate" -> {
                val payload = SDUIParser.decodeActionPayload<NavigatePayload>(action.payload)
                    ?: return
                emit(HomeEffect.Navigate(route = payload.route, transition = payload.transition))
            }

            "api_call" -> {
                val payload = SDUIParser.decodeActionPayload<APICallPayload>(action.payload)
                    ?: return
                runCatching { apiClient.execute(payload) }
                    .onFailure { emit(HomeEffect.ShowToast("Action failed")) }
            }

            "deep_link" -> {
                val payload = SDUIParser.decodeActionPayload<DeepLinkPayload>(action.payload)
                    ?: return
                emit(HomeEffect.OpenDeepLink(uri = payload.uri, fallbackUrl = payload.fallbackUrl))
            }

            "share" -> {
                val payloadMap = SDUIParser.decodeActionPayload<Map<String, String>>(action.payload)
                emit(
                    HomeEffect.ShareContent(
                        title = payloadMap?.get("title") ?: "",
                        url = payloadMap?.get("url") ?: "",
                    ),
                )
            }

            "dismiss" -> emit(HomeEffect.NavigateBack)
        }
    }

    private suspend fun paginate(listId: String) {
        val info = _state.value.paginationState[listId] ?: return
        val nextUrl = info.nextPageUrl ?: return

        runCatching {
            apiClient.execute(APICallPayload(method = "GET", url = nextUrl))
        }.onSuccess { result ->
            if (result.statusCode == 200 && result.body != null) {
                appendPageItems(listId, result.body)
            }
        }.onFailure {
            _state.update { current ->
                current.copy(
                    paginationState = current.paginationState + (
                        listId to info.copy(isLoading = false)
                    ),
                )
            }
            emit(HomeEffect.ShowToast("Failed to load more"))
        }
    }

    private fun appendPageItems(listId: String, json: String) {
        data class PageResponse(
            val items: List<UIComponent>,
            @kotlinx.serialization.SerialName("next_page_url") val nextPageUrl: String?,
        )

        val page = runCatching {
            SDUIParser.json.decodeFromString<PageResponse>(json)
        }.getOrNull() ?: return

        _state.update { current ->
            val screen = current.screen ?: return@update current
            val updatedScreen = appendToList(screen.screen, listId, page.items)
            val updatedPagination = current.paginationState + (
                listId to PaginationInfo(
                    listId = listId,
                    nextPageUrl = page.nextPageUrl,
                    isLoading = false,
                    hasMore = page.nextPageUrl != null,
                )
            )
            current.copy(
                contentState = ContentState.Success(screen.copy(screen = updatedScreen)),
                paginationState = updatedPagination,
            )
        }
    }

    private fun appendToList(
        root: UIComponent,
        targetId: String,
        items: List<UIComponent>,
    ): UIComponent {
        if (root.id == targetId) return root.copy(children = root.children + items)
        return root.copy(children = root.children.map { appendToList(it, targetId, items) })
    }

    private suspend fun emit(effect: HomeEffect) {
        _effects.send(effect)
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
