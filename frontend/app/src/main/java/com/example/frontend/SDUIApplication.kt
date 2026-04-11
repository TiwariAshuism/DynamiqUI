package com.example.frontend

import android.app.Application

import com.example.sdui.cinema.CinemaRegistry
import com.example.sdui.renderer.ComponentRegistryV2
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class SDUIApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        registerCustomComponents()
    }

    private fun registerCustomComponents() {
        // Without this, ComponentRegistry.get() falls back to a no-op and the UI is blank.
        ComponentRegistryV2.registerAll()
        CinemaRegistry.register()
    }
}
