package com.example.frontend

import androidx.arch.core.executor.testing.InstantTaskExecutorRule
import com.example.sdui.feature.home.HomeViewModel
import com.example.sdui.feature.home.domain.FetchScreenForNavTargetUseCase
import com.example.sdui.feature.home.domain.LoadSduiScreenStaleWhileRevalidateUseCase
import com.example.sdui.feature.home.domain.PaginateCarouselUseCase
import com.example.sdui.feature.home.domain.SduiEngagementUseCase
import com.example.sdui.feature.home.mvi.ContentState
import com.example.sdui.models.ScreenMetadata
import com.example.sdui.models.ScreenResponse
import com.example.sdui.models.UIComponent
import com.example.sdui.offline.DiskScreenCache
import com.example.sdui.realtime.SSEClient
import com.example.sdui.renderer.AnalyticsLogger
import com.example.sdui.renderer.SDUIApiClient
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
    screen = UIComponent(
        type = "container",
        id = "home_screen",
        version = 1,
        children = children,
    ),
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
    private lateinit var mockDiskCache: DiskScreenCache
    private lateinit var mockApiClient: SDUIApiClient
    private lateinit var mockAnalytics: AnalyticsLogger
    private lateinit var mockSse: SSEClient
    private lateinit var viewModel: HomeViewModel

    @Before
    fun setup() {
        mockRepository = mockk()
        mockDiskCache = mockk(relaxed = true)
        mockApiClient = mockk(relaxed = true)
        mockAnalytics = mockk(relaxed = true)
        mockSse = mockk(relaxed = true)

        coEvery { mockRepository.getHomeScreen() } returns Result.success(testScreenResponse())
        val fetch = FetchScreenForNavTargetUseCase(mockRepository)
        val swr = LoadSduiScreenStaleWhileRevalidateUseCase(fetch, mockDiskCache)
        val paginate = PaginateCarouselUseCase(mockApiClient)
        val engagement = SduiEngagementUseCase(mockApiClient, mockAnalytics)
        viewModel = HomeViewModel(
            swr,
            paginate,
            engagement,
            mockApiClient,
            mockAnalytics,
            mockSse,
        )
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

        val content = viewModel.state.value.contentState
        assertTrue(content is ContentState.Success)
        assertEquals("home", (content as ContentState.Success).screen.screenId)
    }

    @Test
    fun `loadHomeScreen - failure - emits Error state`() = runTest {
        coEvery { mockRepository.getHomeScreen() } returns Result.failure(Exception("network error"))

        viewModel.loadHomeScreen()
        advanceUntilIdle()

        val content = viewModel.state.value.contentState
        assertTrue(content is ContentState.Error)
        assertTrue((content as ContentState.Error).retryable)
    }

    @Test
    fun `retry - calls loadHomeScreen again`() = runTest {
        viewModel.loadHomeScreen()
        advanceUntilIdle()
        viewModel.retry()
        advanceUntilIdle()
        coVerify(atLeast = 2) { mockRepository.getHomeScreen() }
    }
}
