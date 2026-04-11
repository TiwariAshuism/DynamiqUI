package com.example.sdui.navigation

import android.util.Log
import androidx.navigation.NavController
import androidx.navigation.NavGraph.Companion.findStartDestination
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

private const val TAG = "SduiNav"

private val MAIN_TAB_ROUTES = setOf(
    Screen.Home.route,
    Screen.ContinueWatching.route,
    Screen.Trending.route,
)

/**
 * Navigates to an already-resolved graph route (e.g. [RouteResolver] output). Shared by
 * [com.example.sdui.renderer.ActionHandler] and shell [HomeEffect] navigation.
 */
fun NavController.navigateWithSduiRules(
    scope: CoroutineScope,
    graphRoute: String,
) {
    scope.launch(Dispatchers.Main) {
        try {
            navigate(graphRoute) {
                if (graphRoute in MAIN_TAB_ROUTES) {
                    popUpTo(graph.findStartDestination().id) {
                        saveState = true
                    }
                    launchSingleTop = true
                    restoreState = true
                } else {
                    launchSingleTop = true
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Navigation failed for route: $graphRoute", e)
        }
    }
}

/**
 * Resolves a server-style route string then navigates with [navigateWithSduiRules].
 */
fun NavController.navigateSduiServerRoute(
    scope: CoroutineScope,
    serverRoute: String,
) {
    val trimmed = serverRoute.trim().trimStart('/')
    val graphRoute = RouteResolver.resolve(trimmed) ?: run {
        Log.e(TAG, "Unresolvable navigation route: $serverRoute")
        return
    }
    navigateWithSduiRules(scope, graphRoute)
}
