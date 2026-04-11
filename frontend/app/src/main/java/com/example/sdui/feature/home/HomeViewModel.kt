package com.example.sdui.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavBackStackEntry
import com.example.frontend.util.UserContext
import com.example.sdui.feature.home.domain.LoadSduiScreenStaleWhileRevalidateUseCase
import com.example.sdui.feature.home.domain.NavLoadTarget
import com.example.sdui.feature.home.domain.PaginateCarouselUseCase
import com.example.sdui.feature.home.domain.PaginatedCarouselPage
import com.example.sdui.feature.home.domain.SduiCarouselPageMerger
import com.example.sdui.feature.home.domain.SduiEngagementUseCase
import com.example.sdui.feature.home.mvi.ContentState
import com.example.sdui.feature.home.mvi.HomeEffect
import com.example.sdui.feature.home.mvi.HomeIntent
import com.example.sdui.feature.home.mvi.HomeReducer
import com.example.sdui.feature.home.mvi.HomeState
import com.example.sdui.feature.home.mvi.PaginationInfo
import com.example.sdui.feature.home.mvi.SnackbarAction
import com.example.sdui.feature.shell.SduiShellViewModelApi
import com.example.sdui.models.APICallPayload
import com.example.sdui.models.DeepLinkPayload
import com.example.sdui.models.NavigatePayload
import com.example.sdui.models.UIAction
import com.example.sdui.navigation.Screen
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
    private val loadSduiScreenSwr: LoadSduiScreenStaleWhileRevalidateUseCase,
    private val paginateCarousel: PaginateCarouselUseCase,
    private val engagement: SduiEngagementUseCase,
    val apiClient: SDUIApiClient,
    override val analyticsLogger: AnalyticsLogger,
    private val sseClient: SSEClient,
) : ViewModel(), SduiShellViewModelApi {

    private val _state = MutableStateFlow(HomeState())
    override val state: StateFlow<HomeState> = _state.asStateFlow()

    private val _effects = Channel<HomeEffect>(capacity = Channel.BUFFERED)
    override val effects = _effects.receiveAsFlow()

    val userContext: UserContext = UserContext(
        platform = "android",
        appVersion = "1.0.0",
        userTier = "premium",
        enabledFeatureFlags = setOf("downloads_row_enabled", "new_card_design_v2"),
    )

    private var navTarget = NavLoadTarget(Screen.Home.route, null)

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

    override fun process(intent: HomeIntent) {
        _state.update { current -> HomeReducer.reduce(current, intent) }
        viewModelScope.launch {
            handleSideEffects(intent)
        }
    }

    private suspend fun handleSideEffects(intent: HomeIntent) {
        when (intent) {

            is HomeIntent.NavDestinationChanged -> {
                navTarget = NavLoadTarget(intent.routePattern, intent.detailContentId)
                loadWithSWR(forceRefresh = false)
            }

            is HomeIntent.LoadScreen -> loadWithSWR(forceRefresh = false)

            is HomeIntent.RefreshScreen -> loadWithSWR(forceRefresh = true)

            is HomeIntent.RetryAfterError -> loadWithSWR(forceRefresh = false)

            is HomeIntent.ComponentActionTriggered -> handleAction(
                intent.action,
                intent.componentId
            )

            is HomeIntent.SectionSeeAllTapped -> emit(HomeEffect.Navigate(route = intent.route))

            is HomeIntent.LoadNextPage -> paginate(intent.listId)

            is HomeIntent.AddToWatchlist -> {
                engagement.addToWatchlist(intent.contentId)
                    .onSuccess {
                        emit(
                            HomeEffect.ShowSnackbar(
                                message = "Added to watchlist",
                                action = SnackbarAction(
                                    "Undo",
                                    HomeIntent.RemoveFromWatchlist(intent.contentId),
                                ),
                            ),
                        )
                    }
                    .onFailure {
                        _state.update { s -> s.copy(watchlistIds = s.watchlistIds - intent.contentId) }
                        emit(HomeEffect.ShowToast("Failed to add to watchlist"))
                    }
            }

            is HomeIntent.RemoveFromWatchlist -> {
                engagement.removeFromWatchlist(intent.contentId).onFailure {
                    _state.update { s -> s.copy(watchlistIds = s.watchlistIds + intent.contentId) }
                }
            }

            is HomeIntent.ExperimentExposed -> {
                emit(HomeEffect.TrackExperimentExposure(intent.experimentName, intent.variant))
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

    private suspend fun loadWithSWR(forceRefresh: Boolean) {
        loadSduiScreenSwr.execute(
            target = navTarget,
            forceRefresh = forceRefresh,
            getCachedSuccessScreen = { _state.value.screen },
            onStale = { stale -> process(HomeIntent.StaleScreenReceived(stale)) },
            onFresh = { fresh -> process(HomeIntent.FreshScreenReceived(fresh)) },
            onFailed = { error, cached ->
                val currentScreen = cached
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
            },
        )
    }

    private suspend fun handleAction(
        action: UIAction,
        @Suppress("UNUSED_PARAMETER") componentId: String
    ) {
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

        paginateCarousel.fetchNextBody(nextUrl)
            .onSuccess { body ->
                if (body == null) {
                    _state.update { current ->
                        current.copy(
                            paginationState = current.paginationState + (
                                    listId to info.copy(isLoading = false)
                                    ),
                        )
                    }
                    return@onSuccess
                }
                val page = paginateCarousel.decodePage(body) ?: run {
                    _state.update { current ->
                        current.copy(
                            paginationState = current.paginationState + (
                                    listId to info.copy(isLoading = false)
                                    ),
                        )
                    }
                    return@onSuccess
                }
                appendPageItems(listId, page)
            }
            .onFailure {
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

    private fun appendPageItems(listId: String, page: PaginatedCarouselPage) {
        _state.update { current ->
            val screen = current.screen ?: return@update current
            val merged = SduiCarouselPageMerger.appendItems(screen, listId, page)
            val updatedPagination = current.paginationState + (
                    listId to PaginationInfo(
                        listId = listId,
                        nextPageUrl = page.nextPageUrl,
                        isLoading = false,
                        hasMore = page.nextPageUrl != null,
                    )
                    )
            current.copy(
                contentState = ContentState.Success(merged),
                paginationState = updatedPagination,
            )
        }
    }

    private suspend fun emit(effect: HomeEffect) {
        _effects.send(effect)
    }

    fun addToWatchlist(action: UIAction) {
        viewModelScope.launch {
            engagement.addToWatchlistFromAction(action)
        }
    }

    fun rateContent(action: UIAction) {
        viewModelScope.launch {
            engagement.rateContentFromAction(action)
        }
    }
}
