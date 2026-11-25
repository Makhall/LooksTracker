# Authentication and rules (P2)

## Providers

| Provider | Status | Client |
|---|---|---|
| Email / password | enabled in Firebase Auth | Firebase Auth SDK |
| Google | enabled in Firebase Auth | Credential Manager + Google ID token |

The Google flow uses the **web OAuth client** from `google-services.json` as the
Credential Manager `serverClientId`, then exchanges the Google ID token through
`FirebaseAuth.signInWithCredential`. It requires the debug/release SHA
fingerprints to be registered (see `SIGNING.md`).

App files:

- `auth/AuthRepository.kt` - interface
- `auth/FirebaseAuthRepository.kt` - Firebase Auth + `users/{uid}` profile sync
- `auth/AuthViewModel.kt` - UI state, validation and error mapping
- `feature/auth/AuthScreen.kt` - email/password sign-in and sign-up
- `feature/auth/GoogleCredential.kt` - Credential Manager helper
- `ui/home/HomeScreen.kt` - signed-in account card, link Google, sign out

## Account linking

If Google sign-in collides with an existing email/password account, the UI
explains that the email already uses another method and asks the user to sign in
that way first. A signed-in user can link Google from Home. Linking a provider
that already belongs to another Firebase user fails safely.

## Firestore rules (`firebase/firestore.rules`)

- `users/{uid}` - self read; self create/update with an allowlist of fields;
  no list, no delete.
- `users/{uid}/devices/{id}` - self only.
- `users/{uid}/circleIndex/{id}` - self read, worker-only write.
- `circles/{id}` and its `members` / `places` - members only, read-only.
- `circles/{id}/invites` - denied to clients.
- Everything else - denied.

## Realtime Database rules (`firebase/database.rules.json`)

Deny all reads and writes in P2. The live-location rules are introduced with the
tracking milestone (P4) together with the Worker-maintained `access` mirror.

## Tests

Rules tests (Firestore + RTDB emulators):

```powershell
firebase emulators:exec --project demo-looks --only firestore,database "npm --prefix firebase/emulator-tests test"
```

13 cases: profile create/read/update, unknown fields, cross-user denial, list
denial, circle member vs non-member, client write denial, RTDB denial.

Unit tests:

```powershell
.\gradlew.bat testDebugUnitTest
```

## Test accounts

Created for two-phone UAT (email/password only):

- `p2.phone.a@looks.invalid`
- `p2.phone.b@looks.invalid`

They are test identities in project `looks-b3c51`. Delete them before release.
