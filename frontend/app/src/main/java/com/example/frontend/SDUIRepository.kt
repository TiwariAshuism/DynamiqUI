package com.example.frontend

import com.example.sdui.models.ScreenResponse
import com.example.sdui.parser.ParseError
import com.example.sdui.parser.ParseResult
import com.example.sdui.parser.SDUIParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.ResponseBody
import retrofit2.Response

class SDUIRepository(
    private val apiService: BFFApiService,
    private val cache: SDUICache,
) {
    private val currentUserId: String get() = "user_xyz"

    suspend fun getHomeScreen(): Result<ScreenResponse> =
        getCachedScreen("screen:home:$currentUserId") {
            apiService.getHomeScreen(
                userId = currentUserId,
                platform = "android",
            )
        }

    suspend fun getBrowseScreen(): Result<ScreenResponse> =
        getCachedScreen("screen:browse:$currentUserId") {
            apiService.getBrowseScreen(userId = currentUserId)
        }

    suspend fun getLibraryScreen(): Result<ScreenResponse> =
        getCachedScreen("screen:library:$currentUserId") {
            apiService.getLibraryScreen(userId = currentUserId)
        }

    suspend fun getProfileScreen(): Result<ScreenResponse> =
        getCachedScreen("screen:profile:$currentUserId") {
            apiService.getProfileScreen(userId = currentUserId)
        }

    suspend fun getDetailScreen(contentId: String): Result<ScreenResponse> =
        getCachedScreen("screen:detail:$currentUserId:$contentId") {
            apiService.getDetailScreen(contentId = contentId, userId = currentUserId)
        }

    private suspend fun getCachedScreen(
        cacheKey: String,
        network: suspend () -> Response<ResponseBody>,
    ): Result<ScreenResponse> = withContext(Dispatchers.IO) {
        cache.get(cacheKey)?.let { cachedJson ->
            return@withContext SDUIParser.parseScreen(cachedJson)
                .map { Result.success(it) }
                .getOrNull()
                ?: fetchAndParse(cacheKey, network)
        }

        fetchAndParse(cacheKey, network)
    }

    private suspend fun fetchAndParse(
        cacheKey: String,
        network: suspend () -> Response<ResponseBody>,
    ): Result<ScreenResponse> {
        return runCatching {
            val response = network()

            if (!response.isSuccessful) {
                throw Exception("HTTP ${response.code()}: ${response.errorBody()?.string()}")
            }

            val rawJson = response.body()?.string()
                ?: throw Exception("Empty response body")

            if (!rawJson.contains("\"schema_version\"")) {
                throw Exception(
                    "Server did not return an SDUI screen (expected schema_version). " +
                            "Rebuild/redeploy the BFF image so /v1/screen/detail returns ScreenResponse JSON, " +
                            "not a stub like {\"status\":\"not_implemented\"}. " +
                            "Preview: ${rawJson.take(160)}",
                )
            }

            val parseResult = SDUIParser.parseScreen(rawJson)
            if (parseResult is ParseResult.Failure) {
                val err = parseResult.error
                val detail = when (err) {
                    is ParseError.MalformedSchema -> err.message
                    else -> err.toString()
                }
                throw Exception("Schema parse failed: $detail")
            }

            val screenResponse = (parseResult as ParseResult.Success).data

            cache.put(
                key = cacheKey,
                value = rawJson,
                ttlMs = screenResponse.ttlSeconds * 1000L,
            )

            screenResponse
        }
    }
}
