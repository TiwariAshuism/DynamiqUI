package com.example.sdui.feature.home.domain

import com.example.sdui.models.APICallPayload
import com.example.sdui.models.UIAction
import com.example.sdui.parser.SDUIParser
import com.example.sdui.renderer.AnalyticsLogger
import com.example.sdui.renderer.SDUIApiClient
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import javax.inject.Inject

/**
 * Watchlist and rating API calls used by the shell and by registered action handlers.
 */
class SduiEngagementUseCase @Inject constructor(
    private val apiClient: SDUIApiClient,
    private val analyticsLogger: AnalyticsLogger,
) {
    suspend fun addToWatchlist(contentId: String): Result<Unit> = runCatching {
        apiClient.execute(
            APICallPayload(
                method = "POST",
                url = "/v1/watchlist",
                body = buildJsonObject {
                    put("content_id", JsonPrimitive(contentId))
                },
            ),
        )
        Unit
    }

    suspend fun removeFromWatchlist(contentId: String): Result<Unit> = runCatching {
        apiClient.execute(
            APICallPayload(
                method = "DELETE",
                url = "/v1/watchlist/$contentId",
            ),
        )
        Unit
    }

    suspend fun submitRating(contentId: String, rating: String): Result<Unit> = runCatching {
        apiClient.execute(
            APICallPayload(
                method = "POST",
                url = "/v1/ratings",
                body = buildJsonObject {
                    put("content_id", JsonPrimitive(contentId))
                    put("rating", JsonPrimitive(rating))
                },
            ),
        )
        Unit
    }

    suspend fun addToWatchlistFromAction(action: UIAction) {
        val contentId = SDUIParser.decodeActionPayload<Map<String, String>>(action.payload)
            ?.get("content_id") ?: return
        runCatching {
            apiClient.execute(
                APICallPayload(
                    method = "POST",
                    url = "/v1/watchlist",
                    body = buildJsonObject {
                        put("content_id", JsonPrimitive(contentId))
                    },
                ),
            )
            analyticsLogger.logAction(action)
        }
    }

    suspend fun rateContentFromAction(action: UIAction) {
        val payload = SDUIParser.decodeActionPayload<Map<String, String>>(action.payload)
            ?: return
        val contentId = payload["content_id"] ?: return
        val rating = payload["rating"] ?: return
        submitRating(contentId, rating)
    }
}
