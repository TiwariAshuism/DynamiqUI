package com.example.frontend.util

import androidx.compose.runtime.compositionLocalOf
import com.example.sdui.models.Visibility

data class UserContext(
    val platform: String = "android",
    val appVersion: String = "1.0.0",
    val userTier: String = "premium",
    val enabledFeatureFlags: Set<String> = emptySet(),
)

val LocalUserContext = compositionLocalOf { UserContext() }

object VisibilityEvaluator {

    fun shouldShow(visibility: Visibility?, context: UserContext): Boolean {
        if (visibility == null) return true

        if (visibility.platforms.isNotEmpty() && context.platform !in visibility.platforms) {
            return false
        }

        if (visibility.userTiers.isNotEmpty() && context.userTier !in visibility.userTiers) {
            return false
        }

        if (!visibility.featureFlag.isNullOrBlank() &&
            visibility.featureFlag !in context.enabledFeatureFlags
        ) {
            return false
        }

        if (!visibility.minVersion.isNullOrBlank()) {
            if (!isVersionAtLeast(context.appVersion, visibility.minVersion)) {
                return false
            }
        }

        return true
    }

    private fun isVersionAtLeast(current: String, minimum: String): Boolean {
        return try {
            val cur = current.split(".").map { it.toInt() }
            val min = minimum.split(".").map { it.toInt() }
            for (i in 0..minOf(cur.lastIndex, min.lastIndex)) {
                if (cur[i] > min[i]) return true
                if (cur[i] < min[i]) return false
            }
            cur.size >= min.size
        } catch (_: Exception) {
            true
        }
    }
}
