package com.example.sdui.mvi

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.frontend.SDUIRepository
import com.example.sdui.models.APICallPayload
import com.example.sdui.models.DeepLinkPayload
import com.example.sdui.models.NavigatePayload
import com.example.sdui.models.UIAction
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
class HomeViewModelMVI @Inject constructor(
    private val repository: SDUIRepository,
    private val diskCache: DiskScreenCache,
    private val apiClient: SDUIApiClient,
    private val analyticsLogger: AnalyticsLogger,
    private val sseClient: SSEClient,
) : ViewModel() {

    // ── State ────────────────────────────────────────────────────────────
    private val _state = MutableStateFlow(HomeState())
    val state: StateFlow<HomeState> = _state.asStateFlow()

    // ── Effects — one-shot, consumed exactly once ─────────────────────────
    // Channel with BUFFERED capacity: if UI isn't collecting, events queue
    // rather than being dropped (critical for navigation — can't miss those)
    private val _effects = Channel<HomeEffect>(capacity = Channel.BUFFERED)
    val effects = _effects.receiveAsFlow()

    init {
        process(HomeIntent.LoadScreen)
        // Connect SSE real-time updates and bridge to MVI intents
        SSEBridge(sseClient, this).start(viewModelScope)
        sseClient.connect()
    }

    override fun onCleared() {
        super.onCleared()
        sseClient.disconnect()
    }

    // ─────────────────────────────────────────────
    // SINGLE ENTRY POINT
    // ─────────────────────────────────────────────

    fun process(intent: HomeIntent) {
        // 1. Reduce synchronous state changes immediately
        _state.update { current -> HomeReducer.reduce(current, intent) }

        // 2. Handle async side effects
        viewModelScope.launch {
            handleSideEffects(intent)
        }
    }

    // ─────────────────────────────────────────────
    // SIDE EFFECT HANDLER
    // ─────────────────────────────────────────────

    private suspend fun handleSideEffects(intent: HomeIntent) {
        when (intent) {

            is HomeIntent.LoadScreen -> loadWithSWR()

            is HomeIntent.RefreshScreen -> loadWithSWR(forceRefresh = true)

            is HomeIntent.RetryAfterError -> loadWithSWR()

            is HomeIntent.ComponentActionTriggered -> handleAction(
                intent.action,
                intent.componentId
            )

            is HomeIntent.SectionSeeAllTapped -> emit(
                HomeEffect.Navigate(route = intent.route)
            )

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
                                    kotlinx.serialization.json.JsonPrimitive(intent.contentId)
                                )
                            },
                        )
                    )
                    emit(
                        HomeEffect.ShowSnackbar(
                            message = "Added to watchlist",
                            action = SnackbarAction(
                                "Undo",
                                HomeIntent.RemoveFromWatchlist(intent.contentId)
                            ),
                        )
                    )
                }.onFailure {
                    // Rollback optimistic state update
                    _state.update { it.copy(watchlistIds = it.watchlistIds - intent.contentId) }
                    emit(HomeEffect.ShowToast("Failed to add to watchlist"))
                }
            }

            is HomeIntent.RemoveFromWatchlist -> {
                runCatching {
                    apiClient.execute(
                        APICallPayload(
                            method = "DELETE",
                            url = "/v1/watchlist/${intent.contentId}"
                        )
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
                                kotlinx.serialization.json.JsonPrimitive(intent.experimentName)
                            )
                            put("variant", kotlinx.serialization.json.JsonPrimitive(intent.variant))
                        },
                    )
                )
            }

            is HomeIntent.StaleScreenReceived,
            is HomeIntent.FreshScreenReceived -> {
                // State already updated by reducer.
                // Emit accessibility focus refresh after fresh content arrives.
                if (intent is HomeIntent.FreshScreenReceived) {
                    emit(HomeEffect.RefreshAccessibilityFocus("home_screen"))

                    // Fire experiment exposure for the A/B variant baked into the response
                    intent.screen.metadata.abExperiment?.let { variant ->
                        process(HomeIntent.ExperimentExposed("hero_banner_experiment", variant))
                    }
                }
            }

            else -> { /* no async side effect needed */
            }
        }
    }

    // ─────────────────────────────────────────────
    // STALE-WHILE-REVALIDATE LOAD
    // ─────────────────────────────────────────────

    private suspend fun loadWithSWR(forceRefresh: Boolean = false) {
        // Step 1: Try disk cache first (instant, no network)
        if (!forceRefresh) {
            diskCache.get("home")?.let { cachedJson ->
                SDUIParser.parseScreen(cachedJson).getOrNull()?.let { stale ->
                    process(HomeIntent.StaleScreenReceived(stale))
                }
            }
        }

        // Step 2: Always fetch fresh from network
        repository.getHomeScreen()
            .onSuccess { fresh ->
                // Persist to disk for next cold start
                val json = kotlinx.serialization.json.Json.encodeToString(
                    com.example.sdui.models.ScreenResponse.serializer(), fresh
                )
                diskCache.put(
                    screenId = "home",
                    json = json,
                    schemaVersion = fresh.schemaVersion,
                    cacheKey = fresh.metadata.cacheKey ?: "",
                )
                process(HomeIntent.FreshScreenReceived(fresh))
            }
            .onFailure { error ->
                val currentScreen = _state.value.screen
                _state.update { current ->
                    current.copy(
                        contentState = if (currentScreen != null) {
                            // We have stale content — show it with an error banner
                            ContentState.Success(currentScreen).also {
                                // Side-update error banner outside sealed class
                            }
                        } else {
                            ContentState.Error(
                                message = error.message ?: "Unable to load",
                                retryable = true,
                            )
                        },
                        isRefreshing = false,
                        isStale = currentScreen != null,
                        errorBanner = if (currentScreen != null) "Showing cached content" else null,
                    )
                }
            }
    }

    // ─────────────────────────────────────────────
    // ACTION HANDLING
    // ─────────────────────────────────────────────

    private suspend fun handleAction(action: UIAction, componentId: String) {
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
                    )
                )
            }

            "dismiss" -> emit(HomeEffect.NavigateBack)
        }
    }

    // ─────────────────────────────────────────────
    // PAGINATION
    // ─────────────────────────────────────────────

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
            // Reset pagination loading state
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
            val items: List<com.example.sdui.models.UIComponent>,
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
        root: com.example.sdui.models.UIComponent,
        targetId: String,
        items: List<com.example.sdui.models.UIComponent>,
    ): com.example.sdui.models.UIComponent {
        if (root.id == targetId) return root.copy(children = root.children + items)
        return root.copy(children = root.children.map { appendToList(it, targetId, items) })
    }

    // ─────────────────────────────────────────────
    // HELPERS
    // ─────────────────────────────────────────────

    private suspend fun emit(effect: HomeEffect) {
        _effects.send(effect)
    }
}
