package com.looks.app.auth

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AuthViewModelTest {

  private val dispatcher = StandardTestDispatcher()

  @Before
  fun setUp() {
    Dispatchers.setMain(dispatcher)
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun blankSignInShowsError() {
    val viewModel = AuthViewModel(FakeAuthRepository())
    viewModel.signIn("", "")
    assertEquals("Enter your email and password.", viewModel.uiState.value.error)
  }

  @Test
  fun shortPasswordShowsError() {
    val viewModel = AuthViewModel(FakeAuthRepository())
    viewModel.createAccount("Alice", "alice@example.com", "123")
    assertEquals(
      "Password must be at least 6 characters.",
      viewModel.uiState.value.error,
    )
  }

  @Test
  fun failedSignInSurfacesMessageAndStopsLoading() = runTest(dispatcher) {
    val repository = FakeAuthRepository(
      onSignIn = { throw IllegalStateException("boom") },
    )
    val viewModel = AuthViewModel(repository)

    viewModel.signIn("alice@example.com", "secret1")
    advanceUntilIdle()

    assertEquals("boom", viewModel.uiState.value.error)
    assertFalse(viewModel.uiState.value.loading)
  }

  @Test
  fun authStateIsPublishedToUi() = runTest(dispatcher) {
    val repository = FakeAuthRepository()
    val viewModel = AuthViewModel(repository)
    advanceUntilIdle()
    assertFalse(viewModel.uiState.value.initializing)

    repository.state.value = AuthUser(
      uid = "u1",
      email = "alice@example.com",
      displayName = "Alice",
      isEmailVerified = true,
      providerIds = setOf("password"),
    )
    advanceUntilIdle()

    assertEquals("u1", viewModel.uiState.value.user?.uid)
  }
}

private class FakeAuthRepository(
  val state: MutableStateFlow<AuthUser?> = MutableStateFlow(null),
  private val onSignIn: suspend () -> Unit = {},
) : AuthRepository {
  override val currentUser = state

  override suspend fun signInWithEmail(email: String, password: String) = onSignIn()

  override suspend fun createAccount(displayName: String, email: String, password: String) = Unit

  override suspend fun signInWithGoogle(idToken: String) = Unit

  override suspend fun linkGoogle(idToken: String) = Unit

  override suspend fun resendVerificationEmail() = Unit

  override fun signOut() {
    state.value = null
  }
}
