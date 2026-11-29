# Looks 2.0.0 release notes

Release candidate for the private-circle build. Signed with the Looks release
key; not yet published.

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

See `docs/INSTALL.md`. Verify the SHA-256 before installing. Uninstalling
destroys the anonymous identity; the owner must issue a new PIN.

## Known issues

See `docs/KNOWN_ISSUES.md`. The important release blockers are:

- Production Firestore rules/indexes and the Worker are not deployed.
- The release build needs the real Worker URL and service-account secret.
- FCM push, physical lock-screen/DND behavior, OEM background survival,
  8-hour battery, 7-day soak and two-phone UAT are still pending.

## Build

- `versionCode 19`, `versionName 2.0.0`
- Signed release APK, R8 and resource shrinking
- APK: `dist/Looks-2.0.0.apk` (70.7 MB)
- SHA-256: `81284f5ad71a6ffc1ee1b925ba5dc18bc1140aaeaf3b73a39381a113b78f5f2b`
- Signature: APK Signature Scheme v2, certificate `CN=Looks, O=Looks, C=ID`,
  RSA 4096-bit

## Verification

- 18 unit tests, 11 rules tests, lint 0 errors, Worker typecheck.
- Emulator checks for Phases 1-7 and the Phase 8 resilience pass; see
  `docs/TEST_MATRIX.md`.
- 200% font scale Home and Settings screenshots.
- Release APK verified with `apksigner verify`; R8 build succeeded.

## Not yet published

This is a release candidate. It must be rebuilt with the real Worker URL after
the Firebase rules/indexes and Worker are deployed, and it must pass the
physical-device gates in `docs/KNOWN_ISSUES.md` before a GitHub release.
