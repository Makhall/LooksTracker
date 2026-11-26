package com.looks.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.looks.app.auth.AuthViewModel
import com.looks.app.auth.FirebaseAuthRepository
import com.looks.app.data.UserSettingsRepository
import com.looks.app.ui.settings.SettingsViewModel
import com.looks.app.ui.settings.ThemePreferences
import com.looks.app.ui.theme.LooksTheme

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)

    val themePreferences = ThemePreferences(applicationContext)
    enableEdgeToEdge()
    setContent {
      val authViewModel: AuthViewModel = viewModel {
        AuthViewModel(FirebaseAuthRepository())
      }
      val authState by authViewModel.uiState.collectAsStateWithLifecycle()
      val settings: SettingsViewModel = viewModel(
        key = "settings-${authState.user?.uid ?: "signed-out"}",
      ) {
        SettingsViewModel(UserSettingsRepository(), themePreferences)
      }
      val themeMode by settings.themeMode.collectAsStateWithLifecycle()
      LooksTheme(mode = themeMode) {
        Surface(
          modifier = Modifier.fillMaxSize(),
          color = MaterialTheme.colorScheme.background,
        ) {
          MainNavigation(
            settings = settings,
            themeMode = themeMode,
            authViewModel = authViewModel,
          )
        }
      }
    }
  }
}
