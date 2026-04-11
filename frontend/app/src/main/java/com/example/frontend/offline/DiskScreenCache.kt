package com.example.sdui.offline

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.sdui.models.ScreenResponse
import com.example.sdui.parser.SDUIParser
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

// ─────────────────────────────────────────────
// DATASTORE DEFINITION
// ─────────────────────────────────────────────

// One DataStore per screen — keeps files small and enables targeted clearing.
private val Context.homeScreenStore: DataStore<Preferences>
        by preferencesDataStore(name = "sdui_home_screen")

private object HomeScreenKeys {
    val JSON = stringPreferencesKey("screen_json")
    val STORED_AT_MS = longPreferencesKey("stored_at_ms")
    val SCHEMA_VERSION = stringPreferencesKey("schema_version")
    val CACHE_KEY = stringPreferencesKey("cache_key")
}

// ─────────────────────────────────────────────
// DISK CACHE
// ─────────────────────────────────────────────

/**
 * DiskScreenCache persists the raw screen JSON to DataStore (disk).
 *
 * Layered caching strategy:
 *   L1: In-memory LRU (SDUICache) — ~0ms, survives process stays alive
 *   L2: Disk (DiskScreenCache)    — ~2-5ms, survives app restarts, no network
 *   L3: Network (BFF)             — ~100-200ms, authoritative, personalized
 *
 * L2 is critical for two scenarios:
 *   1. App opens offline — user sees stale but usable content
 *   2. App opens with slow network — show stale immediately, refresh in background
 *
 * TTL on disk is intentionally longer than in-memory (24h vs 5min):
 * The screen shown offline may be old, but it's far better than a blank error state.
 */
@Singleton
class DiskScreenCache @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    companion object {
        private const val DISK_TTL_MS = 24 * 60 * 60 * 1000L // 24 hours
    }

    /**
     * Reads cached screen JSON from disk.
     * Returns null if: not stored, expired, or corrupted.
     */
    suspend fun get(screenId: String): String? = withContext(Dispatchers.IO) {
        val prefs = storeFor(screenId).data.firstOrNull() ?: return@withContext null
        val json = prefs[HomeScreenKeys.JSON] ?: return@withContext null
        val storedAt = prefs[HomeScreenKeys.STORED_AT_MS] ?: 0L

        if (System.currentTimeMillis() - storedAt > DISK_TTL_MS) {
            // Expired — clear to free disk space
            clear(screenId)
            return@withContext null
        }

        json
    }

    /**
     * Persists raw screen JSON to disk with a timestamp.
     */
    suspend fun put(
        screenId: String,
        json: String,
        schemaVersion: String,
        cacheKey: String,
    ) = withContext(Dispatchers.IO) {
        storeFor(screenId).edit { prefs ->
            prefs[HomeScreenKeys.JSON] = json
            prefs[HomeScreenKeys.STORED_AT_MS] = System.currentTimeMillis()
            prefs[HomeScreenKeys.SCHEMA_VERSION] = schemaVersion
            prefs[HomeScreenKeys.CACHE_KEY] = cacheKey
        }
    }

    /**
     * Clears cached screen data.
     */
    suspend fun clear(screenId: String) = withContext(Dispatchers.IO) {
        storeFor(screenId).edit { it.clear() }
    }

    /**
     * Returns metadata about the cached screen (without loading full JSON).
     */
    fun metadata(screenId: String): Flow<CacheMetadata?> =
        storeFor(screenId).data.map { prefs ->
            val storedAt = prefs[HomeScreenKeys.STORED_AT_MS] ?: return@map null
            CacheMetadata(
                screenId = screenId,
                storedAtMs = storedAt,
                schemaVersion = prefs[HomeScreenKeys.SCHEMA_VERSION] ?: "",
                cacheKey = prefs[HomeScreenKeys.CACHE_KEY] ?: "",
                ageMs = System.currentTimeMillis() - storedAt,
            )
        }

    private fun storeFor(screenId: String): DataStore<Preferences> =
    // In production: a map of screen ID → DataStore
        // For simplicity, all screens use the home store (extend as needed)
        context.homeScreenStore
}

data class CacheMetadata(
    val screenId: String,
    val storedAtMs: Long,
    val schemaVersion: String,
    val cacheKey: String,
    val ageMs: Long,
)

// ─────────────────────────────────────────────
// STALE-WHILE-REVALIDATE REPOSITORY
// ─────────────────────────────────────────────

/**
 * StaleWhileRevalidateRepository implements the SWR pattern:
 *
 * 1. Return stale disk-cached data immediately (if available)
 * 2. Simultaneously fetch fresh data from network in the background
 * 3. Update UI with fresh data when it arrives
 *
 * This is the pattern Netflix/Airbnb use for home screens:
 * - User opens app and sees content INSTANTLY (from disk)
 * - A second later, content refreshes to fully personalized version
 * - No empty loading states for returning users
 */
class StaleWhileRevalidateRepository(
    private val networkRepository: com.example.frontend.SDUIRepository,
    private val diskCache: DiskScreenCache,
) {
    /**
     * Emits up to two values:
     *   1. Stale cached screen (immediately, if available)
     *   2. Fresh network screen (after ~100-200ms)
     *
     * Callers should update the UI on each emission.
     * The second emission supersedes the first.
     */
    suspend fun getHomeScreen(
        onStale: (ScreenResponse) -> Unit,
        onFresh: (Result<ScreenResponse>) -> Unit,
    ) {
        // 1. Try disk cache immediately (non-blocking)
        val cachedJson = diskCache.get("home")
        if (cachedJson != null) {
            SDUIParser.parseScreen(cachedJson)
                .getOrNull()
                ?.let { onStale(it) }
        }

        // 2. Fetch from network (always — even if we had a cache hit)
        val freshResult = networkRepository.getHomeScreen()

        // 3. Persist fresh data to disk on success
        freshResult.onSuccess { screen ->
            diskCache.put(
                screenId = "home",
                json = cachedJson ?: "", // We'd store the raw JSON here in full impl
                schemaVersion = screen.schemaVersion,
                cacheKey = screen.metadata.cacheKey ?: "",
            )
        }

        onFresh(freshResult)
    }
}

// ─────────────────────────────────────────────
// OFFLINE STATE DETECTION
// ─────────────────────────────────────────────

/**
 * NetworkMonitor observes connectivity and emits the current online state.
 * Used to decide whether to show a "You're offline — showing cached content" banner.
 */
class NetworkMonitor @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    val isOnline: Flow<Boolean> = callbackFlow {
        val connectivityManager = context.getSystemService(
            android.content.Context.CONNECTIVITY_SERVICE,
        ) as android.net.ConnectivityManager

        val callback = object : android.net.ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: android.net.Network) {
                trySend(true)
            }

            override fun onLost(network: android.net.Network) {
                trySend(false)
            }
        }

        val request = android.net.NetworkRequest.Builder()
            .addCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()

        connectivityManager.registerNetworkCallback(request, callback)

        // Emit current state immediately
        val activeNetwork = connectivityManager.activeNetworkInfo
        trySend(activeNetwork?.isConnected == true)

        awaitClose {
            connectivityManager.unregisterNetworkCallback(callback)
        }
    }.distinctUntilChanged()
}
