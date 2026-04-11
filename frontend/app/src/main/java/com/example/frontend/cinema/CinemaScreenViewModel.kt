package com.example.sdui.cinema

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.sdui.designsystem.models.ScreenResponseV2
import com.example.sdui.models.APICallPayload
import com.example.sdui.renderer.ActionHandler
import com.example.sdui.renderer.AnalyticsLogger
import com.example.sdui.renderer.SDUIApiClient
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import javax.inject.Inject

@HiltViewModel
class CinemaScreenViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val httpClient: OkHttpClient,
    private val analyticsLogger: AnalyticsLogger,
) : ViewModel() {

    sealed class State {
        data object Loading : State()
        data class Error(val message: String) : State()
        data class Success(
            val response: ScreenResponseV2,
            val actionHandler: ActionHandler,
        ) : State()
    }

    private val _state = MutableStateFlow<State>(State.Loading)
    val state: StateFlow<State> = _state.asStateFlow()

    // BFF base URL — in production read from BuildConfig
    private val baseUrl = "http://10.0.2.2:8080" // Android emulator localhost

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    fun load(endpoint: String) {
        if (_state.value is State.Success) return // already loaded, skip re-fetch
        _state.value = State.Loading

        viewModelScope.launch {
            runCatching {
                val url = "$baseUrl/v1/$endpoint"
                val request = Request.Builder()
                    .url(url)
                    .header("X-User-ID", "demo_user") // In production: inject from auth
                    .header("X-Schema-Version", "2.1.0")
                    .get()
                    .build()

                val response = httpClient.newCall(request).execute()
                val body = response.body?.string()
                    ?: throw IllegalStateException("Empty response body")

                if (!response.isSuccessful) {
                    throw IllegalStateException("HTTP ${response.code}: $body")
                }

                json.decodeFromString<ScreenResponseV2>(body)
            }
                .onSuccess { screenResponse ->
                    _state.value = State.Success(
                        response = screenResponse,
                        actionHandler = buildActionHandler(screenResponse),
                    )
                }
                .onFailure { error ->
                    _state.value = State.Error(
                        message = error.message ?: "Failed to load screen"
                    )
                }
        }
    }

    fun reload(endpoint: String) {
        _state.value = State.Loading
        load(endpoint)
    }

    // Build an ActionHandler wired to the current state.
    // NavController is threaded through from the screen composable.
    private fun buildActionHandler(response: ScreenResponseV2): ActionHandler {
        // ActionHandler is stateless — it just needs a nav reference at call time.
        // We create a no-NavController version here; the composable will pass the real one.
        return ActionHandler(
            navController = null,
            context = context,
            apiClient = object : SDUIApiClient {
                override suspend fun execute(payload: APICallPayload): SDUIApiClient.APIResult {
                    val request = Request.Builder()
                        .url("$baseUrl${payload.url}")
                        .method(payload.method, null)
                        .build()
                    val r = httpClient.newCall(request).execute()
                    return SDUIApiClient.APIResult(r.code, r.body?.string())
                }
            },
            analyticsLogger = analyticsLogger,
            scope = viewModelScope,
        )
    }
}
