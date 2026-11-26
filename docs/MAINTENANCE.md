# Maintenance runbook

## Deploy backend

```powershell
cd C:\looks\LooksTracker
firebase deploy --only firestore:rules,database --project looks-b3c51

cd cloudflare-worker
wrangler deploy
```

Worker secret (only when rotating):

```powershell
Get-Content -Raw C:\looks\looks-b3c51-firebase-adminsdk-fbsvc-7d3aeebd07.json |
  wrangler secret put GOOGLE_SERVICE_ACCOUNT_JSON
```

## Tests before every deploy

```powershell
.\gradlew.bat testDebugUnitTest
firebase emulators:exec --project demo-looks --only firestore,database `
  "npm --prefix firebase/emulator-tests test"
```

## Release build

```powershell
.\gradlew.bat assembleRelease '-PlooksVersionCode=3' '-PlooksVersionName=1.0.2'
```

Quote the `-P` arguments on Windows; unquoted dots can be split by PowerShell.

Signing inputs:

- `C:\keys\looks-release.jks` (alias `looks`)
- `C:\keys\looks-release-credentials.txt` (offline)
- `keystore.properties` in the repo root (gitignored)

After building:

```powershell
Get-FileHash app\build\outputs\apk\release\app-release.apk -Algorithm SHA256
adb install -r app\build\outputs\apk\release\app-release.apk
```

Never regenerate the release key for an existing install; losing it prevents
updates. Keep at least two offline backups of the keystore and credentials.

## Credential rotation

1. Create a new service-account key (or a dedicated least-privilege account).
2. Update the Worker secret with `wrangler secret put`.
3. Test `/health`, a test push, and one circle/event flow.
4. Revoke the old key in Google Cloud.
5. Record the rotation date.

## Quota monitoring

Weekly during development, daily during load tests:

- Firebase console: RTDB storage/downloads/connections; Firestore reads/writes/
  deletes/storage; Auth users; FCM.
- Cloudflare dashboard: Worker requests and CPU; error 1027 (quota) or 1102
  (CPU).
- Soft budgets: RTDB downloads below 5 GB/month, investigate above 7 GB,
  throttle live cadence near 8 GB. Spark has no spending, only interruption.

## Data hygiene

- Delete old test FCM device docs when tokens change; the Worker currently sends
  to all stored tokens and does not prune automatically.
- Remove test accounts (`p2.phone.a/b@looks.invalid`), test circles (`FamilyUAT`,
  `P3 API Test`, `Debug Circle`), test places and events before real use.
- History older than 7 days is pruned best effort by the app.
- Back up the Firebase project owner account and the Cloudflare account.

## Known operational risks

- Xiaomi/OEM battery managers can stop the foreground service or delay FCM.
- OpenFreeMap public tiles have no SLA; keep the style replaceable and attribute OpenFreeMap/OpenStreetMap.
- Worker Free 10 ms CPU; keep event handlers lean and avoid per-fix Worker calls.
- Service-account key compromise requires rotation and secret update.

