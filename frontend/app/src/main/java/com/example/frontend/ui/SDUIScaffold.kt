package com.example.sdui.ui.screen

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import androidx.navigation.compose.currentBackStackEntryAsState
import com.example.frontend.util.LocalUserContext
import com.example.frontend.util.UserContext
import com.example.sdui.designsystem.ServerDrivenThemeProvider
import com.example.sdui.designsystem.components.SDUIBottomNavBar
import com.example.sdui.designsystem.components.SDUITopBar
import com.example.sdui.designsystem.models.BottomNavConfig
import com.example.sdui.designsystem.models.DesignSystem
import com.example.sdui.designsystem.models.NavIcon
import com.example.sdui.designsystem.models.NavItem
import com.example.sdui.designsystem.models.NavbarConfig
import com.example.sdui.feature.home.HomeViewModel
import com.example.sdui.feature.home.mvi.ContentState
import com.example.sdui.feature.shell.CollectSduiShellEffects
import com.example.sdui.models.NavigatePayload
import com.example.sdui.models.UIAction
import com.example.sdui.navigation.Screen
import com.example.sdui.parser.SDUIParser
import com.example.sdui.renderer.ActionHandler
import com.example.sdui.renderer.SDUIRenderer

/**
 * SDUIScaffold wraps the entire screen in the server-driven design system.
 *
 * Architecture:
 *
 *   ServerDrivenThemeProvider(designSystem, navbar)   ← sets MaterialTheme from server tokens
 *     Scaffold
 *       topBar = SDUITopBar(navbar.top_bar)           ← server-driven logo + actions
 *       bottomBar = SDUIBottomNavBar(navbar.bottom_nav) ← server-driven nav items
 *       content = SDUIRenderer(screen)               ← server-driven page content
 *
 * Every pixel of color, every font size, every spacing value, every icon —
 * all come from the BFF response. The Android app is a pure rendering engine.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SDUIScaffold(
    navController: NavController,
) {
    val activity = LocalContext.current as ComponentActivity
    val viewModel: HomeViewModel = hiltViewModel(activity)

    val vmState by viewModel.state.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    LaunchedEffect(navBackStackEntry) {
        viewModel.loadForNavBackStackEntry(navBackStackEntry)
    }

    val actionHandler = remember(navController) {
        ActionHandler(
            navController = navController,
            context = context,
            apiClient = viewModel.apiClient,
            analyticsLogger = viewModel.analyticsLogger,
            scope = scope,
        )
    }

    LaunchedEffect(Unit) {
        actionHandler.register("add_to_watchlist") { action ->
            viewModel.addToWatchlist(action)
        }
        actionHandler.register("rate_content") { action ->
            viewModel.rateContent(action)
        }
    }

    val userContext = viewModel.userContext
    val snackbarHostState = remember { SnackbarHostState() }

    CollectSduiShellEffects(
        effects = viewModel.effects,
        navController = navController,
        snackbarHostState = snackbarHostState,
        analyticsLogger = viewModel.analyticsLogger,
        onProcessIntent = viewModel::process,
    )

    CompositionLocalProvider(LocalUserContext provides userContext) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            contentWindowInsets = WindowInsets(0.dp),
        ) { _ ->
            when (val cs = vmState.contentState) {
                is ContentState.Loading -> {
                    // Use default dark theme while loading
                    DefaultLoadingTheme {
                        LoadingScreen()
                    }
                }

                is ContentState.Error -> {
                    DefaultLoadingTheme {
                        ErrorScreen(
                            message = cs.message,
                            retryable = cs.retryable,
                            onRetry = viewModel::retry,
                        )
                    }
                }

                is ContentState.Success -> {
                    val designSystem =
                        cs.screen.designSystem ?: defaultDesignSystem(userContext)

                    val navbar = mergeNavbar(cs.screen.navbar)

                    LaunchedEffect(cs.screen.screenId) {
                        viewModel.analyticsLogger.logScreenView(cs.screen.screenId)
                    }

                    ServerDrivenThemeProvider(
                        designSystem = designSystem,
                        navbar = navbar,
                    ) {
                        PullToRefreshBox(
                            isRefreshing = vmState.isRefreshing,
                            onRefresh = viewModel::loadHomeScreen,
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            Scaffold(
                                topBar = {
                                    if (navbar.topBar != null) {
                                        SDUITopBar(
                                            navController = navController,
                                            actionHandler = actionHandler,
                                        )
                                    }
                                },
                                bottomBar = {
                                    if (navbar.bottomNav != null) {
                                        SDUIBottomNavBar(
                                            navController = navController,
                                            actionHandler = actionHandler,
                                        )
                                    }
                                },
                                contentWindowInsets = WindowInsets(0.dp),
                            ) { innerPadding ->
                                SDUIRenderer(
                                    component = cs.screen.screen,
                                    actionHandler = actionHandler,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(innerPadding)
                                        .let {
                                            if (navbar.topBar?.transparent == true)
                                                it.statusBarsPadding()
                                            else it
                                        },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Uses server [NavbarConfig] when it defines bottom items; otherwise supplies a
 * client default so [SDUIBottomNavBar] and [LocalNavbarConfig] are populated.
 * Graph [NavItem.route] values match [androidx.navigation] destinations (no leading slash).
 */
