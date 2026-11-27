# Project cleanup and reset report — 2026-11-27

## Result

`C:\looks\LooksTracker` has been reset to a local foundation for a fresh
implementation. Application source, Worker source, generated build output,
caches and debug logs were removed. Repository configuration, documentation,
lockfiles, Firebase app configuration, signing configuration and development
tooling were retained.

No Firebase project, database, Auth user, Storage object, Cloud Function, FCM
registration, Cloudflare Worker, KV namespace, R2 bucket, Queue, Durable Object,
DNS record, route, secret or environment variable was deleted or modified.
Existing user data and the deployed Worker remain in place.

## Backup and restore points

| Item | Location / value |
|---|---|
| Pre-cleanup git tag | `pre-cleanup-2026-11-27` at `e16f168` |
| Full-history bundle | `C:\Users\ASUS\AppData\Local\Temp\opencode\looks-pre-cleanup-2026-11-27\looks-tracker-all-history.bundle` |
| Bundle SHA-256 | `B7A9CACC8F1EE6DAB96B95E03308222D5486B099E5DF4A379E4454F717E092CE` |
| Config/sensitive backup | `C:\Users\ASUS\AppData\Local\Temp\opencode\looks-pre-cleanup-2026-11-27\looks-config-backup.zip` |
| Backup SHA-256 | `C091097A79B5F7E515FB35CA4CACFB13714385B835C796C7A4F4F150A782C5C1` |

The bundle verifies as a complete history with these refs:

- `e16f168ed9e1509e1b3186e06f47f0f0fc0c127d refs/heads/master`
- `e16f168ed9e1509e1b3186e06f47f0f0fc0c127d refs/tags/pre-cleanup-2026-11-27`
- `e16f168ed9e1509e1b3186e06f47f0f0fc0c127d HEAD`

The config backup contains `google-services.json`, `keystore.properties`,
`local.properties`, Firebase rules/indexes/config, Gradle files and the Worker
configuration. The release signing key and passwords under `C:\keys` were not
copied, read or changed.

Restore options:

- Tracked file: `git checkout pre-cleanup-2026-11-27 -- <path>`
- Untracked configuration/sensitive file: extract `looks-config-backup.zip`.
- Full tree: create a branch from `pre-cleanup-2026-11-27`, or clone the bundle.

## Local inventory before cleanup

| Area | Files | Approx. size |
|---|---:|---:|
| `app/src` (Kotlin, tests, manifest, resources, assets) | 88 | 1.99 MB |
| `cloudflare-worker/src` | 3 | 0.03 MB |
| `firebase/emulator-tests` (including `node_modules`) | 13,326 | 170.06 MB |
| `app/build` | 4,747 | 538.04 MB |
| `build` | 40 | 8.72 MB |
| `.gradle` | 145 | 17.48 MB |
| `docs` (including mockups) | 43 | 3.12 MB |

The repository also contained Gradle wrapper/configuration, Firebase and Worker
configuration, `app/google-services.json`, local signing/SDK properties,
`README.md`, `EXTERNAL_DEPENDENCIES.md`, `docs/` and `.git`.

## Dependency map

### Android application

- Build: Gradle 9.1.0 wrapper, Android Gradle Plugin 9.0.1, Kotlin 2.3.20,
  JVM toolchain 17, compile/target SDK 36, min SDK 29.
- UI: Jetpack Compose BOM 2026.03.01, Material 3, Navigation 3, AndroidX
  Lifecycle, Credential Manager and Google ID.
- Firebase: Firebase BOM 35.2.0 with Auth, Firestore, Realtime Database and
  Messaging.
- Maps/network: MapLibre Native Android 13.7.1, OkHttp 4.12.0,
  kotlinx.serialization 1.13.0.
- External map content: OpenFreeMap vector tiles (no key or billing).
- Version catalog: `gradle/libs.versions.toml`. The app module configuration
  remains in `app/build.gradle.kts`.

### Firebase backend

