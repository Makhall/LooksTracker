# Looks — private family location sharing

Android app (Kotlin + Jetpack Compose) with Firebase Spark and a Cloudflare
Worker. The full product/architecture plan is at [`PLAN.md`](PLAN.md).

> **Reset context:** the previous implementation was removed to create a clean
> foundation. It remains in git tag `pre-cleanup-2026-11-27`. Do not deploy the
> new rules or Worker over the existing live services until two-phone UAT
> passes.

## Current status - Phases 1-8 release candidate (published pre-release)

Implemented:

- Android application module, Compose shell and Material 3 light/dark theme
- `minSdk 26` (Android 8.0+), `targetSdk 36`, package `com.looks.app`
- **Anonymous-only Firebase Auth** (no Google, email, password or linking UI)
- Welcome → anonymous sign-in → identity → permissions → home flow
- `users/{uid}` profile saved to Firestore with name, emoji, color and
  `historyRetentionDays: 7`
- Permission onboarding for notifications, location, background location and
  activity recognition, with live status on Home and Settings
- Settings shell with System/Light/Dark theme persistence
- Private circles: create a circle, join with a 6-digit single-use PIN, member
  list with owner/member roles, owner PIN generation and Android share sheet
- Owner can remove members; a member can leave; when the last member leaves,
  the circle and its data are deleted
- Circle API in the app using the Firebase ID token and OkHttp
- Firestore circle/member reads, role display and manual refresh
- **Background location pipeline:** foreground service with `location` type,
  adaptive 5 s / 10 s / 60 s / 120 s profiles, motion hysteresis, upload
  throttling and low-battery mode
- RTDB live state and presence with `onDisconnect`, 60 s heartbeat, battery,
  charging and network fields
- Persistent tracking notification with a **Stop sharing** action
- Boot and app-update reminder notification; sharing resumes when the app opens
  again if the user had left it enabled
- Local last-known-state cache, Home live-sharing controls and a battery
  optimization guide in Settings
- Debug-only mock location receiver for emulator movement tests
- **Live map:** MapLibre + OpenFreeMap light/dark styles, map lifecycle,
  initial camera, locate control and full-screen map screen
- RTDB member markers with avatar icons, accuracy rings, online/stale states and
  a horizontal member chip row
- Member bottom sheet with on-device `Geocoder` detail address, battery,
  accuracy, network, **Ring**, **Center**, **Locate now**, **Live Watch** and
  **History** actions
- **Live Watch:** viewer heartbeat with `onDisconnect`, 30-minute cap, target
  5-second high-accuracy mode, target `liveMode` indicator, and 5-minute
  "Live circle" toggle
- Offline banner with last-known markers retained
- **History:** Firestore history sampling at 2 minutes (1 minute in Live Watch)
- History screen with member/day selector, trail map, start/stop/end markers,
  stop/trip timeline, playback at 1x/2x/4x, and synchronized point selection
- On-device `Geocoder` detail address per selected history point with
  coordinates fallback and an **Open in Maps** action
- Retention selector (7/30/90 days), best-effort daily cleanup on app open, and
  **Delete my history**
- **Places:** shared circle place list with add/edit/delete, a 100-1000 m
  radius, enter/leave toggles and a per-place member subset
- Map-based place editor seeded from **My location**, a fresh member location,
  or a long-press pin, with the alert radius drawn as a ring on OpenFreeMap
- System geofences registered with `GeofencingClient` (Android 12+ mutable
  `PendingIntent`) **and** an in-service distance check, so alerts still fire
  when Play Services batches or drops a transition
- Local "Arrived at"/"Left" notifications, 10-minute dedupe, RTDB circle events,
  a **Recent circle activity** card on Home, and a **Test alert** action
- **Ring:** member-sheet Ring with confirmation, client 1/60 s + 3/hour limits,
  RTDB `commands/{targetUid}` and Worker FCM push path
- `RingService`: 30-second looping alarm, vibration pattern, partial wake lock,
  alarm-volume raise/restore, `mediaPlayback` foreground service
- `RingActivity`: full-screen over the lock screen with `setShowWhenLocked` and
  `setTurnScreenOn`, sender name, large **Stop ring**, 30-second auto-stop
