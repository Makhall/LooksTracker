package com.looks.app.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Switch
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import com.looks.app.auth.AuthUser
import com.looks.app.feature.auth.rememberGoogleIdTokenLauncher

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
  user: AuthUser,
  busy: Boolean,
  message: String?,
  error: String?,
  onSignOut: () -> Unit,
  onOpenCircles: () -> Unit,
  ringOptIn: Boolean,
  onRingOptInChange: (Boolean) -> Unit,
  onGoogleToken: (String) -> Unit,
  onGoogleError: (String) -> Unit,
  onResendVerification: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val launchGoogle = rememberGoogleIdTokenLauncher(
    onToken = onGoogleToken,
    onError = onGoogleError,
  )

  Scaffold(
    modifier = modifier,
    topBar = { TopAppBar(title = { Text("Looks") }) },
  ) { innerPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .verticalScroll(rememberScrollState())
        .padding(20.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Card(modifier = Modifier.fillMaxWidth()) {
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Text(
            text = "SIGNED IN",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
          )
          Text(
            text = user.label,
            style = MaterialTheme.typography.headlineSmall,
          )
          Text(
            text = user.email ?: "No email on this account",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AssistChip(
              onClick = {},
              label = {
                Text(if (user.isEmailVerified) "Email verified" else "Email unverified")
              },
            )
            if (user.isGoogleLinked) {
              AssistChip(onClick = {}, label = { Text("Google") })
            }
          }
        }
      }

      if (message != null) {
        Text(text = message, color = MaterialTheme.colorScheme.primary)
      }
      if (error != null) {
        Text(text = error, color = MaterialTheme.colorScheme.error)
      }

      Button(
        onClick = onOpenCircles,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text("Circles")
      }

      Card(modifier = Modifier.fillMaxWidth()) {
        Row(
          modifier = Modifier.padding(16.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Allow family to ring my phone",
              style = MaterialTheme.typography.titleSmall,
            )
            Text(
              text = "Up to 20 seconds; you can stop it anytime.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Switch(
            checked = ringOptIn,
            onCheckedChange = onRingOptInChange,
          )
        }
      }

      if (!user.isGoogleLinked) {
        OutlinedButton(
          onClick = { launchGoogle() },
          enabled = !busy,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text("Link Google account")
        }
      }

      if (user.isPasswordLinked && !user.isEmailVerified) {
        TextButton(
          onClick = onResendVerification,
          enabled = !busy,
        ) {
          Text("Resend verification email")
        }
      }

      HorizontalDivider()

      Text(
        text = "Circles are available now. The live map and places are built in the next milestones.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Text(
        text = "Tracking is off by default and always shown by a persistent notification.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      OutlinedButton(
        onClick = onSignOut,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text("Sign out")
      }
    }
  }
}
