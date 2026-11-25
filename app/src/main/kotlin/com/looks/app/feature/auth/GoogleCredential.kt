package com.looks.app.feature.auth

import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.looks.app.auth.AuthConfig
import kotlinx.coroutines.launch

/**
 * Returns a callback that launches the Credential Manager Google ID flow and
 * hands back a raw Google ID token, which Firebase Auth exchanges for a
 * credential. Requires Google Play services and a registered app signature.
 */
@Composable
fun rememberGoogleIdTokenLauncher(
  onToken: (String) -> Unit,
  onError: (String) -> Unit,
): () -> Unit {
  val context = LocalContext.current
  val activity = LocalActivity.current
  val scope = rememberCoroutineScope()
  val currentOnToken by rememberUpdatedState(onToken)
  val currentOnError by rememberUpdatedState(onError)

  return remember(context, activity) {
    {
      scope.launch {
        try {
          val manager = CredentialManager.create(context)
          val option = GetGoogleIdOption.Builder()
            .setServerClientId(AuthConfig.WEB_CLIENT_ID)
            .setFilterByAuthorizedAccounts(false)
            .setAutoSelectEnabled(false)
            .build()
          val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
          val response = manager.getCredential(activity ?: context, request)
          val credential = response.credential

          if (credential is CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
          ) {
            currentOnToken(GoogleIdTokenCredential.createFrom(credential.data).idToken)
          } else {
            currentOnError("Unexpected Google credential type.")
          }
        } catch (e: GetCredentialCancellationException) {
          currentOnError("Google sign-in was cancelled.")
        } catch (e: NoCredentialException) {
          currentOnError("No Google account is available on this device.")
        } catch (e: GetCredentialException) {
          currentOnError(e.message ?: "Google sign-in is unavailable. Check Google Play services.")
        } catch (e: Exception) {
          currentOnError(e.message ?: "Google sign-in failed.")
        }
      }
    }
  }
}