- Ring channel: high importance, `setBypassDnd(true)` once access is granted,
  full-screen intent, Android 14+ `canUseFullScreenIntent()` fallback, and a
  notification **Stop ring** action
- **Locate now:** command with a 10-minute limit; the target requests a fresh
  high-accuracy fix and uploads it immediately
- FCM token registration at `tokens/{uid}/{deviceId}`; Worker `/v1/ring` and
  `/v1/locate` with membership checks and per-sender rate limits
- Settings and onboarding show Do Not Disturb access, full-screen alert status,
  and a **Test ring** action
- Branded adaptive launcher icon with Android 13 monochrome/themed layer,
  Android 12+ splash screen, and a white location-pin notification glyph
- Firebase Realtime Database connection status
- App Check release wiring (not enforced yet)
- MapLibre, Play Services Location, WorkManager, DataStore, FCM and Firebase
  dependencies in place
- Firestore and Realtime Database rules + Firestore history index
- Emulator rules tests (11/11 passing, including places)
- Cloudflare Worker (`looks-api-v2`) with Firebase ID-token verification,
  health/me endpoints, `/v1/circles`, `/v1/invites`, `/v1/join`, `/v1/leave`,
  `/v1/members/remove`, RTDB ACL mirror and daily reconcile
- PIN hardening: single use, 10-minute expiry, per-user and per-IP rate limits
- GitHub Actions workflow for Android build/test/lint and Worker typecheck

Verified on an API 37 x86_64 emulator against local Firebase emulators and
`wrangler dev`:

- Phase 1: welcome → anonymous sign-in → profile save → permissions → home;
  relaunch restores the profile; dark theme switches correctly.
- Phase 2: created a circle in the app, generated a PIN, joined from a second
  fresh anonymous install, saw owner/member roles, removed a member as owner,
  and left as both owner and member; a reused PIN returns HTTP 410 `PIN_USED`,
  and repeated wrong PINs return HTTP 429 `RATE_LIMITED`. A second physical
  phone is still needed for the final exit check.
- Phase 3: started sharing from Home, saw the foreground notification and RTDB
  `live`/`presence` entries, injected mock GPS fixes while the screen was off,
  confirmed a stationary duplicate was throttled while a 50 m+ move uploaded
  immediately, stopped sharing from both the notification and Home, and
  verified the boot reminder plus auto-resume after reopening the app.
- Phase 4: loaded the OpenFreeMap map in light and dark themes, displayed two
  RTDB members with avatar markers and accuracy rings, tapped a marker and a
  chip to open the detail sheet, resolved a real street address with Android
  `Geocoder`, started/stopped Live Watch from the sheet, confirmed the target
  switched to a 5 s high-accuracy request and `liveMode: true`, verified the
  1-viewer privacy indicator on Home, exercised the 5-minute Live circle
  toggle, and checked the offline banner with last-known markers. Two physical
  phones are still needed for the final latency exit check.
- Phase 5: verified a first history point written by the foreground service,
  then loaded seven days of seeded points; the History screen showed a Dublin
  trail with start/stop/end markers, a Stop/Trip/Stop timeline, details for a
  selected street address, trail-tap synchronization, 1x/2x/4x playback,
  empty-day handling, retention persistence at 30 days, and Delete my history.
  A physical-device soak and large-history pagination run are still pending.
- Phase 6: created a place from the map editor, confirmed the Firestore document
  (radius, enter/leave flags, member subset, creator), and verified both
  transitions with mock GPS: leaving produced a **Left Home** notification and
  RTDB event, and arriving produced **Arrived at Home**; both appeared in
  **Recent circle activity** on Home. The **Test alert** action delivered on the
  place channel. The mutable-`PendingIntent` registration error disappeared on
  Android 12+; the emulator's Play Services geofencer still does not report
  mock-location transitions, so the transition itself was exercised through the
  in-service check. A two-phone place test is still pending.
- Phase 7: seeded a second member, opened the member sheet and verified **Ring**,
  **Center**, **Locate now** and **History**. Ring wrote the RTDB command and the
  Worker returned `200`; the target showed a heads-up notification when awake
  and a full-screen `RingActivity` over the lock screen when locked. The alarm
  played through `USAGE_ALARM`, **Stop ring** ended it, and the 30-second
  auto-stop removed the service and notification. With DND access granted the
  ring channel reported `canBypassDnd=true`; DND priority still delivered the
  ring, while total silence suppressed it as documented. **Locate now** wrote the
  command, the target published a fresh Dublin fix, and the command status became
  `done`. The client cooldown and Worker cooldowns returned the expected
  countdowns/`429`; an FCM token was stored in RTDB. Actual FCM delivery is still
  blocked by the missing service-account secret.
