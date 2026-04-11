package com.example.sdui.realtime

import android.util.Log
import com.example.sdui.feature.home.HomeViewModel
import com.example.sdui.feature.home.mvi.HomeIntent
import com.example.sdui.models.UIComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.sse.EventSource
import okhttp3.sse.EventSourceListener
import okhttp3.sse.EventSources
import java.util.concurrent.TimeUnit

private const val TAG = "SSEClient"

// ─────────────────────────────────────────────
// SSE EVENT MODELS
// ─────────────────────────────────────────────

@Serializable
data class SSEEventPayload(
    val id: String = "",
    val type: String = "",
)

@Serializable
data class ComponentPatchPayload(
    @SerialName("component_id") val componentId: String,
    val operation: String, // "replace" | "append" | "remove"
    val component: UIComponent? = null,
    val reason: String? = null,
)

@Serializable
data class InvalidatePayload(
    @SerialName("cache_key") val cacheKey: String,
)

// ─────────────────────────────────────────────
// SSE CLIENT
// ─────────────────────────────────────────────

/**
 * SSEClient establishes a persistent connection to the BFF's SSE endpoint
 * and emits [RealtimeEvent]s for the ViewModel to process.
 *
 * Features:
 * - Automatic exponential-backoff reconnect (1s, 2s, 4s, 8s, max 30s)
 * - Last-Event-ID tracking for seamless reconnect without missed events
 * - App lifecycle awareness: disconnects on background, reconnects on foreground
 * - Heartbeat monitoring: triggers reconnect if no ping received in 60s
 */
class SSEClient(
    private val baseUrl: String,
    private val userId: String,
    private val scope: CoroutineScope,
) {
    private val json = Json { ignoreUnknownKeys = true }

    // OkHttp SSE requires long read timeout
    private val httpClient = OkHttpClient.Builder()
        .readTimeout(0, TimeUnit.MILLISECONDS)  // infinite — SSE is a long-lived connection
        .connectTimeout(10, TimeUnit.SECONDS)
        .build()

    private val _events = MutableSharedFlow<RealtimeEvent>(extraBufferCapacity = 64)
    val events: Flow<RealtimeEvent> = _events.asSharedFlow()

    private var eventSource: EventSource? = null
    private var lastEventId: String? = null
    private var reconnectJob: Job? = null
    private var heartbeatJob: Job? = null
    private var connected = false

    // ─────────────────────────────────────────────
    // LIFECYCLE
    // ─────────────────────────────────────────────

    fun connect() {
        scope.launch(Dispatchers.IO) {
            connectWithRetry(attemptCount = 0)
        }
    }

    fun disconnect() {
        reconnectJob?.cancel()
        heartbeatJob?.cancel()
        eventSource?.cancel()
        eventSource = null
        connected = false
        Log.d(TAG, "SSE disconnected")
    }

    private suspend fun connectWithRetry(attemptCount: Int) {
        if (!scope.isActive) return

        val delayMs = when (attemptCount) {
            0 -> 0L
            1 -> 1_000L
            2 -> 2_000L
            3 -> 4_000L
            4 -> 8_000L
            else -> 30_000L
        }

        if (delayMs > 0) {
            Log.d(TAG, "Reconnecting in ${delayMs}ms (attempt $attemptCount)")
            delay(delayMs)
        }

        openConnection(attemptCount)
    }

    private fun openConnection(attemptCount: Int) {
        val requestBuilder = Request.Builder()
            .url("$baseUrl/v1/screen/updates")
            .header("X-User-ID", userId)
            .header("Accept", "text/event-stream")
            .header("Cache-Control", "no-cache")

        lastEventId?.let { requestBuilder.header("Last-Event-ID", it) }

        val request = requestBuilder.build()
        val factory = EventSources.createFactory(httpClient)

        eventSource = factory.newEventSource(request, object : EventSourceListener() {

            override fun onOpen(eventSource: EventSource, response: Response) {
                Log.d(TAG, "SSE connected (attempt $attemptCount)")
                connected = true
                startHeartbeatWatchdog()
                scope.launch { _events.emit(RealtimeEvent.Connected) }
            }

            override fun onEvent(
                eventSource: EventSource,
                id: String?,
                type: String?,
                data: String,
            ) {
                id?.let { lastEventId = it }
                resetHeartbeatWatchdog()
                handleEvent(type ?: "message", data)
            }

            override fun onClosed(eventSource: EventSource) {
                Log.d(TAG, "SSE connection closed")
                connected = false
                heartbeatJob?.cancel()
                scope.launch { _events.emit(RealtimeEvent.Disconnected) }
                // Reconnect
                reconnectJob = scope.launch(Dispatchers.IO) {
                    connectWithRetry(attemptCount + 1)
                }
            }

            override fun onFailure(eventSource: EventSource, t: Throwable?, response: Response?) {
                Log.w(TAG, "SSE failure: ${t?.message}")
                connected = false
                heartbeatJob?.cancel()
                scope.launch { _events.emit(RealtimeEvent.Error(t?.message ?: "unknown")) }
                reconnectJob = scope.launch(Dispatchers.IO) {
                    connectWithRetry(attemptCount + 1)
                }
            }
        })
    }

    // ─────────────────────────────────────────────
    // EVENT PARSING
    // ─────────────────────────────────────────────

    private fun handleEvent(type: String, data: String) {
        Log.v(TAG, "SSE event: type=$type")
        val event: RealtimeEvent = when (type) {
            "connected" -> RealtimeEvent.Connected

            "ping" -> RealtimeEvent.Heartbeat

            "component_patch" -> runCatching {
                val patch = json.decodeFromString<ComponentPatchPayload>(data)
                RealtimeEvent.ComponentPatch(patch)
            }.getOrElse {
                Log.w(TAG, "Failed to parse component_patch: $data")
                RealtimeEvent.Unknown(type, data)
            }

            "full_refresh" -> RealtimeEvent.FullRefresh(
                reason = runCatching {
                    json.decodeFromString<Map<String, String>>(data)["reason"] ?: ""
                }.getOrDefault("")
            )

            "invalidate" -> runCatching {
                val payload = json.decodeFromString<InvalidatePayload>(data)
                RealtimeEvent.CacheInvalidated(payload.cacheKey)
            }.getOrElse { RealtimeEvent.Unknown(type, data) }

            else -> RealtimeEvent.Unknown(type, data)
        }

        scope.launch { _events.emit(event) }
    }

    // ─────────────────────────────────────────────
    // HEARTBEAT WATCHDOG
    // ─────────────────────────────────────────────

    private fun startHeartbeatWatchdog() {
        heartbeatJob?.cancel()
        heartbeatJob = scope.launch {
            delay(60_000) // expect a ping every 20s; fail after 60s silence
            if (connected) {
                Log.w(TAG, "Heartbeat timeout — reconnecting")
                eventSource?.cancel()
            }
        }
    }

    private fun resetHeartbeatWatchdog() {
        startHeartbeatWatchdog()
    }
}

