package com.looks.app.feature.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.looks.app.auth.AuthUiState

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

  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .verticalScroll(rememberScrollState())
        .imePadding()
        .padding(horizontal = 24.dp, vertical = 32.dp),
      verticalArrangement = Arrangement.Center,
    ) {
      Text(
        text = "Looks",
        style = MaterialTheme.typography.headlineLarge,
        fontWeight = FontWeight.SemiBold,
      )
      Spacer(Modifier.height(4.dp))
      Text(
        text = "Private, consent-based family location sharing.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      Spacer(Modifier.height(24.dp))

      Card(modifier = Modifier.fillMaxWidth()) {
        Column(
          modifier = Modifier.padding(20.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Text(
            text = if (createMode) "Create account" else "Sign in",
            style = MaterialTheme.typography.titleMedium,
          )

          if (createMode) {
            OutlinedTextField(
              value = displayName,
              onValueChange = { displayName = it },
              label = { Text("Name") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )
          }

          OutlinedTextField(
            value = email,
            onValueChange = { email = it },
            label = { Text("Email") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
              keyboardType = KeyboardType.Email,
              imeAction = ImeAction.Next,
            ),
            modifier = Modifier.fillMaxWidth(),
          )

          OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = { Text("Password") },
            singleLine = true,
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
            modifier = Modifier.fillMaxWidth(),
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

          Button(
            onClick = {
              if (createMode) {
                onCreateAccount(displayName, email, password)
              } else {
                onSignIn(email, password)
              }
            },
            enabled = !state.loading,
            modifier = Modifier.fillMaxWidth(),
          ) {
            if (state.loading) {
              CircularProgressIndicator(
                modifier = Modifier.height(18.dp),
                strokeWidth = 2.dp,
              )
            } else {
              Text(if (createMode) "Create account" else "Sign in")
            }
          }

          TextButton(
            onClick = {
              createMode = !createMode
              onClearMessages()
            },
            modifier = Modifier.align(Alignment.CenterHorizontally),
          ) {
            Text(
              if (createMode) {
                "Already have an account? Sign in"
              } else {
                "New here? Create an account"
              }
            )
          }
        }
      }

      Spacer(Modifier.height(20.dp))

      HorizontalDivider()
      Spacer(Modifier.height(12.dp))
      Text(
        text = "or",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
      )
      Spacer(Modifier.height(12.dp))

      OutlinedButton(
        onClick = { launchGoogle() },
        enabled = !state.loading,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text("Continue with Google")
      }

      Spacer(Modifier.height(16.dp))
      Text(
        text = "Location sharing stays off until you turn it on. This app is not an emergency service.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
      )
    }
  }
}
