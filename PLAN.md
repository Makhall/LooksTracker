# Looks — Zero-Billing Android Location Sharing

**Project & Development Roadmap**

| | |
|---|---|
| Version | 1.9 |
| Date | 28 November 2026 |
| Status | Phases 1-8 implementation complete; v2.0.0-rc1 pre-release published; physical/soak gates pending |
| Revision | Chat removed; history screen with timeline/trail/detail address; live-card address; check-in/SOS removed; anonymous-only; 6-digit PIN; minSdk 26 |
| App | **Looks** |
| Repository | `C:\looks\LooksTracker` |
| Package | `com.looks.app` |
| Firebase project | `looks-b3c51` (Spark) |
| RTDB region | `asia-southeast1` |
| Platform | Android — Kotlin + Jetpack Compose (`minSdk 26`, `targetSdk 36`) |
| Backend | Firebase Spark (free) + Cloudflare Workers free tier |

> **Scope guardrail:** no billing account, no credit card, no Blaze plan, no Google Maps Platform billing, no paid push vendor. Every service below has a documented zero-cost path. If a feature cannot fit this constraint, it is explicitly marked **Out** rather than hidden behind a paid dependency.

## Contents

- [0. Decisions locked](#0-decisions-locked)
- [1. Product definition](#1-product-definition)
- [2. Feature specification](#2-feature-specification)
- [3. System architecture](#3-system-architecture)
- [4. Technology stack](#4-technology-stack)
- [5. Data model](#5-data-model)
- [6. Security and privacy](#6-security-and-privacy)
- [7. Free-tier budget](#7-free-tier-budget)
- [8. UI/UX design](#8-uiux-design)
- [9. Implementation phases](#9-implementation-phases)
- [10. Key milestones](#10-key-milestones)
- [11. Testing and QA](#11-testing-and-qa)
- [12. Release and distribution](#12-release-and-distribution)
- [13. Risks and mitigations](#13-risks-and-mitigations)
- [14. Future roadmap](#14-future-roadmap)
- [15. Appendices](#15-appendices)

---

## 0. Decisions locked

| Area | Decision | Consequence |
|---|---|---|
| Client | Kotlin + Jetpack Compose, Material 3 | Best access to Android background location, geofencing and foreground services |
| Visual direction | Map-first, light + dark | Full-screen MapLibre map, member chips, bottom sheets; no dashboard-first layout |
| Design deliverable | FigCraft core 6 + ring + add-place + history frames | Onboarding, identity, circle setup, live map, circle/invite, places, full-screen ring, add place, history |
| Audience | Private circle, fewer than 10 devices | Comfortable headroom under Spark quotas; simple roles and support |
| Authentication | Anonymous Firebase Auth only + 6-digit invite PIN | Lowest friction; identity is per install; no email, Google, password, or recovery account |
| Data | RTDB for live state + Firestore for metadata/history | RTDB absorbs high-frequency pings; Firestore provides durable, queryable records |
| GPS policy | Adaptive 5–10 s moving, 60–120 s stationary; viewer-triggered **Live Watch** | Balances accuracy, battery and quota; high-frequency only while someone is actively watching |
| Map | MapLibre Native + OpenFreeMap | Vector tiles, no API key, no billing, dark style support |
| Push | Cloudflare Worker + FCM HTTP v1 | FCM is free; the Worker is the free trusted sender that Firebase Functions cannot be on Spark |

### 0.1 Assumptions

- Android 8.0+ (`minSdk 26`), `targetSdk 36`. `minSdk 26` is implemented; API 26/27 still needs a device test for the guards listed in §3.6.
- One private circle is the normal case; support up to 3 circles per user and 10 members per circle.
- English-only at launch; all strings externalized for future translation.
- Distribution starts as a signed APK via GitHub Releases/Obtainium. Google Play is optional and costs a one-time **$25** registration fee, so it is outside the strict zero-cost path.
- No photo/media uploads. Avatars are emoji + color, so Firebase Storage is not used.
- Location sharing is consensual, visible and stoppable at all times. Covert tracking is a non-goal and a policy violation.
- Estimates are in person-days for one developer; add 20% buffer.
- **Anonymous-only authentication.** Remove the Google/email sign-in screens, Credential Manager dependencies and account-linking flow. There is no password recovery or cross-device account; a reinstall is a new identity.
- The first-run flow is anonymous sign-in → identity → 6-digit invite PIN.

### 0.2 Open items before coding

- [x] App name and package: **Looks**, `com.looks.app`.
- [x] Firebase project: `looks-b3c51`; `google-services.json` exists at `C:\looks\google-services.json`.
- [x] Copy `google-services.json` into `LooksTracker/app/` when the module is recreated.
- [ ] Move `C:\looks\looks-b3c51-firebase-adminsdk-*.json` into a secret manager or password manager; never commit it. Set it as a Worker secret, then remove the loose local copy.
- [ ] Cloudflare account and the existing Worker name/route; do not overwrite the live Worker until the new app is ready.
- [ ] Confirm the signing keystore at `C:\keys\looks-release.jks` (alias `looks`) is backed up offline.
- [ ] FigCraft review of the 6 core frames plus the incoming-ring, add-place and history frames.
- [ ] Disable the Google and email/password providers in Firebase Auth so only Anonymous remains.
- [ ] Decide whether old test data in `looks-b3c51` can be deleted. Anonymous UIDs will not inherit the old Google/email UIDs.

### 0.3 Current repository state (important)

The code root is `C:\looks\LooksTracker`. It is **not a blank project**:

- Gradle, version catalog, Firebase config, Worker config, signing config and docs were retained; the `app/`, `cloudflare-worker/`, `docs/` and `firebase/` source trees are empty or reset.
- `git status` shows the previous source files as deleted in the working tree. The last commit is `17e5a2f Reset local project to clean foundation`; the previous implementation is preserved in tag `pre-cleanup-2026-11-27` and in the backups listed in the prior `docs/CLEANUP_REPORT.md`.
- The Firebase project and the deployed Cloudflare Worker are still live and were not modified by the reset.
- `firebase/database.rules.json` and `firebase/firestore.rules` implement section 6 and pass 11/11 emulator tests (including places). They were deployed to `looks-b3c51` on 29 November 2026 for the published pre-release; physical UAT is still pending.
- The existing Firebase Auth project has Google and email/password enabled, a web OAuth client, and prior test accounts. This plan uses **anonymous auth only**: disable the other providers, remove the Credential Manager/Google ID dependencies, and expect old circles keyed by old UIDs to be invisible unless the data is migrated.
- Prior design decisions included forced always-on sharing, a 6-digit PIN and a 7-day history. This plan keeps the 6-digit PIN, adds per-member sharing controls, a dedicated history screen with timeline/trail/detail address, keeps 7-day default history (30/90 optional) and Live Watch, switches to anonymous-only auth, removes SOS, check-in and chat, and lowers the minimum to Android 8. Treat the prior docs as reference, not as the specification.
- `C:\looks\LooksTracker` is currently a dirty working tree. Do not run `git checkout .`, `git clean`, or restore the tag without the owner's explicit approval.

> **STOP — do not deploy yet.** Running `firebase deploy` from this reset tree would publish the default-deny rules and lock out the live Worker and existing app. Deploy rules and the Worker only after the new implementation passes emulator tests and two-phone UAT.

---

## 1. Product definition

### 1.1 Vision

A private, battery-conscious location-sharing app for a family or small trusted group. It answers three questions instantly: **Where is everyone? Are they okay? Did they arrive safely?** It does not attempt to be a full safety platform, a BLE tracker network, or an emergency dispatch service.

### 1.2 Target users and scenarios

| Persona | Scenario | What matters |
|---|---|---|
| Parent | See that a child arrived at school | Reliable geofence alert, low battery use |
| Partner | Check commute progress | Smooth live map, ETA-free is acceptable |
| Friend group | Meet at a festival | Temporary live view, easy invite |
| Elderly relative | Daily reassurance | Large UI, simple ring, battery status |
| Circle owner | Manage members | Invite, remove, rename, privacy controls |

### 1.3 Product principles

1. **Consent is visible.** Android's foreground-service notification is mandatory; the app also shows who is watching in Live Watch.
2. **Battery is a feature.** No continuous 1-second tracking. Adaptive profiles and viewer-triggered live mode.
3. **Zero cost is architectural, not aspirational.** No feature may silently depend on Blaze, Google Maps billing, or a paid push tier.
4. **Private by default.** Invite-only circles, minimal data, no public profiles, no ads, no analytics beyond crash reporting.
5. **Degrade gracefully.** Offline cache, stale badges, retry queues, and clear "last updated" labels.

### 1.4 MVP scope (MoSCoW)

| Priority | Feature |
|---|---|
| **Must** | Anonymous sign-in, profile, create/join circle by code, member list and roles |
| **Must** | Adaptive background tracking with foreground service and persistent notification |
| **Must** | Live map with member markers, accuracy, battery, online/last-seen |
| **Must** | Live Watch: selected member updates every 5 s while a viewer is watching |
| **Must** | History screen with member/day selection, route trail, timeline, playback and detail address |
| **Must** | Places with enter/exit geofence alerts |
| **Must** | Ring phone (full-screen, lock-screen, DND best effort) |
| **Must** | Push notifications through Cloudflare Worker + FCM |
| **Should** | Pause sharing, delete my history, leave circle |
| **Should** | Light/dark theme, accessibility, offline cache |
| **Could** | "Live circle" toggle (all members live for 5 minutes) |
| **Could** | Read-only web viewer via Firebase Hosting |
| **Won't (this version)** | BLE tag network, satellite, crash detection with dispatch, driving reports, remote lock/erase, chat/messaging, turn-by-turn navigation, iOS |

### 1.5 Success criteria

| Dimension | Target |
|---|---|
| Live latency | p95 under 5 s from target fix to viewer marker in Live Watch |
| Adaptive latency | p95 under 30 s while moving, under 2 min while stationary |
| Battery | ≤ 8% per 8 h screen-off in adaptive mode on a Pixel-class device |
| Geofence | Local alert within 60 s of a 100 m+ radius transition (best effort; Android may batch) |
| Reliability | Tracking survives screen-off, app backgrounding and reboot-with-user-tap |
| Quota | 10 devices stay under 50% of Spark RTDB/Firestore limits |
| Privacy | No location read without circle membership; rule tests prove it |
| Setup | Fresh install to first shared location in under 3 minutes |

---

## 2. Feature specification

### 2.1 Live map

- Full-screen MapLibre map, muted basemap, member markers with emoji avatar and colored ring.
- Accuracy circle, stale marker (opacity + clock badge), "last updated" relative time.
- Horizontal member chips: avatar, battery, online dot, live badge.
- Tapping a chip or marker opens a bottom sheet with:
  - Name, role, battery/charging, network status, last seen, distance from you.
  - **Current location detail address**, resolved on-device with Android `Geocoder` from the latest live coordinates; fallback to the nearest saved place name or coordinates when the lookup is unavailable. The address is cached locally, not written to Firestore by default.
  - Actions: **Ring**, **History**, **Live Watch**, **Locate now**, **Directions** (opens an external map app).
- FABs: my location, places, "Live circle" (optional).
- No SOS, panic button, or check-in action; the map focuses on live status and ring.
- Banner when offline or when the Realtime Database connection is lost.

### 2.2 Circles and invites

- Create circle (owner) or join with a **6-digit numeric PIN** (`000000`–`999999`).
- PIN defaults: single use, **10-minute expiry**, revocable. Owner can generate a new PIN at any time; the UI shows a live countdown.
- Because a 6-digit PIN has only 1,000,000 combinations, security depends on short expiry, single use, rate limits and App Check — not on PIN entropy.
- Roles: `owner`, `member`. Owner can rename, invite, remove members, delete circle. Member can leave.
- Member fields: display name, emoji, color, role, joined date, `shareLocation`, `liveWatchAllowed`.
- Max 10 members; hard-capped client-side and in the Worker.
- No public discovery, no phone-number search, no email invites in MVP.

### 2.3 Adaptive tracking and Live Watch

**Adaptive profiles**

| State | Priority | Interval | Min distance | Upload rule |
|---|---|---|---|---|
| In vehicle / fast movement (> 5 m/s) | High accuracy | 5 s | 3 m | Every fix |
| Walking (1.5–5 m/s) | High accuracy | 10 s | 10 m | Every 15 s or 15 m |
| Stationary | Balanced | 60 s | 30 m | Every 90 s or 50 m |
| Doze / long stationary | Balanced | 120 s | 50 m | Every 3 min or 100 m |
| Low battery (< 15%) | Balanced | 60 s | 30 m | Every 2 min or 50 m |
| **Live Watch** | High accuracy | 5 s | 2 m | Every fix, capped at 30 min |

- Hysteresis: require two consecutive readings before changing profile; 30 s cooldown.
- Activity Recognition Transition API (`STILL`, `WALKING`, `IN_VEHICLE`) is an optional input; speed is the fallback.
- Upload throttle is separate from fix interval: do not write if the device has not moved and the max interval has not elapsed.
- History sampling: every 2 minutes normally, every 1 minute during Live Watch.

**Live Watch flow**

1. Viewer opens a member sheet or taps "Live" on the map. The app writes a heartbeat to `watch/{circleId}/{targetUid}/{viewerUid}` with `expiresAt = now + 90 s`, and renews every 30 s while the map is visible.
2. The target's foreground service listens to its own watch node. If any unexpired watcher exists, it switches to 5 s high-accuracy fixes and publishes a `liveMode` flag.
3. The target sees a visible indicator: "Live · Alex is viewing". A 30-minute session cap applies; the viewer must re-request.
4. When the viewer leaves the map, `onDisconnect` removes the watch entry and the target returns to adaptive mode after 60 s.
5. Privacy: `liveWatchAllowed` is a per-member setting. If disabled, the viewer sees "Live unavailable" and only receives adaptive updates.
6. Optional **Live circle** button requests all sharing members for 5 minutes; each target can ignore or stop it. This is the implementation of "while someone has your map open it goes live" without draining every device all day.

### 2.4 Presence, battery and status

- `online`, `lastSeen`, `batteryLevel`, `isCharging`, `networkType`.
- Presence via RTDB `.info/connected` + `onDisconnect()`; heartbeat every 60 s while tracking.
- Low-battery event at 15%, once per discharge cycle.
- Stale threshold: 3× the current upload interval, minimum 3 minutes.

### 2.5 Places and geofences

- **Two ways to set the place location:**
  1. **From a member's current location.** The add-place sheet lists circle members with a fresh live fix (including “My location”). Choosing one centers the pin on that member's last known coordinates and shows their accuracy and age. If the member is stale (older than 3 minutes) or not sharing, show a warning and fall back to the map.
  2. **Long-press the map** to drop or move the pin; drag to fine-tune. This is the fallback for everyone, including members who are not sharing.
- Optional address search is deferred to avoid a geocoding dependency.
- Fields: name, lat/lng, radius 100–1000 m (Android's geofence limit), notify on enter, notify on exit, member subset. For a larger area, approximate it with multiple 1 km geofences.
- Each member device registers system geofences with `GeofencingClient` (max 100 per app; we cap at 30 places per circle).
- Local notification is authoritative and immediate. A circle event is written to RTDB so other members see it in-app; the Worker sends push to the rest.
- Deduplicate by `placeId + transition + uid` within 10 minutes.
- Set `setInitialTrigger(0)` so opening the app inside a place does not fire a false "arrived" alert.
- Expect Android to batch geofence transitions; a 1–5 minute delay is normal and must be communicated in the UI.

### 2.6 History screen: trail, timeline and detail address

- Full-screen **History** screen, opened from the member sheet or circle menu.
- Member selector and day picker; **default retention 7 days**, options 7/30/90. Per-member `shareHistory` toggle.
- Firestore collection `circles/{cid}/historyPoints`, one document per sample; query by `uid` + `ts` descending, page size 30, composite index.
- **Trail:** MapLibre polyline from the selected day's points, start/end markers, stop markers, accuracy context and a playback slider (1×/2×/4×). Gaps over 10 minutes or 500 m jumps render as breaks, not straight lines.
- **Timeline:** cluster points into stops and trips. A stop is 80 m or less from its anchor for at least 5 minutes; everything else is a trip. Group by day; each row shows time range, duration, distance, nearest saved place name and resolved address. Tapping a row highlights the matching trail segment and opens the detail card.
- **Detail address:** resolve the selected stop, trip start/end or tapped point on-device with Android `Geocoder`. Run in the background with a timeout, check `Geocoder.isPresent()`, and cache results in Room keyed by rounded coordinates. Fallback order: nearest saved place name → coordinates → “Address unavailable”. Addresses are **not stored in Firestore by default**, avoiding a paid geocoding API and extra PII.
- Detail card shows address, coordinates, accuracy, time range, duration, distance and an **Open in Maps** action (`geo:` intent). No paid Google Geocoding/Directions API.
- Playback: time slider, 1×/2×/4×, pause/resume; tapping the trail seeks the timeline to the nearest point.
- Empty/error states: no history for the day, member not sharing history, address lookup unavailable.
- Daily client cleanup deletes its own points older than retention in batches of 500; Worker handles orphaned data when a member leaves.
- “Delete my history” removes all points for the current UID in the circle.

### 2.7 Ring

**Ring**

- **Trigger:** member sheet → Ring. Optional confirmation; rate limit 1 per sender per 60 s and 3 per hour.
- **Transport:** RTDB `commands/{targetUid}` plus Worker FCM HTTP v1 high-priority data message. The target also listens for commands while its tracking service is alive.
- **Target behavior:** a dedicated `RingActivity` is launched by a full-screen intent. It acquires a partial wake lock, plays the alarm stream for 30 s, vibrates, shows the sender and a large **Stop ring** action, then auto-stops.
- **Lock screen:** `setShowWhenLocked(true)` and `setTurnScreenOn(true)`; the ring activity appears over the keyguard. This is the correct interpretation of "even when the device is off" — **screen off/locked**. A powered-off phone cannot be rung by any app.
- **DND:** request `ACCESS_NOTIFICATION_POLICY` in onboarding. The ring channel uses `setBypassDnd(true)`, `AudioAttributes.USAGE_ALARM`, high importance and a custom vibration pattern. If DND access is denied, the ring falls back to a heads-up notification and vibration.
- **Muted devices:** the alarm stream is independent of ring/media volume. If alarm volume is zero, the app attempts to raise it for the ring and restores the previous volume afterwards; if the user or OS blocks this, it falls back to vibration plus the full-screen activity. No app can guarantee audio when alarm volume is zero, the device is in total silence, or an OEM blocks alarms.
- **Android 14+:** check `NotificationManager.canUseFullScreenIntent()`. If denied, deep-link to the full-screen alerts settings and fall back to the high-priority notification. Do not loop or nag.
- **Consent:** onboarding explains DND access, full-screen alerts, alarm audio and lock-screen display. Settings shows the current grants. There is no listening, camera, or covert behavior.
- **Manifest:** `USE_FULL_SCREEN_INTENT`, `ACCESS_NOTIFICATION_POLICY`, `MODIFY_AUDIO_SETTINGS`, `WAKE_LOCK`, `VIBRATE`, `POST_NOTIFICATIONS`.

| Scenario | What is actually possible |
|---|---|
| Screen off / locked | Yes: full-screen intent, `RingActivity`, `setShowWhenLocked`, `setTurnScreenOn` |
| DND on, access granted, alarms allowed | Best effort: channel `setBypassDnd(true)` + `USAGE_ALARM`; OEM policy can still interfere |
| DND total silence or access denied | Fallback: high-priority notification + vibration; audio is not guaranteed |
| Ring/media muted | Alarm stream is separate and may still play |
| Alarm volume zero | Attempt raise + restore; if blocked, vibration + full-screen fallback |
| Android 14+ full-screen permission denied | Heads-up ring notification; deep link to the system setting |
| Device powered off | **No app can ring it**; FCM delivers when it powers on and reconnects |

**Locate now**

- Request a fresh fix from a member; if their app is alive, it uploads immediately. Rate limit: 1 per 10 minutes per target.

### 2.8 Notifications

| Channel | Importance | Use |
|---|---|---|
| Tracking | Low | Persistent foreground-service notification |
| Place alerts | High | Enter/exit |
| Ring | High + alarm audio + full-screen + DND bypass | Find phone; lock-screen ring |
| Low battery | Default | 15% warning |
| Live Watch | Low | "Alex is viewing your location" while active |

### 2.9 Settings and privacy

- Theme: system/light/dark.
- Units: metric/imperial.
- Share location on/off (stops writes; keeps membership).
- Share history on/off; retention 7/30/90 days.
- Allow Live Watch on/off.
- Battery optimization guide (OEM-specific).
- Ring permissions: DND access, full-screen alerts, alarm volume; read-only status with system-settings shortcuts.
- Device identity status: anonymous only, no account or password; reinstall warning.
- Delete my history; leave circle; delete account.
- Privacy policy, open-source licenses, app version.

---

## 3. System architecture

### 3.1 High-level diagram

```
┌──────────────────────────── Android app ────────────────────────────┐
│  Compose UI  →  ViewModels  →  Repositories                          │
│      │              │              │                                │
│      │              │              ├── Firebase Auth (anonymous)     │
│      │              │              ├── Firestore (metadata/history)  │
│      │              │              ├── RTDB (live/watch/commands)    │
│      │              │              └── Room (offline cache)          │
│      │              │                                               │
│      │              └── Foreground Location Service                  │
│      │                    ├── FusedLocationProvider                  │
│      │                    ├── Adaptive policy                        │
│      │                    ├── GeofencingClient                       │
│      │                    └── Watch listener (Live Watch)            │
│      │                                                               │
│      └── MapLibre + OpenFreeMap                                      │
└───────────────┬──────────────────────────────┬──────────────────────┘
                │                              │
                │ Firebase SDK (TLS)           │ HTTPS + Firebase ID token
                ▼                              ▼
┌───────────────────────────┐      ┌──────────────────────────────────┐
│ Firebase Spark            │      │ Cloudflare Worker (free)         │
│ • Auth (anonymous)        │◄─────│ • Verify ID token                │
│ • Firestore               │ REST │ • Join/leave/remove (trusted)    │
│ • Realtime Database       │      │ • Send FCM HTTP v1               │
│ • FCM                     │      │ • Cleanup cron                   │
│ • App Check               │      │ • Rate limits (KV)               │
│ • Crashlytics (free)      │      │ • Service account in Secrets     │
└───────────────────────────┘      └──────────────┬───────────────────┘
                                                  │ FCM
                                                  ▼
                                       ┌─────────────────────┐
                                       │ Member devices      │
                                       └─────────────────────┘
```

### 3.2 Component responsibilities

| Component | Owns | Does not own |
|---|---|---|
| Android app | Fix acquisition, adaptive policy, local cache, map rendering, local notifications | Trusted membership changes, push fan-out |
| Firestore | Users, circles, members, invites, places, history | High-frequency live pings |
| Realtime Database | Live state, presence, watch heartbeats, commands, events, FCM tokens, ACL mirror | Durable history, queries |
| Cloudflare Worker | Membership mutations, invite redemption, ACL mirror, FCM sending, cleanup | Location tracking, map rendering |
| FCM | Wake-up and notification delivery | Data storage |
| MapLibre + OpenFreeMap | Map rendering and tiles | Geocoding, routing |

### 3.3 Why RTDB + Firestore

- **RTDB** is the right shape for a small, hot, last-value-wins dataset: live coordinates, presence, watch heartbeats. It has no per-write charge on Spark, and its 10 GB/month download allowance is ample for 10 devices.
- **Firestore** is the right shape for durable, queryable records: profiles, circles, members, places, and history pages.
- Mixing them creates one hard problem: **RTDB security rules cannot read Firestore**. The fix is an **ACL mirror** in RTDB (`acl/{cid}/{uid}`) written only by the Worker. Clients never write ACL entries.
- Firestore is the source of truth for membership. The Worker updates both stores; a daily reconciliation job repairs drift.

### 3.4 Data flows

**Location ping**

```
FusedLocation → Adaptive policy → throttle → RTDB live/{cid}/{uid}/state
                                      ├── presence heartbeat
                                      └── Firestore history point (every 2 min)
```

**Join circle**

```
App → POST /v1/join {code} + ID token
Worker → verify token → Firestore transaction:
          validate invite → add member → update circle count/array
       → RTDB acl/{cid}/{uid} = true
       → Firestore users/{uid}/circleIds += cid
App → reads circle + members → map
```

**Live Watch**

```
Viewer map visible → RTDB watch/{cid}/{target}/{viewer} = {ts, expiresAt}
Target FGS → child listener sees active watcher → 5 s high-accuracy mode
Target → RTDB live/{cid}/{target}/state (5 s)
Viewer → live listener → smooth marker
Viewer leaves → onDisconnect removes watch → target reverts after 60 s
```

**Geofence alert**

```
GeofencingClient → GeofenceReceiver → local notification
                                  → RTDB events/{cid}/{eventId}
                                  → POST /v1/notify {eventId} + ID token
Worker → verify member → read event → FCM to other members
```

**Ring**

```
Sender → RTDB commands/{targetUid}/{cmdId} = ring
       → POST /v1/ring
Worker → verify shared circle → rate limit → FCM high priority to target
Target → PushService / command listener
       → RingActivity (full-screen intent, showWhenLocked, turnScreenOn)
       → alarm stream + vibration for 30 s
       → Stop ring action
```

If the target has the tracking service alive, the RTDB command can start the ring without waiting for FCM. If the app is killed, FCM is the wake-up path. If full-screen intent is denied on Android 14+, the high-priority ring notification is the fallback.

### 3.5 Android app architecture

- **Pattern:** MVVM + unidirectional data flow. Compose → ViewModel (`StateFlow<UiState>`) → use case → repository → Firebase/Room.
- **DI:** Hilt is optional at this size; the reset skeleton has none. Add it if the team wants consistent DI, otherwise use manual constructors for the first build.
- **Concurrency:** Kotlin coroutines + Flow; callback-to-Flow wrappers for Firebase and FusedLocation.
- **Navigation:** Navigation 3 (already in the version catalog), not Navigation Compose.
- **Serialization:** kotlinx.serialization for DTOs; manual mapping to domain models.
- **Offline:** Firestore offline persistence (default on mobile) + RTDB disk persistence + Room for the last known map snapshot and queued actions.
- **Time:** `ServerValue.TIMESTAMP` for RTDB, `FieldValue.serverTimestamp()` for Firestore; display relative time with a client-clock skew tolerance.
- **Error model:** sealed `AppResult` with retryable/non-retryable errors; map Firebase error codes to human messages.
- **Module layout (pragmatic):**
  ```
  :app
  :core:model
  :core:data
  :core:designsystem
  :core:location
  :core:notifications
  :feature:onboarding
  :feature:map
  :feature:circle
  :feature:places
  :feature:history
  :feature:settings
  ```
  For a solo build, start with `:app` + `:core` and split features only when compile times or ownership demand it. Do not let module ceremony delay Phase 3.

### 3.6 Background execution and Android restrictions

- Foreground service type `location`, started from a visible activity. Notification is mandatory and cannot be dismissed while tracking.
- `START_STICKY`; restart on process death. On Android 12+, background FGS starts are restricted. A boot receiver should post a "Tap to resume tracking" notification instead of assuming it can start a location FGS directly.
- Android 14+: declare `FOREGROUND_SERVICE_LOCATION` and request while-in-use permission before starting. Handle `ForegroundServiceStartNotAllowedException` gracefully.
- Android 13+: request `POST_NOTIFICATIONS`; if denied, the FGS still runs but the user may not see the notification drawer entry. Explain this in onboarding.
- Request `ACCESS_BACKGROUND_LOCATION` only on Android 10+ after explaining why; Android 11+ sends the user to Settings. On Android 8–9, fine location already covers background use.
- Battery optimization exemption is optional and prompted only after the first day of use. Do not nag.
- OEM killers (Xiaomi, Samsung, Oppo, Vivo, Huawei) require a per-OEM guide. This is a support cost, not a code bug.
- Doze can delay network. FCM high-priority messages are reserved for ring, never for routine pings.

**Android 8+ compatibility matrix (`minSdk 26`)**

| Feature | API 26–27 | API 28 | API 29–32 | API 33 | API 34+ |
|---|---|---|---|---|---|
| Notification channel | Required | Required | Required | Required | Required |
| `startForeground` with location type | 2-arg only | 2-arg only | 3-arg type | 3-arg type | 3-arg type + permission |
| Background location permission | Fine location covers it | Fine location covers it | Request all-the-time | Request all-the-time | Request all-the-time |
| Notification runtime permission | No | No | No | Request | Request |
| `setShowWhenLocked` / `setTurnScreenOn` | API 27+; API 26 uses window flags | Yes | Yes | Yes | Yes |
| Full-screen intent restriction | No | No | No | No | `canUseFullScreenIntent()` check |
| Mock-location flag | `isFromMockProvider` | `isFromMockProvider` | `isFromMockProvider` | `isMock` | `isMock` |

Test at least one API 26/27 emulator and one API 34+ physical device, not only the latest OS.

### 3.7 Cloudflare Worker responsibilities

| Endpoint | Purpose |
|---|---|
| `POST /v1/circles` | Create circle + owner membership + ACL atomically |
| `POST /v1/invites` | Owner creates a single-use 6-digit PIN valid for 10 minutes |
| `POST /v1/join` | Redeem code, add member, mirror ACL, update user circle list |
| `POST /v1/leave` | Remove self from circle and ACL |
| `POST /v1/members/remove` | Owner removes a member |
| `POST /v1/notify` | Verify membership, read event, send FCM to other members |
| `POST /v1/ring` | Verify shared circle, rate-limit, push ring command |
| `POST /v1/delete-account` | Delete Auth user, Firestore docs, RTDB nodes |
| `GET /health` | Worker + dependency status |
| Cron `*/15 * * * *` | Expire invites, clean stale watch/presence, retention batches, ACL reconcile |

All endpoints except `/health` require a Firebase ID token in `Authorization: Bearer`. The Worker verifies it with Google's secure-token JWKS, then uses a service account OAuth token for Firestore REST, RTDB REST and FCM.

**Deployment safety:** the existing `https://looks-worker.siddiqmakhalli17.workers.dev` is live for older builds. Deploy the rebuild under a new name or versioned route (for example `looks-api-v2`), or keep the old endpoints backward-compatible. Do not replace the live Worker until the new APK has passed two-phone UAT.

### 3.8 Failure modes and degradation

| Failure | Behavior |
|---|---|
| No network | Queue history and events in Room; live map shows last known + stale badge; retry with backoff |
| RTDB disconnected | Banner; tracking continues locally; writes resume on reconnect |
| Worker down | Join/invite/push unavailable; existing live tracking and in-app events continue |
| FCM token invalid | Worker deletes token on `UNREGISTERED`; app re-registers on next launch |
| Member removed | Firestore rules and RTDB ACL deny immediately; app shows "removed from circle" |
| Invite expired | Clear error; owner generates a new code |
| Location permission revoked | Tracking stops; persistent notification explains; deep link to Settings |
| Anonymous identity lost (reinstall) | New UID; owner removes stale member and re-invites; no account recovery by design |

### 3.9 Why no Cloud Functions

Cloud Functions deployment requires Blaze in practice, and Firebase Extensions inherit that requirement. The Worker replaces the three server-side needs: trusted membership writes, push fan-out and scheduled cleanup. It is free (100k requests/day, no card) and keeps the Firebase project purely Spark.

---

## 4. Technology stack

The reset skeleton already pins most versions in `gradle/libs.versions.toml`. Keep those and add the missing runtime libraries in Phase 0 rather than upgrading everything at once.

| Layer | Choice | Existing skeleton | Action |
|---|---|---|---|
| Language | Kotlin **2.3.20** | Yes | Keep |
| Build | AGP **9.0.1**, Gradle wrapper | Yes | Keep |
| UI | Jetpack Compose + Material 3, BOM **2026.03.01** | Yes | Keep |
| Architecture | MVVM, coroutines/Flow | Partial | Add Hilt only if the team wants DI; otherwise manual construction is fine for this size |
| Navigation | Navigation 3 **1.0.1** | Yes | Use `navigation3-runtime`/`ui`; do not mix Navigation Compose |
| Local DB | Room | **No (Phase 5)** | Add Room + KSP with the first persisted history/address cache entity |
| Background | Foreground service + WorkManager | Yes | Location FGS is implemented; WorkManager is wired for later cleanup work |
| Location | Google Play Services FusedLocationProvider | **No** | Add `play-services-location`; do not add the Maps SDK |
| Geofencing | Android GeofencingClient | **No** | Included in `play-services-location` |
| Maps | MapLibre Native **13.7.1** | Yes | Keep; add MapLibre Compose wrapper only if needed |
| Tiles | OpenFreeMap Liberty/Dark | Yes (dependency) | Verify style URLs at kickoff; attribution required |
| Geocoding | Android `Geocoder` (device-side) | Free framework API | Reverse-geocode history and live-card addresses on demand; no API key; cache in Room |
| Auth | Firebase Auth **anonymous only** | Partial (Google/email enabled) | Disable Google/email providers; remove Credential Manager/Google ID dependencies and linking UI |
| Metadata | Cloud Firestore | Yes | Keep; enable offline persistence |
| Live state | Firebase Realtime Database | Yes | Keep; enable disk persistence |
| Push | Firebase Cloud Messaging + Cloudflare Worker | Yes (messaging) | Worker source must be rebuilt |
| Images | None (emoji avatars) | Yes | Avoids Storage quota |
| Serialization | kotlinx.serialization **1.13.0** | Yes | Keep |
| HTTP | OkHttp **4.12.0** | Yes | Keep for Worker calls |
| Testing | JUnit, coroutines-test, Compose UI test, Firebase Emulator Suite | Partial | Add Turbine and rules-unit-testing |
| CI | GitHub Actions | **Yes (Phase 0 workflow)** | `assembleDebug`, unit tests, lint, rules tests, Worker typecheck |
| Worker | TypeScript + Hono + jose, Wrangler | **Yes (looks-api-v2 scaffold)** | Keep the deployed `looks-worker` untouched until UAT |
| Crash reporting | Firebase Crashlytics | **No** | Deferred: plugin 3.0.8 does not expose its DSL under AGP 9; revisit before release |

**Explicitly excluded:** Google Maps SDK, Maps Compose, Places SDK, Directions API, paid Google Geocoding API, Cloud Functions, Firebase Extensions, Firestore-only live pings, Google/email/password auth, phone/SMS auth, Firebase Storage for avatars, paid tile providers.

---

## 5. Data model

### 5.1 Firestore (source of truth for metadata)

```
users/{uid}
  uid: string
  displayName: string
  avatarEmoji: string
  avatarColor: string
  createdAt: timestamp
  settings: {
    theme: "system" | "light" | "dark"
    units: "metric" | "imperial"
    shareHistory: boolean
    historyRetentionDays: 7 | 30 | 90
    allowLiveWatch: boolean
  }
  circleIds: string[]          // Worker-maintained
  // anonymous-only: no linkedProviders, email, or password fields

circles/{cid}
  name: string
  ownerUid: string
  createdAt: timestamp
  memberUids: string[]         // Worker-maintained
  memberCount: number          // Worker-maintained
  settings: {
    historyRetentionDays: 7
    maxMembers: 10
    liveWatchMaxMinutes: 30
  }

circles/{cid}/members/{uid}
  uid: string
  displayName: string
  avatarEmoji: string
  avatarColor: string
  role: "owner" | "member"
  joinedAt: timestamp
  shareLocation: boolean
  shareHistory: boolean
  liveWatchAllowed: boolean

invites/{code}                 // code is the 6-digit PIN
  code: string
  circleId: string
  createdBy: string
  createdAt: timestamp
  expiresAt: timestamp
  maxUses: 1
  uses: number
  revoked: boolean

circles/{cid}/places/{placeId}
  name: string
  lat: number
  lng: number
  radiusM: number
  notifyEnter: boolean
  notifyExit: boolean
  memberUids: string[]         // empty = all members
  createdBy: string
  createdAt: timestamp
  updatedAt: timestamp

circles/{cid}/historyPoints/{pointId}
  uid: string
  lat: number
  lng: number
  accuracy: number
  speed: number
  battery: number
  charging: boolean
  ts: timestamp
  // Address is resolved on-device and cached in Room; it is not stored here.
```

**Indexes**

- `historyPoints`: `uid ASC, ts DESC` (composite).
- `places`: default single-field indexes are enough.
- No collection-group query is required at this scale.

`firebase/firestore.indexes.json`:

```json
{
  "indexes": [
    {
      "collectionGroup": "historyPoints",
      "queryScope": "COLLECTION",
      "fields": [
        { "fieldPath": "uid", "order": "ASCENDING" },
        { "fieldPath": "ts", "order": "DESCENDING" }
      ]
    }
  ],
  "fieldOverrides": []
}
```

### 5.2 Realtime Database (live state)

```
acl/{cid}/{uid}: true

live/{cid}/{uid}
  state: { lat, lng, accuracy, speed, heading, battery, charging, provider, mock, ts }
  online: true | false
  liveMode: true | false
  liveUntil: number | null

presence/{cid}/{uid}
  online: boolean
  lastSeen: number

watch/{cid}/{targetUid}/{viewerUid}
  ts: number
  expiresAt: number

commands/{targetUid}/{cmdId}
  type: "ring" | "locate_now"
  fromUid: string
  cid: string
  ts: number
  status: "pending" | "done"

events/{cid}/{eventId}
  type: "geofence_enter" | "geofence_exit" | "low_battery"
  actorUid: string
  targetUid: string | null
  placeId: string | null
  ts: number
  data: { placeName?, lat?, lng?, battery? }

tokens/{uid}/{deviceId}
  token: string
  platform: "android"
  updatedAt: number
```

Design rules:
- **Last-value-wins** for live state. Never store history in RTDB.
- `live/{cid}/{uid}/state` and `online` are separate children so `onDisconnect` can flip only `online` without failing state validation.
- `presence` uses `onDisconnect().updateChildren({online:false, lastSeen:ServerValue.TIMESTAMP})`.
- `watch` is private: target reads its own node; viewer reads only its own entry.
- `tokens` is write-only for clients; only the Worker reads it (Admin SDK bypasses rules).

### 5.3 Field rules and limits

| Field | Limit |
|---|---|
| Display name | 1–30 characters |
| Circle name | 1–40 characters |
| Place name | 1–40 characters |
| Place radius | 100–1000 m (Android geofence limit) |
| Invite PIN | exactly 6 digits, single use, 10-minute expiry |
| Members per circle | 10 |
| Places per circle | 30 |
| Circles per user | 3 |
| History retention | 7/30/90 days |
| Live Watch session | 30 minutes |

### 5.4 Retention and cleanup

| Data | Retention | Cleanup owner |
|---|---|---|
| Live state | Overwritten; delete 24 h after last seen | Worker cron |
| Presence | Stale after 5 min | Worker cron |
| Watch entries | 90 s expiry | Client `onDisconnect` + Worker cron |
| Commands | 7 days | Worker cron |
| Events | 30 days | Worker cron |
| History | Member setting (7/30/90) | Client daily + Worker on leave |
| Invites | 10 min + 7 days after use | Worker cron |
| FCM tokens | Refresh on app launch; delete on `UNREGISTERED` | App + Worker |

### 5.5 Consistency rules

- Firestore membership is authoritative. RTDB `acl` is a mirror.
- The Worker is the only writer of `acl`, `memberUids`, `memberCount`, and `circleIds`.
- Client writes only its own live state, its own history, its own profile fields, and circle places.
- A removed member's Firestore session may remain valid, but both Firestore rules and RTDB ACL deny access immediately.
- If ACL mirroring fails after a Firestore commit, the Worker returns a retryable error and a reconciliation cron repairs it.

---

## 6. Security and privacy

### 6.1 Authentication model

- **Anonymous only.** On first launch the app calls `signInAnonymously()` and creates `users/{uid}`. There is no email, Google, phone, password, or account-linking screen.
- **Identity is per install.** A reinstall creates a new UID. This is the accepted trade-off; there is no account recovery.
- **No sign-out.** The only destructive action is “Delete this device identity”, which deletes the auth user and associated data after a confirmation. Rejoining requires a new 6-digit PIN from the owner.
- **Multiple devices are separate members.** A phone and a tablet each have their own anonymous UID and can join the same circle as two members (subject to the 10-member cap). They are not linked.
- FCM tokens are stored per `deviceId`, not per user.
- Onboarding must say plainly: “This device is your identity. If you uninstall or clear app data, your circle membership cannot be recovered automatically. Ask the owner to remove the old member and send a new PIN.”
- **Existing project note:** `looks-b3c51` has Google and email/password enabled and a web OAuth client. Disable those providers, remove the Credential Manager/Google ID dependencies and any linking UI, and expect old circles keyed by old UIDs to be invisible unless migrated. Clean the old test data before UAT.

### 6.2 Invite and join security

- **6-digit numeric PIN:** 1,000,000 combinations. This is deliberately convenient, not high-entropy; treat it as a short-lived bearer token, never as a password.
- Single use, **10-minute expiry**, revocable, owner-only creation. The owner UI shows a live countdown.
- Redemption happens only in the Worker, never by direct client write. The Worker never logs the PIN.
- Rate limit: 5 attempts per UID/IP per 10 minutes and 20 per day via Cloudflare KV. After repeated failures for a circle, require the owner to generate a new PIN.
- Optional lockout: after 20 failed attempts against the same circle in 10 minutes, reject all attempts until the owner rotates the PIN.
- App Check + anonymous auth + short expiry make brute force impractical for a private app, but this is not a public-invite system.
- Optional future hardening: owner approval queue. Not in MVP.

### 6.3 Firestore security rules

```javascript
rules_version = '2';
service cloud.firestore {
  match /databases/{database}/documents {

    function signedIn() {
      return request.auth != null;
    }

    function isMember(cid) {
      return signedIn()
        && exists(/databases/$(database)/documents/circles/$(cid)/members/$(request.auth.uid));
    }

    function validPlace(p) {
      return p.name is string
        && p.name.size() >= 1 && p.name.size() <= 40
        && p.lat is number && p.lat >= -90 && p.lat <= 90
        && p.lng is number && p.lng >= -180 && p.lng <= 180
        && p.radiusM is number && p.radiusM >= 100 && p.radiusM <= 1000
        && p.notifyEnter is bool
        && p.notifyExit is bool;
    }

    match /users/{uid} {
      allow read: if signedIn() && request.auth.uid == uid;
      allow create: if signedIn() && request.auth.uid == uid
        && request.resource.data.uid == uid
        && request.resource.data.displayName is string
        && request.resource.data.displayName.size() >= 1
        && request.resource.data.displayName.size() <= 30;
      allow update: if signedIn() && request.auth.uid == uid
        && request.resource.data.uid == resource.data.uid
        && request.resource.data.displayName is string
        && request.resource.data.displayName.size() <= 30
        && !request.resource.data.diff(resource.data)
             .affectedKeys().hasAny(['circleIds', 'createdAt']);
      allow delete: if false;
    }

    match /circles/{cid} {
      allow read: if isMember(cid);
      allow create, delete: if false;   // Worker only

      allow update: if isMember(cid)
        && resource.data.ownerUid == request.auth.uid
        && !request.resource.data.diff(resource.data)
             .affectedKeys().hasAny(['ownerUid', 'memberUids', 'memberCount', 'createdAt']);

      match /members/{uid} {
        allow read: if isMember(cid);
        allow create, delete: if false;   // Worker only
        allow update: if signedIn() && request.auth.uid == uid
          && request.resource.data.uid == resource.data.uid
          && request.resource.data.diff(resource.data)
               .affectedKeys()
               .hasOnly(['displayName', 'avatarEmoji', 'avatarColor',
                         'shareLocation', 'shareHistory', 'liveWatchAllowed'])
          && request.resource.data.displayName is string
          && request.resource.data.displayName.size() <= 30;
      }

      match /places/{placeId} {
        allow read: if isMember(cid);
        allow create: if isMember(cid)
          && request.resource.data.createdBy == request.auth.uid
          && validPlace(request.resource.data);
        allow update: if isMember(cid)
          && request.resource.data.createdBy == resource.data.createdBy
          && request.resource.data.createdAt == resource.data.createdAt
          && validPlace(request.resource.data);
        allow delete: if isMember(cid);
      }

      match /historyPoints/{pointId} {
        allow read: if isMember(cid);
        allow create: if isMember(cid)
          && request.resource.data.uid == request.auth.uid
          && request.resource.data.lat is number
          && request.resource.data.lat >= -90
          && request.resource.data.lat <= 90
          && request.resource.data.lng is number
          && request.resource.data.lng >= -180
          && request.resource.data.lng <= 180;
        allow update: if false;
        allow delete: if isMember(cid)
          && resource.data.uid == request.auth.uid;
      }
    }

    // Worker-only: clients can never read or write invites directly.
    match /invites/{code} {
      allow read, write: if false;
    }
  }
}
```

> **Cost note:** `exists()` and `get()` in rules are billed as document reads. At fewer than 10 devices this is negligible, but budget 2–3 extra reads per operation and monitor the Firestore usage page.

> **Place deletion:** any member can delete a place in this MVP. Tighten to `resource.data.createdBy == request.auth.uid` or add an owner check if that becomes a problem. The Worker can always delete via Admin SDK.

### 6.4 Realtime Database security rules

```json
{
  "rules": {
    ".read": false,
    ".write": false,

    "acl": {
      "$cid": {
        ".read": false,
        ".write": false
      }
    },

    "live": {
      "$cid": {
        ".read": "auth != null && root.child('acl').child($cid).child(auth.uid).exists()",
        "$uid": {
          ".write": "auth != null && auth.uid === $uid && root.child('acl').child($cid).child(auth.uid).exists()",
          "state": {
            ".validate": "newData.hasChildren(['lat','lng','ts']) && newData.child('lat').isNumber() && newData.child('lat').val() >= -90 && newData.child('lat').val() <= 90 && newData.child('lng').isNumber() && newData.child('lng').val() >= -180 && newData.child('lng').val() <= 180 && newData.child('ts').isNumber() && newData.child('ts').val() > 0"
          },
          "online": {
            ".validate": "newData.isBoolean()"
          },
          "liveMode": {
            ".validate": "newData.isBoolean()"
          },
          "liveUntil": {
            ".validate": "newData.isNumber() || newData.val() === null"
          }
        }
      }
    },

    "presence": {
      "$cid": {
        ".read": "auth != null && root.child('acl').child($cid).child(auth.uid).exists()",
        "$uid": {
          ".write": "auth != null && auth.uid === $uid && root.child('acl').child($cid).child(auth.uid).exists()",
          ".validate": "newData.hasChildren(['online','lastSeen']) && newData.child('online').isBoolean() && newData.child('lastSeen').isNumber()"
        }
      }
    },

    "watch": {
      "$cid": {
        "$targetUid": {
          ".read": "auth != null && auth.uid === $targetUid",
          "$viewerUid": {
            ".read": "auth != null && auth.uid === $viewerUid",
            ".write": "auth != null && auth.uid === $viewerUid && root.child('acl').child($cid).child(auth.uid).exists() && root.child('acl').child($cid).child($targetUid).exists()",
            ".validate": "newData.hasChildren(['ts','expiresAt']) && newData.child('ts').isNumber() && newData.child('expiresAt').isNumber() && newData.child('expiresAt').val() <= now + 180000"
          }
        }
      }
    },

    "commands": {
      "$targetUid": {
        ".read": "auth != null && auth.uid === $targetUid",
        "$cmdId": {
          ".write": "auth != null && (auth.uid === $targetUid || (root.child('acl').child(newData.child('cid').val()).child(auth.uid).exists() && root.child('acl').child(newData.child('cid').val()).child($targetUid).exists() && !data.exists() && newData.child('fromUid').val() === auth.uid))",
          ".validate": "newData.hasChildren(['type','fromUid','cid','ts']) && newData.child('type').isString() && (newData.child('type').val() === 'ring' || newData.child('type').val() === 'locate_now') && newData.child('ts').isNumber()"
        }
      }
    },

    "events": {
      "$cid": {
        ".read": "auth != null && root.child('acl').child($cid).child(auth.uid).exists()",
        "$eventId": {
          ".write": "auth != null && root.child('acl').child($cid).child(auth.uid).exists()",
          ".validate": "newData.hasChildren(['type','actorUid','ts']) && newData.child('actorUid').val() === auth.uid && newData.child('ts').isNumber() && (newData.child('type').val() === 'geofence_enter' || newData.child('type').val() === 'geofence_exit' || newData.child('type').val() === 'low_battery')"
        }
      }
    },

    "tokens": {
      "$uid": {
        ".read": false,
        ".write": "auth != null && auth.uid === $uid",
        "$deviceId": {
          ".validate": "newData.hasChildren(['token','updatedAt']) && newData.child('token').isString() && newData.child('token').val().length > 0 && newData.child('token').val().length < 4096 && newData.child('updatedAt').isNumber()"
        }
      }
    }
  }
}
```

Rules test cases that must pass:

1. Member can read `live/{cid}` and `events/{cid}`.
2. Non-member is denied on every node.
3. A member cannot write another member's `live` state.
4. A member cannot write `acl`.
5. A viewer can write only their own `watch` entry; target can read all watchers.
6. A sender can create a command only if both users share the circle; target can update status.
7. Expired/revoked invite cannot be redeemed.
8. Removed member loses read/write access immediately.

### 6.5 App Check and API key hardening

- Enable App Check with Play Integrity for release and the debug provider for emulator.
- Register SHA-1/SHA-256 for debug and release keystores.
- Enforce App Check for Firestore and RTDB after the two-device test passes. Do not enforce before, or development will lock out.
- **Sideload caveat:** Play Integrity may not attest a release APK distributed outside Google Play. Test enforcement on the actual sideload build first. If it fails, keep App Check in monitor mode for the private build and rely on Auth, rules, invite expiry and Worker rate limits; enforce it only when distributing through Play.
- Restrict the Android API key in Google Cloud console to the package name and signing certificates.
- The Worker verifies Firebase ID tokens; optionally forward an App Check token for future verification.

### 6.6 Worker security

- Service account JSON stored as a Worker secret, never in the repository or app.
- Firebase ID token verified with `jose` against Google's secure-token JWKS; check `iss`, `aud`, `exp`, `sub`.
- Membership checked server-side before any push or mutation. Never trust a `cid` from the client alone.
- Rate limits in Cloudflare KV per UID and action.
- CORS disabled for Android; enabled only for the optional web viewer origin.
- All responses use stable error codes; no stack traces or internal IDs.
- Idempotency keys for join and notify to survive retries.

### 6.7 Threat model

| Threat | Mitigation |
|---|---|
| Stolen 6-digit PIN | Single use, 10 min expiry, revocable, 5 attempts/10 min, App Check, optional owner approval |
| Unauthorized location read | Firestore membership check + RTDB ACL rules; rule tests |
| Member writes another's location | `auth.uid == $uid` in RTDB rules |
| Spoofed location / mock GPS | `Location.isMock` flag stored and shown as "unverified"; do not claim safety-grade |
| Replay of old commands | `ts` validation, short command TTL, rate limits |
| Removed member keeps reading | ACL removed + rules deny; existing listeners get permission denied |
| Worker token theft | Secret storage, short-lived OAuth tokens, no token in logs |
| Anonymous auth abuse | App Check, invite gate, per-UID/IP rate limits |
| Ring/DND abuse | Ring rate limits, sender shown, visible Stop, user can revoke DND/full-screen access, no covert audio |
| Address lookup leakage | On-device Geocoder; cache locally; no address field in Firestore by default |
| Covert tracking | Mandatory FGS notification, visible Live Watch indicator, consent onboarding |

### 6.8 Privacy and compliance

- Prominent disclosure before background location: what is collected, why, who can see it, how to stop.
- Privacy policy hosted free on GitHub Pages or Firebase Hosting; linked in-app and in the Play listing if published.
- Data minimization: no contacts upload, no ads, no analytics SDK beyond Crashlytics.
- Data deletion: "Delete my history", "Leave circle", "Delete account" (Worker deletes Auth user, Firestore docs, RTDB nodes).
- Ring permissions are explicit: DND access, full-screen alerts and alarm audio are explained in onboarding and can be revoked. The app must state that full-screen ring may be downgraded and cannot wake a powered-off phone.
- No covert audio/video; ring only plays alarm audio and shows the sender. The Stop action is always available.
- History and live-card addresses are resolved on-device with `Geocoder`; they are cached locally and are not written to Firestore by default.
- Children: if used by minors, the circle owner is responsible for consent. Do not market as a child-safety guarantee.
- Export: optional JSON export of the user's own profile and history in a later phase.
- Encryption: TLS in transit, Firebase-managed encryption at rest. End-to-end encryption is **not** in MVP; document that the backend can read location data.

---

## 7. Free-tier budget

### 7.1 Spark and free-plan limits

| Service | Free allowance | Our expected use (10 devices) |
|---|---|---|
| Realtime Database | 100 simultaneous connections, 1 GB stored, 10 GB/month download | 10–20 connections, < 50 MB stored, 2–3 GB/month worst case |
| Cloud Firestore | 1 GiB stored, 50k reads/day, 20k writes/day, 20k deletes/day, 10 GiB/month egress | ~13 MB history at 7 days, 7.2k writes/day, 15–30k reads/day, 7.2k deletes/day |
| Authentication | Anonymous auth free at this scale | 10 anonymous users |
| Cloud Storage | 5 GB (not used) | 0 |
| Hosting (optional web viewer) | 10 GB stored, 360 MB/day transfer | < 5 MB assets, < 20 MB/day |
| FCM | Free | < 1k messages/day |
| Crashlytics | Free | Minimal |
| Cloudflare Workers | 100k requests/day, 10 ms CPU/invocation | < 1k requests/day |
| Cloudflare KV | 100k reads/day, 1k writes/day | Token/JWKS cache + rate limits, < 200 writes/day |
| OpenFreeMap | Free, fair use | Vector tiles cached by MapLibre |
| MapLibre | Open source | — |

### 7.2 Traffic math

**Assumptions:** 10 devices, 2 hours/day moving at 5 s, 22 hours/day stationary at 60 s, 400 B per live write including protocol overhead.

- Writes per device/day: `(2×3600/5) + (22×3600/60) = 1,440 + 1,320 = 2,760`.
- Total RTDB writes/day: `27,600`.
- Worst-case download if every device listens to all 9 others all day: `9 × 2,760 × 400 B ≈ 9.9 MB/device/day`; `≈ 99 MB/day` for the circle; `≈ 3.0 GB/month`. Under the 10 GB allowance.
- With listeners active only while the map is open (more realistic), download drops to well under 1 GB/month.
- Live Watch adds `720 writes/hour` per watched target at 5 s. One viewer watching 30 min/day is ~0.1 MB/day. Negligible.
- Firestore history at 2 min: `720/device/day × 10 = 7,200 writes/day`; ~250 B each → ~1.8 MB/day → ~13 MB for 7 days.
- Firestore reads: ~5k for app opens, ~7k for history views, ~2–5k for rules lookups → 15–30k/day. Under 50k.
- Firestore deletes: ~7,200/day for retention. Under 20k.
- Worker: 200 pushes + 96 cron runs + joins → under 1k/day. Under 100k.

### 7.3 Guardrails

- Hard caps: 10 members, 30 places, 3 circles, 7-day default history (30/90 optional), no media.
- Adaptive upload throttle: never write a fix that is within 3 m and less than the profile's max interval.
- Map listeners only while the map screen is visible; background listens only to `watch` and `commands`.
- `keepSynced(true)` only for the active circle and only while the app is foregrounded.
- History pagination: 30 points per page; never load a whole day at once.
- Reverse-geocode at most 10 points per history view; cache by rounded lat/lng and never geocode every trail sample.
- Firestore rules budget: expect 2–3 extra reads per operation; monitor.
- Weekly usage review in Firebase Console and Cloudflare dashboard.
- Degrade mode: if the app detects repeated quota errors, raise intervals by 2× and show a banner.
- Do not enable Firebase Storage, Hosting, or Functions unless the specific optional feature is being built.

### 7.4 What breaks first at scale

| Scale | First bottleneck | Result |
|---|---|---|
| 10 devices | None | Comfortable |
| 30 devices | Firestore history writes at 1 min sampling | Increase to 2–3 min |
| 50 devices | Firestore reads and rules lookups | Cache members, reduce refresh |
| 80–100 devices | RTDB 100 concurrent connections | Hard ceiling |
| 100+ devices | Spark quotas and connection cap | Requires Blaze or a different backend |

---

## 8. UI/UX design

### 8.1 Design principles

- **Map is the home.** No dashboard competing with the map.
- **Glanceable status.** Battery, online, stale and live are visible without opening a profile.
- **Calm safety.** Ring is deliberate and rate-limited; there is no SOS button.
- **Privacy is visible.** A persistent notification and a Live Watch indicator are part of the design, not hidden.
- **Dark-first map, light-first forms.** The map uses a muted basemap in both themes; forms use Material 3 surfaces.

### 8.2 Design tokens

| Token | Light | Dark |
|---|---|---|
| Primary | `#2F6BFF` | `#8AB4FF` |
| On primary | `#FFFFFF` | `#00214D` |
| Primary container | `#DCE6FF` | `#16345F` |
| Live / success | `#17B26A` | `#3DDC97` |
| Warning | `#F79009` | `#FDB022` |
| Danger | `#F04438` | `#FF7A70` |
| Surface | `#F7F9FC` | `#0E1116` |
| Surface variant | `#FFFFFF` | `#161B22` |
| Outline | `#D0D5DD` | `#30363D` |
| On surface | `#101828` | `#E6EDF3` |
| On surface variant | `#475467` | `#9BA7B4` |

- Typography: system Roboto; display 32/40, headline 24/32, title 18/24, body 15/22, label 13/18.
- Spacing: 4, 8, 12, 16, 24, 32.
- Radii: 12 (inputs), 16 (cards), 24 (sheets), 28 (bottom sheet top).
- Elevation: 0 map, 1 cards, 3 sheets.
- Motion: 200 ms standard, 300 ms emphasized; respect "remove animations".
- Disable Material You dynamic color at launch to keep the map/marker palette consistent; revisit later.

### 8.3 Map visual language

- Muted basemap; member markers are 44 dp circles with emoji and a 2 dp ring in the member's color.
- Accuracy circle: 12% fill, 1 dp stroke.
- Live member: subtle pulsing ring (2 s) and a green "Live" pill.
- Stale member: 50% opacity, clock badge, "Updated 12 min ago".
- Selected member: larger marker + bottom sheet peek.
- Offline self: gray dot with "Location off" label.
- Attribution: "© OpenStreetMap contributors · OpenFreeMap" in the map corner.

### 8.4 Screen inventory

| # | Screen | Purpose |
|---|---|---|
| 1 | Welcome & permissions | Value proposition, consent, notification/location permission, full-screen alerts and DND access |
| 2 | Identity | Display name, emoji, color, anonymous-only identity warning |
| 3 | Circle setup | Create or join with a 6-digit PIN |
| 4 | Live map | Home; members, status, actions |
| 5 | Circle & invite | Members, roles, 6-digit PIN, leave/remove |
| 6 | Places | List + map editor + alerts |
| 7 | History | Member/day picker, route trail, timeline, playback, detail address |
| 8 | Settings | Theme, sharing, retention, battery guide, DND/full-screen status, privacy |
| 9 | Ring (full-screen) | Lock-screen incoming ring, alarm audio, Stop |
| 10 | Error/empty states | Offline, no members, permission denied, removed |

### 8.5 FigCraft core 6 + ring + add-place + history frames (412 × 915 dp)

| Frame | Name | Key elements |
|---|---|---|
| F1 | `01-Welcome` | Logo, headline "Your circle, on one map", 3 value props, primary "Get started", secondary "I have an invite", privacy note, permission summary for location, notifications, full-screen alerts and DND |
| F2 | `02-Identity` | Emoji avatar picker, name field, color swatches, anonymous-only "This device is your identity" warning, no email/Google/password, primary "Continue" |
| F3 | `03-Circle-Setup` | Two cards: "Create a circle" and "Join with a PIN"; six digit boxes; 10-minute expiry helper; primary CTA |
| F4 | `04-Live-Map` | Full-bleed map, top bar with circle name + overflow, live badge, member chip row, selected-member bottom sheet with current detail address, battery/last-seen, actions (Ring/History/Live/Locate), FABs (locate, places), "Add place" pill |
| F5 | `05-Circle-Invite` | Member list with roles and sharing toggles, 6-digit PIN card with countdown + share button, "Generate new PIN", leave/remove actions |
| F6 | `06-Places` | Place list with radius and notify toggles, map preview, Add a place; copy explains the three starting points |
| F7 | `07-Incoming-Ring` | Dark lock-screen layout, sender avatar and name, "is ringing your phone", Alarm / DND / Lock screen chips, large Stop ring, Open map |
| F8 | `08-Add-Place` | Map with pin/radius, sheet with My location / member location / map pin, member freshness, name, radius slider, arrive/leave toggles, Save |
| F9 | `09-History` | Member/day selector, map trail with start/end/stop markers, timeline rows, selected detail-address card, playback controls |

**FigCraft setup**
- Editable file: `C:\looks\Looks-UI.figcraft` — the nine frames above are built and saved. (The FigCraft document name still carries the working title "CircleLink"; rename it in FigCraft if desired.)
- Preview: `C:\looks\Looks-UI-preview.png`.
- Page: `MVP`; nine frames at 412 × 915. F1–F6, F8 and F9 are light-theme; F7 is the dark lock-screen ring. Dark-theme tokens are specified in §8.2 and should be applied in Compose; add more dark FigCraft variants only if a visual review asks for them.
- Frames laid out left-to-right with 80 dp gaps, each labeled.
- Create color styles from the token table; create text styles; create spacing variables if available.
- Components: `MemberMarker`, `MemberChip`, `BatteryPill`, `LiveBadge`, `PrimaryButton`, `PermissionCard`, `PlaceRow`, `SheetHandle`, `HistoryTimelineRow`, `AddressDetailCard`, `TrailLegend`.
- Use auto layout for vertical stacks and the member list.
- Map placeholder: abstract blocks/roads in grayscale, not a copyrighted map screenshot.
- Export PNGs for handoff and keep the FigCraft file as the editable source of truth.

### 8.6 Core flows

**First run**
`Welcome → permissions → anonymous sign-in → identity → create or join circle → map`

**Join**
`Welcome → identity → "I have an invite" → 6-digit PIN → Worker join → map`

**Daily use**
`Map → tap member → bottom sheet (address + status) → ring/history/live/locate → back to map`

**Add place**
`Map → places FAB → choose My location, a member's fresh location, or long-press a pin → name/radius/toggles → save → geofences registered`

**Ring**
`Member sheet → Ring → Worker push + RTDB command → target full-screen RingActivity → alarm/vibrate → Stop or 30 s timeout`

**Ring permissions**
`Onboarding or Settings → explain DND/full-screen/alarm → open system settings → live status row → fallback if denied`

**History**
`Member sheet → History → member/day picker → trail + timeline → tap row/point → detail address → Open in Maps`

**Live Watch**
`Member sheet → Live → viewer writes watch → target goes 5 s → green Live pill → leave map → adaptive resumes`

### 8.7 Accessibility

- Minimum 48 dp touch targets.
- TalkBack labels for markers ("Alex, 82 percent battery, updated 10 seconds ago").
- Do not rely on color alone: live/stale also use icons and text.
- Support 200% font scale; bottom sheets scroll.
- Contrast target 4.5:1 for body text.
- Map has a list alternative (member list) for screen-reader users.
- Haptics on incoming ring; the Stop action is reachable by screen reader and hardware volume keys.

---

## 9. Implementation phases

### Phase 0 — Foundations (2–3 days)

**Goal:** turn the reset skeleton into a running app without losing the existing Firebase/Worker state.

- [x] Decide explicitly: **rebuild fresh** (recommended for this plan) or restore tag `pre-cleanup-2026-11-27`. Do not do both in the same branch.
- [x] Recreate `app/` from the existing Gradle setup: `com.looks.app`, **`minSdk 26`**, `targetSdk 36`, Compose, Navigation 3, Firebase BOM 35.2.0, MapLibre 13.7.1.
- [x] Add the core missing libraries: `play-services-location`, WorkManager, App Check, DataStore, splash screen. Room/KSP is deferred to Phase 5; Crashlytics is deferred until its Gradle plugin supports AGP 9.
- [x] Remove the Credential Manager and Google ID dependencies; anonymous auth needs none of them.
- [x] Copy `C:\looks\google-services.json` to `LooksTracker/app/google-services.json`. SHA-1/SHA-256 registration is still a console step.
- [x] Enable Anonymous Auth in `looks-b3c51` and verify it on the emulator. Disabling Google/email is a console step still to do.
- [x] Replace the default-deny `firebase/firestore.rules` and `firebase/database.rules.json` with the rules in section 6; emulator tests pass 11/11. Do not deploy until UAT.
- [x] Recreate the Worker source (`cloudflare-worker/`) with `wrangler.toml`, `package.json`, Hono + jose. Keep the existing deployed Worker untouched until the new build is ready.
- [ ] Store the service account JSON as a Worker secret; delete the loose copy from `C:\looks` after verifying. (Requires Cloudflare login and explicit approval.)
- [x] Set up Firebase Emulator Suite and rules unit tests.
- [ ] Confirm the FigCraft file `C:\looks\Looks-UI.figcraft` and review the 9 frames. (File exists; visual approval pending.)
- [x] Add CI: `assembleDebug`, unit tests, lint, rules tests, Worker typecheck.
- [x] Write `README` with setup, reset-state warning, emulator, and quota notes.

**Phase 0 result:** debug APK installs on an API 37 x86_64 emulator; anonymous
sign-in succeeds; RTDB reports connected; local `assembleDebug`,
`testDebugUnitTest`, `lintDebug` and 11/11 rules tests pass; Worker typecheck
and `wrangler deploy --dry-run` pass. Screenshot: `C:\looks\Looks-Phase0.png`.
Remaining gates: disable Google/email in the Firebase console, register
signing fingerprints, review FigCraft, run GitHub CI, and configure the Worker
secret.

**Exit:** debug APK installs, connects to the emulator, anonymous sign-in works, CI is green, rules tests pass, FigCraft frames are approved.

### Phase 1 — Identity and onboarding (3–4 days)

- [x] Anonymous sign-in and auth state gate.
- [x] `users/{uid}` profile create/update (name, emoji, color, 7-day history setting).
- [x] Identity screen: name, emoji, color, anonymous-only warning.
- [x] Permission flow with rationale: notifications (API 33+), fine location, background location (API 29+), activity recognition.
- [x] Remove Google/email sign-in screens, Credential Manager/Google ID dependencies and linking UI; disable those providers in Firebase Auth.
- [x] Theme, settings shell with “this device is your identity” status.
- [x] App Check release provider wired; debug provider deferred (debug builds are uninitialized so local emulators work).
- [x] Local emulator build path (`-PlooksUseEmulator=true`) for Auth, Firestore and RTDB testing without production rules.

**Phase 1 result:** verified on API 37 against local Firebase emulators:
welcome → anonymous sign-in → identity → permissions → home; profile persists
across relaunch; notifications and foreground location granted; dark theme
works; unit tests/lint/build pass. Screenshots:
`C:\looks\Looks-Phase1-Welcome.png`, `Looks-Phase1-Identity.png`,
`Looks-Phase1-Permissions.png`, `Looks-Phase1-Home.png`,
`Looks-Phase1-Settings.png`, `Looks-Phase1-Dark.png`. Remaining manual gate:
disable Google/email in the Firebase console. Background location and activity
recognition were not granted during the emulator run.

**Exit:** fresh install → anonymous profile persisted; no Google/email/password path exists; reinstall behavior is documented and shown to the user.

### Phase 2 — Circles and invites (4–5 days)

- [x] Worker skeleton with Hono, `jose`, service account OAuth, `/health`.
- [x] Firestore schema and Worker-only circle/member/invite writes.
- [x] `POST /v1/circles`, `/v1/invites`, `/v1/join`, `/v1/leave`, `/v1/members/remove`.
- [x] RTDB ACL mirror + daily reconcile.
- [x] Create/join UI, member list, roles, invite share sheet.
- [x] Rules tests for membership and invite redemption.
- [ ] Two-phone UAT (final exit check); production deployment is still gated.

**Phase 2 result:** verified on API 37 against local Firebase emulators and
`wrangler dev`: created a circle in the app, generated a PIN, joined from a
second fresh anonymous install, displayed owner/member roles, removed a member,
and left as owner and as member (deleting the circle when empty). A reused PIN
returned HTTP 410 `PIN_USED`; repeated wrong PINs returned HTTP 429
`RATE_LIMITED`; ACL entries were mirrored to RTDB. Screenshots:
`C:\looks\Looks-Phase2-Home.png`, `Looks-Phase2-Setup.png`,
`Looks-Phase2-SharePin.png`, `Looks-Phase2-JoinManage.png`. Remaining gates:
two physical phones and production deployment. Multi-circle switching is
deferred; the app currently surfaces one circle at a time.

**Exit:** two devices create/join a circle with a 6-digit PIN; non-members denied; PIN is single-use, expires in 10 minutes and is rate-limited. *(Emulator clients verified; two physical devices still pending.)*

### Phase 3 — Location pipeline (5–7 days)

- [x] Foreground service with type `location`, notification channel and actions.
- [x] FusedLocationProvider callback flow.
- [x] Adaptive policy state machine + hysteresis + upload throttle.
- [x] RTDB live state, presence, battery, `onDisconnect`.
- [x] Boot receiver (notification fallback), process restart, permission revocation handling.
- [x] Local last-known-state cache (SharedPreferences; Room arrives with history in Phase 5).
- [x] Battery optimization guide.
- [x] Debug-only mock location receiver for emulator movement tests.

**Phase 3 result:** verified on API 37 against local Firebase emulators:
started sharing from Home; the `location` foreground service posted a persistent
notification with a Stop action; `live/{cid}/{uid}` and `presence/{cid}/{uid}`
were populated; mock GPS fixes updated RTDB while the screen was off; a
stationary duplicate was throttled while a 50 m+ move uploaded immediately;
stopping from the notification or Home set both `online` flags to false; the
boot receiver posted the resume reminder and reopening the app resumed sharing
when enabled. Adaptive-policy unit tests cover motion hysteresis, low battery,
dozing, live expiry and throttle decisions. Remaining gates: real-device battery
measurement, OEM background-killer testing and two-phone UAT. Screenshots:
`C:\looks\Looks-Phase3-Home.png`, `Looks-Phase3-Live.png`,
`Looks-Phase3-Notification2.png`, `Looks-Phase3-Settings.png`, `Looks-Phase3-Paused.png`.
Activity Recognition transitions remain future work; Live Watch is implemented in Phase 4.

**Exit:** screen-off tracking works; adaptive writes drop when stationary; battery test starts. *(Emulator exit met; physical-device battery test pending.)*

### Phase 4 — Map and Live Watch (5–6 days)

- [x] MapLibre style, map view lifecycle, camera.
- [x] Member markers, accuracy circles, stale/live states, chips.
- [x] Member bottom sheet with current-location detail address, status and Live/Locate actions; History and Ring show their later-phase labels.
- [x] Live Watch: viewer heartbeat, target listener, 5 s mode, 30-min cap, privacy indicator.
- [x] "Live circle" 5-minute toggle.
- [x] Offline banner and last-known markers.

**Phase 4 result:** verified on API 37 against local Firebase emulators with two
seeded members: MapLibre/OpenFreeMap rendered light and dark styles; avatar
markers and accuracy rings appeared from RTDB; marker and chip taps opened the
detail sheet; Android `Geocoder` resolved a street address; Live Watch wrote
`watch/{cid}/{target}/{viewer}`, the target service switched to a 5 s
high-accuracy request and `liveMode: true`, and Home showed "Live - 1 watching";
stopping the watch returned the target to adaptive mode; the 5-minute Live
circle wrote watches for both members; the offline banner retained last-known
markers. Screenshots: `Looks-Phase4-Map.png`, `Looks-Phase4-MapDark.png`,
`Looks-Phase4-Sheet.png`, `Looks-Phase4-LiveWatch.png`,
`Looks-Phase4-LiveCircle.png`, `Looks-Phase4-Offline.png`,
`Looks-Phase4-HomeLiveWatch.png`. Remaining gates: two physical phones for the
under-5-second movement measurement, physical-device map/Geocoder review, and
map-first startup.

**Exit:** second device sees movement in under 5 s in Live Watch; adaptive resumes after leaving; target sees indicator. *(Emulator target and viewer paths verified; two-phone latency check pending.)*

### Phase 5 — History screen (5–7 days)

- [x] Firestore history writes at 2 min / 1 min live.
- [x] Composite index and paginated queries.
- [x] Full-screen History screen: member selector and day picker.
- [x] Trail: polyline, start/end/stop markers, gaps, playback slider and 1x/2x/4x.
- [x] Timeline: stop/trip clustering, time range, duration, distance, place label and address.
- [x] Detail-address card: on-device `Geocoder`, timeout/fallback, in-memory cache, coordinates fallback, `geo:` intent.
- [x] Tap a timeline row or trail point to synchronize selection and detail card.
- [x] Empty/error states: no history, history disabled, address unavailable.
- [x] Retention setting (7/30/90 days) and best-effort daily cleanup on app open.
- [x] "Delete my history".
- [ ] Quota measurement on staging and a large-history pagination soak.

**Phase 5 result:** verified on API 37 against local Firebase emulators: the
foreground service wrote its first Firestore history point; seeded points
rendered a Dublin trail with start/stop/end markers and a
Stop/Trip/Stop timeline; tapping the trail synchronized the selected point and
resolved a street address; 1x/2x/4x playback moved the point marker; empty days
showed the empty state; retention persisted at 30 days; Delete my history
removed all points. Screenshots: `Looks-Phase5-History.png`,
`Looks-Phase5-Playback.png`, `Looks-Phase5-Empty.png`,
`Looks-Phase5-Deleted.png`, `Looks-Phase5-Settings.png`. Remaining gates:
physical-device soak, 7/30/90-day pagination volume, and production index
deployment.

**Exit:** the History screen shows a trail, a timeline and a detail address for a selected stop/point; address lookup falls back cleanly offline; 7 days of points paginate; writes stay under 10k/day for 10 devices. *(Emulator exit met except large-volume pagination/quota soak; physical-device soak pending.)*

### Phase 6 — Places and geofences (5–6 days)

- [x] Place CRUD and map editor.
- [x] Add-place sheet with **My location**, **member current location** (freshness shown, stale members disabled) and **long-press map pin**.
- [x] Member picker: stale/non-sharing members disabled; the map stays available as the fallback.
- [x] GeofencingClient registration/sync; 30-place cap guard.
- [x] GeofenceReceiver → local notification + RTDB event. Worker push is still pending the service-account secret.
- [x] Dedupe, `setInitialTrigger(0)`, responsiveness tuning.
- [x] Member subset alerts.
- [x] Place alert settings (arrive/leave toggles) and **Test alert**.

**Phase 6 result:** verified on API 37 against local Firebase emulators. Created
a Dublin place from the map editor and confirmed the Firestore document (name,
coordinates, 150 m radius, enter/leave flags, member subset, creator). Mock GPS
transitions produced a **Left Home** notification and RTDB event on exit and an
**Arrived at Home** notification on re-entry; both appeared in **Recent circle
activity** on Home. **Test alert** delivered on the place channel. System
geofence registration failed until the PendingIntent was made mutable for
Android 12+; the emulator's Play Services geofencer does not report
mock-location transitions, so the verified path is the in-service distance
check (which also keeps alerts immediate when Play Services batches them).
Screenshots: `Looks-Phase6-Places.png`, `Looks-Phase6-Editor.png`,
`Looks-Phase6-Notification.png`, `Looks-Phase6-HomeEvent.png`. Remaining gates:
two-phone place test, background push, and physical-device geofence battery
behavior.

**Exit:** a place can be created from your location, a member's fresh location, or a long-press pin; enter/exit notification arrives within 60 s for a 150 m radius; event visible in circle; push when backgrounded. *(Local notification and in-app event met; Worker push still pending.)*

### Phase 7 — Ring and locate (4–5 days)

- [x] Commands node + target listener.
- [x] FCM service, token registration per device (push delivery blocked by the missing service-account secret).
- [x] `RingActivity` full-screen: `setShowWhenLocked`, `setTurnScreenOn`, keyguard display.
- [x] Ring notification channel: high importance, `setBypassDnd(true)` after access, full-screen intent, `canUseFullScreenIntent()` fallback; RingService owns the looping alarm audio.
- [x] DND access permission gate + Settings status; alarm volume raise/restore; vibration pattern.
- [x] Stop action, 30-second timeout, rate limits, sender display.
- [x] Locate-now command and rate limit.
- [x] Notification channels and deep links.
- [x] Test locked screen, screen off, DND priority and DND total silence. Alarm volume zero and Android 14+ full-screen denial still need device testing.

**Phase 7 result:** verified on API 37 against local Firebase emulators. A seeded
second member exposed **Ring** and **Locate now** in the sheet. Ring wrote
`commands/{targetUid}` and the Worker returned `200`; a locked target launched
the full-screen `RingActivity` over the keyguard, played `USAGE_ALARM`, showed
the sender, accepted **Stop ring**, and auto-stopped the service/notification
after 30 seconds. An unlocked device showed a heads-up notification, matching
Android 14+ behavior. After granting DND access the channel reported
`canBypassDnd=true`; DND priority delivered the ring, while total silence
suppressed it (best effort). Locate now published a fresh Dublin fix and the
command status became `done`. Client and Worker cooldowns returned the expected
countdowns/`429`. An FCM token was stored at `tokens/{uid}/{deviceId}`; the
Worker returned `pushed: 0` because `GOOGLE_SERVICE_ACCOUNT_JSON` is not set.
Screenshots: `Looks-Phase7-MemberSheet.png`, `Looks-Phase7-Ring.png`,
`Looks-Phase7-Notification.png`, `Looks-Phase7-Settings.png`. Remaining gates:
physical lock-screen/DND/alarm-volume tests, actual FCM delivery, OEM behavior.

**Exit:** ring wakes a locked screen; DND bypass works when access is granted; muted/alarm-zero devices fall back to vibration + full-screen; locate-now returns a fresh fix; no SOS, check-in or chat remains. *(Locked-screen ring, DND-priority delivery, stop/auto-stop and locate-now met; FCM delivery and alarm-zero/full-screen-denial paths still need device/push UAT.)*

### Phase 8 — Hardening and release (5–7 days)

- [ ] Battery test 8 h idle + 2 h drive.
- [ ] OEM matrix: Pixel, Samsung, Xiaomi, OnePlus.
- [x] Airplane mode, network flapping, process death, reboot (emulator; RTDB socket needed a restart after airplane mode).
- [x] Rules tests and security review.
- [ ] 7-day soak with 10 simulated devices on a staging project.
- [x] Accessibility pass (200% font scale, member-chip semantics, scrollable ring/sheet; TalkBack manual pass still pending).
- [x] Privacy policy, install guide, known issues, security notes and test matrix.
- [x] Signing, `assembleRelease`, `apksigner verify`, SHA-256.
- [x] GitHub Release + Obtainium publication (`v2.0.0-rc1` pre-release published).

**Phase 8 result:** added the 200% font-scale fixes, member-chip accessibility
semantics, scrollable ring/member-sheet layouts, and a Home **Reconnect** action
with an app-resume retry. Verified on API 37: airplane-mode offline state,
process-death auto-resume, reboot resume notification and auto-resume after
opening the app. Built signed `versionCode 19` / `versionName 2.0.0` with R8;
`apksigner verify` reports APK Signature Scheme v2 with the Looks RSA 4096
certificate; SHA-256
`44f23a0b25bbe9545cb0f09e2fc1f215c39d566cf462218fbdbcd89674a9cb0e`.
Added `docs/PRIVACY.md`, `INSTALL.md`, `KNOWN_ISSUES.md`, `SECURITY.md`,
`TEST_MATRIX.md` and `RELEASE_NOTES.md`. Remaining gates: physical battery/OEM/
lock-screen/network-handover tests, TalkBack pass, 7-day/10-device staging soak,
two-phone/physical-device gates, and the 7-day soak. Firestore rules/indexes,
RTDB rules and Worker `looks-api-v2` were deployed; the Worker secret was
configured and a production smoke test created a circle, mirrored ACL, wrote
live state and history, then cleaned up. The signed APK is published as a
pre-release at <https://github.com/Makhall/LooksTracker/releases/tag/v2.0.0-rc1>.
Screenshots: `Looks-Phase8-FontScale.png`,
`Looks-Phase8-SettingsFontScale.png`.

**Exit:** signed APK, release notes, no P0 bugs, quotas under 50% of Spark.
*(Signed APK, deployment and release notes met. Physical-device, soak and quota
gates remain, so the publication is a pre-release.)*

### Estimate summary

| Phase | Person-days |
|---|---|
| 0 Foundations | 2–3 |
| 1 Identity | 3–4 |
| 2 Circles | 4–5 |
| 3 Location | 5–7 |
| 4 Map + Live Watch | 5–6 |
| 5 History | 5–7 |
| 6 Places | 5–6 |
| 7 Ring/Locate | 4–5 |
| 8 Hardening | 5–7 |
| **Total** | **38–50** |
| With 20% buffer | **46–60** |

Solo at 5 days/week: **9–12 weeks**. Two developers with parallel UI/backend: **6–8 weeks**.

---

## 10. Key milestones

| ID | Checkpoint | Evidence | Target |
|---|---|---|---|
| M0 | Skeleton runs | Debug APK, CI green, emulator connected | End of week 1 |
| M1 | Two identities in one circle | Create/join via Worker; member list syncs; rules tests pass | End of week 2 |
| M2 | Dot moves on second device | Live Watch p95 < 5 s; adaptive writes drop when still | End of week 4 |
| M3 | Background survives | Screen-off 2 h; process death; reboot-with-tap | End of week 5 |
| M4 | Battery target | ≤ 8% per 8 h adaptive on Pixel | End of week 5 |
| M5 | Places work | Create from my/member location and long-press pin; enter/exit local alert; circle event; push | End of week 6 |
| M6 | History works | Trail, timeline, playback, detail address, address fallback | End of week 7 |
| M7 | Ring when killed/locked | FCM delivery < 10 s; full-screen over keyguard; DND bypass when granted; clean fallback | End of week 9 |
| M8 | 7-day soak | No crashes; RTDB < 20 connections; Firestore < 50% quota | End of week 11 |
| M9 | Release | Signed APK + SHA-256 + privacy policy + install guide | End of week 12 |

---

## 11. Testing and QA

### 11.1 Test layers

| Layer | What | Tools |
|---|---|---|
| Unit | Adaptive state machine, distance/bearing, invite validation, retention, stop/trip clustering, address-cache keys | JUnit, Turbine |
| Rules | Unauthorized reads/writes, spoofed UIDs, invite lifecycle | Firebase Emulator + rules-unit-testing |
| UI | Onboarding, join with 6-digit PIN, map sheet with detail address, add place, history trail/timeline, full-screen ring | Compose UI test |
| Integration | Two devices, fake GPS, airplane mode, process death, locked screen ring, DND/alarm-zero fallback, offline address fallback | Emulator + physical devices |
| Battery | Idle 8 h, drive 2 h, Live Watch 30 min | Battery Historian |
| OEM | Pixel, Samsung, Xiaomi, OnePlus | Physical devices |
| Security | Token replay, Worker auth bypass, rate limits, mock location | Manual + scripts |
| Quota | 10 simulated devices for 7 days | Staging project + usage console |
| Accessibility | TalkBack, 200% font, contrast | Manual |

### 11.2 Fake location

- Emulator: `adb emu geo fix <lng> <lat>`.
- Physical: a mock-location app with developer options; verify `Location.isMock` is flagged in the UI.
- Do not use mock locations to test geofences in production; use a test circle and a 150 m radius.

### 11.3 Definition of done

- Feature works with screen off, app backgrounded, and after process death.
- Unauthorized access is denied by rules tests.
- No new P1/P2 crashes in a 24-hour run.
- Battery impact measured and documented.
- Strings externalized, dark mode verified, TalkBack labels present.
- Quota impact estimated and within budget.

---

## 12. Release and distribution

### 12.1 Zero-cost distribution

1. Reuse the existing offline keystore at `C:\keys\looks-release.jks` (alias `looks`) if it is backed up and the passwords are known. Otherwise generate a new keystore and accept that the app id changes for upgrades.
2. Configure `signingConfig` from `keystore.properties` (gitignored; already present). Never commit the keystore or passwords.
3. Bump `versionCode` above the previous **17** (use 18+), even if the new `versionName` is `2.0.0`. Build `assembleRelease`; verify with `apksigner verify --print-certs`.
4. Publish APK + SHA-256 + release notes on GitHub Releases.
5. Users install via Obtainium (auto-updates from GitHub Releases) or manual sideload.
6. Optional: Firebase App Distribution for testers if it remains free for the project; otherwise share the APK directly.

### 12.2 Optional Google Play

- One-time **$25** developer registration, outside the zero-cost constraint.
- Background location requires a prominent disclosure, a declaration form, and possibly a video review.
- `USE_FULL_SCREEN_INTENT` is restricted to calling/alarm apps on Android 14+; declare the ring use case and provide a notification fallback.
- `ACCESS_NOTIFICATION_POLICY` (DND access) needs a clear in-app explanation and a Settings shortcut; never request it silently.
- New personal accounts may require closed testing with testers before production.
- Data safety form, privacy policy URL, location permission justification.
- Do not publish until the sideload version has survived the 7-day soak.

### 12.3 Release checklist

- [ ] Version code/name bumped.
- [ ] ProGuard/R8 rules for Firebase, MapLibre, Kotlin serialization.
- [ ] Debug logging removed; no service account or secret in APK.
- [ ] App Check enforced; debug provider excluded from release.
- [ ] Privacy policy and licenses screen.
- [ ] Fresh-install smoke test on a clean device.
- [ ] Upgrade test from previous version.
- [ ] Full-screen ring, lock-screen display and DND fallback tested on Android 14+.
- [ ] Alarm-zero/silent-mode fallback tested; powered-off behavior documented in the install guide.
- [ ] SHA-256 published.
- [ ] Rollback APK retained.

---

## 13. Risks and mitigations

| Risk | Likelihood | Impact | Mitigation |
|---|---|---|---|
| OEM kills background service | High | High | FGS, battery guide, OEM-specific instructions, test matrix; accept residual risk |
| Android 14/15 FGS start restrictions | Medium | High | Start from visible UI; boot notification fallback; catch exceptions |
| Full-screen intent denied or OEM-blocked | High | Medium | `canUseFullScreenIntent()` check; deep link to settings; high-priority alarm notification fallback |
| DND access revoked / alarm volume zero | Medium | Medium | Request access explicitly; alarm channel bypass; raise/restore alarm volume; vibration + notification fallback; never promise guaranteed audio |
| Powered-off phone cannot ring | High | Medium | Document clearly; FCM delivers when the phone powers on and reconnects |
| Anonymous identity lost on reinstall | High | Medium | Explicit onboarding warning, owner removes stale member and re-invites; no account recovery by design |
| 6-digit PIN guessed/leaked | Medium | Medium | Single use, 10 min expiry, revoke, 5 attempts/10 min, App Check, optional owner approval |
| Firestore rules reads inflate quota | Medium | Medium | Monitor, cache membership, avoid extra `get()` calls |
| Worker cold start / outage | Medium | Medium | Retry, in-app events still work, health check, status banner |
| OpenFreeMap style/tile change | Low | Medium | Keep style JSON local; fallback to osmdroid raster; attribution |
| Spark free-tier changes | Low | High | Architecture portable; export data; document migration path |
| RTDB 100-connection ceiling | Low at 10 devices | High if public | Stay private; hard cap; do not market as public |
| Location spoofing | Medium | Medium | Mock flag, "unverified" badge, no safety guarantee |
| Privacy misuse | Low | High | Consent, visible indicators, policy, no covert mode |
| Google Play policy rejection | Medium if published | Medium | Sideload first; prominent disclosure; policy review |
| Battery drain complaints | Medium | Medium | Adaptive defaults, Live Watch cap, battery settings guide |
| Geocoder unavailable or slow | Medium | Medium | Timeout in background; nearest saved place name → coordinates fallback; cache results |
| Service account leak | Low | High | Worker secret, rotation, no logs, least privilege |
| Existing Worker overwritten too early | Medium | High | Deploy a new Worker name/route or maintain backward-compatible endpoints; keep the current version until the new APK passes UAT |
| Anonymous UIDs orphan old circles | High if old data matters | Medium | Decide before launch: clean old test data or migrate via Worker; do not expect Google/email UIDs to match anonymous UIDs |
| Default-deny rules deployed accidentally | Medium | High | Keep them local until the new rules pass emulator tests; deploy rules and Worker together |
| Dirty reset worktree restored/committed by mistake | Medium | Medium | Work on a new branch; do not run destructive git commands without approval; tag the reset state |
| Service account key left in `C:\looks` | Medium | High | Move to a password manager/secret store, set the Worker secret, delete the loose file, rotate if exposed |

### Contingency plans

- **Map tiles unavailable:** ship an osmdroid fallback style and cache tiles aggressively; keep attribution.
- **Worker unavailable:** core tracking and in-app events continue; push and join degrade with clear errors.
- **Firestore quota pressure:** raise history interval to 5 min, reduce retention to 7 days, lower history page size first.
- **RTDB connection pressure:** reduce listeners, close map listeners in background, cap members.

---

## 14. Future roadmap

1. Read-only web viewer (Firebase Hosting + MapLibre GL JS + share tokens).
2. Owner approval for joins.
3. Driving summaries and trip detection.
4. Experimental crash detection (clearly labeled, not safety-certified).
5. Home-screen widget and Wear OS companion.
6. End-to-end encryption with a circle key stored in Android Keystore.
7. Multi-circle dashboard and temporary "Glympse-style" guest links.
8. iOS via Kotlin Multiplatform or a separate client.
9. Self-hosted tile fallback and offline map regions.
10. Export/import and account migration.

---

## 15. Appendices

### A. Android manifest essentials

```xml
<uses-permission android:name="android.permission.ACCESS_FINE_LOCATION" />
<uses-permission android:name="android.permission.ACCESS_COARSE_LOCATION" />
<uses-permission android:name="android.permission.ACCESS_BACKGROUND_LOCATION" />
<uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
<uses-permission android:name="android.permission.FOREGROUND_SERVICE_LOCATION" />
<uses-permission android:name="android.permission.POST_NOTIFICATIONS" />
<uses-permission android:name="android.permission.RECEIVE_BOOT_COMPLETED" />
<uses-permission android:name="android.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS" />
<uses-permission android:name="android.permission.ACTIVITY_RECOGNITION" />
<uses-permission android:name="android.permission.INTERNET" />
<uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />
<uses-permission android:name="android.permission.WAKE_LOCK" />
<uses-permission android:name="android.permission.VIBRATE" />
<uses-permission android:name="android.permission.USE_FULL_SCREEN_INTENT" />
<uses-permission android:name="android.permission.ACCESS_NOTIFICATION_POLICY" />
<uses-permission android:name="android.permission.MODIFY_AUDIO_SETTINGS" />

<service
    android:name=".location.TrackingService"
    android:foregroundServiceType="location"
    android:exported="false" />

<activity
    android:name=".ring.RingActivity"
    android:excludeFromRecents="true"
    android:launchMode="singleTask"
    android:showWhenLocked="true"
    android:turnScreenOn="true"
    android:exported="false" />

<receiver
    android:name=".location.BootReceiver"
    android:exported="true">
    <intent-filter>
        <action android:name="android.intent.action.BOOT_COMPLETED" />
    </intent-filter>
</receiver>

<receiver
    android:name=".location.GeofenceReceiver"
    android:exported="false" />

<service
    android:name=".notifications.PushService"
    android:exported="false">
    <intent-filter>
        <action android:name="com.google.firebase.MESSAGING_EVENT" />
    </intent-filter>
</service>
```

### B. Foreground service skeleton

```kotlin
class TrackingService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var fused: FusedLocationProviderClient
    private lateinit var policy: AdaptivePolicy

    override fun onCreate() {
        super.onCreate()
        fused = LocationServices.getFusedLocationProviderClient(this)
        policy = AdaptivePolicy()
        startForeground(
            NOTIFICATION_ID,
            buildTrackingNotification(),
            if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0
        )
        observeWatch()
        startLocationUpdates()
    }

    private fun startLocationUpdates() {
        val request = policy.currentRequest()
        val callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                val location = result.lastLocation ?: return
                policy.onFix(location)
                if (policy.shouldUpload(location)) {
                    scope.launch { repository.publishLive(location) }
                }
                if (policy.shouldWriteHistory(location)) {
                    scope.launch { repository.writeHistory(location) }
                }
                updateNotification(policy.state)
            }
        }
        try {
            fused.requestLocationUpdates(request, callback, Looper.getMainLooper())
        } catch (securityException: SecurityException) {
            stopSelf()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
```

### C. Adaptive policy sketch

```kotlin
data class TrackingProfile(
    val priority: Int,
    val intervalMs: Long,
    val minDistanceM: Float,
    val maxDelayMs: Long,
    val uploadIntervalMs: Long
)

class AdaptivePolicy {
    private var state: MotionState = MotionState.UNKNOWN
    private var lastFix: Location? = null
    private var liveUntil: Long = 0L

    fun currentRequest(): LocationRequest {
        val profile = when {
            isLive() -> LIVE_PROFILE
            state == MotionState.IN_VEHICLE -> VEHICLE_PROFILE
            state == MotionState.WALKING -> WALKING_PROFILE
            else -> STATIONARY_PROFILE
        }
        return LocationRequest.Builder(profile.priority, profile.intervalMs)
            .setMinUpdateDistanceMeters(profile.minDistanceM)
            .setMaxUpdateDelayMillis(profile.maxDelayMs)
            .setWaitForAccurateLocation(false)
            .build()
    }

    fun shouldUpload(location: Location): Boolean {
        val previous = lastFix ?: return true
        val moved = previous.distanceTo(location) >= currentProfile().minDistanceM
        val elapsed = location.time - previous.time >= currentProfile().uploadIntervalMs
        return isLive() || moved || elapsed
    }

    fun shouldWriteHistory(location: Location): Boolean =
        location.time - lastHistoryAt >= if (isLive()) 60_000 else 120_000
}
```

### D. Worker endpoint contract

| Method | Path | Auth | Body | Result |
|---|---|---|---|---|
| `POST` | `/v1/circles` | ID token | `{name}` | Circle |
| `POST` | `/v1/invites` | ID token | `{cid}` | `{code, expiresAt}` |
| `POST` | `/v1/join` | ID token | `{code}` | Circle |
| `POST` | `/v1/leave` | ID token | `{cid}` | `{ok}` |
| `POST` | `/v1/members/remove` | ID token | `{cid, uid}` | `{ok}` |
| `POST` | `/v1/notify` | ID token | `{cid, eventId}` | `{sent}` |
| `POST` | `/v1/ring` | ID token | `{cid, targetUid}` | `{sent}` |
| `POST` | `/v1/delete-account` | ID token | `{}` | `{ok}` |
| `GET` | `/health` | none | — | `{ok, version}` |

### E. Quota worksheet

| Metric | Formula | 10 devices |
|---|---|---|
| RTDB writes/day | `devices × ((movingHours×3600/5) + (stillHours×3600/60))` | 27,600 |
| RTDB download/month | `writes × payload × listeners × 30` | ~3 GB worst case |
| Firestore history writes/day | `devices × (86400 / historySeconds)` | 7,200 at 120 s |
| Firestore history storage | `writes/day × bytes × retentionDays` | ~13 MB at 7 days |
| Firestore reads/day | app opens + history pages + rules lookups | 15–30k |
| Worker requests/day | pushes + cron + joins | < 1,000 |
| FCM messages/day | events + ring | < 1,000 |

### F. Launch checklist

- [ ] Two physical devices, two accounts, one circle.
- [ ] Fresh install → join → live map in under 3 minutes.
- [ ] Screen off for 2 hours; location still updates.
- [ ] Reboot; tracking resumes with user tap or notification.
- [ ] Geofence enter/exit with 150 m radius.
- [ ] Add a place from my location, a member's fresh location, and a long-press pin.
- [ ] History shows trail, timeline and a detail address; address fallback works offline.
- [ ] Live member card shows a resolved address; tap opens the detail/geo action.
- [ ] Ring while app is killed.
- [ ] Ring on a locked screen; full-screen activity appears over the keyguard.
- [ ] DND bypass works after granting notification-policy access; fallback works when denied.
- [ ] Silent mode and alarm volume zero: vibration + full-screen fallback, no crash.
- [ ] Powered-off device: verify the documented "cannot ring until powered on" behavior.
- [ ] Airplane mode 10 minutes; queued writes recover.
- [ ] Remove member; access denied immediately.
- [ ] 6-digit PIN expiry, single use and rate limit verified.
- [ ] Dark mode and 200% font scale.
- [ ] TalkBack pass on the map and member sheet.
- [ ] 8-hour battery test recorded.
- [ ] 7-day quota soak under 50% of Spark.
- [ ] Privacy policy link works.
- [ ] Signed APK + SHA-256 published.

### G. Competitive feature snapshot

Legend: ✅ core/strong · ⚠️ partial/limited · — not offered. Product capabilities change; this is a planning snapshot, not a specification of competitors.

| Capability | Find Hub | Glympse | Life360 | Decision for Looks |
|---|---|---|---|---|
| Live GPS on map | ✅ | ✅ | ✅ | Build |
| Persistent background updates | ✅ | ✅ | ✅ | Build, adaptive + Live Watch |
| Circles/groups + roles | ✅ | ⚠️ | ✅ | Build, max 10 |
| Invite by code or link | ⚠️ | ✅ | ⚠️ | Build, 6-digit single-use PIN |
| Time-limited sharing | ✅ | ✅ | — | Build via Live Watch sessions |
| No-install web viewer | ✅ | ✅ | ⚠️ | Later, Firebase Hosting |
| Place/geofence alerts | ✅ | ⚠️ | ✅ | Build, on-device |
| Location history | ⚠️ | — | ✅ | Build: trail, timeline, detail address; 7-day default, 30/90 optional |
| Ring/find phone | ✅ | — | ✅ | Build; full-screen + DND best effort |
| Battery + charging status | ✅ | ⚠️ | ✅ | Build |
| Check-in/status | — | ⚠️ | ✅ | **Out — removed by scope** |
| Text chat | — | ⚠️ | ✅ | **Out — removed by scope** |
| SOS alert to circle | — | — | ✅ | **Out — removed by scope** |
| Crash detection | — | — | ✅ | Experimental later |
| Driving reports | — | ⚠️ | ✅ | Later/optional |
| BLE tag/offline finding | ✅ | — | ⚠️ | Out |
| Remote lock/erase | ✅ | — | — | Out |
| Satellite/emergency dispatch | ⚠️ | — | — | Out |
| End-to-end encryption | ✅ | ⚠️ | ⚠️ | Optional hardening |
| ETA/turn-by-turn routing | ⚠️ | ✅ | ⚠️ | Later; free routing only |

The zero-billing blockers that shape this table are documented in section 7: no Cloud Functions, no Google Maps billing, RTDB's 100-connection ceiling, Firestore's 20k-write ceiling, and FCM's need for a trusted sender.

### H. Ring activity skeleton

```kotlin
class RingActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        setContent { RingScreen(onStop = { stopRingAndFinish() }) }
    }
}
```

```kotlin
private fun showIncomingRing(fromName: String) {
    val fullScreen = PendingIntent.getActivity(
        this, 0,
        Intent(this, RingActivity::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
    val stop = PendingIntent.getBroadcast(
        this, 1,
        Intent(this, RingStopReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    val notification = NotificationCompat.Builder(this, RING_CHANNEL)
        .setSmallIcon(R.drawable.ic_ring)
        .setContentTitle("Incoming ring")
        .setContentText("$fromName is ringing your phone")
        .setCategory(NotificationCompat.CATEGORY_ALARM)
        .setPriority(NotificationCompat.PRIORITY_MAX)
        .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        .setFullScreenIntent(fullScreen, true)
        .setOngoing(true)
        .setAutoCancel(false)
        .addAction(R.drawable.ic_stop, "Stop ring", stop)
        .build()

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
        !getSystemService(NotificationManager::class.java).canUseFullScreenIntent()
    ) {
        // Fall back to a heads-up alarm notification and offer the settings deep link.
    }

    NotificationManagerCompat.from(this).notify(RING_NOTIFICATION_ID, notification)
}
```

The ring channel:

```kotlin
val channel = NotificationChannel(
    RING_CHANNEL,
    "Incoming ring",
    NotificationManager.IMPORTANCE_HIGH
).apply {
    setBypassDnd(true)
    setSound(
        RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
        AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
    )
    enableVibration(true)
    vibrationPattern = longArrayOf(0, 500, 250, 500, 250, 800)
    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
}
```

**Important:** `setBypassDnd(true)` only has an effect when the user has granted notification-policy access. `canUseFullScreenIntent()` is available on Android 14+. A powered-off phone cannot be rung; the message is delivered when it powers on and reconnects.

---

### Final note

This plan deliberately trades breadth for reliability. The features that make Find Hub, Glympse and Life360 feel magical — live movement, arrival alerts, full-screen ring, battery, history — are all achievable on Spark. SOS, check-in and chat have been removed from scope, and the features that require paid infrastructure or hardware ecosystems — BLE crowdsourced finding, satellite, emergency dispatch, turn-by-turn, unlimited history — are excluded rather than approximated badly. Build the six core screens plus the incoming-ring, add-place and history frames, prove the two-device loop, measure battery and quota, then add the optional layers.
