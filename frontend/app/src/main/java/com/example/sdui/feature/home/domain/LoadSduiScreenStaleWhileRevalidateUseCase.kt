package com.example.sdui.feature.home.domain

import com.example.sdui.models.ScreenResponse
import com.example.sdui.offline.DiskScreenCache
import com.example.sdui.parser.SDUIParser
import kotlinx.serialization.json.Json
import javax.inject.Inject

/**
 * Disk stale-then-network fresh flow for the main SDUI shell (home tab uses disk cache key "home").
 */
class LoadSduiScreenStaleWhileRevalidateUseCase @Inject constructor(
    private val fetchScreen: FetchScreenForNavTargetUseCase,
    private val diskCache: DiskScreenCache,
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun execute(
        target: NavLoadTarget,
        forceRefresh: Boolean,
        getCachedSuccessScreen: () -> ScreenResponse?,
        onStale: (ScreenResponse) -> Unit,
        onFresh: (ScreenResponse) -> Unit,
        onFailed: (Throwable, cached: ScreenResponse?) -> Unit,
    ) {
        val isHomeTab = target.isHomeTab()

        if (!forceRefresh && isHomeTab) {
            diskCache.get("home")?.let { cachedJson ->
                SDUIParser.parseScreen(cachedJson).getOrNull()?.let(onStale)
            }
        }

        fetchScreen(target)
            .onSuccess { fresh ->
                if (isHomeTab) {
                    val encoded = json.encodeToString(ScreenResponse.serializer(), fresh)
                    diskCache.put(
                        screenId = "home",
                        json = encoded,
                        schemaVersion = fresh.schemaVersion,
                        cacheKey = fresh.metadata.cacheKey ?: "",
                    )
                }
                onFresh(fresh)
            }
            .onFailure { error ->
                onFailed(error, getCachedSuccessScreen())
            }
    }
}
