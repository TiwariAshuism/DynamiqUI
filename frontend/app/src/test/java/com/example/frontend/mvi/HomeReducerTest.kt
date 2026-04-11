package com.example.frontend.mvi

import com.example.sdui.feature.home.mvi.ContentState
import com.example.sdui.feature.home.mvi.HomeIntent
import com.example.sdui.feature.home.mvi.HomeReducer
import com.example.sdui.feature.home.mvi.HomeState
import com.example.sdui.feature.home.mvi.PaginationInfo
import com.example.sdui.models.ScreenMetadata
import com.example.sdui.models.ScreenResponse
import com.example.sdui.models.UIComponent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// ─────────────────────────────────────────────
// PURE REDUCER TESTS — no coroutines needed
// Reducers are the most important thing to test in MVI.
// They must be pure: same input always produces same output.
// ─────────────────────────────────────────────

class HomeReducerTest {

    private fun blankState() = HomeState()

    private fun successState(screen: ScreenResponse = mockScreen()) = HomeState(
        contentState = ContentState.Success(screen),
    )

    private fun mockScreen(abExperiment: String = "control") = ScreenResponse(
        schemaVersion = "2.1.0",
        requestId = "req_test",
        screenId = "home",
        ttlSeconds = 300,
        metadata = ScreenMetadata(
            userId = "u1",
            generatedAt = "2024-01-01T00:00:00Z",
            abExperiment = abExperiment
        ),
        screen = UIComponent(type = "container", id = "root", version = 1),
    )

    // ── LoadScreen ───────────────────────────────────────────────────────

    @Test
    fun `LoadScreen - transitions to Loading state`() {
        val state = HomeReducer.reduce(blankState(), HomeIntent.LoadScreen)
        assertTrue(state.contentState is ContentState.Loading)
    }

    @Test
    fun `LoadScreen - clears error banner`() {
        val state = HomeReducer.reduce(
            blankState().copy(errorBanner = "Some error"),
            HomeIntent.LoadScreen,
        )
        assertNull(state.errorBanner)
    }

    @Test
    fun `LoadScreen - is not refreshing`() {
        val state = HomeReducer.reduce(blankState(), HomeIntent.LoadScreen)
        assertFalse(state.isRefreshing)
    }

    // ── RefreshScreen ────────────────────────────────────────────────────

    @Test
    fun `RefreshScreen - marks isRefreshing true`() {
        val state = HomeReducer.reduce(successState(), HomeIntent.RefreshScreen)
        assertTrue(state.isRefreshing)
    }

    @Test
    fun `RefreshScreen - when Success, marks isStale true`() {
        val state = HomeReducer.reduce(successState(), HomeIntent.RefreshScreen)
        assertTrue(state.isStale)
    }

    @Test
    fun `RefreshScreen - when Loading, isStale stays false`() {
        val state = HomeReducer.reduce(blankState(), HomeIntent.RefreshScreen)
        assertFalse(state.isStale)
    }

    // ── StaleScreenReceived ──────────────────────────────────────────────

    @Test
    fun `StaleScreenReceived - sets Success content state`() {
        val screen = mockScreen()
        val state = HomeReducer.reduce(blankState(), HomeIntent.StaleScreenReceived(screen))
        assertTrue(state.contentState is ContentState.Success)
        assertEquals(screen, (state.contentState as ContentState.Success).screen)
    }

    @Test
    fun `StaleScreenReceived - marks isStale and isRefreshing`() {
        val state = HomeReducer.reduce(blankState(), HomeIntent.StaleScreenReceived(mockScreen()))
        assertTrue(state.isStale)
        assertTrue(state.isRefreshing)
    }

    // ── FreshScreenReceived ──────────────────────────────────────────────

    @Test
    fun `FreshScreenReceived - clears stale and refreshing flags`() {
        val staleState = blankState().copy(isStale = true, isRefreshing = true)
        val state = HomeReducer.reduce(staleState, HomeIntent.FreshScreenReceived(mockScreen()))
        assertFalse(state.isStale)
        assertFalse(state.isRefreshing)
    }

    @Test
    fun `FreshScreenReceived - updates active experiments from metadata`() {
        val screen = mockScreen(abExperiment = "variant_b")
        val state = HomeReducer.reduce(blankState(), HomeIntent.FreshScreenReceived(screen))
        assertEquals("variant_b", state.activeExperiments["hero_banner_experiment"])
    }

