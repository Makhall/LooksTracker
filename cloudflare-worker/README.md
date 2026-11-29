# Looks API v2 — Phase 0 scaffold

This is a **separate** Worker deployment from the live `looks-worker` service.
Do not replace the live Worker until the rebuilt Android app passes two-phone
UAT.

## What is implemented

- `GET /` — service identity
- `GET /health` — dependency/configuration status
- `GET /v1/me` — verifies a Firebase ID token and returns the anonymous UID
- Phase 2 endpoint stubs returning `501`

## Local development

```powershell
npm install
npm run typecheck
npx wrangler dev
```

Create `.dev.vars` from `.dev.vars.example` for local secrets. Never commit
`.dev.vars`.

## Deployment

```powershell
npx wrangler login
npx wrangler secret put GOOGLE_SERVICE_ACCOUNT_JSON
npx wrangler deploy
```

Use a **different Worker name/route** from the production `looks-worker`.
`wrangler.toml` currently uses `looks-api-v2`.

## Phase 2 work

Implement trusted membership mutations, Firestore/RTDB REST clients, FCM HTTP
v1 sending, invite redemption, and cleanup cron. Keep the service account in a
Worker secret and never in the Android app.
