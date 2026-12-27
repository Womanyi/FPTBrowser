package com.manyi.lianzhouftp

import android.app.Application
import androidx.appcompat.app.AppCompatDelegate
import com.manyi.lianzhouftp.data.model.ThemeMode

class LianzhouApp : Application() {
    override fun onCreate() {
        super.onCreate()
        AppCore.init(this)
        AppCompatDelegate.setDefaultNightMode(
            when (AppCore.settings.themeMode) {
                ThemeMode.SYSTEM -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
                ThemeMode.LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
                ThemeMode.DARK -> AppCompatDelegate.MODE_NIGHT_YES
            }
        )
    }
}