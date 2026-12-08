package com.example.evcarui

import android.app.Application
import com.example.evcarui.settings.SettingsRepository

/** Runs once when the app process starts, before any screen is shown. */
class EVCarApplication : Application() {

    override fun onCreate() {
        super.onCreate()

        // Apply the saved light/dark preference before the first screen draws
        SettingsRepository(this).applyTheme()

        NotificationHelper.createChannels(this)
    }
}
