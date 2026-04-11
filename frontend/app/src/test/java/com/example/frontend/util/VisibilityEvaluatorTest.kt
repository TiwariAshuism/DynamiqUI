package com.example.frontend.util

import com.example.frontend.models.Visibility
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VisibilityEvaluatorTest {

    private val androidPremiumUser = UserContext(
        platform = "android",
        appVersion = "5.2.0",
        userTier = "premium",
        enabledFeatureFlags = setOf("feature_x", "downloads_row"),
    )

    // ─────────────────────────────────────────────
    // Null visibility
    // ─────────────────────────────────────────────

    @Test
    fun `null visibility - always visible`() {
        assertTrue(VisibilityEvaluator.shouldShow(null, androidPremiumUser))
    }

    @Test
    fun `empty visibility - always visible`() {
        val visibility = Visibility()
        assertTrue(VisibilityEvaluator.shouldShow(visibility, androidPremiumUser))
    }

    // ─────────────────────────────────────────────
    // Platform rules
    // ─────────────────────────────────────────────

    @Test
    fun `platform match - visible`() {
        val visibility = Visibility(platforms = listOf("android", "ios"))
        assertTrue(VisibilityEvaluator.shouldShow(visibility, androidPremiumUser))
    }

    @Test
    fun `platform mismatch - hidden`() {
        val visibility = Visibility(platforms = listOf("ios", "web"))
        assertFalse(VisibilityEvaluator.shouldShow(visibility, androidPremiumUser))
    }

    @Test
    fun `empty platform list - visible on all platforms`() {
        val visibility = Visibility(platforms = emptyList())
        assertTrue(VisibilityEvaluator.shouldShow(visibility, androidPremiumUser))
    }

    // ─────────────────────────────────────────────
    // User tier rules
    // ─────────────────────────────────────────────

    @Test
    fun `tier match - visible`() {
        val visibility = Visibility(userTiers = listOf("premium", "standard"))
        assertTrue(VisibilityEvaluator.shouldShow(visibility, androidPremiumUser))
    }

    @Test
    fun `tier mismatch - hidden`() {
        val visibility = Visibility(userTiers = listOf("free"))
        assertFalse(VisibilityEvaluator.shouldShow(visibility, androidPremiumUser))
    }

    @Test
    fun `upsell banner - visible to free users only`() {
        val upsellVisibility = Visibility(userTiers = listOf("free"))
        val freeUser = UserContext(platform = "android", appVersion = "1.0.0", userTier = "free")
        val premiumUser =
            UserContext(platform = "android", appVersion = "1.0.0", userTier = "premium")

        assertTrue(VisibilityEvaluator.shouldShow(upsellVisibility, freeUser))
        assertFalse(VisibilityEvaluator.shouldShow(upsellVisibility, premiumUser))
    }

    // ─────────────────────────────────────────────
    // Feature flag rules
    // ─────────────────────────────────────────────

    @Test
    fun `feature flag enabled - visible`() {
        val visibility = Visibility(featureFlag = "feature_x")
        assertTrue(VisibilityEvaluator.shouldShow(visibility, androidPremiumUser))
    }

    @Test
    fun `feature flag not enabled - hidden`() {
        val visibility = Visibility(featureFlag = "feature_not_enabled")
        assertFalse(VisibilityEvaluator.shouldShow(visibility, androidPremiumUser))
    }

    @Test
    fun `null feature flag - no restriction`() {
        val visibility = Visibility(featureFlag = null)
        assertTrue(VisibilityEvaluator.shouldShow(visibility, androidPremiumUser))
    }

    @Test
    fun `blank feature flag - no restriction`() {
        val visibility = Visibility(featureFlag = "  ")
        assertTrue(VisibilityEvaluator.shouldShow(visibility, androidPremiumUser))
    }

    // ─────────────────────────────────────────────
    // Version rules
    // ─────────────────────────────────────────────

    @Test
    fun `version meets minimum - visible`() {
        val visibility = Visibility(minVersion = "5.0.0")
        assertTrue(VisibilityEvaluator.shouldShow(visibility, androidPremiumUser)) // app = 5.2.0
    }

    @Test
    fun `version exact match - visible`() {
        val visibility = Visibility(minVersion = "5.2.0")
        assertTrue(VisibilityEvaluator.shouldShow(visibility, androidPremiumUser))
    }

    @Test
    fun `version below minimum - hidden`() {
        val visibility = Visibility(minVersion = "6.0.0")
        assertFalse(VisibilityEvaluator.shouldShow(visibility, androidPremiumUser))
    }

    @Test
    fun `version minor update - visible`() {
        val visibility = Visibility(minVersion = "5.1.0")
        // app = 5.2.0 ≥ 5.1.0 → visible
        assertTrue(VisibilityEvaluator.shouldShow(visibility, androidPremiumUser))
    }

    @Test
    fun `version patch update - hidden for older patch`() {
        val userWithOldPatch = UserContext(appVersion = "5.2.1", userTier = "premium")
        val visibility = Visibility(minVersion = "5.2.3")
        assertFalse(VisibilityEvaluator.shouldShow(visibility, userWithOldPatch))
    }

    @Test
    fun `malformed version string - defaults to visible`() {
        val visibility = Visibility(minVersion = "not-a-version")
        // Should not crash, default to showing the component
        assertTrue(VisibilityEvaluator.shouldShow(visibility, androidPremiumUser))
    }

    // ─────────────────────────────────────────────
    // Combined rules (all must pass)
    // ─────────────────────────────────────────────

    @Test
    fun `all rules match - visible`() {
        val visibility = Visibility(
            platforms = listOf("android"),
            userTiers = listOf("premium"),
            featureFlag = "downloads_row",
            minVersion = "4.0.0",
        )
        assertTrue(VisibilityEvaluator.shouldShow(visibility, androidPremiumUser))
    }

    @Test
    fun `one rule fails - hidden`() {
        val visibility = Visibility(
            platforms = listOf("android"),  // ✓ matches
            userTiers = listOf("free"),     // ✗ user is premium
            featureFlag = "downloads_row",  // ✓ enabled
            minVersion = "4.0.0",           // ✓ app is 5.2.0
        )
        assertFalse(VisibilityEvaluator.shouldShow(visibility, androidPremiumUser))
    }
}
