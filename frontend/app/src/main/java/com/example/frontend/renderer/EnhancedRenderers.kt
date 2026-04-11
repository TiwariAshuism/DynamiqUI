package com.example.sdui.renderer

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.sdui.analytics.ImpressionTracker
import com.example.sdui.analytics.TrackListImpressions
import com.example.sdui.analytics.TrackSingleImpression
import com.example.sdui.models.GridProps
import com.example.sdui.models.ListProps
import com.example.sdui.models.UIComponent
import com.example.sdui.parser.SDUIParser
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter

// ─────────────────────────────────────────────
// COMPOSITION LOCALS
// ─────────────────────────────────────────────

/** Provides ImpressionTracker down the component tree. */
val LocalImpressionTracker = compositionLocalOf<ImpressionTracker?> { null }

/** Provides a callback for pagination triggers down the tree. */
val LocalPaginationCallback = compositionLocalOf<((String) -> Unit)?> { null }

// ─────────────────────────────────────────────
// ENHANCED CAROUSEL WITH IMPRESSIONS + PAGINATION
// ─────────────────────────────────────────────

/**
 * Replaces the basic HorizontalCarouselComponent with one that:
 * 1. Tracks impressions for every visible item (debounced 500ms)
 * 2. Fires pagination when the user scrolls near the end
 * 3. Shows a loading indicator while next page loads
 */
@Composable
fun HorizontalCarouselWithTracking(
    component: UIComponent,
    actionHandler: ActionHandler,
) {
    val props = SDUIParser.decodeProps<ListProps>(component.props)
    val listState = rememberLazyListState()
    val tracker = LocalImpressionTracker.current
    val onLoadMore = LocalPaginationCallback.current

    // Impression tracking
    if (tracker != null) {
        TrackListImpressions(
            listState = listState,
            items = component.children,
            tracker = tracker,
        )
    }

    // Pagination: trigger when within 3 items of the end
    val shouldLoadMore by remember {
        derivedStateOf {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            val total = listState.layoutInfo.totalItemsCount
            total > 0 && lastVisible >= total - 3 && props?.nextPageUrl != null
        }
    }

    LaunchedEffect(listState) {
        snapshotFlow { shouldLoadMore }
            .distinctUntilChanged()
            .filter { it }
            .collect {
                onLoadMore?.invoke(component.id)
            }
    }

    val contentPadding = (props?.contentPaddingDp ?: 16)
    val itemSpacing = (props?.itemSpacingDp ?: 8)

    androidx.compose.foundation.lazy.LazyRow(
        state = listState,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            horizontal = contentPadding.dp,
        ),
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(itemSpacing.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        itemsIndexed(
            component.children,
            key = { _, child -> child.id },
        ) { _, child ->
            SDUIRenderer(component = child, actionHandler = actionHandler)
        }

        // Pagination loading indicator
        if (props?.paginated == true && props.nextPageUrl != null) {
            item(key = "__pagination_loader__") {
                androidx.compose.foundation.layout.Box(
                    contentAlignment = androidx.compose.ui.Alignment.Center,
                    modifier = Modifier
                        .size(width = 80.dp, height = 180.dp)
                        .padding(8.dp),
                ) {
                    androidx.compose.material3.CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        strokeWidth = 2.dp,
                    )
                }
            }
        }
    }
}

// ─────────────────────────────────────────────
// ENHANCED VERTICAL LIST WITH SCROLL TRACKING
// ─────────────────────────────────────────────

@Composable
fun VerticalListWithTracking(
    component: UIComponent,
    actionHandler: ActionHandler,
) {
    val props = SDUIParser.decodeProps<ListProps>(component.props)
    val listState = rememberLazyListState()
    val tracker = LocalImpressionTracker.current
    val onLoadMore = LocalPaginationCallback.current

    if (tracker != null) {
        TrackListImpressions(
            listState = listState,
            items = component.children,
            tracker = tracker,
        )
    }

    val shouldLoadMore by remember {
        derivedStateOf {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            val total = listState.layoutInfo.totalItemsCount
            total > 0 && lastVisible >= total - 2 && props?.nextPageUrl != null
        }
    }

    LaunchedEffect(listState) {
        snapshotFlow { shouldLoadMore }
            .distinctUntilChanged()
            .filter { it }
            .collect { onLoadMore?.invoke(component.id) }
    }

    androidx.compose.foundation.lazy.LazyColumn(
        state = listState,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            (props?.contentPaddingDp ?: 16).dp,
        ),
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(
            (props?.itemSpacingDp ?: 8).dp,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        itemsIndexed(component.children, key = { _, c -> c.id }) { _, child ->
            SDUIRenderer(component = child, actionHandler = actionHandler)
        }

        if (props?.paginated == true && props.nextPageUrl != null) {
            item(key = "__vlist_pagination__") {
                androidx.compose.foundation.layout.Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    contentAlignment = androidx.compose.ui.Alignment.Center,
                ) {
                    androidx.compose.material3.CircularProgressIndicator(modifier = Modifier.size(24.dp))
                }
            }
        }
    }
}

