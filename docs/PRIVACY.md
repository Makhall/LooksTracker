# Looks privacy policy

Last updated: 28 November 2026

Looks is a private location-sharing app for a small, invite-only circle. This
policy describes the data the app handles and the choices you have. It is a
project policy for a self-hosted/private build, not a legal opinion.

## What Looks collects

- **Anonymous identity:** a Firebase anonymous user ID, the display name,
  emoji and colour you choose, and the circles you belong to. There is no
  email, phone number, password or social login.
- **Location while sharing:** precise or approximate coordinates, accuracy,
  speed, heading, provider, mock-location flag and timestamps when you turn on
  location sharing or a member requests Locate now.
- **Device status:** battery level, charging state, network type, motion state
  and online/last-seen presence while sharing.
- **History:** sampled location points kept for 7, 30 or 90 days according to
  your setting. The default is 7 days.
- **Places:** names, coordinates, radius and alert settings you save.
- **Commands and events:** ring/locate requests, arrival/departure events and
  Live Watch heartbeats.
- **Push token:** a Firebase Cloud Messaging token tied to this installation,
  used only to deliver ring/locate and circle events.
- **Local app data:** theme, retained permissions, last-known location and
  command cooldowns on the device.

## Where it is stored

- Firebase Authentication, Cloud Firestore and Firebase Realtime Database
  (project `looks-b3c51`) store the data above.
- A Cloudflare Worker verifies circle membership and sends push messages. It
  keeps short-lived rate-limit counters in memory.
- Firebase Cloud Messaging delivers push messages to the device.
- Addresses for the map and history are resolved on the device with Android
  `Geocoder`. The platform provider may receive the coordinates to perform the
  lookup; Looks does not store the resolved address in Firebase.

## Who can see it

- Only members of your circle can read your live state, history, places and
  events. Circle membership is enforced by Firebase security rules and RTDB ACL
  entries.
- The circle owner can remove members. A removed member loses access.
- Looks does not sell data, show ads or include third-party analytics SDKs.
- Do Not Disturb access, notification permission and full-screen alert
  permission are used only for ring alerts and can be revoked in Android
  Settings.

## Retention and deletion

- Live state is overwritten as new fixes arrive; presence is marked offline.
- History is deleted automatically when it is older than the selected retention
  window. Cleanup is best effort and runs when the app opens.
- **Delete my history** removes your history points in the current circle.
- **Leave circle** removes your membership; when the last member leaves, the
  circle and its data are deleted by the Worker.
- Uninstalling or clearing app data destroys the anonymous identity. Looks
  cannot recover it; the owner must remove the stale member and issue a new
  PIN.
- There is no email/password account to delete. A full account-deletion endpoint
  is not included in this build.

## Security

- Traffic uses HTTPS/WSS. Release builds do not allow cleartext traffic.
- Firebase security rules restrict reads/writes to circle members and the
  current user.
- The Worker verifies Firebase ID tokens and checks circle membership before
  sending a push.
- No system can guarantee delivery or audio. Do Not Disturb, alarm volume,
  OEM battery policy, network loss and a powered-off phone can delay or block a
  ring. Looks shows the sender and always provides a Stop action.
- App Check is wired for release but not enforced in this build, so a sideloaded
  APK remains usable without Play Integrity attestation.

## Children

Looks is intended for a private family or friend circle. A parent or guardian
should manage a child's device and explain location sharing. The app does not
know ages and does not provide a separate child account.

## Changes and contact

This policy may change when the app changes. The current version is shown in
Settings. For a private deployment, use the operator contact published with the
release.
