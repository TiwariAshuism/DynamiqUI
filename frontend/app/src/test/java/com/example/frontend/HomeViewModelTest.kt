package com.example.frontend

import androidx.arch.core.executor.testing.InstantTaskExecutorRule
import com.example.frontend.models.CardUIComponent
import com.example.frontend.models.ContainerUIComponent
import com.example.frontend.models.HorizontalCarouselUIComponent
import com.example.frontend.models.ScreenMetadata
import com.example.frontend.models.ScreenResponse
import com.example.frontend.models.UIComponent
import com.example.frontend.renderer.AnalyticsLogger
import com.example.frontend.renderer.SDUIApiClient
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

// ─────────────────────────────────────────────────────────
// Minimal ScreenResponse builder for tests
// ─────────────────────────────────────────────────────────

fun testScreenResponse(children: List<UIComponent> = emptyList()) = ScreenResponse(
    schemaVersion = "2.1.0",
    requestId = "req_test",
    screenId = "home",
    ttlSeconds = 300,
    metadata = ScreenMetadata(userId = "u_test", generatedAt = "2024-01-01T00:00:00Z"),
    screen = ContainerUIComponent(
        id = "home_screen",
        version = 1,
        children = children,
    ),
)

fun paginatedCarousel(id: String, items: List<UIComponent>, nextPageUrl: String?): UIComponent {
    return HorizontalCarouselUIComponent(
        id = id,
        version = 1,
        paginated = true,
        itemSpacingDp = 8,
        nextPageUrl = nextPageUrl,
        children = items,
    )
}

fun testCard(id: String) = CardUIComponent(
    id = id,
    version = 1,
    children = emptyList(),
)

// ─────────────────────────────────────────────────────────
// Tests
// ─────────────────────────────────────────────────────────

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val instantTaskExecutorRule = InstantTaskExecutorRule()

    private lateinit var mockRepository: SDUIRepository
    private lateinit var mockApiClient: SDUIApiClient
    private lateinit var mockAnalytics: AnalyticsLogger
    private lateinit var viewModel: HomeViewModel

    @Before
    fun setup() {
        mockRepository = mockk()
        mockApiClient = mockk(relaxed = true)
        mockAnalytics = mockk(relaxed = true)

        coEvery { mockRepository.getHomeScreen() } returns Result.success(testScreenResponse())
        viewModel = HomeViewModel(mockRepository, mockApiClient, mockAnalytics)
    }

    @Test
    fun `init - does not auto-fetch screen`() = runTest {
        coVerify(exactly = 0) { mockRepository.getHomeScreen() }
    }

    @Test
    fun `loadHomeScreen - success - emits Success state`() = runTest {
        val screen = testScreenResponse()
        coEvery { mockRepository.getHomeScreen() } returns Result.success(screen)

        viewModel.loadHomeScreen()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue(state is ScreenUiState.Success)
        assertEquals("home", (state as ScreenUiState.Success).screen.screenId)
    }

    @Test
    fun `loadHomeScreen - failure - emits Error state`() = runTest {
        coEvery { mockRepository.getHomeScreen() } returns Result.failure(Exception("network error"))

        viewModel.loadHomeScreen()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue(state is ScreenUiState.Error)
        assertTrue((state as ScreenUiState.Error).retryable)
    }

    @Test
    fun `retry - calls loadHomeScreen again`() = runTest {
        viewModel.loadHomeScreen()
        advanceUntilIdle()
        viewModel.retry()
        advanceUntilIdle()
        coVerify(atLeast = 2) { mockRepository.getHomeScreen() }
    }

    @Test
    fun `loadNextPage - no next page url - does nothing`() = runTest {
        val carousel = paginatedCarousel(
            id = "no_more_pages_carousel",
            items = listOf(testCard("c0")),
            nextPageUrl = null, // no next page
        )
        val screen = testScreenResponse(children = listOf(carousel))
        coEvery { mockRepository.getHomeScreen() } returns Result.success(screen)

        viewModel.loadHomeScreen()
        advanceUntilIdle()

        viewModel.loadNextPage("no_more_pages_carousel")
        advanceUntilIdle()

        // API client must NOT have been called
        coVerify(exactly = 0) { mockApiClient.execute(any()) }
    }
}
