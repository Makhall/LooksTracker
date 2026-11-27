# External dependencies and terms register (release audit)

| Component | Use | License / terms | Notes |
|---|---|---|---|
| Kotlin, coroutines | language/runtime | Apache-2.0 | |
| Jetpack Compose, Material 3, AndroidX | UI | Apache-2.0 | |
| Inter | UI typeface | SIL OFL 1.1 | static 400/500/600/700; license file was in the pre-reset source (git tag `pre-cleanup-2026-11-27`) |
| Firebase Android SDK (Auth, Firestore, RTDB, Messaging) | backend client | Firebase Terms of Service | Spark plan, no billing |
| Firebase Spark | auth, DB, FCM | Firebase Terms / quotas | no Cloud Functions |
| Cloudflare Workers | trusted API | Cloudflare Self-Serve Terms | Free plan |
| MapLibre Native Android | map renderer | BSD-2-Clause | attribution retained |
| OpenFreeMap vector tiles | map content/style | MIT service, OpenMapTiles/ODbL data | free public instance, no key/billing, attribution, no SLA |
| OkHttp | HTTPS client | Apache-2.0 | |
| kotlinx.serialization | JSON | Apache-2.0 | |
| Google Play services / Credential Manager | Google sign-in | Google APIs Terms | |
| Coil? | not used | — | |

## Attribution

- MapLibre's info attribution control keeps OpenFreeMap/OpenStreetMap credits; the wide text is hidden.
- MapLibre attribution/logo is retained by the SDK.

## Policy notes

- OpenFreeMap is a free public instance with no SLA; the style URL is replaceable and attribution must remain.
- Firebase and Cloudflare free-plan terms and quotas can change; recheck at
  each release.
- No paid map, routing, geocoding, Places, Cloud Functions, Cloud Run or Storage
  dependency is used.

