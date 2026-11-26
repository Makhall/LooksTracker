# Firebase and Cloudflare quota budget (Spark / Free)

## Hard limits used by the design

| Service | Spark / Free limit | Design response |
|---|---|---|
| RTDB connections | 100 simultaneous | family size 2-10; listeners only while map open |
| RTDB storage | 1 GB | live overwritten; history 7 days; events 7 days |
| RTDB downloads | 10 GB/month | compact live payloads, adaptive cadence, bounded history |
| Firestore storage | 1 GiB | metadata only (profiles, circles, places, devices) |
| Firestore reads | 50,000/day | no per-fix documents; cache membership/places |
| Firestore writes | 20,000/day | Worker-only writes for circles/places/events |
| Firestore deletes | 20,000/day | rare |
| Auth | Google + email/password; SMS needs billing | no phone auth |
| FCM | free transport | Worker HTTP v1 sends |
| Cloud Functions | requires Blaze | not used |
| Cloudflare Workers | 100,000 req/day, 10 ms CPU | only discrete events, invites, SOS/ring, not GPS |

## Budget estimates

- Live: 2 devices at 10 s, 24 h = 17,280 RTDB writes/day (overwritten).
- 10 devices at 10 s = 86,400/day; avoid all-device 5 s boost.
- History: 1 point/60 s/user = 1,440/day; 7 days ≈ 10k points/user.
- RTDB downloads: target below 5 GB/month; investigate above 7 GB; throttle
  listeners/boost near 8 GB.
- Worker: geofence/event/SOS/ring traffic is user-driven; far below 100k/day.
- FCM: one send per recipient per event; no per-location pushes.

## Monitoring

- Firebase console usage dashboards (weekly; daily during load tests).
- Cloudflare Workers requests/CPU; watch 1027 (quota) and 1102 (CPU).
- App-side: listener count, live cadence, history sample counts.
- If a quota is approached, reduce cadence/listeners or pause noncritical relay;
  never enable billing.

Quotas and free-plan terms can change; recheck at release time.
