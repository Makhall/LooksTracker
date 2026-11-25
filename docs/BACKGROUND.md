# Background and adaptive stability (P5)

## Cadence policy

| Mode | Requested interval | Trigger |
|---|---:|---|
| Boost | 5 s | a valid viewer session for the circle, capped at 2 min continuous |
| Moving | 10 s | 2 consecutive moving fixes (speed >= 0.8 m/s or >= 30 m step) |
| Still | 30 s | 3 consecutive still fixes, or 2 min without movement |
| Power save | 60 s | battery <= 14% while unplugged, or thermal status >= SEVERE |

Intervals are requests to the OS, not guarantees. The service re-registers
`LocationManager` only when the interval changes.

## Viewer sessions

- The map screen writes `/viewerSessions/{circleId}/{viewerUid}` with a 2-minute
  expiry, refreshes it every 60 s, and removes it on dispose.
- The tracker ignores its own session and boosts while any other valid session
  exists.
- Continuous boost is capped at 2 minutes; after that it reverts to 10/30 s
  until all viewer sessions disappear.
- Sessions are member-readable and self-writable under the RTDB rules.

## Battery and thermal

- `EXTRA_PLUGGED` is the reliable charging signal (`EXTRA_STATUS` can stay
  stale after `dumpsys battery unplug`).
- `PowerManager.currentThermalStatus` at SEVERE or worse forces power save.
- `degraded` and `cadenceSec` are published with each fix so viewers see it.

## Connection handling

- `.info/connected` gates publishing. While offline, no stale payloads are
  queued; the notification says "No network - updates paused".
- On reconnect, the last fix is published only if it is at most 120 s old.
- Presence keeps using `onDisconnect`; the service refreshes presence after
  reconnect.

## Status reporting

`TrackingState.status` drives the map header and notification text:

- `Live (10 s)` / `Live (30 s)`
- `Live boost (5 s)`
- `Power save (60 s)`
- `Location is off - not updating`
- `No network - updates paused`
- `Location permission removed`
- `Location sharing off`

## P5 UAT (2026-11-25)

| Check | Result |
|---|---|
| Stationary cadence | logcat `mode=STILL interval=30000`, header `Live (30 s)` |
| Publish | `published seq=1 acc=11.6 circles=1` |
| Low battery 10% unplugged | logcat `degraded=true battery=10 charging=false`, `POWER_SAVE 60 s`, header `Power save (60 s)` |
| Battery reset | `degraded=false`, back to `Live (30 s)` |
| Location off (`location_mode 0`) | header `Location is off - not updating` |
| Location restored | back to `Live (30 s)` |
| Manual viewer session | logcat `boost=true`, `BOOST 5000`, header `Live boost (5 s)` |
| Viewer session removed | `boost=false`, back to `STILL 30000` |
| Screen-off run (8 min) | seq 5 -> 21, 30 s while still, 10 s while moving, service survived |
| Notification Stop | service stopped, pref false, `/live` removed, UI shows off |
| App viewer session | B opening the map boosted A (`boost=true`, `BOOST 5000`); Back reverted |
| Disable cleanup | `/live` removed for both users when sharing turned off |
| App viewer session removed | `boost=false`, back to `STILL 30000` |

## Bugs found and fixed during P5

1. The notification Stop left `liveEnabled=true`; the service now clears the
   preference and awaits cleanup before stopping.
2. Disabling the pref before the service recomputed its active circles left
   `/live` behind. `refreshActiveCircles` now reconciles removed circles and
   deletes their live/presence nodes.
3. Battery charging used `EXTRA_STATUS`, which stays stale after
   `dumpsys battery unplug`. Switched to `EXTRA_PLUGGED`.
4. Boost/power-save state is published so viewers see power-save mode.

## Known limitations

- The screen-off run is an 8-minute smoke test, not the full 15/30/60-minute
  battery evaluation the plan asks for.
- Boost cap resets only after every viewer session disappears.
- Tracking does not auto-start after a reboot or app process death; opening the
  map with sharing enabled resumes it (user-visible).
- OEM autostart/battery settings are not changed automatically; Xiaomi behavior
  must be documented per device.
- No history recording, route replay, or temporary-share expiry yet.
