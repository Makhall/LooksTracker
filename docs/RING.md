# Remote ring (P7)

## Ring permission

- Ringing is enabled by circle membership; there is no per-user or per-circle
  ring toggle.
- Android 14+ requires the system **Full-screen alerts** permission for the
  ring activity to wake and show over the lock screen. The blocking permission
  gate requires it; Settings shows its status.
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
- `RingActivity` calls `setShowWhenLocked(true)` and `setTurnScreenOn(true)`,
  so a granted Full-screen alerts permission wakes the display over the lock
  screen.
- It writes `commandAcks/{targetUid}/{commandId}`:
  `{ fromUid, state, atMs }` with `ringing`, `stopped`, `timed_out` or
  `expired`.

## Rules

- `commands` recipient-only read, client-write denied.
- `commandAcks` target-write; caller read via the command's `fromUid`.
- `ringCooldowns` client-inaccessible.
- Full-screen alerts uses the Android 14+ app permission; no per-user ring flag.

## 1.4.0 lock-screen UAT (2026-11-26)

| Check | Result |
|---|---|
| Full-screen alerts permission | Android 16 reported `Allowed` |
| Screen locked, FCM ring | RingActivity resumed and woke the display |
| Lock-screen result | Full-screen "INCOMING RING" with Stop ring/Open map |
| Timeout | Ring stopped automatically after 20 s |

## Known limitations

- Auto-ring relies on high-priority FCM; force-stopped apps and OEM background
  restrictions can prevent delivery, and the fallback is a notification.
- Full-screen alerts can be revoked; some OEMs may still downgrade to a
  notification. The app cannot override that.
- Ringtone respects device volume/DND policy; no bypass is attempted.
- No dedicated in-app ring history screen yet; notifications and RTDB only.
