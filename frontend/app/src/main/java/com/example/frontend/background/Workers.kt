package com.example.sdui.background

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkRequest
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.frontend.SDUIRepository
import com.example.sdui.offline.DiskScreenCache
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.util.concurrent.TimeUnit

// ─────────────────────────────────────────────
// PERIODIC BACKGROUND REFRESH WORKER
// ─────────────────────────────────────────────

/**
 * ScreenRefreshWorker runs every 30 minutes to keep the disk cache warm.
 *
 * Why 30 minutes?
 * - Short enough that cache is reasonably fresh when user opens the app
 * - Long enough to not drain battery or waste data
 * - Constraints: only on unmetered network (WiFi) while not in low-battery mode
 *
 * This implements the "cache warming" half of the SWR strategy:
 * the worker pre-populates disk cache so the SWR pattern has stale data to serve
 * immediately when the user opens the app.
 */
@HiltWorker
class ScreenRefreshWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val repository: SDUIRepository,
    private val diskCache: DiskScreenCache,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        return try {
            val screenResult = repository.getHomeScreen()

            screenResult.fold(
                onSuccess = { screen ->
                    // Re-serialize and store to disk
                    // In a real impl we'd keep the raw JSON from the network layer
                    val json = kotlinx.serialization.json.Json.encodeToString(
                        com.example.sdui.models.ScreenResponse.serializer(),
                        screen,
                    )
                    diskCache.put(
                        screenId = "home",
                        json = json,
                        schemaVersion = screen.schemaVersion,
                        cacheKey = screen.metadata.cacheKey ?: "",
                    )
                    android.util.Log.d(
                        TAG,
                        "Background refresh succeeded: screen=${screen.screenId}"
                    )
                    Result.success()
                },
                onFailure = { error ->
                    android.util.Log.w(TAG, "Background refresh failed: ${error.message}")
                    // Retry up to 3 times with exponential backoff
                    if (runAttemptCount < 3) Result.retry() else Result.failure()
                },
            )
        } catch (e: Exception) {
            android.util.Log.e(TAG, "Background refresh exception", e)
            Result.retry()
        }
    }

    companion object {
        private const val TAG = "ScreenRefreshWorker"
        const val WORK_NAME = "sdui_home_refresh"

        fun schedule(workManager: WorkManager) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.UNMETERED) // WiFi only
                .setRequiresBatteryNotLow(true)
                .build()

            val request = PeriodicWorkRequestBuilder<ScreenRefreshWorker>(
                repeatInterval = 30,
                repeatIntervalTimeUnit = TimeUnit.MINUTES,
                // Flex window: run anytime in the last 10 minutes of the interval
                flexTimeInterval = 10,
                flexTimeIntervalUnit = TimeUnit.MINUTES,
            )
                .setConstraints(constraints)
                .setBackoffCriteria(
                    backoffPolicy = BackoffPolicy.EXPONENTIAL,
                    backoffDelay = WorkRequest.MIN_BACKOFF_MILLIS,
                    timeUnit = TimeUnit.MILLISECONDS,
                )
                .build()

            workManager.enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP, // don't reschedule if already queued
                request,
            )
        }
    }
}

// ─────────────────────────────────────────────
// PUSH-NOTIFICATION TRIGGERED PREFETCH
// ─────────────────────────────────────────────

/**
 * PrefetchWorker is triggered by a push notification payload.
 *
 * When the server sends a push notification (e.g., "New episode of Severance is out"),
 * it includes a hint in the payload: "prefetch": "home".
 * The notification receiver enqueues this worker immediately.
 *
 * By the time the user taps the notification and opens the app, the home screen
 * is already cached — they see the fresh content instantly.
 *
 * This is exactly how Netflix achieves near-instant loads after notifications.
 */
@HiltWorker
class PrefetchWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val repository: SDUIRepository,
    private val diskCache: DiskScreenCache,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val screenId = inputData.getString(KEY_SCREEN_ID) ?: "home"
        android.util.Log.d(TAG, "Prefetching screen: $screenId")

        return try {
            val result = repository.getHomeScreen()
            result.fold(
                onSuccess = { screen ->
                    val json = kotlinx.serialization.json.Json.encodeToString(
                        com.example.sdui.models.ScreenResponse.serializer(),
                        screen,
                    )
                    diskCache.put(
                        screenId = screenId,
                        json = json,
                        schemaVersion = screen.schemaVersion,
                        cacheKey = screen.metadata.cacheKey ?: "",
                    )
                    android.util.Log.d(TAG, "Prefetch complete for screen: $screenId")
                    Result.success()
                },
                onFailure = {
                    android.util.Log.w(TAG, "Prefetch failed: ${it.message}")
                    Result.failure()
                },
            )
        } catch (e: Exception) {
            android.util.Log.e(TAG, "Prefetch exception", e)
            Result.failure()
        }
    }

    companion object {
        private const val TAG = "PrefetchWorker"
        const val KEY_SCREEN_ID = "screen_id"

        /**
         * Enqueue an immediate prefetch for the given screen.
         * Triggered by push notification receipt.
         */
        fun enqueue(workManager: WorkManager, screenId: String = "home") {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED) // any network
                .build()

            val request = OneTimeWorkRequestBuilder<PrefetchWorker>()
                .setConstraints(constraints)
                .setInputData(workDataOf(KEY_SCREEN_ID to screenId))
                .setExpedited(androidx.work.OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .build()

            workManager.enqueueUniqueWork(
                "prefetch_$screenId",
                ExistingWorkPolicy.REPLACE, // a new notification supersedes old prefetch
                request,
            )
        }
    }
}

// ─────────────────────────────────────────────
// FIREBASE MESSAGING SERVICE INTEGRATION
// ─────────────────────────────────────────────

/**
 * SDUIMessagingService handles push notifications with SDUI prefetch hints.
 *
 * Expected notification payload:
 * {
 *   "data": {
 *     "type": "content_update",
 *     "prefetch_screen": "home",
 *     "invalidate_cache": "true"
 *   }
 * }
 */
// Uncomment when Firebase messaging dependency is added:
//
// class SDUIMessagingService : FirebaseMessagingService() {
//
//     override fun onMessageReceived(remoteMessage: RemoteMessage) {
//         val data = remoteMessage.data
//         val prefetchScreen = data["prefetch_screen"]
//
//         if (prefetchScreen != null) {
//             // Enqueue prefetch before showing notification
//             PrefetchWorker.enqueue(
//                 workManager = WorkManager.getInstance(applicationContext),
//                 screenId = prefetchScreen,
//             )
//         }
//
//         // Show notification UI
//         showNotification(data)
//     }
//
//     override fun onNewToken(token: String) {
//         // Register token with backend for targeted push delivery
//         // PushTokenRepository.register(token)
//     }
// }