- Phase 8: added a 200% font-scale pass (Home actions stack, Settings status
  values fit, ring screen scrolls), a Reconnect action for RTDB network
  recovery, and release docs. Verified process-death auto-resume, reboot
  reminder + resume, airplane-mode offline state, a signed R8 release build
  (APK Signature Scheme v2), and a release SHA-256. The emulator's RTDB socket
  sometimes needed a process restart after airplane mode; physical network
  handover, battery, OEM and soak gates remain.

Screenshots:
[`docs/screenshots/Looks-Phase1-Welcome.png`](docs/screenshots/Looks-Phase1-Welcome.png),
[`docs/screenshots/Looks-Phase1-Identity.png`](docs/screenshots/Looks-Phase1-Identity.png),
[`docs/screenshots/Looks-Phase1-Permissions.png`](docs/screenshots/Looks-Phase1-Permissions.png),
[`docs/screenshots/Looks-Phase1-Home.png`](docs/screenshots/Looks-Phase1-Home.png),
[`docs/screenshots/Looks-Phase1-Settings.png`](docs/screenshots/Looks-Phase1-Settings.png),
[`docs/screenshots/Looks-Phase1-Dark.png`](docs/screenshots/Looks-Phase1-Dark.png),
[`docs/screenshots/Looks-Phase2-Home.png`](docs/screenshots/Looks-Phase2-Home.png),
[`docs/screenshots/Looks-Phase2-Setup.png`](docs/screenshots/Looks-Phase2-Setup.png),
[`docs/screenshots/Looks-Phase2-Invite.png`](docs/screenshots/Looks-Phase2-Invite.png),
[`docs/screenshots/Looks-Phase2-SharePin.png`](docs/screenshots/Looks-Phase2-SharePin.png),
[`docs/screenshots/Looks-Phase2-JoinManage.png`](docs/screenshots/Looks-Phase2-JoinManage.png),
[`docs/screenshots/Looks-Phase3-Home.png`](docs/screenshots/Looks-Phase3-Home.png),
[`docs/screenshots/Looks-Phase3-Live.png`](docs/screenshots/Looks-Phase3-Live.png),
[`docs/screenshots/Looks-Phase3-Notification2.png`](docs/screenshots/Looks-Phase3-Notification2.png),
[`docs/screenshots/Looks-Phase3-Settings.png`](docs/screenshots/Looks-Phase3-Settings.png),
[`docs/screenshots/Looks-Phase4-Map.png`](docs/screenshots/Looks-Phase4-Map.png),
[`docs/screenshots/Looks-Phase4-MapDark.png`](docs/screenshots/Looks-Phase4-MapDark.png),
[`docs/screenshots/Looks-Phase4-Sheet.png`](docs/screenshots/Looks-Phase4-Sheet.png),
[`docs/screenshots/Looks-Phase4-LiveWatch.png`](docs/screenshots/Looks-Phase4-LiveWatch.png),
[`docs/screenshots/Looks-Phase4-LiveCircle.png`](docs/screenshots/Looks-Phase4-LiveCircle.png),
[`docs/screenshots/Looks-Phase4-Offline.png`](docs/screenshots/Looks-Phase4-Offline.png),
[`docs/screenshots/Looks-Phase4-HomeLiveWatch.png`](docs/screenshots/Looks-Phase4-HomeLiveWatch.png),
[`docs/screenshots/Looks-Phase5-History.png`](docs/screenshots/Looks-Phase5-History.png),
[`docs/screenshots/Looks-Phase5-Playback.png`](docs/screenshots/Looks-Phase5-Playback.png),
[`docs/screenshots/Looks-Phase5-Empty.png`](docs/screenshots/Looks-Phase5-Empty.png),
[`docs/screenshots/Looks-Phase5-Deleted.png`](docs/screenshots/Looks-Phase5-Deleted.png),
[`docs/screenshots/Looks-Phase5-Settings.png`](docs/screenshots/Looks-Phase5-Settings.png),
[`docs/screenshots/Looks-Phase6-Places.png`](docs/screenshots/Looks-Phase6-Places.png),
[`docs/screenshots/Looks-Phase6-Editor.png`](docs/screenshots/Looks-Phase6-Editor.png),
[`docs/screenshots/Looks-Phase6-Notification.png`](docs/screenshots/Looks-Phase6-Notification.png),
[`docs/screenshots/Looks-Phase6-HomeEvent.png`](docs/screenshots/Looks-Phase6-HomeEvent.png),
[`docs/screenshots/Looks-Phase7-MemberSheet.png`](docs/screenshots/Looks-Phase7-MemberSheet.png),
[`docs/screenshots/Looks-Phase7-Ring.png`](docs/screenshots/Looks-Phase7-Ring.png),
[`docs/screenshots/Looks-Phase7-Notification.png`](docs/screenshots/Looks-Phase7-Notification.png),
[`docs/screenshots/Looks-Phase7-Settings.png`](docs/screenshots/Looks-Phase7-Settings.png),
[`docs/screenshots/Looks-Phase8-FontScale.png`](docs/screenshots/Looks-Phase8-FontScale.png),
[`docs/screenshots/Looks-Phase8-SettingsFontScale.png`](docs/screenshots/Looks-Phase8-SettingsFontScale.png).

