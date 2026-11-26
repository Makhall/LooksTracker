# SOS and remote ring (P7)

## Ring permission

- Ringing is enabled by circle membership; there is no per-user or per-circle
  ring toggle.
- Android 14+ requires the system **Full-screen alerts** permission for the
  ring activity to wake and show over the lock screen. The Permissions screen
  gates setup on it; Settings shows its status and can reopen the system page.
- DND access is still required for the alarm stream; both are best effort.

## Ring command

`POST /v1/commands/ring { circleId, targetUid }`

Worker checks:

1. caller is a member of the circle;
2. target is a member;
3. 60-second per caller-target cooldown (RTDB `ringCooldowns`).

Then it writes `commands/{targetUid}/{commandId}` with a 30-second expiry and
sends a high-priority data FCM (`type=ring`, commandId, fromUid, fromName,
expiresAtMs).

Target behaviour:

- `LooksMessagingService` tries to start `RingService` directly (high-priority
  FCM allowlist); if blocked it shows a "Ring requested" notification with a
  Ring action.
- `RingService` is a foreground `mediaPlayback` service: alarm ringtone, up to
  20 seconds, persistent notification with **Stop** and a full-screen
  `RingActivity` intent.
- `RingActivity` calls `setShowWhenLocked(true)` and `setTurnScreenOn(true)`, so
  a granted Full-screen alerts permission wakes the display over the lock screen.
- It writes `commandAcks/{targetUid}/{commandId}`:
  `{ fromUid, state, atMs }` with `ringing`, `stopped`, `timed_out` or
  `expired`.
- Ack reads are allowed for the target and for the caller via the command's
  `fromUid`; the caller sees "Ring: ringing" / "Ring: stopped".

## SOS

`POST /v1/events/sos`

- Verifies membership, 60-second per-user cooldown, event dedupe.
- Stores `events/{circleId}/{eventId}` with `type=sos`, actor, timestamp,
  7-day expiry and last coordinates (no coordinates in FCM).
- Sends a high-priority FCM to every other member device.

Recipient:

- High-importance "SOS from ..." notification with **Acknowledge** and open-app.
- Acknowledge runs `SosAckReceiver` -> `POST /v1/events/sos/ack`.
- Worker stores `sosAcks/{circleId}/{eventId}/{uid}` and sends a
  `sos_ack` FCM to the sender.
- Sender sees "p2.phone.b acknowledged your SOS".

## Rules

- `commands` recipient-only read, client-write denied.
- `commandAcks` target-write; caller read via the command's `fromUid`.
- `ringCooldowns` / `sosCooldowns` client-inaccessible.
- `sosAcks` member-read, client-write denied.
- `events` member-read, client-write denied.
- Full-screen alerts uses the Android 14+ app permission; no per-user ring flag.

## P7 UAT (2026-11-26)

| Check | Result |
|---|---|
| A rings B | `201`, `sent:1`; B RingService foreground "Ringing for p2.phone.a" |
| Ack | `commandAcks/... state=ringing`; A header "Ring: ringing" |
| B taps Stop | ack `state=stopped`; A header "Ring: stopped" |
| Timeout | ack `state=timed_out`; A header "Ring: timed_out" |
| Rapid second ring | `429 cooldown` |
| A sends SOS | `201`, `sent:1`; B "SOS from p2.phone.a" |
| B acknowledges | `sosAcks` stored; A "p2.phone.b acknowledged your SOS" |
| FCM delivery | `LooksFcm type=test` and `type=sos_ack` on A |

## 1.3.0 lock-screen ring UAT (2026-11-26)

| Check | Result |
|---|---|
| Full-screen alerts permission | Android 16 reported `Allowed`; Permissions shows 4/4 |
| Screen locked, FCM ring | RingActivity resumed and woke the display |
| Lock-screen result | Full-screen "INCOMING RING" with Stop ring/Open map |
| Timeout | Ring stops automatically after 20 s |

## Known limitations

- Auto-ring relies on high-priority FCM; force-stopped apps and OEM background
  restrictions can prevent delivery, and the fallback is a notification.
- Full-screen alerts can be revoked; some OEMs may still downgrade to a
  notification. The app cannot override that.
- Ringtone respects device volume/DND policy; no bypass is attempted.
- SOS requires a current location from the tracking service.
- No dedicated in-app SOS/ring history screen yet; notifications and RTDB only.
- Cooldowns are per caller-target (ring) and per user (SOS); not a global rate
  limiter.
- Both phones were tested with notifications granted; denial paths are not
  exhaustively covered.
