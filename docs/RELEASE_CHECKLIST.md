# Release checklist and zero-billing audit (P9)

> **QA build (2026-11-26):** the release APK was rebuilt after the end-to-end
> QA fixes at version **1.0.8** (`versionCode 9`), 19.64 MB, SHA-256
> `26b96c7a7267829fc6e21cc2e28a03b281caf32bfa68642f75a6f04ba45c4ec2`.
> It is installed on the Android 16 QA phone (`6HSOUGQWFQZLXS7X`); the Android
> 14 phone still runs P9. This is not the P9 binary recorded below. The Worker
> is deployed (`a63df0ee-9aa5-42cc-8fa2-fef7d584ce4f`).
## QA artifact

| Field | Value |
|---|---|
| Package | `com.looks.app` |
| Version | **1.0.8** (`versionCode 9`) |
| Min / target SDK | 29 / 36 |
| ABI | arm64-v8a |
| Size | 19.64 MB |
| APK | `app/build/outputs/apk/release/app-release.apk` |
| SHA-256 | `26b96c7a7267829fc6e21cc2e28a03b281caf32bfa68642f75a6f04ba45c4ec2` |
| Installed | Android 16 `6HSOUGQWFQZLXS7X` |
| Signing | release keystore `C:\keys\looks-release.jks`, alias `looks` |

## P9 artifact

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

- Worker: `https://looks-worker.siddiqmakhalli17.workers.dev` (version
  `a63df0ee-9aa5-42cc-8fa2-fef7d584ce4f`, health OK)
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
- **Android 16 end-to-end QA (1.0.8, 2026-11-26):** signup/sign-in, all four
  permissions granted, circle create, forced prefs verified in RTDB
  (`liveEnabled`, `historyVisible`, `historyRecordEnabled` all true, no expiry),
  live updates every 30 s, place add/edit/delete, Alerts feed and filters, Member
  detail last alert + recent activity, Circle detail places collapse and member
  navigation, History stop/drive timeline with Geocoder addresses, Light/Dark/
  Dynamic themes, and 200% font scale. A test FCM ring produced both a heads-up
  notification and the full-screen `RingActivity`.
- Fixed during QA: Alerts crash from `getValue(Number::class.java)`, FCM device
  token never registered after sign-in, share prefs listener not retrying after
  an auth race, ring sender-name contrast, and 200% layout breakage in Settings,
  status/permission rows, bottom navigation and map overlays.
- Android 14 was not reimaged with 1.0.8; P9 remains there.

## Post-release reset (2026-11-26)

- **Google API key restriction applied**: the Android key is limited to package
  `com.looks.app` with the debug SHA-1 (`d56496d1...`) and release SHA-1
  (`e79d9e3f...`). Email sign-in and Firestore reads were re-verified on the
  release build with the restriction active.
- **Full test-data reset**:
  - Auth users 0 (test A/B deleted)
  - Firestore circles 0, users 0, invites 0
  - RTDB nodes cleared: access, live, presence, sharePrefs, history, events,
    commands, commandAcks, ringCooldowns, sosCooldowns, sosAcks, viewerSessions
  - Both release apps cleared to the sign-in screen
- **Signing backup**: `C:\keys\backup\2026-11-26\` plus
  `looks-signing-backup-2026-11-26.zip` (ZIP SHA-256
  `5725d9bbb8815e430ad1058fd8564661fde56a5307a1b99423d06c3c274dfeb3`); move it
  offline.

## Known gaps before public/real-family use

- Worker uses the default Firebase Admin SDK service account; a dedicated
  least-privilege account and key rotation are recommended.
- Invalid FCM tokens are not pruned automatically; old device docs were removed
  manually during P9.
- History records only while live sharing is on.
- No in-app SOS/ring history screen.
- No invitation-revocation UI.
- Screen-off testing was an 8-minute run, not the full 15/30/60-minute battery
  evaluation.
- Android 14 (`x4xsfquwayrc6xjv`) still runs P9; install 1.0.8 there before
  repeating two-phone ring and battery tests.
- Alerts rows are read-only; tap actions remain pending.
- The 1.0.8 ring path was verified with a test FCM payload, not a second
  signed-in phone.

## Rollback

- Install the previous signed APK (same key) with `adb install -r`.
- Restore rules by checking out the previous `firebase/` files and re-running
  `firebase deploy --only firestore:rules,database`.
- Worker rollback: redeploy the previous version from Git.
