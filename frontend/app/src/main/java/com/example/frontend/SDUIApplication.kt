package com.example.frontend

import android.app.Application

import coil.ImageLoader
import coil.ImageLoaderFactory
import com.example.sdui.cinema.CinemaRegistry
import com.example.sdui.renderer.ComponentRegistryV2
import dagger.hilt.android.HiltAndroidApp
import okhttp3.OkHttpClient

@HiltAndroidApp
class SDUIApplication : Application(), ImageLoaderFactory {

    override fun onCreate() {
        super.onCreate()
        registerCustomComponents()
    }

    /**
     * Coil uses OkHttp with a minimal default User-Agent; many CDNs and stock hosts
     * (Unsplash, Freepik, etc.) reject those requests. Use a browser-like UA so remote
     * HTTPS images load reliably.
     */
    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .okHttpClient {
                OkHttpClient.Builder()
                    .addInterceptor { chain ->
                        val req = chain.request().newBuilder()
                            .header(
                                "User-Agent",
                                "Mozilla/5.0 (Linux; Android 14; Mobile) " +
                                        "AppleWebKit/537.36 (KHTML, like Gecko) " +
                                        "Chrome/120.0.0.0 Mobile Safari/537.36",
                            )
                            .header(
                                "Accept",
                                "image/avif,image/webp,image/apng,image/*,*/*;q=0.8",
                            )
                            .build()
                        chain.proceed(req)
                    }
                    .build()
            }
            .build()
    }

    private fun registerCustomComponents() {
        // Without this, ComponentRegistry.get() falls back to a no-op and the UI is blank.
        ComponentRegistryV2.registerAll()
        CinemaRegistry.register()
    }
}