- Project `looks-b3c51`, number `836503783543`.
- Auth: email/password and Google providers, existing users retained.
- Firestore: default `STANDARD` / `FIRESTORE_NATIVE` database.
- Realtime Database:
  `https://looks-b3c51-default-rtdb.asia-southeast1.firebasedatabase.app`.
- FCM: Android app registration retained; no local FCM credentials removed.
- Storage: no Storage rules/config were present locally; no bucket or object
  was deleted.
- Cloud Functions: no local Functions directory; no Function was changed.
- Billing/plan: Spark, with no paid backend dependency recorded.

### Cloudflare Worker

- Worker `looks-worker` at
  `https://looks-worker.siddiqmakhalli17.workers.dev`.
- Runtime: Cloudflare Workers with `compatibility_date = "2026-11-01"`.
- Bindings: `FIREBASE_PROJECT_ID` and `RTDB_URL` are plain Worker vars in
  `wrangler.toml`.
- Secret: `GOOGLE_SERVICE_ACCOUNT_JSON` remains a remote Worker secret. Its value
  was not read or changed.
- The Worker implementation used Firebase Admin/Identity Toolkit and FCM HTTP v1;
  the local source was removed, but the deployed version is unchanged.

### Tooling and lockfiles

- Firebase CLI, Wrangler 4.168.0, Node/npm, JDK 17 and Android SDK 36.
- `gradle/libs.versions.toml` and `gradle/wrapper/*` are retained.
- `firebase/emulator-tests/package.json` and `package-lock.json` are retained as
  the test dependency baseline. `rules.test.mjs` was removed with the old rules,
  so recreate tests before using `npm test`.
- `cloudflare-worker/package.json` is retained. The Worker source is absent, so
  `wrangler dev`/`deploy` will fail until the fresh implementation is added.

## Sensitive files and credentials

| Item | Handling |
|---|---|
| `C:\keys\looks-release.jks` | Release signing keystore; outside the repo; retained, not read or changed. |
| `C:\keys\looks-release-credentials.txt` | Offline signing passwords; outside the repo; retained, not read or changed. |
| `keystore.properties` | Local signing configuration; gitignored; retained. |
| `local.properties` | Local Android SDK path; gitignored; retained. |
| `app/google-services.json` | Firebase Android app configuration; tracked; retained. It contains the Firebase API key and project identifiers. |
| `cloudflare-worker/wrangler.toml` | Non-secret vars only; retained. The real service-account credential is the remote Worker secret. |
| Remote `GOOGLE_SERVICE_ACCOUNT_JSON` | Worker secret; preserved remotely; value not read or changed. |
| Firebase CLI session | Used for read-only inventory; not copied into the repository. |

No unlisted `.env`, `.dev.vars`, `*.jks`, `*.keystore`, service-account JSON or
other credential file was found inside the repository after cleanup; the
retained items are the ones listed above. `.git`, the pre-cleanup tag and the
bundle still contain the historical source and configuration.

## Remote Firebase inventory — read-only

- Project `looks-b3c51` (`looks`, number `836503783543`) is active.
- Apps: Android `1:836503783543:android:42a95ab79d27e85b781e72` and Web
  `1:836503783543:web:2ea8d7150df0de67781e72`. `apps:list` reports the Android
  app twice (three rows total) but all rows have the same app ID; no app was
  changed.
- Auth: email/password enabled, Google provider enabled, MFA disabled. Existing
  users were not listed, exported, changed or deleted.
- Firestore: one `STANDARD`/`FIRESTORE_NATIVE` database at
  `projects/looks-b3c51/databases/(default)`.
- Realtime Database and FCM remain attached to the project. QA account/circle
  data (`QA Five`, `QA Six`, `QA Family`) was not read, changed or deleted.
- No Cloud Function was deployed or deleted from this session.

## Remote Cloudflare inventory — read-only

- Worker `looks-worker` remains deployed with active version
  `5a61258d-7ef3-422b-bc41-02244f894a39`.
- Secret `GOOGLE_SERVICE_ACCOUNT_JSON` is still listed on the Worker.
- KV namespace list is empty. R2 is not enabled on the account. Queues and
  Durable Objects are not configured.
