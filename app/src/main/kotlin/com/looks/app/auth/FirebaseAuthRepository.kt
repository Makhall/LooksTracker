package com.looks.app.auth

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await

class FirebaseAuthRepository(
  private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
  private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(),
) : AuthRepository {

  private val _currentUser = MutableStateFlow(auth.currentUser?.toAuthUser())
  override val currentUser: Flow<AuthUser?> = _currentUser.asStateFlow()

  private val listener = FirebaseAuth.AuthStateListener { publishUser() }

  init {
    auth.addAuthStateListener(listener)
  }

  override suspend fun signInWithEmail(email: String, password: String) {
    val result = auth.signInWithEmailAndPassword(email.trim(), password).await()
    result.user?.let { syncProfile(it) }
  }

  override suspend fun createAccount(displayName: String, email: String, password: String) {
    val result = auth.createUserWithEmailAndPassword(email.trim(), password).await()
    val user = result.user ?: error("Account creation returned no user")
    val name = displayName.trim()

    user.updateProfile(
      UserProfileChangeRequest.Builder().setDisplayName(name).build()
    ).await()

    runCatching { user.sendEmailVerification().await() }
    syncProfile(user, name)
    auth.currentUser?.reload()?.await()
    publishUser()
  }

  override suspend fun signInWithGoogle(idToken: String) {
    val credential = GoogleAuthProvider.getCredential(idToken, null)
    val result = auth.signInWithCredential(credential).await()
    result.user?.let { syncProfile(it) }
  }

  override suspend fun linkGoogle(idToken: String) {
    val user = auth.currentUser ?: error("Not signed in")
    val credential = GoogleAuthProvider.getCredential(idToken, null)
    user.linkWithCredential(credential).await()
    auth.currentUser?.reload()?.await()
    publishUser()
  }

  override suspend fun resendVerificationEmail() {
    val user = auth.currentUser ?: return
    user.sendEmailVerification().await()
  }

  override fun signOut() {
    auth.signOut()
  }

  private fun publishUser() {
    _currentUser.value = auth.currentUser?.toAuthUser()
  }

  /**
   * Creates users/{uid} on first sign-in and refreshes the mutable display
   * fields afterwards. The security rules bound every field written here.
   */
  private suspend fun syncProfile(user: FirebaseUser, displayNameOverride: String? = null) {
    val doc = firestore.collection("users").document(user.uid)
    val snapshot = doc.get().await()
    val name = displayNameOverride?.takeIf { it.isNotBlank() }
      ?: user.displayName?.takeIf { it.isNotBlank() }
      ?: user.email?.substringBefore('@')
      ?: "Member"

    if (!snapshot.exists()) {
      doc.set(
        mapOf(
          "displayName" to name,
          "photoUrl" to user.photoUrl?.toString(),
          "preferredLanguage" to "id",
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        )
      ).await()
    } else {
      doc.set(
        mapOf(
          "displayName" to name,
          "photoUrl" to user.photoUrl?.toString(),
          "updatedAt" to FieldValue.serverTimestamp(),
        ),
        SetOptions.merge(),
      ).await()
    }
  }
}

private fun FirebaseUser.toAuthUser(): AuthUser = AuthUser(
  uid = uid,
  email = email,
  displayName = displayName,
  isEmailVerified = isEmailVerified,
  providerIds = providerData.mapNotNull { it.providerId }.toSet(),
)
