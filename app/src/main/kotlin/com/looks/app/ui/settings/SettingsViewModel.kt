package com.looks.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.looks.app.data.UserSettingsRepository
import com.looks.app.ui.theme.LooksThemeMode
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(
  private val repository: UserSettingsRepository,
  private val themePreferences: ThemePreferences,
) : ViewModel() {
  val ringOptIn: StateFlow<Boolean> = repository.ringOptIn()
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

  val themeMode: StateFlow<LooksThemeMode> = themePreferences.mode

  fun setRingOptIn(enabled: Boolean) {
    viewModelScope.launch { repository.setRingOptIn(enabled) }
  }

  fun setThemeMode(mode: LooksThemeMode) {
    themePreferences.set(mode)
  }
}
