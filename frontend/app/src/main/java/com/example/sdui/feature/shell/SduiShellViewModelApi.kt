package com.example.sdui.feature.shell

import com.example.sdui.feature.home.mvi.HomeEffect
import com.example.sdui.feature.home.mvi.HomeIntent
import com.example.sdui.feature.home.mvi.HomeState
import com.example.sdui.renderer.AnalyticsLogger
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * Contract for the root SDUI shell `ViewModel`.
 *
 * Template for another tab or flow: add an `mvi` package (Intent, State, Effect, Reducer), a
 * `ViewModel` with state, effects, and `process`, plus `domain` use cases for fetch, SWR, and
 * pagination. In the host composable, collect `effects` with `CollectSduiShellEffects` so
 * navigation, snackbars, and system work stay out of the VM.
 */
interface SduiShellViewModelApi {
    val state: StateFlow<HomeState>
    val effects: Flow<HomeEffect>
    val analyticsLogger: AnalyticsLogger
    fun process(intent: HomeIntent)
}
