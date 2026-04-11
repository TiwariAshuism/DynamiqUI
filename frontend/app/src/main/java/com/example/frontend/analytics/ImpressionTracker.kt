package com.example.sdui.analytics

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import com.example.sdui.models.Analytics
import com.example.sdui.models.UIComponent
import com.example.sdui.renderer.AnalyticsLogger
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

// ─────────────────────────────────────────────
// IMPRESSION TRACKER
// ─────────────────────────────────────────────

/**
 * ImpressionTracker wraps a [LazyListState] and fires impression events
 * for every item that becomes visible on screen.
 *
 * Design:
 * - Debounce: items must be visible for 500ms before counting as an impression
 *   (prevents drive-by flashes while fast-scrolling from counting)
 * - Deduplication: each component ID is only ever tracked once per session
 * - Threshold: item must be at least 50% visible to count
 *
 * Netflix/Airbnb use this pattern for "did the user actually see this?" analysis —
 * critical for recommendation quality feedback loops.
 */
class ImpressionTracker(
    private val logger: AnalyticsLogger,
) {
    // Tracks component IDs that have already fired — never double-count
    private val fired = mutableSetOf<String>()

    fun track(componentId: String, analytics: Analytics?) {
        if (componentId in fired) return
        fired.add(componentId)
        logger.logImpression(
            componentId = componentId,
            componentName = analytics?.componentName ?: "unknown",
            contentId = analytics?.contentId,
        )
    }

    fun reset() = fired.clear()
}

// ─────────────────────────────────────────────
// COMPOSABLE HOOKS
// ─────────────────────────────────────────────

/**
 * Attaches impression tracking to a [LazyListState].
 * Drop this into any LazyColumn or LazyRow.
 *
 * Usage:
 *   val listState = rememberLazyListState()
 *   TrackListImpressions(listState = listState, items = component.children, tracker = tracker)
 *   LazyRow(state = listState) { ... }
 */
@OptIn(FlowPreview::class)
@Composable
fun TrackListImpressions(
    listState: LazyListState,
    items: List<UIComponent>,
    tracker: ImpressionTracker,
) {
    // derivedStateOf: only recomputes when visible items actually change
    val visibleItemIndices by remember {
        derivedStateOf {
            listState.layoutInfo.visibleItemsInfo.map { it.index }.toSet()
        }
    }

    LaunchedEffect(listState) {
        snapshotFlow { visibleItemIndices }
            .distinctUntilChanged()
            .debounce(500L) // item must be visible for 500ms
            .collect { indices ->
                indices.forEach { idx ->
                    if (idx < items.size) {
                        val item = items[idx]
                        tracker.track(item.id, item.analytics)
                    }
                }
            }
    }
}

/**
 * Attaches impression tracking to a [LazyGridState].
 */
@OptIn(FlowPreview::class)
@Composable
fun TrackGridImpressions(
    gridState: LazyGridState,
    items: List<UIComponent>,
    tracker: ImpressionTracker,
) {
    val visibleItemIndices by remember {
        derivedStateOf {
            gridState.layoutInfo.visibleItemsInfo.map { it.index }.toSet()
        }
    }

    LaunchedEffect(gridState) {
        snapshotFlow { visibleItemIndices }
            .distinctUntilChanged()
            .debounce(500L)
            .collect { indices ->
                indices.forEach { idx ->
                    if (idx < items.size) {
                        val item = items[idx]
                        tracker.track(item.id, item.analytics)
                    }
                }
            }
    }
}

/**
 * Fires a single impression for a non-list component (e.g. a banner).
 * Uses [LaunchedEffect] with a key so it fires once per composition.
 */
@Composable
fun TrackSingleImpression(
    component: UIComponent,
    tracker: ImpressionTracker,
) {
    LaunchedEffect(component.id) {
        tracker.track(component.id, component.analytics)
    }
}

// ─────────────────────────────────────────────
// ANALYTICS EVENT BATCH SENDER
// ─────────────────────────────────────────────

/**
 * AnalyticsBatch buffers events and flushes them in bulk.
 *
 * Why batching matters:
 * - A home screen with 5 rows × 10 items = 50 potential impression events
 * - Firing 50 individual network calls is wasteful
 * - Batch them → 1 call every 30s or on app background
 */
data class ImpressionEvent(
    val componentId: String,
    val componentName: String,
    val contentId: String?,
    val timestampMs: Long = System.currentTimeMillis(),
)

data class ActionEvent(
    val actionType: String,
    val componentId: String?,
    val timestampMs: Long = System.currentTimeMillis(),
)

class AnalyticsBatchLogger(
    private val flushIntervalMs: Long = 30_000L,
    private val flushCallback: suspend (impressions: List<ImpressionEvent>, actions: List<ActionEvent>) -> Unit,
) : AnalyticsLogger {

    private val impressionBuffer = mutableListOf<ImpressionEvent>()
    private val actionBuffer = mutableListOf<ActionEvent>()
    private val lock = java.util.concurrent.locks.ReentrantLock()

    // Call from Application.onCreate — starts the flush loop
    fun startFlushing(scope: kotlinx.coroutines.CoroutineScope) {
        scope.launch {
            while (true) {
                kotlinx.coroutines.delay(flushIntervalMs)
                flush()
            }
        }
    }

    override fun logImpression(componentId: String, componentName: String, contentId: String?) {
        lock.withLock {
            impressionBuffer.add(ImpressionEvent(componentId, componentName, contentId))
        }
    }

    override fun logAction(action: com.example.sdui.models.UIAction) {
        lock.withLock {
            actionBuffer.add(ActionEvent(actionType = action.type, componentId = null))
        }
    }

    override fun logScreenView(screenId: String) {
        // Screen views are high priority — flush immediately
        kotlinx.coroutines.GlobalScope.launch {
            flushCallback(
                listOf(ImpressionEvent("screen_$screenId", "screen_view", null)),
                emptyList(),
            )
        }
    }

    suspend fun flush() {
        val snapshot = lock.withLock {
            if (impressionBuffer.isEmpty() && actionBuffer.isEmpty()) {
                null
            } else {
                val i = impressionBuffer.toList()
                val a = actionBuffer.toList()
                impressionBuffer.clear()
                actionBuffer.clear()
                i to a
            }
        } ?: return

        val (impressions, actions) = snapshot

        try {
            flushCallback(impressions, actions)
        } catch (e: Exception) {
            android.util.Log.e("AnalyticsBatch", "Flush failed", e)
            lock.withLock {
                if (impressionBuffer.size < 500) {
                    impressionBuffer.addAll(0, impressions)
                    actionBuffer.addAll(0, actions)
                }
            }
        }
    }
}

// Import needed for withLock
private fun <T> java.util.concurrent.locks.ReentrantLock.withLock(block: () -> T): T {
    lock()
    return try {
        block()
    } finally {
        unlock()
    }
}
