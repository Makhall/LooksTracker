# Install and user guide (Looks 1.0.1)

## Requirements

- Android 10 or newer, arm64 device.
- Two phones for a family circle.
- Google Play services for FCM and Google Sign-In.

## Install

1. Copy `app-release.apk` to the phone.
2. Open it and allow "Install unknown apps" for the file manager/browser.
3. Install and open **Looks**.
4. Alternative: `adb install -r app-release.apk`.

The APK is signed with the project release key. Future updates must be signed
with the same key.

## First run

1. Sign in with Google or email/password.
2. Allow notifications (Android 13+) and location permissions.
3. Create a circle (Circles -> Create circle) or join with the owner's 6-digit PIN.
4. Open the circle -> Live map.
5. Turn on **Share my location** or use **Sharing options -> 15 min / 1 hour**.

## Daily use

- **Live map**: member markers, accuracy, battery, freshness, recenter.
- **Places**: add a place from Alerts (circle picker), long-press the map or
  use a member's current location, set radius and receive arrival/departure
  alerts.
- **History**: seven-day GPS trace with addresses and stop/drive timeline.
- **Ring**: a circle member can ring you for up to 20 seconds; full-screen
  alerts wake the lock screen, and DND access keeps the alarm stream working.
- **Stop sharing**: leave the circle. There is no per-circle sharing toggle.

## Phone settings (important on Xiaomi/Redmi)

- Battery -> App battery saver -> **No restrictions** for Looks.
- Autostart: allow Looks.
- Lock the app in recents if the OEM kills background services.
- Keep Google Play services unrestricted for FCM.
- Without these, Android/OEM may stop location updates or delay pushes.

## Troubleshooting

| Symptom | Check |
|---|---|
| Location stale | GPS on, precise location permission, sharing on, battery restriction |
| No alerts | Notification permission, FCM/Play services, battery saver, force-stop |
| Map blank | Internet; OpenFreeMap availability; coordinates still shown in cards |
| Ring not heard | Full-screen alerts permission, volume/DND, force-stopped app |
| Cannot install update | Same signing key; uninstall only if you accept data loss |

## Uninstall and data

Uninstalling removes local app data. Server data (profile, circle, history,
places, events) remains until deleted. Before uninstalling, stop sharing,
delete history you want removed, and leave circles you no longer need.

## Limitations

Best-effort only. Do not rely on Looks for emergencies. Powered-off or
force-stopped phones cannot report location or be rung.

