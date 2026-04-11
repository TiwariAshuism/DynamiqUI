package com.example.sdui.di

import android.content.Context
import android.util.Log
import com.example.frontend.BFFApiService
import com.example.frontend.BuildConfig
import com.example.frontend.SDUICache
import com.example.frontend.SDUIRepository
import com.example.sdui.models.APICallPayload
import com.example.sdui.models.UIAction
import com.example.sdui.renderer.AnalyticsLogger
import com.example.sdui.renderer.SDUIApiClient
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.scalars.ScalarsConverterFactory
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    // ── BFF base URL — swap for environment-specific URL ────────────────
    private const val BFF_BASE_URL = "http://10.0.2.2:8080"

    @Provides
    @Singleton
    fun provideOkHttpClient(): OkHttpClient {
        return OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                // Inject auth token from your auth manager here
                val request = chain.request().newBuilder()
                    .addHeader("X-Platform", "android")
                    .addHeader("X-App-Version", "1.0.0")
                    .addHeader("X-Schema-Version", "2.1.0")
                    .build()
                chain.proceed(request)
            }
            .addInterceptor(
                HttpLoggingInterceptor { message ->
                    Log.d("OkHttp", message)
                }.apply {
                    level = if (BuildConfig.DEBUG)
                        HttpLoggingInterceptor.Level.BODY
                    else
                        HttpLoggingInterceptor.Level.NONE
                }
            )
            .build()
    }

    @Provides
    @Singleton
    fun provideRetrofit(okHttpClient: OkHttpClient): Retrofit {
        return Retrofit.Builder()
            .baseUrl(BFF_BASE_URL)
            .client(okHttpClient)
            // ScalarsConverterFactory returns raw String — we parse it ourselves
            // via SDUIParser so we control deserialization exactly
            .addConverterFactory(ScalarsConverterFactory.create())
            .build()
    }

    @Provides
    @Singleton
    fun provideBFFApiService(retrofit: Retrofit): BFFApiService {
        return retrofit.create(BFFApiService::class.java)
    }
}

@Module
@InstallIn(SingletonComponent::class)
object RepositoryModule {

    @Provides
    @Singleton
    fun provideSDUICache(): SDUICache = SDUICache(maxSize = 20)

    @Provides
    @Singleton
    fun provideDiskScreenCache(
        @ApplicationContext context: Context,
    ): com.example.sdui.offline.DiskScreenCache =
        com.example.sdui.offline.DiskScreenCache(context)

    @Provides
    @Singleton
    fun provideNetworkMonitor(
        @ApplicationContext context: Context,
    ): com.example.sdui.offline.NetworkMonitor =
        com.example.sdui.offline.NetworkMonitor(context)

    @Provides
    @Singleton
    fun provideSDUIRepository(
        apiService: BFFApiService,
        cache: SDUICache,
    ): SDUIRepository = SDUIRepository(apiService, cache)

    @Provides
    @Singleton
    fun provideStaleWhileRevalidateRepository(
        networkRepo: SDUIRepository,
        diskCache: com.example.sdui.offline.DiskScreenCache,
    ): com.example.sdui.offline.StaleWhileRevalidateRepository =
        com.example.sdui.offline.StaleWhileRevalidateRepository(networkRepo, diskCache)
}

@Module
@InstallIn(SingletonComponent::class)
object AnalyticsModule {

    @Provides
    @Singleton
    fun provideAnalyticsLogger(): AnalyticsLogger = object : AnalyticsLogger {

        override fun logAction(action: UIAction) {
            // In production: Firebase.analytics.logEvent("sdui_action", bundle { ... })
            Log.d("Analytics", "action: type=${action.type}")
        }

        override fun logImpression(componentId: String, componentName: String, contentId: String?) {
            Log.d(
                "Analytics",
                "impression: component=$componentName id=$componentId contentId=$contentId"
            )
        }

        override fun logScreenView(screenId: String) {
            Log.d("Analytics", "screen_view: $screenId")
        }

        override fun logExperimentExposure(experimentName: String, variant: String) {
            Log.d("Analytics", "experiment_exposure: $experimentName=$variant")
        }

        override fun logConversion(experimentName: String, eventName: String) {
            Log.d("Analytics", "conversion: $experimentName event=$eventName")
        }
    }
}

@Module
@InstallIn(SingletonComponent::class)
object APIClientModule {

    @Provides
    @Singleton
    fun provideSDUIApiClient(okHttpClient: OkHttpClient): SDUIApiClient {
        return object : SDUIApiClient {
            override suspend fun execute(payload: APICallPayload): SDUIApiClient.APIResult {
                return withContext(Dispatchers.IO) {
                    val requestBuilder = okhttp3.Request.Builder().url(payload.url)
                    payload.headers.forEach { (k, v) -> requestBuilder.addHeader(k, v) }

                    val body = when (payload.method.uppercase()) {
                        "POST", "PUT", "PATCH" -> {
                            val json = payload.body?.toString() ?: "{}"
                            json.toRequestBody("application/json; charset=utf-8".toMediaType())
                        }

                        else -> null
                    }

                    val request = requestBuilder.method(payload.method.uppercase(), body).build()
                    val response = okHttpClient.newCall(request).execute()

                    SDUIApiClient.APIResult(
                        statusCode = response.code,
                        body = response.body?.string(),
                    )
                }
            }
        }
    }
}

@Module
@InstallIn(SingletonComponent::class)
object RealtimeModule {

    // SSEClient is scoped per-user session.
    // In production: inject userID from an AuthRepository.
    private const val BFF_BASE_URL = "http://10.0.2.2:8080"
    private const val DEFAULT_USER_ID = "demo_user"

    @Provides
    @Singleton
    fun provideSSEClient(okHttpClient: OkHttpClient): com.example.sdui.realtime.SSEClient {
        return com.example.sdui.realtime.SSEClient(
            baseUrl = BFF_BASE_URL,
            userId = DEFAULT_USER_ID,
            scope = kotlinx.coroutines.GlobalScope,
        )
    }
}
