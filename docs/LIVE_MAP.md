# Live map and foreground tracking (P4)

## Data path

```
LocationManager (GPS 10 s / network 30 s)
        -> TrackingService (foreground, type=location)
        -> /live/{circleId}/{uid}  (RTDB, direct from phone)
        -> authorized members' listeners
        -> MapLibre markers + member cards
```

Sharing is **off by default**. The user enables it per circle from the map
screen. The preference lives in `/sharePrefs/{circleId}/{uid}`.

## RTDB rules (deployed)

- `access/{circleId}/{uid}` - clients cannot read or write; Worker-only mirror.
- `sharePrefs/{circleId}/{uid}` - owner only; requires an `access` record.
- `live/{circleId}/{uid}`:
  - read by a circle member only while the subject's `liveEnabled` is true and
    `expiresAtMs` is `0` or in the future (server time `now`);
  - the subject can always read their own node;
  - write only by the subject, with an `access` record and sharing enabled;
  - deletes are allowed so stopping can remove the node;
  - schema validation for lat/lng/accuracy/battery/motion/updatedAtMs/seq.
- `presence/{circleId}/{uid}` - own write with `onDisconnect`, member read.

All other paths remain denied.

## Foreground service

`tracking/TrackingService.kt`

- Started only from a visible UI action (`startForegroundService`), never from
  a push or another user.
- Persistent, low-importance notification with a **Stop** action.
- `START_NOT_STICKY`: the OS does not silently restart tracking.
- Filters fixes: accuracy <= 250 m, age <= 120 s, 4 s publish throttle.
- Publishes `lat`, `lng`, `accuracyM`, `speedMps`, `batteryPct`, `charging`,
  `motion`, `updatedAtMs`, `seq`.
- On stop: removes `/live` for active circles, sets presence offline, removes
  the notification.
- Active circles are recomputed from Firestore `circleIndex` + RTDB
  `sharePrefs`; enabling/disabling one circle refreshes the set.

`updatedAtMs` is device time in P4; server-time freshness is a later hardening
item.

## Map

- MapLibre Native `13.7.1` with OpenFreeMap vector styles: Liberty in light
  theme and Dark in dark theme. No API key, billing account, or paid tiles.
- Members are drawn as GeoJSON points (blue = you, green = others) with
  meter-accurate accuracy fills generated as 64-point polygons.
- Member cards show freshness, accuracy, battery, charging and motion. The map
  card has no Ring action; Ring is in Member detail.
- "Not sharing a location" is shown when a member has no readable live node.
- Wide attribution text is hidden; MapLibre's ⓘ control keeps OpenFreeMap/OpenStreetMap credits.
- A denied read (member not sharing) retries every 20 s so a member who starts
  sharing appears without reopening the screen.

## P4 two-phone UAT (2026-11-25)

| Step | Result |
|---|---|
| A opens `FamilyUAT` map | OSM tiles render, world view before fix |
| A enables sharing | persistent notification, service `isForeground=true` |
| A live payload in RTDB | lat/lng/accuracy 13 m/battery/motion present |
| B joins circle, opens map, shares | both members visible on both phones |
| A sees B | updated 22 s ago, accuracy 100 m |
| B sees A | updated 21 s ago, accuracy 100 m |
| A disables sharing | B shows A "Not sharing a location" immediately |
| A re-enables | B sees A again after the 20 s retry |
| Sharing resume after app restart | opening the map restarts the service when prefs are on |

Screenshots: `map-a2.png`, `map-b1.png` (local UAT artifacts, not committed).

## Known limitations / next milestone (P5)

- Adaptive cadence, power save and viewer boost are implemented; see
  `BACKGROUND.md`.
- No history recording, route replay, or temporary sharing expiry UI.
- OpenFreeMap public tiles are free with attribution but have no SLA; keep the style replaceable and monitor availability.
- Screen-off behavior is tested as a short smoke run; a full battery evaluation
  remains open.
- Listener retry for non-sharing members is every 20 s (quota trade-off).
- Device clock is trusted for freshness; `serverUpdatedAtMs` is recorded for
  auditing only.


