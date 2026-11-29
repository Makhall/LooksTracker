# Install and first run

## Requirements

- Android 8.0 (API 26) or newer. API 26/27 are guarded but the current test
  device is API 37.
- A phone with Google Play services for FCM and `Geocoder`. MapLibre and
  OpenFreeMap do not need a Google Maps API key.
- A circle invitation from the owner (6-digit PIN, single use, 10 minutes).

## Install from a GitHub release

1. Download `Looks-<version>.apk` and `Looks-<version>.apk.sha256` from the
   release page.
2. Verify the checksum (PowerShell):

   ```powershell
   Get-FileHash .\Looks-2.0.0.apk -Algorithm SHA256
   ```

   Compare it with the published file.
3. Open the APK. Allow "Install unknown apps" for the browser or file manager
   if Android asks.
4. If an older Looks build is installed with a different signing key, uninstall
   it first. Uninstalling destroys the anonymous identity; ask the owner for a
   new PIN.

## Obtainium

1. Install Obtainium.
2. Add `https://github.com/Makhall/LooksTracker`.
3. Enable **include pre-releases** for the `v2.0.0-rc1` build, select the APK
   asset and enable update checks.
4. Keep the same signing key so Android can update in place. A reinstall with a
   different key requires uninstalling and creates a new identity.

## First run

1. Tap **Get started**. Looks creates an anonymous Firebase identity.
2. Choose a display name, emoji and colour. The name and emoji are visible to
   your circle.
3. Allow notifications, location, background location and activity recognition.
   Allow Do Not Disturb access and full-screen alerts if you want ring to work
   over the lock screen. These are optional and can be changed in Settings.
4. Create a circle or join one with a 6-digit PIN.
5. Tap **Start sharing** on Home. Android shows a persistent foreground-service
   notice while sharing is on.

## Owner flow

1. Create the circle and enter its name.
2. Open **Manage** and generate a PIN.
3. Share the PIN with the person you trust. It is single use and expires after
   10 minutes.
4. The member appears after joining. You can remove a stale member and issue a
   new PIN.

## Member flow

1. Enter the PIN under **Join with a PIN**.
2. Tap **Start sharing**.
3. Open **Open live map** to see the circle, tap a member chip for details, and
   use Ring, Locate now, Live Watch and History.

## Troubleshooting

- **No location:** allow precise location and background location. On Android
  11+, choose **Allow all the time** in app settings.
- **Sharing stops in the background:** set Looks to **Unrestricted** in battery
  settings and allow autostart on Xiaomi/Samsung/OnePlus-style ROMs.
- **No ring or silent ring:** allow notifications, Do Not Disturb access and
  full-screen alerts; raise alarm volume; check that the phone is not in total
  silence.
- **Ring does not wake the screen:** Android 14+ may show a heads-up
  notification instead when the phone is unlocked. On the lock screen the
  full-screen activity is used.
- **No push while the app is closed:** the current build has not been deployed
  with the Worker service-account secret. In-app command listening works while
  the app or tracking service is alive.
- **Reinstalled the app:** the anonymous identity is gone. Ask the owner to
  remove the old member and issue a new PIN.

## Production deployment status

The `v2.0.0-rc1` pre-release is built against deployed Firestore/RTDB rules and
Worker `looks-api-v2`, with the service-account secret configured. The APK uses
the real Worker URL. This is still a pre-release because two-phone UAT and the
physical-device checks in `docs/KNOWN_ISSUES.md` are pending. Rebuild with
`-PlooksWorkerUrl=...` only if the Worker host changes.
