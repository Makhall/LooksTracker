# Looks privacy policy (private family use)

Looks is a private, consent-based location-sharing app for a small family
circle. It is **not** an emergency service or a guaranteed tracking system.

## Data collected

- Account: email, display name, photo URL (if Google), sign-in providers.
- Device: FCM token, device label, notification/ring preferences.
- Location: live coordinates, accuracy, speed, motion, battery state.
- History (opt-in): sampled GPS points for up to 7 days.
- Places: names, coordinates, radius, alert settings.
- Events: arrivals/departures, SOS, acknowledgements, ring commands.

## Why

To show consenting circle members each other's approximate location, send
arrival/departure alerts, and support SOS/ring within the circle.

## Who can see it

Only signed-in members of the same circle, and only while the owner's sharing
settings allow it. Live location reads require the server-side access mirror
and an unexpired share. History requires the owner's visibility toggle.
Strangers, non-members and former members are denied by security rules.

## Retention

- Live location is overwritten; it is removed when sharing stops.
- History: 7 days, then pruned; the owner can delete a day at any time.
- Events and commands: 7-day expiry.
- Account/profile data remains until deleted by the owner.

## Controls

- Sharing is off by default.
- Stop or pause sharing at any time; temporary shares expire server-side.
- History recording and visibility are independent opt-ins.
- Leave a circle, remove members, sign out, or delete history.
- Notifications show while tracking is active.

## Third parties

- Google Firebase (Auth, Firestore, RTDB, FCM) â€” Spark plan, no billing.
- Cloudflare Workers Free â€” event relay and FCM sender.
- OpenFreeMap vector tiles (OpenMapTiles/OpenStreetMap data) - map display; standard tile and font requests include device IP.

No ads, analytics SDKs, data selling, or public discovery.

## Security

HTTPS only; Firebase ID tokens verified server-side; default-deny rules; no
location in push payloads; service credentials held as Worker secrets.

## Limitations

Best-effort delivery. Do not rely on Looks for emergencies. Call local emergency
services. A powered-off or force-stopped phone cannot be tracked or rung.

## Contact

The project owner controls the Firebase project and the Cloudflare Worker.

