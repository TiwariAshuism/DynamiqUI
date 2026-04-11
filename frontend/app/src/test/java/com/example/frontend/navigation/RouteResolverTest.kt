package com.example.frontend.navigation

import com.example.sdui.navigation.RouteResolver
import com.example.sdui.navigation.Screen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteResolverTest {

    // ── Positive cases ────────────────────────────────────────────────────

    @Test
    fun `resolves home route`() {
        assertEquals(Screen.Home.route, RouteResolver.resolve("/home"))
        assertEquals(Screen.Home.route, RouteResolver.resolve("home"))
        assertEquals(Screen.Home.route, RouteResolver.resolve("/"))
        assertEquals(Screen.Home.route, RouteResolver.resolve(""))
    }

    @Test
    fun `resolves detail route with contentId`() {
        val result = RouteResolver.resolve("/detail/content_001")
        assertEquals("detail/content_001", result)
    }

    @Test
    fun `resolves detail route without leading slash`() {
        val result = RouteResolver.resolve("detail/content_abc")
        assertEquals("detail/content_abc", result)
    }

    @Test
    fun `resolves player route without resume`() {
        val result = RouteResolver.resolve("/player/content_001")
        assertEquals("player/content_001?resume=false", result)
    }

    @Test
    fun `resolves player route with resume=true`() {
        val result = RouteResolver.resolve("/player/content_021?resume=true")
        assertEquals("player/content_021?resume=true", result)
    }

    @Test
    fun `resolves player route with resume=false`() {
        val result = RouteResolver.resolve("/player/content_055?resume=false")
        assertEquals("player/content_055?resume=false", result)
    }

    @Test
    fun `resolves continue-watching route`() {
        assertEquals(Screen.ContinueWatching.route, RouteResolver.resolve("/continue-watching"))
    }

    @Test
    fun `resolves trending route`() {
        assertEquals(Screen.Trending.route, RouteResolver.resolve("/trending"))
    }

    @Test
    fun `resolves subscription route`() {
        val result = RouteResolver.resolve("/subscription/upgrade")
        assertEquals("subscription/upgrade", result)
    }

    @Test
    fun `resolves recommendations route`() {
        val result = RouteResolver.resolve("/recommendations/row_recs_scifi")
        assertEquals("recommendations/row_recs_scifi", result)
    }

    @Test
    fun `resolves browse library profile`() {
        assertEquals(Screen.CinemaBrowse.route, RouteResolver.resolve("/browse"))
        assertEquals(Screen.CinemaLibrary.route, RouteResolver.resolve("library"))
        assertEquals(Screen.CinemaProfile.route, RouteResolver.resolve("/profile"))
    }

    // ── Negative cases ────────────────────────────────────────────────────

    @Test
    fun `returns null for unknown route`() {
        assertNull(RouteResolver.resolve("/unknown/path/xyz"))
    }

    @Test
    fun `returns null for completely unknown root segment`() {
        assertNull(RouteResolver.resolve("/settings/profile"))
    }

    // ── Edge cases ────────────────────────────────────────────────────────

    @Test
    fun `handles content ID with hyphens`() {
        val result = RouteResolver.resolve("/detail/content-with-hyphens-123")
        assertEquals("detail/content-with-hyphens-123", result)
    }

    @Test
    fun `handles content ID with underscores`() {
        val result = RouteResolver.resolve("/detail/content_001")
        assertNotNull(result)
        assertTrue(result!!.contains("content_001"))
    }

    @Test
    fun `player route with unknown query param — defaults resume to false`() {
        val result = RouteResolver.resolve("/player/c1?autoplay=true")
        // resume not in query → defaults to false
        assertEquals("player/c1?resume=false", result)
    }
}
