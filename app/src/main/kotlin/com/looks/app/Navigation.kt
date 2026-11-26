package com.looks.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.looks.app.auth.AuthViewModel
import com.looks.app.feature.auth.AuthScreen
import com.looks.app.ui.permissions.PermissionGate
import com.looks.app.ui.settings.SettingsViewModel
import com.looks.app.ui.shell.MainShell
import com.looks.app.ui.theme.LooksThemeMode

@Composable
fun MainNavigation(
  settings: SettingsViewModel,
  themeMode: LooksThemeMode,
  authViewModel: AuthViewModel,
) {
  val state by authViewModel.uiState.collectAsStateWithLifecycle()
  val user = state.user

  when {
    state.initializing -> LoadingScreen()
    user == null -> AuthScreen(
      state = state,
      onSignIn = authViewModel::signIn,
      onCreateAccount = authViewModel::createAccount,
      onGoogleToken = authViewModel::signInWithGoogle,
      onError = authViewModel::showError,
      onClearMessages = authViewModel::clearMessages,
    )
    else -> PermissionGate {
      MainShell(
        user = user,
        authState = state,
        themeMode = themeMode,
        settings = settings,
        onSignOut = authViewModel::signOut,
        onGoogleToken = authViewModel::linkGoogle,
        onGoogleError = authViewModel::showError,
        onResendVerification = authViewModel::resendVerification,
        onClearMessages = authViewModel::clearMessages,
      )
    }
  }
}

@Composable
private fun LoadingScreen() {
  Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
    CircularProgressIndicator()
  }
}
