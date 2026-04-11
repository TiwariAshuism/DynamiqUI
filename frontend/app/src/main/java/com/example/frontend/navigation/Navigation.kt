package com.example.sdui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.navigation.navDeepLink
import com.example.sdui.ui.screen.SDUIScaffold

// ─────────────────────────────────────────────
// TYPE-SAFE ROUTE DEFINITIONS
// ─────────────────────────────────────────────

/**
 * Sealed class hierarchy for all navigation routes.
 *
 * Using a sealed class instead of raw strings:
 * - compile-time exhaustiveness in `when` expressions
 * - parameter encoding is encapsulated here, not scattered at call sites
 * - deep link URI pattern lives alongside route definition
 */
sealed class Screen(val route: String) {

    // ── Simple routes ────────────────────────────────────────
    data object Home : Screen("home")
    data object ContinueWatching : Screen("continue-watching")
    data object Trending : Screen("trending")
    data object Subscription : Screen("subscription/{action}") {
        fun createRoute(action: String) = "subscription/$action"
    }

    // ── Cinema screens ────────────────────────────────────────
    data object CinemaHome : Screen("cinema/home")
    data object CinemaNew : Screen("cinema/new")
    data object CinemaSearch : Screen("cinema/search") {
        fun createRoute(query: String = "") =
            if (query.isBlank()) "cinema/search" else "cinema/search?q=${query}"
    }

    data object CinemaDownloads : Screen("cinema/downloads")
    data object CinemaLibrary : Screen("cinema/library")
    data object CinemaProfile : Screen("cinema/profile")
    data object CinemaTop10 : Screen("cinema/top10")
    data object CinemaAwards : Screen("cinema/awards")
    data object CinemaBrowse : Screen("cinema/browse")
    data object CinemaNotifications : Screen("cinema/notifications")
    data object CinemaCollection : Screen("cinema/collection/{collectionId}") {
        const val ARG = "collectionId"
        fun createRoute(id: String) = "cinema/collection/$id"
    }

    data object CinemaDetail : Screen("cinema/detail/{contentId}") {
        const val ARG_CONTENT_ID = "contentId"
        fun createRoute(id: String) = "cinema/detail/$id"
        val deepLinkURI = "cinema://detail/{$ARG_CONTENT_ID}"
    }

    // ── Routes with required parameters ──────────────────────
    data object Detail : Screen("detail/{contentId}") {
        const val ARG_CONTENT_ID = "contentId"
        fun createRoute(contentId: String) = "detail/$contentId"

        // Deep link: myapp://detail/content_001
        val deepLinkURI = "myapp://detail/{$ARG_CONTENT_ID}"

        // Web deep link: https://watch.example.com/detail/content_001
        val webDeepLinkURI = "https://watch.example.com/detail/{$ARG_CONTENT_ID}"
    }

    data object Player : Screen("player/{contentId}") {
        const val ARG_CONTENT_ID = "contentId"
        const val ARG_RESUME = "resume"

        fun createRoute(contentId: String, resume: Boolean = false) =
            "player/$contentId?resume=$resume"

        val deepLinkURI = "myapp://player/{$ARG_CONTENT_ID}"
    }

    data object RecommendationRow : Screen("recommendations/{rowId}") {
        const val ARG_ROW_ID = "rowId"
        fun createRoute(rowId: String) = "recommendations/$rowId"
    }
}

// ─────────────────────────────────────────────
// NAV HOST
// ─────────────────────────────────────────────