// ─────────────────────────────────────────────
// REALTIME EVENT SEALED CLASS
// ─────────────────────────────────────────────

sealed class RealtimeEvent {
    data object Connected : RealtimeEvent()
    data object Disconnected : RealtimeEvent()
    data object Heartbeat : RealtimeEvent()
    data class Error(val message: String) : RealtimeEvent()
    data class ComponentPatch(val payload: ComponentPatchPayload) : RealtimeEvent()
    data class FullRefresh(val reason: String) : RealtimeEvent()
    data class CacheInvalidated(val cacheKey: String) : RealtimeEvent()
    data class Unknown(val type: String, val data: String) : RealtimeEvent()
}

// ─────────────────────────────────────────────
// VIEWMODEL INTEGRATION
// ─────────────────────────────────────────────

/**
 * Bridges the SSEClient with the MVI ViewModel.
 * Translates [RealtimeEvent]s into [HomeIntent]s.
 *
 * Usage in [HomeViewModel].init:
 *   SSEBridge(sseClient, this).start(viewModelScope)
 */
class SSEBridge(
    private val client: SSEClient,
    private val viewModel: HomeViewModel,
) {
    fun start(scope: CoroutineScope) {
        scope.launch {
            client.events.collect { event ->
                when (event) {
                    is RealtimeEvent.FullRefresh -> {
                        Log.d(TAG, "SSE full refresh: ${event.reason}")
                        viewModel.process(HomeIntent.RefreshScreen)
                    }

                    is RealtimeEvent.CacheInvalidated -> {
                        Log.d(TAG, "SSE cache invalidated: ${event.cacheKey}")
                        // Trigger a background refresh (SWR: stale screen stays visible,
                        // fresh screen replaces it when ready)
                        viewModel.process(HomeIntent.RefreshScreen)
                    }

                    is RealtimeEvent.ComponentPatch -> {
                        Log.d(
                            TAG,
                            "SSE patch: component=${event.payload.componentId} op=${event.payload.operation}"
                        )
                        // For now, trigger full refresh on any patch
                        // Full partial-update support requires plumbing ComponentPatch through MVI
                        viewModel.process(HomeIntent.RefreshScreen)
                    }

                    is RealtimeEvent.Error -> {
                        Log.w(TAG, "SSE error: ${event.message}")
                        // Don't propagate to ViewModel — SSE errors are silent degradation
                    }

                    else -> { /* Connected/Heartbeat/Unknown — no action needed */
                    }
                }
            }
        }
    }
}
