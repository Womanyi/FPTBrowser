package com.manyi.lianzhouftp.data

import android.content.Context
import com.manyi.lianzhouftp.data.model.SortMode
import com.manyi.lianzhouftp.data.model.ThemeMode

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("lianzhou_settings", Context.MODE_PRIVATE)

    var themeMode: ThemeMode
        get() = ThemeMode.fromName(prefs.getString("theme", ThemeMode.SYSTEM.name))
        set(value) = prefs.edit().putString("theme", value.name).apply()

    var concurrency: Int
        get() = prefs.getInt("concurrency", 2).coerceIn(1, 3)
        set(value) = prefs.edit().putInt("concurrency", value.coerceIn(1, 3)).apply()

    var timeoutSeconds: Int
        get() = prefs.getInt("timeout", 20).coerceIn(5, 120)
        set(value) = prefs.edit().putInt("timeout", value.coerceIn(5, 120)).apply()

    var showHidden: Boolean
        get() = prefs.getBoolean("show_hidden", false)
        set(value) = prefs.edit().putBoolean("show_hidden", value).apply()

    var sortMode: SortMode
        get() = SortMode.fromName(prefs.getString("sort_mode", SortMode.NAME.name))
        set(value) = prefs.edit().putString("sort_mode", value.name).apply()

    var sortAscending: Boolean
        get() = prefs.getBoolean("sort_asc", true)
        set(value) = prefs.edit().putBoolean("sort_asc", value).apply()

    var agreedVersion: Int
        get() = prefs.getInt("agreed_version", 0)
        set(value) = prefs.edit().putInt("agreed_version", value).apply()

    var notificationAsked: Boolean
        get() = prefs.getBoolean("notification_asked", false)
        set(value) = prefs.edit().putBoolean("notification_asked", value).apply()

    var defaultServerSeeded: Boolean
        get() = prefs.getBoolean("default_server_seeded_v1", false)
        set(value) = prefs.edit().putBoolean("default_server_seeded_v1", value).apply()

    fun isAgreed(): Boolean = agreedVersion >= CURRENT_AGREEMENT_VERSION

    companion object {
        const val CURRENT_AGREEMENT_VERSION = 1
    }
}
