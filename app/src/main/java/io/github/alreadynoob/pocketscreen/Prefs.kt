package io.github.alreadynoob.pocketscreen

import android.content.Context
import io.github.alreadynoob.pocketscreen.ui.ThemeMode

/** Small settings store. Everything the app remembers goes through here. */
object Prefs {
    private fun p(c: Context) = c.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun themeMode(c: Context): ThemeMode =
        ThemeMode.entries.firstOrNull { it.name == p(c).getString("theme_mode", null) } ?: ThemeMode.System

    fun setThemeMode(c: Context, m: ThemeMode) { p(c).edit().putString("theme_mode", m.name).apply() }
}
