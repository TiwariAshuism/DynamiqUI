package com.example.sdui.ui.screen

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.activity.ComponentActivity
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import androidx.navigation.compose.currentBackStackEntryAsState
import com.example.frontend.util.LocalUserContext
import com.example.sdui.HomeViewModel
import com.example.sdui.ScreenUiState
import com.example.sdui.renderer.ActionHandler
import com.example.sdui.renderer.SDUIRenderer

/**
 * HomeScreen is the top-level Composable for the SDUI home screen.
 *
 * Responsibilities:
 * 1. Observe [HomeViewModel] state (Loading / Success / Error)
 * 2. Provide [LocalUserContext] for visibility evaluation
 * 3. Wire up [ActionHandler] with NavController
 * 4. Delegate all rendering to [SDUIRenderer] — HomeScreen itself
 *    knows nothing about component layouts
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    navController: NavController,
) {
    val activity = LocalContext.current as ComponentActivity
    val viewModel: HomeViewModel = hiltViewModel(activity)
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    LaunchedEffect(navBackStackEntry) {
        viewModel.loadForNavBackStackEntry(navBackStackEntry)
    }

    // Build action handler once — stable across recompositions
    val actionHandler = remember(navController) {
        ActionHandler(
            navController = navController,
            context = context,
            apiClient = viewModel.apiClient,
            analyticsLogger = viewModel.analyticsLogger,
            scope = scope,
        )
    }

    // Register custom actions (feature-specific — not in default handler set)
    LaunchedEffect(Unit) {
        actionHandler.register("add_to_watchlist") { action ->
            viewModel.addToWatchlist(action)
        }
        actionHandler.register("rate_content") { action ->
            viewModel.rateContent(action)
        }
    }

    // Provide user context for visibility rules down the entire tree
    val userContext = viewModel.userContext
    CompositionLocalProvider(LocalUserContext provides userContext) {
        Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
            PullToRefreshBox(
                isRefreshing = uiState is ScreenUiState.Loading,
                onRefresh = viewModel::loadHomeScreen,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                AnimatedContent(
                    targetState = uiState,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "screen_transition",
                ) { state ->
                    when (state) {
                        is ScreenUiState.Loading -> LoadingScreen()
                        is ScreenUiState.Error -> ErrorScreen(
                            message = state.message,
                            retryable = state.retryable,
                            onRetry = viewModel::retry,
                        )

                        is ScreenUiState.Success -> {
                            // Log screen view for analytics
                            LaunchedEffect(state.screen.screenId) {
                                viewModel.analyticsLogger.logScreenView(state.screen.screenId)
                            }

                            // Delegate entirely to the SDUI renderer
                            SDUIRenderer(
                                component = state.screen.screen,
                                actionHandler = actionHandler,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .statusBarsPadding(),
                            )
                        }
                    }
                }
            }
        }
    }
}

// ─────────────────────────────────────────────
// LOADING STATE
// ─────────────────────────────────────────────

@Composable
internal fun LoadingScreen() {
    // Shimmer skeleton that mirrors expected home layout
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
    ) {
        // Hero shimmer
        ShimmerBox(
            modifier = Modifier
                .fillMaxWidth()
                .height(400.dp)
        )
        Spacer(modifier = Modifier.height(16.dp))

        // Section header + row of cards
        repeat(3) {
            ShimmerBox(
                modifier = Modifier
                    .fillMaxWidth(0.4f)
                    .height(20.dp)
                    .padding(horizontal = 16.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))
            ShimmerRow()
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun ShimmerBox(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .shimmer(),
    )
}

@Composable
private fun ShimmerRow() {
    androidx.compose.foundation.layout.Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
    ) {
        repeat(4) {
            ShimmerBox(
                modifier = Modifier
                    .size(width = 120.dp, height = 180.dp)
                    .shimmer(),
            )
        }
    }
}

// Shimmer modifier — animates alpha for skeleton loading effect
private fun Modifier.shimmer(): Modifier = then(
    drawWithContent {
        drawContent()
        drawRect(color = Color.Gray.copy(alpha = 0.15f))
    },
)

// ─────────────────────────────────────────────
// ERROR STATE
// ─────────────────────────────────────────────

@Composable
internal fun ErrorScreen(
    message: String,
    retryable: Boolean,
    onRetry: () -> Unit,
) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(32.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.WifiOff,
                contentDescription = null,
                modifier = Modifier.size(48.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "Something went wrong",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            if (retryable) {
                Spacer(modifier = Modifier.height(24.dp))
                Button(onClick = onRetry) {
                    Text("Try again")
                }
            }
        }
    }
}
