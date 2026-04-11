package com.example.sdui.feature.home.domain

import com.example.sdui.models.APICallPayload
import com.example.sdui.parser.SDUIParser
import com.example.sdui.renderer.SDUIApiClient
import javax.inject.Inject

/**
 * Fetches the next page JSON for a paginated horizontal list / carousel.
 */
class PaginateCarouselUseCase @Inject constructor(
    private val apiClient: SDUIApiClient,
) {
    suspend fun fetchNextBody(nextUrl: String): Result<String?> = runCatching {
        val result = apiClient.execute(APICallPayload(method = "GET", url = nextUrl))
        if (result.statusCode == 200) result.body else null
    }

    fun decodePage(body: String): PaginatedCarouselPage? =
        runCatching {
            SDUIParser.json.decodeFromString<PaginatedCarouselPage>(body)
        }.getOrNull()
}