@Composable
fun SDUINavHost(
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
    startDestination: String = Screen.Home.route,
) {
    NavHost(
        navController = navController,
        startDestination = startDestination,
        modifier = modifier,
    ) {

        // ── Home ────────────────────────────────────────────────
        composable(route = Screen.Home.route) {
            SDUIScaffold(navController = navController)
        }

        // ── Detail ──────────────────────────────────────────────
        composable(
            route = Screen.Detail.route,
            arguments = listOf(
                navArgument(Screen.Detail.ARG_CONTENT_ID) {
                    type = NavType.StringType
                },
            ),
            deepLinks = listOf(
                navDeepLink { uriPattern = Screen.Detail.deepLinkURI },
                navDeepLink { uriPattern = Screen.Detail.webDeepLinkURI },
            ),
        ) { backStackEntry ->
            val contentId = backStackEntry.arguments
                ?.getString(Screen.Detail.ARG_CONTENT_ID) ?: return@composable

            // Detail screen is also SDUI-driven — same renderer, different screen_id
            // SDUIDetailScreen(navController = navController, contentId = contentId)
            // Placeholder until detail screen is wired:
            SDUIScaffold(navController = navController)
        }

        // ── Player ──────────────────────────────────────────────
        composable(
            route = Screen.Player.route + "?resume={resume}",
            arguments = listOf(
                navArgument(Screen.Player.ARG_CONTENT_ID) {
                    type = NavType.StringType
                },
                navArgument(Screen.Player.ARG_RESUME) {
                    type = NavType.BoolType
                    defaultValue = false
                },
            ),
            deepLinks = listOf(
                navDeepLink { uriPattern = Screen.Player.deepLinkURI },
            ),
        ) { _ ->
            // PlayerScreen(...)
            SDUIScaffold(navController = navController)
        }

        // ── Continue Watching ───────────────────────────────────
        composable(route = Screen.ContinueWatching.route) {
            // SDUIListScreen("continue_watching")
            SDUIScaffold(navController = navController)
        }

        // ── Trending ────────────────────────────────────────────
        composable(route = Screen.Trending.route) {
            // SDUIListScreen("trending")
            SDUIScaffold(navController = navController)
        }

        // ── Subscription ────────────────────────────────────────
        composable(
            route = Screen.Subscription.route,
            arguments = listOf(
                navArgument("action") { type = NavType.StringType },
            ),
        ) { backStackEntry ->
            val action = backStackEntry.arguments?.getString("action") ?: "upgrade"
            // SubscriptionScreen(action)
            SDUIScaffold(navController = navController)
        }

        // ── Cinema Home ─────────────────────────────────────────
        composable(
            route = Screen.CinemaHome.route,
            enterTransition = { com.example.sdui.cinema.animations.navEnterTransition() },
            exitTransition = { com.example.sdui.cinema.animations.navExitTransition() },
            popEnterTransition = { com.example.sdui.cinema.animations.navPopEnterTransition() },
            popExitTransition = { com.example.sdui.cinema.animations.navPopExitTransition() },
        ) {
            com.example.sdui.cinema.screens.CinemaHomeScreen(navController = navController)
        }

        // ── Cinema Library ──────────────────────────────────────
        composable(
            route = Screen.CinemaLibrary.route,
            enterTransition = { com.example.sdui.cinema.animations.navEnterTransition() },
            exitTransition = { com.example.sdui.cinema.animations.navExitTransition() },
            popEnterTransition = { com.example.sdui.cinema.animations.navPopEnterTransition() },
            popExitTransition = { com.example.sdui.cinema.animations.navPopExitTransition() },
        ) {
            com.example.sdui.cinema.screens.CinemaLibraryScreen(navController = navController)
        }

        // ── Cinema Search ───────────────────────────────────────
        composable(
            route = Screen.CinemaSearch.route + "?q={q}",
            arguments = listOf(navArgument("q") { type = NavType.StringType; defaultValue = "" }),
            enterTransition = { com.example.sdui.cinema.animations.navEnterTransition() },
            exitTransition = { com.example.sdui.cinema.animations.navExitTransition() },
            popEnterTransition = { com.example.sdui.cinema.animations.navPopEnterTransition() },
            popExitTransition = { com.example.sdui.cinema.animations.navPopExitTransition() },
        ) { entry ->
            val query = entry.arguments?.getString("q") ?: ""
            com.example.sdui.cinema.screens.CinemaSearchScreen(
                navController = navController,
                initialQuery = query,
            )
        }

        // ── Cinema Detail ───────────────────────────────────────
        composable(
            route = Screen.CinemaDetail.route,
            arguments = listOf(navArgument(Screen.CinemaDetail.ARG_CONTENT_ID) {
                type = NavType.StringType
            }),
            deepLinks = listOf(navDeepLink { uriPattern = Screen.CinemaDetail.deepLinkURI }),
            enterTransition = { com.example.sdui.cinema.animations.navEnterTransition() },
            exitTransition = { com.example.sdui.cinema.animations.navExitTransition() },
            popEnterTransition = { com.example.sdui.cinema.animations.navPopEnterTransition() },
            popExitTransition = { com.example.sdui.cinema.animations.navPopExitTransition() },
        ) { entry ->
            val contentId =
                entry.arguments?.getString(Screen.CinemaDetail.ARG_CONTENT_ID) ?: return@composable
            com.example.sdui.cinema.screens.CinemaDetailScreen(
                navController = navController,
                contentId = contentId,
            )
        }

        // ── Cinema simple routes (shared composable) ────────────
        listOf(
            Screen.CinemaNew.route,
            Screen.CinemaDownloads.route,
            Screen.CinemaProfile.route,
            Screen.CinemaTop10.route,
            Screen.CinemaAwards.route,
            Screen.CinemaBrowse.route,
            Screen.CinemaNotifications.route,
        ).forEach { route ->
            composable(route) {
                com.example.sdui.cinema.screens.CinemaSimpleScreen(
                    navController = navController,
                    route = route,
                )
            }
        }

        composable(
            route = Screen.CinemaCollection.route,
            arguments = listOf(navArgument(Screen.CinemaCollection.ARG) {
                type = NavType.StringType
            }),
        ) { entry ->
            val id = entry.arguments?.getString(Screen.CinemaCollection.ARG) ?: return@composable
            com.example.sdui.cinema.screens.CinemaSimpleScreen(
                navController = navController,
                route = "cinema/collection/$id",
            )
        }
    }
}