## Branding

- Adaptive launcher icon: layered blue gradient background, white rounded **L**
  and orange location pin foreground, plus a monochrome layer for Android 13
  themed icons.
- Splash screen: `Theme.Looks.Starting` with the branded logo; light and dark
  backgrounds use the existing `window_background` colors.
- Notification glyph: white location-pin vector at `drawable/ic_notification.xml`,
  used by the foreground service and place alerts.
- Store preview: [`docs/screenshots/Looks-Icon-512.png`](docs/screenshots/Looks-Icon-512.png) (512×512 PNG).
- Splash capture: [`docs/screenshots/Looks-Splash.png`](docs/screenshots/Looks-Splash.png).

Debug APK: `app/build/outputs/apk/debug/app-debug.apk`

> A normal debug build uses the real Firebase project and therefore requires
> the new Firestore rules to be deployed before profile creation works. To test
> locally without touching production, use the emulator build described below.

## Prerequisites

- JDK 17+ (JDK 21 tested)
- Android SDK 36, build tools 36
- Node 20+ / npm
- Firebase CLI and Wrangler
- For local rules tests: Firebase Emulator Suite

## Build

```powershell
.\gradlew.bat assembleDebug
.\gradlew.bat testDebugUnitTest
.\gradlew.bat lintDebug
```

The debug APK includes ARM (`arm64-v8a`, `armeabi-v7a`) and `x86_64` ABIs so
the local emulator can run it.

### Local Firebase emulator build

Run Auth, Firestore, Realtime Database and the Worker locally, then build a
debug APK that points at `10.0.2.2`:

```powershell
firebase emulators:start --project looks-b3c51 --only auth,firestore,database

# In a second terminal, from cloudflare-worker:
npx wrangler dev --ip 127.0.0.1 --port 8787

# In a third terminal:
.\gradlew.bat assembleDebug -PlooksUseEmulator=true
adb install -r app\build\outputs\apk\debug\app-debug.apk
```

The emulator build defaults `WORKER_BASE_URL` to `http://10.0.2.2:8787`; override
it with `-PlooksWorkerUrl=https://...` if needed. The debug manifest allows
cleartext only for `10.0.2.2` emulator traffic. Release builds never use the
emulator and never allow cleartext.

For movement tests without a real phone, the debug APK includes a mock-location
receiver:

```powershell
adb shell appops set com.looks.app android:mock_location allow
adb shell am broadcast -a com.looks.app.debug.SET_MOCK_LOCATION `
  -p com.looks.app --ed lat 53.3700 --ed lng -6.2500
```

This works with the screen off and lets you verify RTDB updates and upload
throttling. The receiver is not included in release builds. The emulator build
constructs the RTDB instance with the full `http://10.0.2.2:9000` URL so the
regional database namespace and Auth emulator token work together.

MapLibre uses the multi-backend (`vulkan-opengl`) artifact. The headless API 37
AVD was run with `-gpu host`; the SwiftShader Vulkan path was unstable during
long map sessions.

