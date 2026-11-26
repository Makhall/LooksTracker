package com.looks.app.ui.settings

import android.content.Context
import com.looks.app.ui.theme.LooksThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Device-local appearance preference; no Firestore write is needed. */
class ThemePreferences(context: Context) {
  private val prefs = context.applicationContext
    .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  private val _mode = MutableStateFlow(read())
  val mode: StateFlow<LooksThemeMode> = _mode.asStateFlow()

  fun set(mode: LooksThemeMode) {
    prefs.edit().putString(KEY_MODE, mode.storageKey).apply()
    _mode.value = mode
  }

  private fun read(): LooksThemeMode = when (prefs.getString(KEY_MODE, null)) {
    "dark" -> LooksThemeMode.Dark
    "light" -> LooksThemeMode.Light
    "dynamic" -> LooksThemeMode.Dynamic
    else -> LooksThemeMode.System
  }

  private val LooksThemeMode.storageKey: String
    get() = when (this) {
      LooksThemeMode.System -> "system"
      LooksThemeMode.Dark -> "dark"
      LooksThemeMode.Light -> "light"
      LooksThemeMode.Dynamic -> "dynamic"
    }

  private companion object {
    const val PREFS_NAME = "looks_appearance"
    const val KEY_MODE = "theme_mode"
  }
}
