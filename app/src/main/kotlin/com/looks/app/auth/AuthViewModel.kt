package com.looks.app.auth

import androidx.credentials.exceptions.GetCredentialException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AuthUiState(
  val initializing: Boolean = true,
  val user: AuthUser? = null,
  val loading: Boolean = false,
  val error: String? = null,
  val message: String? = null,
)

class AuthViewModel(private val repository: AuthRepository) : ViewModel() {

  private val _uiState = MutableStateFlow(AuthUiState())
  val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

  init {
    viewModelScope.launch {
      repository.currentUser.collect { user ->
        _uiState.update { it.copy(user = user, initializing = false) }
      }
    }
  }

  fun signIn(email: String, password: String) {
    if (email.isBlank() || password.isBlank()) {
      showError("Enter your email and password.")
      return
    }
    perform { repository.signInWithEmail(email, password); null }
  }

  fun createAccount(displayName: String, email: String, password: String) {
    when {
      displayName.isBlank() -> return showError("Enter your name.")
      email.isBlank() -> return showError("Enter your email.")
      password.length < 6 -> return showError("Password must be at least 6 characters.")
    }
    perform {
      repository.createAccount(displayName, email, password)
      "Account created. Check your email to verify it."
    }
  }

  fun signInWithGoogle(idToken: String) {
    perform { repository.signInWithGoogle(idToken); null }
  }

  fun linkGoogle(idToken: String) {
    perform { repository.linkGoogle(idToken); "Google account linked." }
  }

  fun resendVerification() {
    perform { repository.resendVerificationEmail(); "Verification email sent." }
  }

  fun signOut() {
    repository.signOut()
    _uiState.update { it.copy(error = null, message = null) }
  }

  fun showError(message: String) {
    _uiState.update { it.copy(error = message, message = null) }
  }

  fun clearMessages() {
    _uiState.update { it.copy(error = null, message = null) }
  }

  private fun perform(block: suspend () -> String?) {
    viewModelScope.launch {
      _uiState.update { it.copy(loading = true, error = null, message = null) }
      try {
        val message = block()
        _uiState.update { it.copy(loading = false, message = message) }
      } catch (t: Throwable) {
        _uiState.update { it.copy(loading = false, error = authErrorMessage(t)) }
      }
    }
  }
}

internal fun authErrorMessage(t: Throwable): String = when (t) {
  is FirebaseAuthInvalidCredentialsException -> "Email or password is incorrect."
  is FirebaseAuthInvalidUserException -> "No account exists for that email."
  is FirebaseAuthWeakPasswordException -> "Password is too weak (minimum 6 characters)."
  is FirebaseAuthRecentLoginRequiredException ->
    "Please sign out and sign in again before linking a provider."
  is FirebaseAuthUserCollisionException -> when (t.errorCode) {
    "ERROR_EMAIL_ALREADY_IN_USE" -> "That email is already registered. Sign in instead."
    "ERROR_ACCOUNT_EXISTS_WITH_DIFFERENT_CREDENTIAL" ->
      "This email already uses another sign-in method. Sign in that way, then link Google from Home."
    else -> "This account conflicts with an existing sign-in method."
  }
  is FirebaseNetworkException -> "Network error. Check your connection and try again."
  is GetCredentialException -> "Google sign-in is unavailable on this device."
  else -> t.localizedMessage ?: "Sign-in failed. Try again."
}