## Firebase console setup (manual, required)

Project: `looks-b3c51`

1. Authentication → Sign-in method:
   - Enable **Anonymous**
   - Disable **Google** and **Email/Password**
2. App Check: register the debug/release SHA-256 fingerprints.
3. Keep App Check **unenforced** until the two-phone test passes.
4. The new rules in `firebase/` pass the emulator suite (11 tests, including
   places). Deploy them to
   `looks-b3c51` only after reviewing the diff and completing two-phone UAT;
   a normal debug build needs them for profile creation.
5. Deploy the Worker only under the separate `looks-api-v2` name.

`app/google-services.json` is the existing project configuration. The client
API key should be restricted to the package name and signing certificates in
Google Cloud console.

## Rules tests

```powershell
firebase emulators:exec --project demo-looks --only firestore,database `
  "npm --prefix firebase/emulator-tests test"
```

Current suites verify:

- own-profile create only; cross-user profile write denied
- member circle read; outsider denied
- Worker-only circle creation
- own-history write only; cross-user history denied; own-point retry update
  allowed
- valid place create/update by members; outsider and out-of-range radius denied
- invites denied to clients
- member live read; outsider denied
- own live write only; ACL client write denied
- geofence event validation; unknown type denied
- member ring command; outsider denied

## Cloudflare Worker

```powershell
cd cloudflare-worker
npm install
npm run typecheck
npx wrangler deploy --dry-run
```

Local Phase 2 verification against the Auth, Firestore and RTDB emulators:
`/v1/circles`, `/v1/invites`, `/v1/join`, `/v1/leave` and
`/v1/members/remove` returned `200`; the ACL mirror was written to RTDB; a
reused PIN returned `410 PIN_USED`; repeated wrong PINs returned
`429 RATE_LIMITED`; `/health` returned `200` with
`serviceAccountConfigured: false`, and `/v1/me` returned `401` without a
Firebase ID token. That local check ran before the production secret was
configured; the deployed Worker now reports `serviceAccountConfigured: true`.
The join rate limiter is in-memory per Worker instance (5 attempts per user
and 20 per IP per 10 minutes); a durable limiter is a deployment follow-up.
Phase 7 `/v1/ring` and `/v1/locate` returned `200` with
`pushConfigured: false` and `pushed: 0`, then `429 RING_COOLDOWN` /
`429 LOCATE_COOLDOWN` on a repeat. Command rate limits are also in-memory per
Worker instance; direct RTDB command writes are limited client-side only.

Deploy only after UAT:

```powershell
npx wrangler secret put GOOGLE_SERVICE_ACCOUNT_JSON
npx wrangler deploy
```

The Worker name is `looks-api-v2`, deliberately separate from the live
`looks-worker` deployment. Never commit the service account JSON; the loose
admin SDK key in `C:\looks` should be moved to a secret store.

## Signing and release

- Keystore: `C:\keys\looks-release.jks` (alias `looks`)
- Gradle reads `keystore.properties` (gitignored)
- This release candidate uses `versionCode 19`, `versionName 2.0.0`
- Release build uses R8 and resource shrinking
- Signed APK: `dist/Looks-2.0.0.apk`
- SHA-256: `44f23a0b25bbe9545cb0f09e2fc1f215c39d566cf462218fbdbcd89674a9cb0e`
- Worker: `https://looks-api-v2.siddiqmakhalli17.workers.dev`
- Repository: [`Makhall/LooksTracker`](https://github.com/Makhall/LooksTracker)
- Published: [`v2.0.0-rc1` pre-release](https://github.com/Makhall/LooksTracker/releases/tag/v2.0.0-rc1)
- Verify: `apksigner verify --verbose dist/Looks-2.0.0.apk`
- Release docs: [`docs/RELEASE_NOTES.md`](docs/RELEASE_NOTES.md),
  [`docs/INSTALL.md`](docs/INSTALL.md),
  [`docs/PRIVACY.md`](docs/PRIVACY.md),
  [`docs/KNOWN_ISSUES.md`](docs/KNOWN_ISSUES.md),
  [`docs/SECURITY.md`](docs/SECURITY.md),
  [`docs/TEST_MATRIX.md`](docs/TEST_MATRIX.md)

The APK is a signing/R8 candidate, not a published release. Rebuild it with the
real Worker URL after deploying Firebase rules/indexes and the Worker.

## Known limitations

- FCM push delivery was not exercised end to end. The device obtained and stored
  an FCM token and the Worker has `GOOGLE_SERVICE_ACCOUNT_JSON` configured; the
  RTDB command listener and notification path were verified locally, but a real
  push to a backgrounded/killed app still needs a two-device test.
- The release APK is built with the real Worker URL and signed for publishing.
  Rebuild with `-PlooksWorkerUrl=...` only if the Worker host changes.
- After airplane mode the emulator's RTDB socket sometimes stayed in
  "Reconnecting" until the app process was restarted. The Home **Reconnect**
  action and an app-resume retry were added; physical network-handover testing
  is still required.
- Ring audio, DND bypass and full-screen behavior need physical-device testing.
  On Android 14+ an unlocked device normally gets a high-priority heads-up
  notification; the full-screen activity appears when the screen is off/locked.
  In total silence DND can suppress the ring despite a bypass-capable channel.
- The emulator's minimum alarm volume is 1, so the alarm-volume-zero raise and
  restore path could not be exercised; it is guarded and catches blocked volume
  changes.
- Ring/locate Worker rate limits are per Worker instance and reset on redeploy.
  A sender that writes directly to RTDB bypasses the Worker limits; the client
  cooldowns are persisted in SharedPreferences.
- Circles are surfaced one at a time in the app even though the Worker allows
  up to 3 per user; multi-circle switching is deferred.
- Phases 2–7 were verified with emulator clients, seeded Firestore/RTDB data and
  mock GPS, not two physical phones.
- Place alerts have two paths: system geofences (best effort; Android and OEM
  battery managers may batch or delay them) and an in-service distance check
  that runs while location sharing is active. A killed app with sharing off
  will not evaluate places locally.
- Place alerts notify the acting member's own device and write a circle event.
  The Worker push path is deployed and the service-account secret is configured;
  a real push delivery test to another member is still pending.
- A place's member subset is captured when the place is saved. Members who join
  later are not added automatically and need the place edited.
- The app still opens on the Home dashboard; the map is one tap away. Map-first
  startup is deferred until the live map has had a visual review.
- The join rate limiter is per Worker instance and resets on redeploy; move it
  to durable storage before public distribution.
- Adaptive motion classification uses GPS speed first and distance/time as a
  fallback; Activity Recognition transitions are not wired yet.
- Live Watch was verified with a seeded second member and an external watch
  write; the under-5-second two-phone latency exit check is still pending.
- Map and history detail addresses use Android `Geocoder`; when the service is
  unavailable the UI falls back to coordinates. Addresses are cached only in
  memory and are not persisted to Firebase.
- History cleanup runs at most once per 24 hours when the app opens; it is not
  a server-side retention job yet.
- History pagination was exercised with 30 points; a large 7/30/90-day history
  load still needs a soak test.
- Production rules, the Firestore history index and the Worker are deployed.
  A production smoke test created a circle, mirrored its RTDB ACL, and wrote
  live/history data; the temporary test account was deleted afterward.
- Chat, SOS and check-in are out of scope.
- Anonymous identity is per install; uninstall/reinstall is a new identity.
  The owner must remove the stale member and issue a new 6-digit PIN.
- App Check debug provider is not initialized; release uses Play Integrity but
  enforcement remains off.
- Crashlytics is deferred: plugin 3.0.8 did not expose its DSL under AGP 9, and
  the SDK without the plugin crashes at startup.
- No Room database yet. The last known location uses a small SharedPreferences
  cache, history addresses use an in-memory cache, and history itself is stored
  in Firestore. Room can be added later for offline address and trail caching.
- No instrumented UI test yet.
- API 26/27 behavior is guarded in code but not yet tested on an API 26 system
  image; the local emulator is API 37.
- The Phase 3 emulator run granted notifications, foreground/background location
  and activity recognition, and verified screen-off fixes with mock GPS.
- Realtime Database now connects in emulator builds through the explicit
  emulator URL; production still uses the normal regional database URL.
- OEM background killers, Doze and Android 14+ full-screen-intent behavior still
  need physical-device testing.
- Map rendering was tested on the host-GPU Vulkan path; OpenGL fallback and
  physical-device marker rendering still need a device pass.
