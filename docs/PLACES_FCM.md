# Places, geofences and FCM (P6)

## FCM gate (passed)

- Android registers `users/{uid}/devices/{androidId}` with the FCM token,
  device label, platform, notification opt-in (rules already allow self).
- `LooksMessagingService` handles token refresh and data messages.
- Worker endpoint `POST /v1/notifications/test` sends a high-priority data
  message to the caller's devices through FCM HTTP v1.
- OAuth scope now includes `https://www.googleapis.com/auth/firebase.messaging`.

Evidence (2026-11-26):

```
B devices: 1  token cF_8nykg... label 22120RN86G optIn true
test push: 200 {"sent":1,"total":1}
notification: "Looks test" / "Push notifications are working."
```

## Places

- Worker `POST /v1/circles/{id}/places` (any member) creates or updates a place.
- Validation: name 1-40, radius 50-1000 m, dwell 0-300 s, lat/lng bounds.
- Firestore `circles/{id}/places/{placeId}`: name, lat, lng, radiusM,
  alertOnEnter, alertOnExit, dwellSeconds, ownerUid, createdAt, updatedAt.
- Members read places through the existing circle rules; clients cannot write.
- Map UI: **Add place** opens an interactive vector map. The center pin and
  radius polygon can be moved by long-pressing the map, or set from a member's
  current location. The form has a name, radius slider and forced alerts. Places
  render as orange radius polygons.

## Local geofence evaluator

`tracking/GeofenceEvaluator.kt` (pure Kotlin, unit tested):

- 25 m (or 25% of radius) hysteresis band.
- Enter: 2 consecutive inside fixes and the dwell time satisfied.
- Exit: 2 consecutive outside fixes.
- Per-place 5-minute cooldown.
- Emits a UUID event ID, capture time, coordinates and accuracy.

The tracking service refreshes places every 60 s and evaluates every accepted
fix. Geofences only run while the location service is active (sharing on).

## Event pipeline

`POST /v1/events/geofence`:

- verifies the caller is a member;
- verifies the place exists;
- rejects stale events (>10 min) and implausible coordinates vs the place;
- dedupes by `events/{circleId}/{eventId}`;
- stores an RTDB event (member-readable, client-write denied);
- sends FCM to every other opted-in member device, excluding the actor.

Evidence (2026-11-26):

```
logcat: geofence enter Home (09:00:39)
logcat: geofence exit Home  (09:05:58, after the 5-minute cooldown)
logcat: geofence enter Home (09:11:05, place restored to B's position)
RTDB events/{circle}:
  3829e1ab-... type enter, placeName Home, eventState sent
  d87376a9-... type exit,  placeName Home, eventState sent
guards: duplicate eventId -> 200 {"duplicate":true}
        far-away enter   -> 400 {"error":"implausible_event"}
two-phone push: phone A received "p2.phone.b arrived at Home"
```

The exit test moved the place center from B's location to `-6.2, 106.9`;
the local evaluator detected the two outside fixes and emitted the exit. The
place was then restored to B's position (dwell 0) and the enter pushed to
phone A through FCM.

## Known limitations

- No in-app alert history screen yet; alerts are system notifications + RTDB.
- Place editing/deleting is built; edit opens from the Circle detail places list.
- Long-press placement is implemented; a member selection captures the member's
  location at that moment and does not follow them live.
- Geofences only evaluate while the foreground tracking service is running.
- Fan-out cost is one Firestore devices read per recipient; benchmark for 10
  devices and cache tokens before release.
- No durable rate limiting beyond event dedupe and the client cooldown.
- Two-phone geofence push verified (A received the enter notification).
- Test data: the `Home` place `fc43bfc6-...` was moved and restored to B's
  position; it remains in the project for P7 testing.

