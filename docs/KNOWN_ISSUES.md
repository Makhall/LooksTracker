# Known issues and release gates

## Release blockers

- **Production rules/indexes are not deployed.** The signed APK uses
  `looks-b3c51`; profile creation and circle reads require the rules in
  `firebase/` to be deployed. Do not distribute to testers before this.
- **Worker URL and service-account secret are not configured.** The release
  build's default `WORKER_BASE_URL` is a placeholder. Build with
  `-PlooksWorkerUrl=https://<worker-host>` after deploying `looks-api-v2`, and
  set `GOOGLE_SERVICE_ACCOUNT_JSON` so FCM push works.
- **FCM push is not verified end to end.** Tokens register and the Worker
  builds the request, but `/v1/ring` and `/v1/locate` return `pushed: 0` until
  the secret is present.

## Physical-device and soak gates

- Two-phone UAT: invite/join, live latency, Live Watch under 5 s, ring over a
  real lock screen, locate-now response and history.
- 8-hour idle + 2-hour drive battery run.
- 7-day/10-device staging soak and Spark quota measurement.
- OEM matrix: Pixel, Samsung, Xiaomi, OnePlus. Check autostart, Doze, DND,
  alarm audio and full-screen intents.
- API 26/27 system image. Current verification is API 37.
- OpenGL MapLibre fallback and physical-device marker/Geocoder rendering.

## Behaviour limits

- **Alarm volume zero:** Looks attempts to raise and restore alarm volume, but
  Android/OEM policy may block it. Total silence can suppress ring audio even
  with DND access.
- **Android 14+ full-screen alerts:** if the OS denies full-screen intent, the
  app shows a high-priority notification and links to the setting. An unlocked
  device normally gets a heads-up notification rather than a full-screen
  activity.
- **Removed member:** access is denied immediately by rules/ACL, but an already
  queued push may still arrive until its TTL expires.
- **History cleanup:** client-side and best effort; there is no server-side
  retention job yet.
- **History volume:** pagination was exercised with 30 points; a large
  7/30/90-day run is pending.
- **Addresses:** `Geocoder` may be unavailable offline. The UI falls back to
  coordinates; addresses are cached only in memory.
- **Multi-circle:** the app surfaces one circle at a time even though the Worker
  permits three.
- **No Room database:** last-known state and command cooldowns use
  SharedPreferences; history addresses are in memory.
- **App Check:** release uses Play Integrity wiring but enforcement is off.
  Sideloaded builds may not pass Play Integrity; keep enforcement off until
  tested.
- **Crashlytics:** deferred because the plugin DSL did not work under AGP 9.
- **No chat, SOS or check-in.** These are intentionally out of scope.
- **Anonymous identity is per install.** Uninstall/reinstall is a new identity;
  there is no recovery flow.
- **Command rate limits in the Worker are per instance** and reset on redeploy.
  Direct RTDB command writes bypass the Worker; client cooldowns are persisted
  in SharedPreferences.
- **Emulator RTDB reconnect after airplane mode:** the UI enters the
  reconnecting state and the new **Reconnect** action nudges the SDK, but the
  emulator's RTDB socket sometimes stays down until the app process is
  restarted. Firestore/location writes and process-death recovery work. A
  physical-device network-handover test is still required.
- **Release APK URL:** `dist/Looks-2.0.0.apk` is a signing/R8 candidate built
  with the placeholder Worker URL. Rebuild with `-PlooksWorkerUrl=...` after
  deploying the Worker.

## Verification snapshot

- Build, unit tests, lint: pass (18 unit tests, 0 lint errors).
- Firestore/RTDB rules: 11/11 emulator tests pass.
- Worker TypeScript typecheck and bundle dry-run: pass.
- Phase 7 ring/locate emulator checks: lock-screen ring, stop, 30-second
  auto-stop, DND priority, locate-now fresh fix and Worker `429` limits.
- Release signing and R8: see `docs/RELEASE_NOTES.md`.
