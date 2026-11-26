# Looks — private family location sharing

Android (Kotlin/Jetpack Compose) with Firebase Spark and Cloudflare Workers Free.
Consent-based live location, geofence alerts, SOS, remote ring, history and
temporary sharing for a small private circle.

## Architecture

```
Android (Kotlin/Compose, MapLibre)
  |-- Firebase Auth (Google + email/password)
  |-- Firestore (profiles, circles, places, devices)
  |-- Realtime Database (live, history, prefs, events, commands)
  |-- FCM (alerts, SOS, ring)
Cloudflare Worker (Free) — trusted API
  |-- verifies Firebase ID tokens
  |-- circles/invites/membership + RTDB access mirror
  |-- geofence/SOS/ring events, FCM HTTP v1
OpenStreetMap raster tiles via MapLibre
```

## Repository layout

- `app/` — Android application
- `cloudflare-worker/` — Worker source and `wrangler.toml`
- `firebase/` — Firestore/RTDB rules and emulator tests
- `docs/` — architecture, signing, auth, circles, live map, background,
  places/FCM, SOS/ring, history, privacy, install, release, maintenance

## Prerequisites

- JDK 17+ (built with Temurin 25)
- Android SDK 36 (compile), minSdk 29
- Node 20+, npm
- Firebase CLI, Wrangler, a Cloudflare account (Free)
- Two Android phones for UAT

## Build and test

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

```powershell
firebase deploy --only firestore:rules,database --project looks-b3c51
cd cloudflare-worker
wrangler deploy
wrangler secret put GOOGLE_SERVICE_ACCOUNT_JSON
```

## Release

- Version **1.0.1** (`versionCode 2`), arm64-v8a, minSdk 29, targetSdk 36.
- APK SHA-256:
  `660128b58689d7d7d2db9d298b2000a075571b172e89aeb4345b7369914adfc5`
- Size: 18.8 MB (R8 + arm64 only).

## Accounts after the P9 reset

The test accounts were removed and all test circles/places/events/history were
deleted. The project is empty and ready for real family accounts:

1. Sign in with a real Google or email account on each phone.
2. Create a circle on one phone, invite the other.
3. Grant location and notification permissions.
4. Turn on sharing only when you want it.

The release checklist records the reset and the API key restriction.
