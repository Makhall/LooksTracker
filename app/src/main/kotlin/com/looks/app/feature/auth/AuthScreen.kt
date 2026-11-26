package com.looks.app.feature.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.looks.app.auth.AuthUiState
import com.looks.app.ui.designsystem.LooksButton
import com.looks.app.ui.designsystem.LooksButtonVariant
import com.looks.app.ui.designsystem.LooksCard
import com.looks.app.ui.designsystem.LooksTextField
import com.looks.app.ui.theme.LooksTokens

@Composable
fun AuthScreen(
  state: AuthUiState,
  onSignIn: (String, String) -> Unit,
  onCreateAccount: (String, String, String) -> Unit,
  onGoogleToken: (String) -> Unit,
  onError: (String) -> Unit,
  onClearMessages: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var createMode by rememberSaveable { mutableStateOf(false) }
  var displayName by rememberSaveable { mutableStateOf("") }
  var email by rememberSaveable { mutableStateOf("") }
  var password by rememberSaveable { mutableStateOf("") }
  var passwordVisible by rememberSaveable { mutableStateOf(false) }

  val launchGoogle = rememberGoogleIdTokenLauncher(
    onToken = onGoogleToken,
    onError = onError,
  )

  Column(
    modifier = modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState())
      .imePadding()
      .padding(horizontal = 20.dp, vertical = 24.dp),
  ) {
    Spacer(Modifier.height(16.dp))
    Text(
      text = "Looks",
      style = MaterialTheme.typography.headlineLarge,
    )
    Spacer(Modifier.height(4.dp))
    Text(
      text = "Private family location sharing",
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    Spacer(Modifier.height(28.dp))

    LooksCard(modifier = Modifier.fillMaxWidth()) {
      Text(
        text = if (createMode) "Create account" else "Sign in",
        style = MaterialTheme.typography.titleLarge,
      )
      Spacer(Modifier.height(16.dp))

      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (createMode) {
          LooksTextField(
            value = displayName,
            onValueChange = { displayName = it },
            label = "Name",
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
          )
        }

        LooksTextField(
          value = email,
          onValueChange = { email = it },
          label = "Email",
          keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Email,
            imeAction = ImeAction.Next,
          ),
        )

        LooksTextField(
          value = password,
          onValueChange = { password = it },
          label = "Password",
          visualTransformation = if (passwordVisible) {
            VisualTransformation.None
          } else {
            PasswordVisualTransformation()
          },
          keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Password,
            imeAction = ImeAction.Done,
          ),
          trailingIcon = {
            TextButton(onClick = { passwordVisible = !passwordVisible }) {
              Text(if (passwordVisible) "Hide" else "Show")
            }
          },
        )

        if (state.error != null) {
          Text(
            text = state.error,
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodySmall,
          )
        }
        if (state.message != null) {
          Text(
            text = state.message,
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.bodySmall,
          )
        }

        LooksButton(
          text = if (createMode) "Create account" else "Sign in",
          onClick = {
            if (createMode) {
              onCreateAccount(displayName, email, password)
            } else {
              onSignIn(email, password)
            }
          },
          modifier = Modifier.fillMaxWidth(),
          enabled = !state.loading,
          loading = state.loading,
        )

        LooksButton(
          text = if (createMode) {
            "Already have an account? Sign in"
          } else {
            "New here? Create an account"
          },
          onClick = {
            createMode = !createMode
            onClearMessages()
          },
          modifier = Modifier.fillMaxWidth(),
          variant = LooksButtonVariant.Text,
          enabled = !state.loading,
        )
      }
    }

    Spacer(Modifier.height(12.dp))

    LooksButton(
      text = "Continue with Google",
      onClick = launchGoogle,
      modifier = Modifier.fillMaxWidth(),
      variant = LooksButtonVariant.Outlined,
      enabled = !state.loading,
      leadingIcon = {
        Text(
          "G",
          color = Color(0xFF4285F4),
          fontWeight = FontWeight.Bold,
        )
      },
    )

    Spacer(Modifier.height(28.dp))

    Text(
      text = "Location sharing follows your circle settings.\nThis app is not an emergency service.",
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.outline,
      textAlign = TextAlign.Center,
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = LooksTokens.ScreenPadding),
    )
  }
}
