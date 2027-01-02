package com.projectlethe.app.data

import android.content.Context

/** User-selectable app theme. The background is always a solid colour. */
enum class ThemeMode(val label: String, val description: String) {
    LIGHT("Light", "Light background with dark text"),
    PURE_BLACK("Pure Black", "Pure black background with dark glass"),
    MIDNIGHT("Midnight", "Deep midnight navy background")
}

/** Persists the selected [ThemeMode] in app-private preferences. */
class ThemeStore(context: Context) {
    private val prefs = context.getSharedPreferences("lethe_theme", Context.MODE_PRIVATE)

    fun load(): ThemeMode = when (prefs.getString(KEY, ThemeMode.MIDNIGHT.name)) {
        ThemeMode.LIGHT.name -> ThemeMode.LIGHT
        ThemeMode.PURE_BLACK.name -> ThemeMode.PURE_BLACK
        else -> ThemeMode.MIDNIGHT
    }

    fun save(mode: ThemeMode) {
        prefs.edit().putString(KEY, mode.name).apply()
    }

    private companion object {
        const val KEY = "mode"
    }
}
