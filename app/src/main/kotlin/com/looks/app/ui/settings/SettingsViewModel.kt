package com.looks.app.ui.settings

import androidx.lifecycle.ViewModel
import com.looks.app.ui.theme.LooksThemeMode
import kotlinx.coroutines.flow.StateFlow

class SettingsViewModel(
  private val themePreferences: ThemePreferences,
) : ViewModel() {
  val themeMode: StateFlow<LooksThemeMode> = themePreferences.mode

  fun setThemeMode(mode: LooksThemeMode) {
    themePreferences.set(mode)
  }
}
