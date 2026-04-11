package com.example.sdui.renderer

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.navigation.NavController
import com.example.sdui.models.APICallPayload
import com.example.sdui.models.DeepLinkPayload
import com.example.sdui.models.NavigatePayload
import com.example.sdui.models.UIAction
import com.example.sdui.navigation.RouteResolver
import com.example.sdui.navigation.Screen
import com.example.sdui.parser.SDUIParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

private const val TAG = "ActionHandler"

/**
 * ActionHandler is the single point of entry for all SDUI-driven interactions.
 *
 * Responsibilities:
 * - Dispatch action to the correct handler based on `type`
 * - Decode typed payload from raw JsonElement
 * - Execute side effects: navigation, API calls, deep links
 * - Emit analytics events alongside each action
 *
 * New action types can be added without touching existing code (open/closed).
 */
class ActionHandler(
    private val navController: NavController?,
    private val context: Context,
    private val apiClient: SDUIApiClient,
    private val analyticsLogger: AnalyticsLogger,
    private val scope: CoroutineScope,
) {
    // Registry of type → handler function (open for extension)
    private val handlers = mutableMapOf<String, (UIAction) -> Unit>()

    init {
        registerDefaultHandlers()
    }

    fun handle(action: UIAction) {
        Log.d(TAG, "Handling action: type=${action.type}")
        analyticsLogger.logAction(action)

        val handler = handlers[action.type]
        if (handler != null) {
            handler(action)
        } else {
            Log.w(TAG, "No handler registered for action type: '${action.type}'")
        }
    }

    /**
     * Register a custom action handler.
     * Useful for feature-specific actions (e.g., "add_to_watchlist", "share_content").
     */
    fun register(type: String, handler: (UIAction) -> Unit) {
        handlers[type] = handler
    }

    // ─────────────────────────────────────────────
    // DEFAULT HANDLERS
    // ─────────────────────────────────────────────

    private fun registerDefaultHandlers() {
        handlers["navigate"] = ::handleNavigate
        handlers["api_call"] = ::handleApiCall
        handlers["deep_link"] = ::handleDeepLink
        handlers["share"] = ::handleShare
        handlers["dismiss"] = ::handleDismiss
    }

    private fun handleNavigate(action: UIAction) {
        val payload = SDUIParser.decodeActionPayload<NavigatePayload>(action.payload)
            ?: run {
                Log.e(TAG, "navigate: failed to decode payload")
                return
            }

        // Build the navigation route with params
        // e.g., route="/detail/{contentId}" + params={"contentId": "abc"}
        val resolvedRoute = payload.params.entries.fold(payload.route) { route, (key, value) ->
            route.replace("{$key}", value)
        }

        // BFF sends "/detail/id"; NavHost routes are "detail/{contentId}" (no leading slash).
        val graphRoute = RouteResolver.resolve(resolvedRoute)
        if (graphRoute == null) {
            Log.e(TAG, "Unresolvable navigation route: $resolvedRoute")
            return
        }

        Log.d(
            TAG,
            "Navigating: server=$resolvedRoute graph=$graphRoute transition=${payload.transition}",
        )

        // Execute on main thread — NavController is not thread-safe
        scope.launch(Dispatchers.Main) {
            try {
                val controller = navController ?: run {
                    Log.e(TAG, "navigate: NavController is null for route $graphRoute")
                    return@launch
                }
                val isMainTab = graphRoute in MAIN_TAB_ROUTES
                controller.navigate(graphRoute) {
                    if (isMainTab) {
                        popUpTo(controller.graph.startDestinationId) {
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

    private companion object {
        val MAIN_TAB_ROUTES = setOf(
            Screen.Home.route,
            Screen.ContinueWatching.route,
            Screen.Trending.route,
        )
    }

    private fun handleApiCall(action: UIAction) {
        val payload = SDUIParser.decodeActionPayload<APICallPayload>(action.payload)
            ?: run {
                Log.e(TAG, "api_call: failed to decode payload")
                return
            }

        scope.launch(Dispatchers.IO) {
            try {
                val result = apiClient.execute(payload)
                Log.d(TAG, "API call succeeded: ${payload.url}, status=${result.statusCode}")
            } catch (e: Exception) {
                Log.e(TAG, "API call failed: ${payload.url}", e)
            }
        }
    }

    private fun handleDeepLink(action: UIAction) {
        val payload = SDUIParser.decodeActionPayload<DeepLinkPayload>(action.payload)
            ?: return

        scope.launch(Dispatchers.Main) {
            try {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(payload.uri)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                if (intent.resolveActivity(context.packageManager) != null) {
                    context.startActivity(intent)
                } else if (payload.fallbackUrl != null) {
                    // Fallback to browser
                    val fallback =
                        Intent(Intent.ACTION_VIEW, Uri.parse(payload.fallbackUrl)).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                    context.startActivity(fallback)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Deep link failed: ${payload.uri}", e)
            }
        }
    }

    private fun handleShare(action: UIAction) {
        val title = action.payload?.let {
            SDUIParser.json.decodeFromJsonElement(
                kotlinx.serialization.json.JsonObject.serializer(),
                it
            ).get("title")?.toString()?.trim('"') ?: "Check this out"
        } ?: "Check this out"

        val url = action.payload?.let {
            SDUIParser.json.decodeFromJsonElement(
                kotlinx.serialization.json.JsonObject.serializer(),
                it
            ).get("url")?.toString()?.trim('"') ?: ""
        } ?: ""

        scope.launch(Dispatchers.Main) {
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, title)
                putExtra(Intent.EXTRA_TEXT, url)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(Intent.createChooser(shareIntent, title).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
        }
    }

    private fun handleDismiss(action: UIAction) {
        scope.launch(Dispatchers.Main) {
            navController?.popBackStack()
        }
    }
}

// ─────────────────────────────────────────────
// SUPPORTING INTERFACES
// ─────────────────────────────────────────────

/**
 * SDUIApiClient abstracts the HTTP layer for api_call actions.
 * Inject a real Retrofit/OkHttp impl in production.
 */
interface SDUIApiClient {
    data class APIResult(val statusCode: Int, val body: String?)

    suspend fun execute(payload: APICallPayload): APIResult
}

/**
 * AnalyticsLogger emits action events to your analytics pipeline.
 * Inject a real impl (Firebase, Amplitude, etc.) in production.
 */
interface AnalyticsLogger {
    fun logAction(action: UIAction)
    fun logImpression(componentId: String, componentName: String, contentId: String?)
    fun logScreenView(screenId: String)
}
