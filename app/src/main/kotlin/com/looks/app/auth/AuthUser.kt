package com.looks.app.auth

/** UI-facing representation of the signed-in Firebase user. */
data class AuthUser(
  val uid: String,
  val email: String?,
  val displayName: String?,
  val isEmailVerified: Boolean,
  val providerIds: Set<String>,
) {
  val isGoogleLinked: Boolean get() = providerIds.contains("google.com")
  val isPasswordLinked: Boolean get() = providerIds.contains("password")

  val label: String
    get() = displayName?.takeIf { it.isNotBlank() }
      ?: email?.substringBefore('@')
      ?: "Member"
}
