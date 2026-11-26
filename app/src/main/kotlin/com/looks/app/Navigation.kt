package com.looks.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.looks.app.auth.AuthUiState
import com.looks.app.auth.AuthUser
import com.looks.app.auth.AuthViewModel
import com.looks.app.auth.FirebaseAuthRepository
import com.looks.app.data.DeviceRepository
import com.looks.app.data.UserSettingsRepository
import com.looks.app.feature.auth.AuthScreen
import com.looks.app.ui.circles.CirclesScreen
import com.looks.app.ui.history.HistoryScreen
import com.looks.app.ui.home.HomeScreen
import com.looks.app.ui.map.LiveMapScreen
import com.looks.app.ui.settings.SettingsViewModel

@Composable
fun MainNavigation(
  authViewModel: AuthViewModel = viewModel { AuthViewModel(FirebaseAuthRepository()) },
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
    else -> SignedInNavigation(
      user = user,
      state = state,
      onSignOut = authViewModel::signOut,
      onGoogleToken = authViewModel::linkGoogle,
      onGoogleError = authViewModel::showError,
      onResendVerification = authViewModel::resendVerification,
      onClearMessages = authViewModel::clearMessages,
    )
  }
}

@Composable
private fun SignedInNavigation(
  user: AuthUser,
  state: AuthUiState,
  onSignOut: () -> Unit,
  onGoogleToken: (String) -> Unit,
  onGoogleError: (String) -> Unit,
  onResendVerification: () -> Unit,
  onClearMessages: () -> Unit,
) {
  val backStack = rememberNavBackStack(Main)
  val context = LocalContext.current
  val settings: SettingsViewModel = viewModel {
    SettingsViewModel(UserSettingsRepository())
  }
  val ringOptIn by settings.ringOptIn.collectAsStateWithLifecycle()

  LaunchedEffect(user.uid) {
    runCatching { DeviceRepository(context.applicationContext).register() }
  }

  NavDisplay(
    backStack = backStack,
    onBack = { backStack.removeLastOrNull() },
    entryProvider =
      entryProvider {
        entry<Main> {
          HomeScreen(
            user = user,
            busy = state.loading,
            message = state.message,
            error = state.error,
            onSignOut = {
              onClearMessages()
              onSignOut()
            },
            onOpenCircles = { backStack.add(Circles) },
            ringOptIn = ringOptIn,
            onRingOptInChange = settings::setRingOptIn,
            onGoogleToken = onGoogleToken,
            onGoogleError = onGoogleError,
            onResendVerification = onResendVerification,
          )
        }
        entry<Circles> {
          CirclesScreen(
            onBack = { backStack.removeLastOrNull() },
            onOpenMap = { circle -> backStack.add(LiveMap(circle.id, circle.name)) },
            onOpenHistory = { circle -> backStack.add(History(circle.id, circle.name)) },
          )
        }
        entry<History> { key ->
          HistoryScreen(
            circleId = key.circleId,
            circleName = key.circleName,
            onBack = { backStack.removeLastOrNull() },
          )
        }
        entry<LiveMap> { key ->
          LiveMapScreen(
            circleId = key.circleId,
            circleName = key.circleName,
            onBack = { backStack.removeLastOrNull() },
          )
        }
      },
  )
}

@Composable
private fun LoadingScreen() {
  Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
    CircularProgressIndicator()
  }
}
