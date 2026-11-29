# Test matrix

## Automated

| Check | Command | Result |
|---|---|---|
| Android build | `.\gradlew.bat assembleDebug -PlooksUseEmulator=true` | pass |
| Unit tests | `.\gradlew.bat testDebugUnitTest` | 18/18 |
| Lint | `.\gradlew.bat lintDebug` | 0 errors, 53 warnings |
| Firestore/RTDB rules | `firebase emulators:exec --project demo-looks --only firestore,database "npm --prefix firebase/emulator-tests test"` | 11/11 |
| Worker typecheck | `npm run typecheck` (cloudflare-worker) | pass |
| Worker bundle | `npx wrangler deploy --dry-run` | pass |
| Release build | `.\gradlew.bat assembleRelease` | pass (R8, 70.7 MB) |
| APK signature | `apksigner verify --verbose` | pass (v2, RSA 4096) |

## Emulator verification (API 37)

| Area | Result |
|---|---|
| Anonymous onboarding, profile, permissions | pass |
| Circle create/join/PIN/remove/leave | pass |
| Adaptive location, RTDB live/presence, boot reminder | pass |
| Map, member sheet, Live Watch, Live circle, offline banner | pass |
| History trail/timeline/playback/address/retention/delete | pass |
| Places CRUD, radius ring, enter/exit alerts, events | pass |
| Ring over lock screen, stop, 30 s auto-stop, DND priority | pass |
| Locate now fresh fix and Worker cooldown | pass |
| Airplane mode / RTDB reconnect | partial: offline state shown; Reconnect action; emulator RTDB socket needed a process restart |
| Process death and auto-resume | pass: force-stop → relaunch resumed tracking |
| Reboot and boot reminder | pass: resume notification shown; launch resumed tracking |
| 200% font scale | pass after fixes: Home buttons stack, Settings values fit, ring screen scrolls |
| Release build / signing | pass: R8, APK Signature Scheme v2, SHA-256 recorded |
| Production rules/indexes/RTDB deploy | pass: `firebase deploy` completed |
| Production Worker deploy + secret | pass: `/health` reports `serviceAccountConfigured:true` |
| Production smoke test | pass: anonymous auth, profile, Worker circle + ACL, RTDB live, Firestore history; test data deleted |
| GitHub publication | pass: `v2.0.0-rc1` pre-release with APK and SHA-256 asset; asset digest matches local hash |

## Physical-device gates (pending)

| Area | Devices |
|---|---|
| Two-phone invite/live/Live Watch latency | 2 Android phones |
| Ring lock screen, DND, alarm volume zero, full-screen denial | Pixel + OEM |
| Background survival, Doze, autostart | Pixel, Samsung, Xiaomi, OnePlus |
| Battery 8 h idle + 2 h drive | Pixel-class |
| Map/Geocoder rendering, OpenGL fallback | at least one non-Vulkan device |
| API 26/27 system image | emulator or device |
| 7-day/10-device staging soak and quota | staging project |

## Production gates

- [x] Deploy Firestore rules, indexes and RTDB rules.
- [x] Deploy the Worker and configure `GOOGLE_SERVICE_ACCOUNT_JSON`.
- [x] Build the release APK with the real Worker URL.
- [ ] Register the release SHA-256 for App Check and restrict the API key.
- [ ] Publish the privacy policy and complete store/sideload review.
