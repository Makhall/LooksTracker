# External dependencies and terms register (release audit)

| Component | Use | License / terms | Notes |
|---|---|---|---|
| Kotlin, coroutines | language/runtime | Apache-2.0 | |
| Jetpack Compose, Material 3, AndroidX | UI | Apache-2.0 | |
| Inter | UI typeface | SIL OFL 1.1 | static 400/500/600/700; license at `app/src/main/assets/licenses/Inter-OFL.txt` |
| Firebase Android SDK (Auth, Firestore, RTDB, Messaging) | backend client | Firebase Terms of Service | Spark plan, no billing |
| Firebase Spark | auth, DB, FCM | Firebase Terms / quotas | no Cloud Functions |
| Cloudflare Workers | trusted API | Cloudflare Self-Serve Terms | Free plan |
| MapLibre Native Android | map renderer | BSD-2-Clause | attribution retained |
| OpenStreetMap data/tiles | map content | ODbL data; tile usage policy | small family use, attribution, no bulk download |
| OkHttp | HTTPS client | Apache-2.0 | |
| kotlinx.serialization | JSON | Apache-2.0 | |
| Google Play services / Credential Manager | Google sign-in | Google APIs Terms | |
| Coil? | not used | — | |

## Attribution

- "© OpenStreetMap contributors" is shown on the live map, history map, and in
  the map style source.
- MapLibre attribution/logo is retained by the SDK.

## Policy notes

- OSM public tile servers are not a guaranteed free CDN; the style URL is
  replaceable and must remain policy-compliant.
- Firebase and Cloudflare free-plan terms and quotas can change; recheck at
  each release.
- No paid map, routing, geocoding, Places, Cloud Functions, Cloud Run or Storage
  dependency is used.
