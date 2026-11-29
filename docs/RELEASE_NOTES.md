# Looks 2.0.0-rc1 release notes

Published pre-release for the private-circle build:
<https://github.com/Makhall/LooksTracker/releases/tag/v2.0.0-rc1>. Signed with
the Looks release key and built against the deployed Firebase project and
Worker.

## Highlights

- Anonymous, invite-only circles with 6-digit single-use PINs.
- Adaptive live location, presence, battery and network status.
- MapLibre/OpenFreeMap live map with member sheets and on-device addresses.
- Live Watch and 5-minute Live circle.
- History trail, stop/trip timeline, playback, detail address, 7/30/90-day
  retention and Delete my history.
- Places with enter/leave alerts, a map editor and circle activity events.
- Ring over the lock screen, 30-second alarm, Stop action, DND/full-screen
  permission status and Locate now.
- Settings for theme, permissions, ring access, battery reliability and history.

## Install

Download `Looks-2.0.0.apk` and `Looks-2.0.0.apk.sha256` from the release assets.
Verify the checksum before installing. Uninstalling destroys the anonymous
identity; the owner must issue a new PIN.

## Deployment

- Firebase Firestore rules, indexes and RTDB rules are deployed to
  `looks-b3c51`.
- Worker `looks-api-v2` is deployed at
  `https://looks-api-v2.siddiqmakhalli17.workers.dev` with
  `GOOGLE_SERVICE_ACCOUNT_JSON` configured.
- A production smoke test created a circle through the Worker, mirrored its
  RTDB ACL, wrote live location and one history point, then deleted the test
  account and data.

## Known issues

See `docs/KNOWN_ISSUES.md`. This is a pre-release because these gates remain:

- FCM push delivery to a backgrounded/killed app was not exercised end to end.
- Physical lock-screen/DND/alarm-volume behavior, OEM background survival,
  8-hour battery, 7-day soak and two-phone UAT are still pending.
- The emulator RTDB socket needed a process restart after airplane mode.

## Build

- `versionCode 19`, `versionName 2.0.0`
- Signed release APK, R8 and resource shrinking
- APK: `dist/Looks-2.0.0.apk` (70.7 MB)
- SHA-256: `44f23a0b25bbe9545cb0f09e2fc1f215c39d566cf462218fbdbcd89674a9cb0e`
- Signature: APK Signature Scheme v2, certificate `CN=Looks, O=Looks, C=ID`,
  RSA 4096-bit

## Verification

- 18 unit tests, 11 rules tests, lint 0 errors, Worker typecheck and bundle.
- Emulator checks for Phases 1-7 and the Phase 8 resilience pass; see
  `docs/TEST_MATRIX.md`.
- 200% font scale Home and Settings screenshots.
- Production smoke test: anonymous auth, profile, Worker circle creation, ACL
  mirror, RTDB live state and Firestore history write.
- Release APK verified with `apksigner verify`; R8 build succeeded.