- No route, DNS record, zone or environment variable was changed.
- `workers_dev = true` remains in `wrangler.toml`.

## Removal, retention and reset decisions

### Removed locally

| Path | Reason | Recovery |
|---|---|---|
| `app/src` | Application source, resources, assets and tests. | `git checkout pre-cleanup-2026-11-27 -- app/src` |
| `app/build` | Generated Android build output. | Rebuild after source is restored. |
| `build` | Generated root build output. | Rebuild. |
| `.gradle`, `.kotlin` | Gradle/Kotlin caches. | Recreated by Gradle. |
| `cloudflare-worker/src` | Obsolete Worker implementation. | `git checkout pre-cleanup-2026-11-27 -- cloudflare-worker/src` |
| `cloudflare-worker/.wrangler`, `.wrangler` | Local Wrangler cache/account metadata. | Recreated by Wrangler. |
| `firebase/emulator-tests/node_modules` | Installed test dependencies. | `npm ci` in `firebase/emulator-tests`. |
| `firebase/emulator-tests/rules.test.mjs` | Tests for the removed app-specific rules. | Restore from the pre-cleanup tag. |
| `database-debug.log`, `firestore-debug.log` | Temporary emulator logs. | Recreated by the emulators. |

### Reset locally

- `firebase/firestore.rules` is now a default-deny template.
- `firebase/database.rules.json` is now a root-level default-deny template.
- `firebase/firestore.indexes.json` remains empty.
- These are local templates only. No remote rules were deployed, changed or
  read during this reset.

### Retained

- `.git`, `.gitignore`, tags and history.
- `README.md`, `docs/` (including `docs/mockups`), `EXTERNAL_DEPENDENCIES.md`
  and this report.
- Gradle wrapper, version catalog, `build.gradle.kts`, `settings.gradle.kts`,
  `gradle.properties`, `gradlew` and `gradlew.bat`.
- `app/build.gradle.kts`, `app/google-services.json`,
  `app/proguard-rules.pro` and `app/.gitignore`.
- `keystore.properties`, `local.properties`, `.firebaserc`, `firebase.json`.
- Firebase rule/index templates and emulator test package/lockfile.
- `cloudflare-worker/wrangler.toml` and `cloudflare-worker/package.json`.
- The pre-existing untracked `.idea/` directory was left untouched.
- All remote Firebase and Cloudflare resources, secrets and data.

### Not performed

- No `firebase deploy`, rules release, index deploy, Auth change, user export or
  data migration.
- No `wrangler deploy`, version rollback, secret change, KV/R2/Queue/Durable
  Object operation, route change or DNS change.
- No deletion of the Firebase project, Firestore/RTDB data, Storage content,
  Auth users, service accounts, API keys, Cloudflare Worker, zones or secrets.
- No credential rotation or keystore change.

Any future remote change remains gated on explicit approval after reviewing the
fresh implementation.

## Verification after reset

- Remote project, apps, Firestore database, Worker deployment, Worker secret
  name and KV list were checked read-only and match the pre-cleanup inventory.
- Local generated caches and logs are absent.
- Local rules are default-deny templates and indexes are empty.
- Source-like files are limited to configuration, documentation, Gradle tooling
  and the retained Firebase/Worker package files.
- The pre-cleanup bundle verifies successfully and the tag resolves to
  `e16f168`.
- Configuration/signing files and the release keystore remain present.

## Guardrails for the fresh implementation

1. Implement and test new Firestore/RTDB rules before deploying; do not deploy
   the local default-deny templates over the live rules.
2. Recreate `cloudflare-worker/src` before running Wrangler; the remote Worker
   remains on version `5a61258d-7ef3-422b-bc41-02244f894a39`.
3. Recreate `app/src` before running Gradle; the Android app configuration and
   Firebase registration are already retained.
4. Recreate the rules test file or write new tests before using
   `firebase/emulator-tests`.
5. Do not rotate or delete the signing key, Firebase credentials, Worker secret
   or existing QA data without explicit approval.