private fun mergeNavbar(server: NavbarConfig?): NavbarConfig {
    val bottom = server?.bottomNav?.takeIf { it.items.isNotEmpty() }
        ?: defaultMainBottomNav()
    return NavbarConfig(
        bottomNav = bottom,
        topBar = server?.topBar,
    )
}

private fun navigateTo(routePayload: String): UIAction = UIAction(
    type = "navigate",
    payload = SDUIParser.json.encodeToJsonElement(
        NavigatePayload.serializer(),
        NavigatePayload(route = routePayload),
    ),
)

private fun defaultMainBottomNav(): BottomNavConfig = BottomNavConfig(
    items = listOf(
        NavItem(
            id = "nav_home",
            label = "Home",
            icon = NavIcon(type = "material", value = "home_outlined"),
            activeIcon = NavIcon(type = "material", value = "home"),
            route = Screen.Home.route,
            action = navigateTo("/home"),
        ),
        NavItem(
            id = "nav_continue",
            label = "Continue",
            icon = NavIcon(type = "material", value = "play_arrow"),
            activeIcon = NavIcon(type = "material", value = "play_arrow"),
            route = Screen.ContinueWatching.route,
            action = navigateTo("/continue-watching"),
        ),
        NavItem(
            id = "nav_trending",
            label = "Trending",
            icon = NavIcon(type = "material", value = "star_outlined"),
            activeIcon = NavIcon(type = "material", value = "star"),
            route = Screen.Trending.route,
            action = navigateTo("/trending"),
        ),
    ),
)

// ─────────────────────────────────────────────
// FALLBACK DEFAULTS
// ─────────────────────────────────────────────

/**
 * Default design system used while the server response is loading.
 * Provides a sensible dark-mode Netflix-style appearance.
 */
private fun defaultDesignSystem(context: UserContext): DesignSystem {
    val isDark = true // in production: read from system setting
    return com.example.sdui.designsystem.models.DesignSystem(
        version = "default",
        mode = if (isDark) "dark" else "light",
        colors = com.example.sdui.designsystem.models.ColorTokens(),
        typography = com.example.sdui.designsystem.models.TypographyTokens(),
        spacing = com.example.sdui.designsystem.models.SpacingTokens(),
        radius = com.example.sdui.designsystem.models.RadiusTokens(),
        elevation = com.example.sdui.designsystem.models.ElevationTokens(),
        components = com.example.sdui.designsystem.models.ComponentTokens(),
    )
}

@Composable
private fun DefaultLoadingTheme(content: @Composable () -> Unit) {
    ServerDrivenThemeProvider(
        designSystem = defaultDesignSystem(UserContext()),
        content = content,
    )
}
