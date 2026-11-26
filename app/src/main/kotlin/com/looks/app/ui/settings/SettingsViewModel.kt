package com.looks.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.looks.app.data.UserSettingsRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(
  private val repository: UserSettingsRepository,
) : ViewModel() {
  val ringOptIn: StateFlow<Boolean> = repository.ringOptIn()
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

  fun setRingOptIn(enabled: Boolean) {
    viewModelScope.launch { repository.setRingOptIn(enabled) }
  }
}
