package com.example.sdui.feature.shell

import android.widget.Toast
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavController
import com.example.sdui.feature.home.mvi.HomeEffect
import com.example.sdui.feature.home.mvi.HomeIntent
import com.example.sdui.navigation.navigateSduiServerRoute
import com.example.sdui.renderer.AnalyticsLogger
import kotlinx.coroutines.flow.Flow

/**
 * Single place to turn [HomeEffect] into UI / system side effects for the main SDUI shell.
 * Keeps [com.example.sdui.feature.home.HomeViewModel] free of Android UI details.
 */
@Composable
fun CollectSduiShellEffects(
    effects: Flow<HomeEffect>,
    navController: NavController,
    snackbarHostState: SnackbarHostState,
    analyticsLogger: AnalyticsLogger,
    onProcessIntent: (HomeIntent) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(effects, navController, snackbarHostState, analyticsLogger) {
        effects.collect { effect ->
            when (effect) {
                is HomeEffect.Navigate -> {
                    navController.navigateSduiServerRoute(scope, effect.route)
                }

                HomeEffect.NavigateBack -> {
                    navController.popBackStack()
                }

                is HomeEffect.OpenDeepLink -> openDeepLinkOrFallback(
                    context,
                    effect.uri,
                    effect.fallbackUrl,
                )

                is HomeEffect.ShowSnackbar -> {
                    val result = snackbarHostState.showSnackbar(
                        message = effect.message,
                        actionLabel = effect.action?.label,
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        effect.action?.let { action ->
                            onProcessIntent(action.intent)
                        }
                    }
                }

                is HomeEffect.ShowToast -> {
                    Toast.makeText(context, effect.message, Toast.LENGTH_SHORT).show()
                }

                is HomeEffect.TrackExperimentExposure -> {
                    analyticsLogger.logExperimentExposure(effect.name, effect.variant)
                }

                is HomeEffect.TrackConversion -> {
                    analyticsLogger.logConversion(effect.experimentName, effect.eventName)
                }

                is HomeEffect.ShareContent -> sharePlainText(context, effect.title, effect.url)

                is HomeEffect.RefreshAccessibilityFocus -> {
                    // Optional: request focus on a semantics node by id in a future iteration.
                }
            }
        }
    }
}
