# Release checklist and zero-billing audit (P9)

## Artifact

| Field | Value |
|---|---|
| Package | `com.looks.app` |
| Version | **1.0.1** (`versionCode 2`) |
| Min / target SDK | 29 / 36 |
| ABI | arm64-v8a |
| Size | 18.8 MB |
| APK | `app/build/outputs/apk/release/app-release.apk` |
| SHA-256 | `660128b58689d7d7d2db9d298b2000a075571b172e89aeb4345b7369914adfc5` |
| Signing | release keystore `C:\keys\looks-release.jks`, alias `looks` |
| Cert SHA-1 | `E7:9D:9E:3F:E2:67:73:11:6F:52:13:DF:29:FD:6C:2E:7A:34:07:4F` |
| Cert SHA-256 | `12:DC:E7:4E:F1:C1:2C:98:A2:4A:C3:C4:85:A1:9E:7A:20:BC:72:BF:91:32:27:4A:CF:68:B1:14:81:3B:88:0D` |
| Firebase SHA certs | 4 registered (debug SHA-1/256 + release SHA-1/256) |

Upgrade test: 1.0.0 (`versionCode 1`) -> `adb install -r` 1.0.1 on both phones,
same signing key, app data preserved, launch OK.

## Zero-billing audit (2026-11-26)

| Check | Evidence |
|---|---|
| Cloudflare subscriptions | `[]` |
| Cloudflare payment methods | `[]` |
| Workers plan | Free (no paid subscription) |
| Firebase plan | Spark; no billing account linked (owner confirmation) |
| Firebase Cloud Billing API | disabled on the project (consistent with Spark) |
| Paid products used | none: no Cloud Functions, Cloud Run, Cloud Storage dependency, Google Maps Platform, or paid tiles |
| APK/Worker secrets | service account only in Worker secret; no key in APK/Git |

Recheck the Firebase and Cloudflare dashboards before inviting more devices.

## Deployed backend

- Worker: `https://looks-worker.siddiqmakhalli17.workers.dev`
- Firestore and RTDB rules: deployed (default deny)
- Worker secret: `GOOGLE_SERVICE_ACCOUNT_JSON`
- FCM: HTTP v1, `firebase.messaging` scope

## Test evidence

- Firestore/RTDB rules: **27/27** emulator tests.
- Android unit tests: pass (auth, cadence, geofences).
- Debug UAT: live map, geofence enter/exit + two-phone push, SOS + ack, ring +
  stop/timeout, history replay/delete, temporary expiry `200 -> 401`.
- Release UAT: email login on both phones, map render, FCM test push, remote
  ring (`Ring: ringing`), upgrade 1.0.0 -> 1.0.1.
- Worker guards: no auth 401, non-member 403, duplicate 200, implausible 400,
  ring cooldown 429, target opted-out 403.

## Known gaps before public/real-family use

- API key restriction in Google Cloud is not applied; restrict the Android key
  to package `com.looks.app` plus the debug/release SHA-1s.
- Worker uses the default Firebase Admin SDK service account; a dedicated
  least-privilege account and key rotation are recommended.
- Invalid FCM tokens are not pruned automatically; old device docs were removed
  manually during P9.
- History records only while live sharing is on.
- No in-app SOS/ring history screen.
- No invitation-revocation UI.
- Screen-off testing was an 8-minute run, not the full 15/30/60-minute battery
  evaluation.
- Test accounts, circles, places, events and history remain in the project;
  delete before real use.

## Rollback

- Install the previous signed APK (same key) with `adb install -r`.
- Restore rules by checking out the previous `firebase/` files and re-running
  `firebase deploy --only firestore:rules,database`.
- Worker rollback: redeploy the previous version from Git.