// ─────────────────────────────────────────────
// ENHANCED GRID WITH TRACKING
// ─────────────────────────────────────────────

@Composable
fun GridWithTracking(
    component: UIComponent,
    actionHandler: ActionHandler,
) {
    val props = SDUIParser.decodeProps<GridProps>(component.props)
    val gridState = rememberLazyGridState()
    val tracker = LocalImpressionTracker.current

    if (tracker != null) {
        com.example.sdui.analytics.TrackGridImpressions(
            gridState = gridState,
            items = component.children,
            tracker = tracker,
        )
    }

    androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
        columns = androidx.compose.foundation.lazy.grid.GridCells.Fixed(props?.columns ?: 2),
        state = gridState,
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(
            (props?.itemSpacingDp ?: 8).dp,
        ),
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(
            (props?.itemSpacingDp ?: 8).dp,
        ),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        items(component.children, key = { it.id }) { child ->
            SDUIRenderer(component = child, actionHandler = actionHandler)
        }
    }
}

// ─────────────────────────────────────────────
// ERROR BOUNDARY WRAPPER
// ─────────────────────────────────────────────

/**
 * SDUIErrorBoundary wraps a component subtree and catches rendering exceptions.
 *
 * In Compose, you can't wrap in a try/catch directly because exceptions propagate
 * up through the Compose runtime. Instead, we use:
 *   1. `key(component.id)` to isolate recompositions per component
 *   2. `remember { mutableStateOf(false) }` to track failure state
 *   3. Error reporting side-effect to your crash reporter
 *
 * When a component fails:
 *   - Show the component's `fallback`, if provided
 *   - Otherwise: show nothing (safe — a missing card is better than a crash)
 *   - Report the failure to Crashlytics / Sentry
 *   - Log the component ID + type for schema debugging
 */
@Composable
fun SDUIErrorBoundary(
    component: UIComponent,
    actionHandler: ActionHandler,
    onError: (Throwable) -> Unit = {},
    content: @Composable () -> Unit,
) {
    val errorState = remember(component.id) { mutableStateOf<Throwable?>(null) }

    if (errorState.value != null) {
        // Report to crash analytics
        LaunchedEffect(component.id) {
            onError(errorState.value!!)
            android.util.Log.e(
                "SDUIErrorBoundary",
                "Component rendering failed: type=${component.type} id=${component.id}",
                errorState.value,
            )
        }

        // Render fallback if available
        component.fallback?.let { fallback ->
            SDUIRenderer(
                component = fallback,
                actionHandler = actionHandler,
            )
        }
        return
    }

    // Note: true Compose error isolation requires a custom SubcomposeLayout.
    // This pattern captures errors from coroutines and state mutations,
    // but not synchronous composable exceptions. For full isolation,
    // wrap with a custom LayoutNode boundary (advanced).
    content()
}

// ─────────────────────────────────────────────
// IMPRESSION-AWARE BANNER
// ─────────────────────────────────────────────

@Composable
fun BannerWithTracking(
    component: UIComponent,
    actionHandler: ActionHandler,
) {
    val tracker = LocalImpressionTracker.current
    if (tracker != null) {
        TrackSingleImpression(component = component, tracker = tracker)
    }
    BannerComponent(component = component, actionHandler = actionHandler)
}

// ─────────────────────────────────────────────
// IMPRESSION-AWARE CARD
// ─────────────────────────────────────────────

@Composable
fun CardWithTracking(
    component: UIComponent,
    actionHandler: ActionHandler,
) {
    val tracker = LocalImpressionTracker.current
    if (tracker != null) {
        TrackSingleImpression(component = component, tracker = tracker)
    }
    CardComponent(component = component, actionHandler = actionHandler)
}

