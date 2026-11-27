# Looks — private family location sharing

Android (Kotlin/Jetpack Compose) with Firebase Spark and Cloudflare Workers Free.
Consent-based live location, geofence alerts, remote ring, history and
temporary sharing for a small private circle.

> **Reset status (2026-11-27):** the application and Worker source trees were
> removed locally to create a clean foundation for a fresh implementation. The
> previous implementation is preserved in git tag `pre-cleanup-2026-11-27` and
> in the backups listed in `docs/CLEANUP_REPORT.md`. The Firebase project and
> the deployed Cloudflare Worker are still live and were not modified. Local
> Firebase rules are default-deny templates; do not deploy them until the new
> rules are implemented and reviewed.

## Architecture

```
Android (Kotlin/Compose, MapLibre)
  |-- Firebase Auth (Google + email/password)
  |-- Firestore (profiles, circles, places, devices)
  |-- Realtime Database (live, history, prefs, events, commands)
  |-- FCM (alerts, ring)
Cloudflare Worker (Free) — trusted API
  |-- verifies Firebase ID tokens
  |-- circles/invites/membership + RTDB access mirror
  |-- geofence/ring events, FCM HTTP v1
OpenFreeMap vector tiles (Liberty/Dark) via MapLibre
```

## Repository layout

- `app/` — Android application configuration (`google-services.json` retained;
  source reset)
- `cloudflare-worker/` — Worker configuration (`wrangler.toml`, `package.json`;
  source reset)
- `firebase/` — default-deny rules templates, empty indexes and emulator test
  dependency lockfile
- `docs/` — architecture, signing, auth, circles, live map, background,
  places/FCM, ring, history, privacy, install, release, maintenance and the
  cleanup report

## Prerequisites

- JDK 17+ (built with Temurin 25)
- Android SDK 36 (compile), minSdk 29
- Node 20+, npm
- Firebase CLI, Wrangler, a Cloudflare account (Free)
- Two Android phones for UAT

## Build and test

The source tree is intentionally absent after the reset. The commands below
apply once the fresh implementation has been added.

```powershell
.\gradlew.bat assembleDebug
.\gradlew.bat testDebugUnitTest
.\gradlew.bat assembleRelease
```

Rules tests:

```powershell
firebase emulators:exec --project demo-looks --only firestore,database `
  "npm --prefix firebase/emulator-tests test"
```

## Release signing

- Keystore: `C:\keys\looks-release.jks` (alias `looks`)
- Passwords: `C:\keys\looks-release-credentials.txt` — **offline only**
- Gradle reads `keystore.properties` (gitignored). Never commit it.
- The release APK is `app/build/outputs/apk/release/app-release.apk`.

See `docs/SIGNING.md` and `docs/RELEASE_CHECKLIST.md`.

## Backend deployment

The deployed Worker and remote Firebase resources are unchanged. Do not run the
commands below while the local rules are default-deny or while the Worker source
is absent; implement and review the new rules and Worker first.

```powershell
firebase deploy --only firestore:rules,database --project looks-b3c51
cd cloudflare-worker
wrangler deploy
wrangler secret put GOOGLE_SERVICE_ACCOUNT_JSON
```

## Release

- Feature build **1.4.0** (`versionCode 17`), arm64-v8a, minSdk 29, targetSdk 36.
- APK SHA-256:
  `c89ca5af6370ccd467b6375f62d91d807ade5c86872ba2ba6965f77fc9688f2d`
- Size: 19.64 MB (R8 + arm64 only).
- P9 remains the last published release; 1.4.0 is the current QA build on both
  phones.

## First run

1. Sign in with a real Google or email account on each phone.
2. Create a circle on one phone and share its six-digit, single-use PIN.
3. Grant location (Allow all the time), notifications, full-screen alerts and DND access.
4. Joining starts live location, history and ringing automatically. Leave the
   circle to stop sharing; there is no per-circle toggle.

The basemap uses OpenFreeMap vector tiles (Liberty/Dark) with no API key or
billing account. The release checklist records the QA state and API key
restriction.
