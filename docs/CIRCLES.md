# Circles, invites and membership mirroring (P3)

## Worker

- URL: `https://looks-worker.siddiqmakhalli17.workers.dev`
- Source: `cloudflare-worker/src`
- Plan: Cloudflare Workers Free (0 subscriptions, no payment method)
- Secret: `GOOGLE_SERVICE_ACCOUNT_JSON` (set with `wrangler secret put`, never in Git)
- Vars: `FIREBASE_PROJECT_ID`, `RTDB_URL` in `wrangler.toml`

Every non-health request must send `Authorization: Bearer <Firebase ID token>`.
The Worker verifies the RS256 signature against Google's securetoken JWKS,
checks `aud`, `iss`, `exp`, `iat` and `sub`, and caches keys per isolate.

## Endpoints

| Method | Path | Auth rule |
|---|---|---|
| GET | `/health` | public |
| POST | `/v1/circles` | any signed-in user |
| POST | `/v1/circles/{id}/invites` | circle owner |
| POST | `/v1/invites/redeem` | any signed-in user with a valid code |
| POST | `/v1/circles/{id}/leave` | member; owner only when alone |
| POST | `/v1/circles/{id}/members/{uid}/remove` | circle owner |

## Data

- `circles/{id}` - name, ownerUid, status, createdAt (Worker-only writes)
- `circles/{id}/members/{uid}` - role, joinedAt, **displayName** (copied by the
  Worker so members can see each other without reading private profiles)
- `users/{uid}/circleIndex/{circleId}` - name, role, joinedAt (Worker-maintained)
- `invites/{sha256(code)}` - circleId, createdBy, expiresAt, maxUses, usedCount,
  revoked. **Top-level instead of `circles/{id}/invites`** so redemption is a
  direct document read by code hash, with no collection-group query.
- RTDB `access/{circleId}/{uid}` - `{ role, joinedAt }`, written only by the
  Worker with OAuth admin credentials.

## Why the RTDB mirror

RTDB rules cannot read Firestore. P4 live-location rules will check
`access/{circleId}/{viewerUid}`, which the Worker maintains here. Clients can
never write it. Node removals delete the RTDB entitlement first, then the
Firestore membership.

## Google OAuth note

RTDB REST admin calls require **both** scopes:

```
https://www.googleapis.com/auth/userinfo.email
https://www.googleapis.com/auth/firebase.database
```

Omitting `userinfo.email` returns `401 Unauthorized request` even though the
service account has the right IAM roles.

## Security properties verified

- No token / invalid token -> 401.
- Non-member cannot create an invite (403 `not_member`).
- Non-owner member cannot create an invite (403 `not_owner`).
- Invite codes are random 24-byte values; only the SHA-256 hash is stored.
- Expiry and usage limits are enforced server-side.
- Re-redeeming as an existing member is idempotent and does not consume a use.
- Removed member loses Firestore reads immediately (403) and the circle
  disappears from their index.
- Leaving deletes membership, index and RTDB access.

## Known limitations (tracked for later milestones)

- No durable rate limiting yet (P6/P9 hardening).
- Owner must remove other members before leaving; no ownership transfer.
- No invite revocation UI yet (the `revoked` flag exists).
- Cross-database updates are not atomic; RTDB revocation happens before
  Firestore deletion, and additions retry idempotently.
- Worker CPU was not formally benchmarked; all P3 requests stayed inside the
  Free limit (no 1102 errors). P6 should measure under `wrangler tail`.

## P3 two-phone UAT (2026-11-25)

| Step | Result |
|---|---|
| A creates `FamilyUAT` | success |
| A generates invite | 32-char code, 24h, 5 uses |
| B joins with code | success; both members visible |
| A sees B without refresh | live Firestore listener |
| A removes B | member gone; B sees PERMISSION_DENIED |
| B's circle index | empty after removal |
| B leaves a circle | success, list empty |
| B reads any circle via REST | 403 for all |
| RTDB mirror | owner + member present; removed member absent |

Test circles created during P3 remain in the project for further testing;
delete them before release.