// ─────────────────────────────────────────────
// ROUTE RESOLVER
// ─────────────────────────────────────────────

/**
 * RouteResolver converts server-side route strings to typed [Screen] instances.
 *
 * The server sends routes like "/detail/content_001" or "/player/c1?resume=true".
 * This resolver normalises them into NavController-compatible route strings.
 *
 * Why this exists: the server doesn't know the client's internal route format.
 * The resolver is the adapter layer between the BFF's semantic routes and the
 * NavController's URI template format.
 */
object RouteResolver {

    /**
     * Resolves a server-provided route string into the NavController route format.
     * Returns null if the route cannot be resolved (unrecognised pattern).
     */
    fun resolve(serverRoute: String): String? {
        val normalised = serverRoute.trimStart('/')

        return when {
            normalised == "home" || normalised.isEmpty() ->
                Screen.Home.route

            normalised.startsWith("detail/") -> {
                val contentId = normalised.removePrefix("detail/")
                Screen.Detail.createRoute(contentId)
            }

            normalised.startsWith("player/") -> {
                val rest = normalised.removePrefix("player/")
                val (contentId, query) = splitPathAndQuery(rest)
                val resume = query["resume"]?.toBooleanStrictOrNull() ?: false
                Screen.Player.createRoute(contentId, resume)
            }

            normalised == "continue-watching" ->
                Screen.ContinueWatching.route

            normalised == "trending" ->
                Screen.Trending.route

            normalised.startsWith("subscription/") -> {
                val action = normalised.removePrefix("subscription/")
                Screen.Subscription.createRoute(action)
            }

            normalised.startsWith("recommendations/") -> {
                val rowId = normalised.removePrefix("recommendations/")
                Screen.RecommendationRow.createRoute(rowId)
            }

            // ── Cinema routes ─────────────────────────────────────
            normalised == "cinema/home" || normalised == "home" && normalised.isEmpty() ->
                Screen.CinemaHome.route

            normalised == "cinema/library" || normalised == "library" ->
                Screen.CinemaLibrary.route

            normalised.startsWith("cinema/search") || normalised.startsWith("search") -> {
                val (_, query) = splitPathAndQuery(normalised)
                Screen.CinemaSearch.createRoute(query["q"] ?: "")
            }

            normalised.startsWith("cinema/detail/") -> {
                val id = normalised.removePrefix("cinema/detail/")
                Screen.CinemaDetail.createRoute(id)
            }

            normalised.startsWith("cinema/collection/") -> {
                val id = normalised.removePrefix("cinema/collection/")
                Screen.CinemaCollection.createRoute(id)
            }

            normalised == "cinema/new" -> Screen.CinemaNew.route
            normalised == "cinema/downloads" -> Screen.CinemaDownloads.route
            normalised == "cinema/profile" -> Screen.CinemaProfile.route
            normalised == "cinema/top10" -> Screen.CinemaTop10.route
            normalised == "cinema/awards" -> Screen.CinemaAwards.route
            normalised == "cinema/browse" -> Screen.CinemaBrowse.route
            normalised == "cinema/notifications" -> Screen.CinemaNotifications.route

            // Legacy short paths from navbar actions
            normalised == "new" -> Screen.CinemaNew.route
            normalised == "downloads" -> Screen.CinemaDownloads.route
            normalised == "profile" -> Screen.CinemaProfile.route
            normalised == "top10" -> Screen.CinemaTop10.route
            normalised == "awards" -> Screen.CinemaAwards.route
            normalised == "browse" -> Screen.CinemaBrowse.route
            normalised == "notifications" -> Screen.CinemaNotifications.route
            normalised.startsWith("collection/") -> {
                val id = normalised.removePrefix("collection/")
                Screen.CinemaCollection.createRoute(id)
            }

            else -> {
                android.util.Log.w("RouteResolver", "Unresolvable route: $serverRoute")
                null
            }
        }
    }

    private fun splitPathAndQuery(s: String): Pair<String, Map<String, String>> {
        val idx = s.indexOf('?')
        if (idx == -1) return Pair(s, emptyMap())
        val path = s.substring(0, idx)
        val query = s.substring(idx + 1)
            .split('&')
            .mapNotNull {
                val kv = it.split('=')
                if (kv.size == 2) kv[0] to kv[1] else null
            }
            .toMap()
        return Pair(path, query)
    }
}
