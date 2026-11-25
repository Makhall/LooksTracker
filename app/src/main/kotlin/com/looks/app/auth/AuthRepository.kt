package com.looks.app.auth

import kotlinx.coroutines.flow.Flow

interface AuthRepository {
  val currentUser: Flow<AuthUser?>

  suspend fun signInWithEmail(email: String, password: String)

  suspend fun createAccount(displayName: String, email: String, password: String)

  suspend fun signInWithGoogle(idToken: String)

  suspend fun linkGoogle(idToken: String)

  suspend fun resendVerificationEmail()

  fun signOut()
}
