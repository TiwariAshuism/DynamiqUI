package com.example.frontend.e2e

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.navigation.compose.rememberNavController
import com.example.frontend.ui.theme.SDUITheme
import com.example.frontend.util.LocalUserContext
import com.example.frontend.util.UserContext
import com.example.sdui.feature.home.mvi.ContentState
import com.example.sdui.feature.home.mvi.HomeIntent
import com.example.sdui.feature.home.mvi.HomeReducer
import com.example.sdui.feature.home.mvi.HomeState
import com.example.sdui.models.APICallPayload
import com.example.sdui.models.ScreenMetadata
import com.example.sdui.models.ScreenResponse
import com.example.sdui.models.UIAction
import com.example.sdui.models.UIComponent
import com.example.sdui.models.Visibility
import com.example.sdui.parser.SDUIParser
import com.example.sdui.renderer.ActionHandler
import com.example.sdui.renderer.AnalyticsLogger
import com.example.sdui.renderer.SDUIApiClient
import com.example.sdui.renderer.SDUIRenderer
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * End-to-end user journey tests.
 *
 * These tests simulate complete user flows from screen load to interaction,
 * verifying that the MVI pipeline, SDUI renderer, and navigation all work
 * together correctly — not just in isolation.
 *
 * Each test represents a real usage scenario with realistic screen data.
 *
 * Test strategy:
 *   - Unit tests: individual components in isolation (SDUIParserTest, VisibilityEvaluatorTest)
 *   - Integration tests: renderer + registry + action handler together (SDUIRendererUITest)
 *   - E2E tests: full screen journey with realistic data (this file)
 */
class UserJourneyTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    // ── Journey 1: Cold start → see home screen ───────────────────────────

    @Test
    fun journey_coldStart_homeScreenRendersAllSections() {
        val screenResponse = buildRealisticHomeScreen()

        composeTestRule.setContent {
            SDUITheme {
                CompositionLocalProvider(
                    LocalUserContext provides UserContext(
                        platform = "android",
                        appVersion = "1.0.0",
                        userTier = "premium",
                    ),
                ) {
                    val navController = rememberNavController()
                    SDUIRenderer(
                        component = screenResponse.screen,
                        actionHandler = testActionHandler(navController),
                    )
                }
            }
        }

        // Hero banner should be visible
        composeTestRule
            .onNodeWithTag("hero_banner", useUnmergedTree = true)
            .assertExists()

        // Trending section header should be visible
        composeTestRule
            .onNodeWithText("Trending Now")
            .assertIsDisplayed()

        // Continue watching section should be visible
        composeTestRule
            .onNodeWithText("Continue Watching")
            .assertIsDisplayed()
    }

    // ── Journey 2: Premium user → no upsell banner ────────────────────────

    @Test
    fun journey_premiumUser_doesNotSeeUpsellBanner() {
        val screenResponse = buildRealisticHomeScreen(includeFreeUpsell = true)

        composeTestRule.setContent {
            SDUITheme {
                CompositionLocalProvider(
                    LocalUserContext provides UserContext(userTier = "premium"),
                ) {
                    SDUIRenderer(
                        component = screenResponse.screen,
                        actionHandler = testActionHandler(),
                    )
                }
            }
        }

        composeTestRule
            .onNodeWithText("Unlock Premium")
            .assertDoesNotExist()
    }

    // ── Journey 3: Free user → sees upsell banner ─────────────────────────

    @Test
    fun journey_freeUser_seesUpsellBanner() {
        val screenResponse = buildRealisticHomeScreen(includeFreeUpsell = true)

        composeTestRule.setContent {
            SDUITheme {
                CompositionLocalProvider(
                    LocalUserContext provides UserContext(userTier = "free"),
                ) {
                    SDUIRenderer(
                        component = screenResponse.screen,
                        actionHandler = testActionHandler(),
                    )
                }
            }
        }

        composeTestRule
            .onNodeWithText("Unlock Premium")
            .assertIsDisplayed()
    }

    // ── Journey 4: User taps play button → navigation fires ───────────────

    @Test
    fun journey_tapPlayButton_navigatesToPlayer() {
        var navigatedRoute: String? = null
        val screenResponse = buildRealisticHomeScreen()

        composeTestRule.setContent {
            SDUITheme {
                SDUIRenderer(
                    component = screenResponse.screen,
                    actionHandler = capturingActionHandler { route ->
                        navigatedRoute = route
                    },
                )
            }
        }

        // Tap the hero play button
        composeTestRule
            .onNodeWithText("▶  Play")
            .assertIsDisplayed()
            .performClick()

        composeTestRule.waitForIdle()

        assertNotNull("Navigation should have fired", navigatedRoute)
        assertTrue(
            "Should navigate to player, got: $navigatedRoute",
            navigatedRoute?.startsWith("/player/") == true,
        )
    }

    // ── Journey 5: MVI reducer handles full SWR lifecycle ─────────────────

    @Test
    fun journey_swr_staleReplacesByFresh() {
        val staleScreen = buildRealisticHomeScreen(title = "Stale Content")
        val freshScreen = buildRealisticHomeScreen(title = "Fresh Content")

        var state = HomeState()

        // 1. Load starts
        state = HomeReducer.reduce(state, HomeIntent.LoadScreen)
        assertTrue(state.contentState is ContentState.Loading)

        // 2. Stale disk content arrives
        state = HomeReducer.reduce(state, HomeIntent.StaleScreenReceived(staleScreen))
        assertTrue(state.contentState is ContentState.Success)
        assertTrue(state.isStale)
        assertTrue(state.isRefreshing)

        // 3. Fresh network content arrives
        state = HomeReducer.reduce(state, HomeIntent.FreshScreenReceived(freshScreen))
        assertFalse(state.isStale)
        assertFalse(state.isRefreshing)
        assertTrue(state.contentState is ContentState.Success)

        // Fresh content superseded stale
        val screen = (state.contentState as ContentState.Success).screen
        assertNotNull(screen)
    }

    // ── Journey 6: Unknown component type degrades gracefully ──────────────

    @Test
    fun journey_unknownComponentType_rendersWithoutCrash() {
        val screenWithUnknown = UIComponent(
            type = "container",
            id = "root",
            version = 1,
            children = listOf(
                UIComponent(
                    type = "future_component_v5", // doesn't exist in registry
                    id = "unknown_comp",
                    version = 1,
                    props = buildJsonObject { put("some_future_prop", "value") },
                    fallback = UIComponent(
                        type = "text",
                        id = "unknown_fallback",
                        version = 1,
                        props = buildJsonObject {
                            put("content", "Content unavailable")
                            put("text_style", "caption")
                        },
                    ),
                ),
                UIComponent(
                    type = "text",
                    id = "after_unknown",
                    version = 1,
                    props = buildJsonObject {
                        put("content", "This should still render")
                        put("text_style", "body")
                    },
                ),
            ),
        )

        // Should not crash
        composeTestRule.setContent {
            SDUITheme {
                SDUIRenderer(
                    component = screenWithUnknown,
                    actionHandler = testActionHandler(),
                )
            }
        }

        // Subsequent sibling still renders correctly
        composeTestRule
            .onNodeWithText("This should still render")
            .assertIsDisplayed()
    }

    // ── Journey 7: Pagination state correctly indexed ─────────────────────

    @Test
    fun journey_pagination_stateCorrectlyBuilt() {
        val carousel = UIComponent(
            type = "horizontal_carousel",
            id = "paginated_row",
            version = 1,
            props = buildJsonObject {
                put("paginated", true)
                put("next_page_url", "https://api.example.com/recs?page=2")
                put("item_spacing_dp", 8)
            },
            children = emptyList(),
        )
        val screen = ScreenResponse(
            schemaVersion = "2.1.0",
            requestId = "req_e2e",
            screenId = "home",
            ttlSeconds = 300,
            metadata = ScreenMetadata(userId = "u_e2e", generatedAt = "2024-01-01T00:00:00Z"),
            screen = UIComponent(
                type = "container",
                id = "root",
                version = 1,
                children = listOf(carousel)
            ),
        )

        val state = HomeReducer.reduce(
            HomeState(),
            HomeIntent.FreshScreenReceived(screen),
        )

        val pagination = state.paginationState["paginated_row"]
        assertNotNull(pagination)
        assertEquals("https://api.example.com/recs?page=2", pagination!!.nextPageUrl)
        assertTrue(pagination.hasMore)
        assertFalse(pagination.isLoading)
    }

    // ─────────────────────────────────────────────
    // TEST DATA BUILDERS
    // ─────────────────────────────────────────────

    private fun buildRealisticHomeScreen(
        title: String = "Dune: Part Three",
        includeFreeUpsell: Boolean = false,
    ): ScreenResponse {
        val playPayload = buildJsonObject {
            put("route", "/player/content_001")
            put("transition", "none")
        }
        val infoPayload = buildJsonObject {
            put("route", "/detail/content_001")
            put("transition", "none")
        }

        val heroOverlay = listOf(
            UIComponent(
                type = "text", id = "hero_title", version = 1,
                props = buildJsonObject { put("content", title); put("text_style", "heading1") },
            ),
            UIComponent(
                type = "button", id = "hero_play", version = 1,
                props = buildJsonObject { put("label", "▶  Play"); put("variant", "primary") },
                action = UIAction(type = "navigate", payload = playPayload),
            ),
            UIComponent(
                type = "button", id = "hero_info", version = 1,
                props = buildJsonObject {
                    put("label", "ⓘ  More Info"); put(
                    "variant",
                    "secondary"
                )
                },
                action = UIAction(type = "navigate", payload = infoPayload),
            ),
        )

        val sections = mutableListOf(
            UIComponent(
                type = "banner", id = "hero_banner", version = 1,
                props = buildJsonObject {
                    put("background_url", "https://cdn.example.com/backdrops/001.jpg")
                    put("content_desc", "Hero backdrop")
                    put("gradient_type", "bottom_fade")
                },
                // overlay passed via children for test simplicity
                children = heroOverlay,
            ),
            buildSection(
                "Continue Watching",
                "section_cw",
                listOf(buildCard("cw_card_1", "Severance"))
            ),
            buildSection(
                "Trending Now",
                "section_trending",
                (1..5).map { buildCard("trending_$it", "Title $it") }),
        )

        if (includeFreeUpsell) {
            sections.add(
                UIComponent(
                    type = "container",
                    id = "upsell_banner",
                    version = 1,
                    visibility = Visibility(userTiers = listOf("free")),
                    children = listOf(
                        UIComponent(
                            type = "text", id = "upsell_title", version = 1,
                            props = buildJsonObject {
                                put(
                                    "content",
                                    "Unlock Premium"
                                ); put("text_style", "heading2")
                            },
                        ),
                    ),
                ),
            )
        }

        return ScreenResponse(
            schemaVersion = "2.1.0",
            requestId = "req_e2e_test",
            screenId = "home",
            ttlSeconds = 300,
            metadata = ScreenMetadata(userId = "e2e_user", generatedAt = "2024-01-01T00:00:00Z"),
            screen = UIComponent(
                type = "container", id = "home_screen", version = 1,
                children = sections,
            ),
        )
    }

    private fun buildSection(title: String, id: String, cards: List<UIComponent>): UIComponent =
        UIComponent(
            type = "section", id = id, version = 1,
            props = buildJsonObject { put("title", title) },
            children = listOf(
                UIComponent(
                    type = "horizontal_carousel", id = "${id}_list", version = 1,
                    props = buildJsonObject {
                        put("item_spacing_dp", 8); put(
                        "content_padding_dp",
                        16
                    )
                    },
                    children = cards,
                ),
            ),
        )

    private fun buildCard(id: String, title: String): UIComponent =
        UIComponent(
            type = "card", id = id, version = 1,
            props = buildJsonObject { put("content_type", "portrait"); put("corner_radius_dp", 8) },
            children = listOf(
                UIComponent(
                    type = "text", id = "${id}_title", version = 1,
                    props = buildJsonObject { put("content", title); put("text_style", "caption") },
                ),
            ),
        )

    // ─────────────────────────────────────────────
    // TEST HELPERS
    // ─────────────────────────────────────────────

    private fun testActionHandler(
        navController: androidx.navigation.NavController? = null,
    ): ActionHandler {
        val context =
            androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext
        return ActionHandler(
            navController = navController,
            context = context,
            apiClient = mockApiClient(),
            analyticsLogger = noOpAnalytics(),
            scope = kotlinx.coroutines.MainScope(),
        )
    }

    private fun capturingActionHandler(onNavigate: (String) -> Unit): ActionHandler {
        val handler = testActionHandler()
        handler.register("navigate") { action ->
            val payload = SDUIParser
                .decodeActionPayload<com.example.sdui.models.NavigatePayload>(action.payload)
            payload?.route?.let { onNavigate(it) }
        }
        return handler
    }

    private fun mockApiClient() = object : SDUIApiClient {
        override suspend fun execute(payload: APICallPayload) = SDUIApiClient.APIResult(200, null)
    }

    private fun noOpAnalytics() = object : AnalyticsLogger {
        override fun logAction(action: UIAction) {}
        override fun logImpression(
            componentId: String,
            componentName: String,
            contentId: String?
        ) {
        }

        override fun logScreenView(screenId: String) {}
    }
}
