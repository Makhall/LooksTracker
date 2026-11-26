# History, replay and temporary sharing (P8)

## History storage

`/history/{circleId}/{uid}/{yyyyMMdd}/{sampleId}`:

```json
{ "lat": -6.16, "lng": 106.77, "accuracyM": 20, "updatedAtMs": 1795660000000 }
```

- Owner-only writes, and only while `sharePrefs.historyRecordEnabled` is true.
- Members may read a user's day only while `historyVisible` is true; the owner
  can always read their own.
- Samples are written by the tracking service every 60 s or 75 m, with a 30 s
  minimum, so a normal day stays near 1,440 points.
- Retention: 7 daily partitions. On the first sample of a new day the service
  deletes the partition from 7 days ago (best effort).
- Day keys use the device's local timezone (`yyyyMMdd`).

## Temporary sharing

- `sharePrefs.expiresAtMs` is enforced by the **live read rule using server
  `now`**, so expiry works even if the owner's phone is offline.
- Sharing options dialog: **15 min**, **1 hour**, **Stop**; the map header shows
  "Temporary share until HH:mm".
- The tracking service checks expiries every 5 s and stops when all shares have
  expired.
- History visibility is a durable toggle, independent of the live expiry.

## History UI

- Circle detail -> **History**.
- Member chips (you + members), 7 day chips, sample count and GPS-trace distance.
- MapLibre polyline split at gaps over 5 minutes; green start, red end; fit to
  bounds.
- **Delete day** for your own history with confirmation.
- Clearly labelled as a straight-line GPS trace, not road distance.

## P8 UAT (2026-11-26)

| Check | Result |
|---|---|
| Temporary 15 min share | prefs `expiresAtMs` set; header `Temporary share until 09:56` |
| Recording | 3 real samples, 60 s apart |
| Replay | seeded route + real points -> **14 samples / 0.74 km**, polyline rendered |
| Delete day | UI 0 samples; RTDB day empty |
| Server expiry | B read A live **200 -> 401** after `expiresAtMs` moved into the past |
| Owner offline | expiry test did not require A to publish |
| Cleanup | live off, history toggles on, live/presence removed |

The screenshot route includes 10 synthetic samples seeded for the demo plus the
real recorded points; production routes are GPS-only.

## Known limitations

- History records only while live sharing is on (the tracking service runs for
  live circles).
- Member history requires the owner to enable visibility; there is no request
  flow.
- Delete is per day and self-only; no delete-all or export yet.
- Pruning is best effort: one old partition per new day.
- No hard 1,500-sample cap; the 30 s minimum bounds normal usage.
- Polyline is not simplified; very large days may render slowly.
- No road snapping or routing; distance is straight-line.
