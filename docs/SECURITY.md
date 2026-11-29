# Security notes

## Reporting

This is a private project. Report a vulnerability to the operator contact
published with the release. Do not open a public issue containing a working
exploit, a PIN, a Firebase ID token, a service-account key or a user's location.

## Data and trust boundaries

- The Android client authenticates anonymously with Firebase Auth.
- Firestore holds profiles, circles/members, places and history.
- Realtime Database holds live state, presence, watch heartbeats, commands,
  events, ACL entries and FCM tokens.
- The Cloudflare Worker is the trusted mutation/push path. It verifies Firebase
  ID tokens with Google's JWKS, checks circle membership and applies rate
  limits before push.
- Firebase and Cloudflare are trusted infrastructure. The app does not provide
  end-to-end encryption; the operators of those services can process data.

## Controls in this build

- Firestore rules require circle membership for circle data. A user can create
  only their own history point and can update/delete only their own points.
- RTDB rules require an ACL entry for live/presence/events, restrict each
  member to their own live/presence node, and validate event/command types.
- The Worker is the only circle creator and member remover; clients cannot
  create circles or edit `circleIds`.
- Invite PINs are 6 digits, single use, expire in 10 minutes and are rate
  limited in the Worker. The PIN is never logged.
- Ring and locate commands require both devices to be circle members. Worker
  limits are 1 ring per 60 s / 3 per hour and 1 locate per 10 minutes.
- Release builds disable cleartext traffic; debug builds allow only the local
  emulator hosts.
- Release builds use R8/resource shrinking.
- `android:allowBackup="false"` keeps app data out of Android backups.
- Components are not exported except the launcher activity and the protected
  boot receiver.

## Known gaps

- App Check is wired for release but not enforced. A sideloaded APK may not
  pass Play Integrity; test before enabling enforcement.
- Production Firebase rules/indexes and Worker `looks-api-v2` are deployed.
  Physical-device UAT and the 7-day soak are still pending.
- The Worker service-account secret is configured, but a real background push
  delivery test is still pending.
- Command/join rate limits are in memory per Worker instance, not durable KV.
- A client can write a command directly to RTDB; Worker rate limits apply only
  to the push path. Client cooldowns are persisted locally.
- There is no server-side history retention job; cleanup is client-side.
- There is no account-deletion endpoint. Leaving a circle and deleting history
  are available.
- Debug builds include an exported mock-location receiver. It is excluded from
  release builds.
- Physical-device lock-screen, DND, alarm-volume and OEM battery behavior still
  need testing.

## Secret handling

- The release keystore is at `C:\keys\looks-release.jks`; keep an offline
  backup. `keystore.properties` is gitignored.
- `GOOGLE_SERVICE_ACCOUNT_JSON` belongs in Wrangler secrets, never in the
  repository or the APK.
- A loose admin SDK key outside the repository should be moved to a secret
  store and rotated before production.
- Never commit Firebase ID tokens, FCM tokens or a user's location to logs or
  issues.