    @Test
    fun `FreshScreenReceived - control variant recorded`() {
        val screen = mockScreen(abExperiment = "control")
        val state = HomeReducer.reduce(blankState(), HomeIntent.FreshScreenReceived(screen))
        assertEquals("control", state.activeExperiments["hero_banner_experiment"])
    }

    // ── Watchlist ────────────────────────────────────────────────────────

    @Test
    fun `AddToWatchlist - adds contentId to set`() {
        val state = HomeReducer.reduce(blankState(), HomeIntent.AddToWatchlist("content_001"))
        assertTrue("content_001" in state.watchlistIds)
    }

    @Test
    fun `AddToWatchlist - is idempotent`() {
        val afterFirst = HomeReducer.reduce(blankState(), HomeIntent.AddToWatchlist("content_001"))
        val afterSecond = HomeReducer.reduce(afterFirst, HomeIntent.AddToWatchlist("content_001"))
        assertEquals(1, afterSecond.watchlistIds.size)
    }

    @Test
    fun `RemoveFromWatchlist - removes contentId from set`() {
        val withItem = blankState().copy(watchlistIds = setOf("content_001", "content_002"))
        val state = HomeReducer.reduce(withItem, HomeIntent.RemoveFromWatchlist("content_001"))
        assertFalse("content_001" in state.watchlistIds)
        assertTrue("content_002" in state.watchlistIds)
    }

    @Test
    fun `RemoveFromWatchlist - noop when item not present`() {
        val state = HomeReducer.reduce(blankState(), HomeIntent.RemoveFromWatchlist("not_here"))
        assertTrue(state.watchlistIds.isEmpty())
    }

    // ── ExperimentExposed ────────────────────────────────────────────────

    @Test
    fun `ExperimentExposed - records variant`() {
        val state = HomeReducer.reduce(
            blankState(),
            HomeIntent.ExperimentExposed("new_card_design", "variant_a"),
        )
        assertEquals("variant_a", state.activeExperiments["new_card_design"])
    }

    @Test
    fun `ExperimentExposed - subsequent exposure overwrites`() {
        val afterFirst = HomeReducer.reduce(
            blankState(),
            HomeIntent.ExperimentExposed("exp", "control"),
        )
        val afterSecond = HomeReducer.reduce(
            afterFirst,
            HomeIntent.ExperimentExposed("exp", "variant_b"),
        )
        assertEquals("variant_b", afterSecond.activeExperiments["exp"])
    }

    // ── LoadNextPage ─────────────────────────────────────────────────────

    @Test
    fun `LoadNextPage - sets isLoading on the list`() {
        val withPagination = blankState().copy(
            paginationState = mapOf(
                "carousel_1" to PaginationInfo("carousel_1", "https://api/recs?page=2"),
            ),
        )
        val state = HomeReducer.reduce(withPagination, HomeIntent.LoadNextPage("carousel_1"))
        assertTrue(state.paginationState["carousel_1"]?.isLoading == true)
    }

    @Test
    fun `LoadNextPage - noop when no pagination info for list`() {
        val before = blankState()
        val after = HomeReducer.reduce(before, HomeIntent.LoadNextPage("unknown_list"))
        assertEquals(before.paginationState, after.paginationState)
    }

    @Test
    fun `LoadNextPage - noop when no next page url`() {
        val withExhausted = blankState().copy(
            paginationState = mapOf(
                "carousel_1" to PaginationInfo("carousel_1", nextPageUrl = null, hasMore = false),
            ),
        )
        val state = HomeReducer.reduce(withExhausted, HomeIntent.LoadNextPage("carousel_1"))
        assertFalse(state.paginationState["carousel_1"]?.isLoading ?: false)
    }

    // ── State convenience property ────────────────────────────────────────

    @Test
    fun `HomeState screen - returns null when Loading`() {
        assertNull(blankState().screen)
    }

    @Test
    fun `HomeState screen - returns screen when Success`() {
        val screen = mockScreen()
        val state = successState(screen)
        assertEquals(screen, state.screen)
    }

    // ── Reducer purity ────────────────────────────────────────────────────

    @Test
    fun `reducer is pure - same input always produces same output`() {
        val intent = HomeIntent.AddToWatchlist("content_abc")
        val initial = blankState()
        val result1 = HomeReducer.reduce(initial, intent)
        val result2 = HomeReducer.reduce(initial, intent)
        assertEquals(result1, result2)
    }

    @Test
    fun `reducer does not mutate input state`() {
        val initial = blankState()
        val copy = initial.copy()
        HomeReducer.reduce(initial, HomeIntent.AddToWatchlist("c1"))
        assertEquals(copy, initial) // original unchanged
    }
}
