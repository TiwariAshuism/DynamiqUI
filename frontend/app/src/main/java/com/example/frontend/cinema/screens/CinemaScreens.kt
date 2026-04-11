package com.example.sdui.cinema.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import com.example.sdui.cinema.CinemaScreenViewModel
import com.example.sdui.cinema.components.CinemaScaffold
import com.example.sdui.designsystem.ServerDrivenThemeProvider
import com.example.sdui.renderer.SDUIRenderer

// ─────────────────────────────────────────────
// SHARED SCREEN PATTERN
// Every Cinema screen follows the same 3-step pattern:
//   1. ViewModel fetches ScreenResponseV2 from /v1/cinema/<screen>
//   2. ServerDrivenThemeProvider compiles design tokens → MaterialTheme
//   3. CinemaScaffold wraps: CinemaTopBar + content + CinemaBottomNavBar
//      content = LazyColumn { SDUIRenderer(response.screen) }
//
// Zero layout logic lives in the Composable — it's a pure renderer.
// ─────────────────────────────────────────────

// ─────────────────────────────────────────────
// CINEMA HOME SCREEN
// ─────────────────────────────────────────────

@Composable
fun CinemaHomeScreen(
    navController: NavController,
    viewModel: CinemaScreenViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()

    LaunchedEffect(Unit) { viewModel.load("cinema/home") }

    CinemaScreenContent(
        state = state,
        navController = navController,
        onRetry = { viewModel.load("cinema/home") },
    )
}

// ─────────────────────────────────────────────
// CINEMA LIBRARY SCREEN
// ─────────────────────────────────────────────

@Composable
fun CinemaLibraryScreen(
    navController: NavController,
    viewModel: CinemaScreenViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()

    LaunchedEffect(Unit) { viewModel.load("cinema/library") }

    CinemaScreenContent(
        state = state,
        navController = navController,
        onRetry = { viewModel.load("cinema/library") },
    )
}

// ─────────────────────────────────────────────
// CINEMA SEARCH SCREEN
// ─────────────────────────────────────────────

@Composable
fun CinemaSearchScreen(
    navController: NavController,
    initialQuery: String = "",
    viewModel: CinemaScreenViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    val endpoint = if (initialQuery.isBlank()) "cinema/search"
    else "cinema/search?q=$initialQuery"

    LaunchedEffect(initialQuery) { viewModel.load(endpoint) }

    CinemaScreenContent(
        state = state,
        navController = navController,
        onRetry = { viewModel.load(endpoint) },
    )
}

// ─────────────────────────────────────────────
// CINEMA DETAIL SCREEN
// ─────────────────────────────────────────────

@Composable
fun CinemaDetailScreen(
    navController: NavController,
    contentId: String,
    viewModel: CinemaScreenViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()

    LaunchedEffect(contentId) { viewModel.load("cinema/detail/$contentId") }

    CinemaScreenContent(
        state = state,
        navController = navController,
        onRetry = { viewModel.load("cinema/detail/$contentId") },
    )
}

// ─────────────────────────────────────────────
// CINEMA SIMPLE SCREEN
// Used for: New, Downloads, Profile, Top10, Awards, Browse, Notifications, Collection
// Just passes the route to the BFF and renders whatever comes back.
// ─────────────────────────────────────────────

@Composable
fun CinemaSimpleScreen(
    navController: NavController,
    route: String,
    viewModel: CinemaScreenViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    val endpoint = route.trimStart('/')

    LaunchedEffect(route) { viewModel.load(endpoint) }

    CinemaScreenContent(
        state = state,
        navController = navController,
        onRetry = { viewModel.load(endpoint) },
    )
}

// ─────────────────────────────────────────────
// SHARED CONTENT RENDERER
// Handles Loading / Error / Success states.
// On Success: wraps with ServerDrivenThemeProvider + CinemaScaffold.
// ─────────────────────────────────────────────

@Composable
private fun CinemaScreenContent(
    state: CinemaScreenViewModel.State,
    navController: NavController,
    onRetry: () -> Unit,
) {
    when (state) {
        is CinemaScreenViewModel.State.Loading -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF131313)),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(color = Color(0xFFE50914), strokeWidth = 2.dp)
            }
        }

        is CinemaScreenViewModel.State.Error -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF131313)),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Text(state.message, color = Color(0xFF9A9A9A), fontSize = 14.sp)
                    com.example.sdui.designsystem.components.ThemedButton(
                        component = com.example.sdui.models.UIComponent(
                            type = "button", id = "retry_btn", version = 1,
                            props = kotlinx.serialization.json.buildJsonObject {
                                put("label", kotlinx.serialization.json.JsonPrimitive("Try Again"))
                                put("variant", kotlinx.serialization.json.JsonPrimitive("primary"))
                            },
                        ),
                        onClick = onRetry,
                    )
                }
            }
        }

        is CinemaScreenViewModel.State.Success -> {
            val response = state.response

            // Apply the server's design system as MaterialTheme for this screen
            ServerDrivenThemeProvider(
                designSystem = response.designSystem,
                navbar = response.navbar,
            ) {
                CinemaScaffold(
                    navController = navController,
                    actionHandler = state.actionHandler,
                    navbarConfig = response.navbar,
                ) { padding ->
                    LazyColumn(
                        contentPadding = padding,
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xFF131313)),
                    ) {
                        item {
                            SDUIRenderer(
                                component = response.screen,
                                actionHandler = state.actionHandler,
                            )
                        }
                    }
                }
            }
        }
    }
}
