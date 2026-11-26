import { verifyFirebaseIdToken } from "./auth.js";
import {
  bool,
  dbl,
  docName,
  fcmSend,
  fsCommit,
  fsGet,
  fsList,
  int,
  readBool,
  readDouble,
  readInt,
  readString,
  readTimestamp,
  rtdbDelete,
  rtdbGet,
  rtdbPut,
  str,
  ts,
} from "./google.js";

const HEADERS = {
  "content-type": "application/json; charset=utf-8",
  "cache-control": "no-store",
};

const json = (body, status = 200) =>
  new Response(JSON.stringify(body), { status, headers: HEADERS });
const fail = (status, code) => json({ error: code }, status);

const CIRCLE_ID = /^[A-Za-z0-9-]{1,64}$/;
const UID = /^[A-Za-z0-9]{1,128}$/;
const INVITE_CODE = /^\d{6}$/;
const EVENT_ID = /^[A-Za-z0-9-]{8,64}$/;

export default {
  async fetch(request, env) {
    const url = new URL(request.url);

    if (request.method === "GET" && url.pathname === "/health") {
      return json({ ok: true, service: "looks-worker", version: 1 });
    }
    if (request.method !== "POST") return fail(405, "method_not_allowed");

    const authorization = request.headers.get("authorization") || "";
    if (!authorization.toLowerCase().startsWith("bearer ")) {
      return fail(401, "unauthorized");
    }

    let user;
    try {
      user = await verifyFirebaseIdToken(
        authorization.slice(7).trim(),
        env.FIREBASE_PROJECT_ID,
      );
    } catch {
      return fail(401, "unauthorized");
    }
    if (!user) return fail(401, "unauthorized");

    try {
      if (url.pathname === "/v1/circles") {
        return await createCircle(request, env, user);
      }
      if (url.pathname === "/v1/invites/redeem") {
        return await redeemInvite(request, env, user);
      }
      if (url.pathname === "/v1/notifications/test") {
        return await sendTestNotification(env, user);
      }

      let match = url.pathname.match(/^\/v1\/circles\/([^/]+)\/invites$/);
      if (match) return await createInvite(request, env, user, match[1]);

      match = url.pathname.match(/^\/v1\/circles\/([^/]+)\/places$/);
      if (match) return await upsertPlace(request, env, user, match[1]);

      match = url.pathname.match(/^\/v1\/circles\/([^/]+)\/places\/([^/]+)\/delete$/);
      if (match) return await deletePlace(env, user, match[1], match[2]);

      if (url.pathname === "/v1/events/geofence") {
        return await createGeofenceEvent(request, env, user);
      }
      if (url.pathname === "/v1/events/sos") {
        return await createSos(request, env, user);
      }
      if (url.pathname === "/v1/events/sos/ack") {
        return await ackSos(request, env, user);
      }
      if (url.pathname === "/v1/commands/ring") {
        return await ringTarget(request, env, user);
      }

      match = url.pathname.match(/^\/v1\/circles\/([^/]+)\/leave$/);
      if (match) return await leaveCircle(env, user, match[1]);

      match = url.pathname.match(/^\/v1\/circles\/([^/]+)\/members\/([^/]+)\/remove$/);
      if (match) return await removeMember(env, user, match[1], match[2]);

      return fail(404, "not_found");
    } catch (error) {
      console.error("request_failed", String(error));
      return fail(500, "server_error");
    }
  },
};

async function readJson(request) {
  const text = await request.text();
  if (text.length > 4096) return null;
  try {
    return JSON.parse(text || "{}");
  } catch {
    return null;
  }
}

async function sha256Hex(value) {
  const digest = await crypto.subtle.digest(
    "SHA-256",
    new TextEncoder().encode(value),
  );
  return [...new Uint8Array(digest)]
    .map((b) => b.toString(16).padStart(2, "0"))
    .join("");
}

function randomPin() {
  const value = crypto.getRandomValues(new Uint32Array(1))[0] % 1_000_000;
  return String(value).padStart(6, "0");
}

const INVITE_WINDOW_MS = 10 * 60_000;
const INVITE_MAX_FAILURES = 5;

async function inviteAttempts(env, uid) {
  return (await rtdbGet(env, `inviteAttempts/${uid}`)) || {};
}

async function inviteRateLimited(env, uid) {
  const attempts = await inviteAttempts(env, uid);
  const blockedUntilMs = Number(attempts.blockedUntilMs || 0);
  return blockedUntilMs > Date.now();
}

async function recordInviteFailure(env, uid) {
  const now = Date.now();
  const attempts = await inviteAttempts(env, uid);
  const windowStartMs = Number(attempts.windowStartMs || 0);
  const sameWindow = now - windowStartMs <= INVITE_WINDOW_MS;
  const count = sameWindow ? Number(attempts.count || 0) + 1 : 1;
  const blockedUntilMs = count >= INVITE_MAX_FAILURES ? now + INVITE_WINDOW_MS : 0;
  await rtdbPut(env, `inviteAttempts/${uid}`, {
    windowStartMs: sameWindow ? windowStartMs : now,
    count,
    blockedUntilMs,
  });
}

async function clearInviteFailures(env, uid) {
  await rtdbDelete(env, `inviteAttempts/${uid}`);
}

async function memberDoc(env, circleId, uid) {
  return fsGet(env, `circles/${circleId}/members/${uid}`);
}

async function enableForcedSharing(env, circleId, uid) {
  await rtdbPut(env, `sharePrefs/${circleId}/${uid}`, {
    liveEnabled: true,
    expiresAtMs: 0,
    historyRecordEnabled: true,
    historyVisible: true,
    updatedAtMs: Date.now(),
  });
}

async function displayNameFor(env, user) {
  const profile = await fsGet(env, `users/${user.uid}`);
  return (
    readString(profile, "displayName") ||
    (user.email ? user.email.split("@")[0] : "Member")
  );
}

// POST /v1/circles  { name }
async function createCircle(request, env, user) {
  const body = await readJson(request);
  if (!body) return fail(400, "invalid_json");

  const name = typeof body.name === "string" ? body.name.trim() : "";
  if (name.length < 1 || name.length > 60) return fail(400, "invalid_name");

  const circleId = crypto.randomUUID();
  const nowIso = new Date().toISOString();
  const displayName = await displayNameFor(env, user);

  const result = await fsCommit(env, [
    {
      update: {
        name: docName(env, `circles/${circleId}`),
        fields: {
          name: str(name),
          ownerUid: str(user.uid),
          status: str("active"),
          createdAt: ts(nowIso),
        },
      },
      currentDocument: { exists: false },
    },
    {
      update: {
        name: docName(env, `circles/${circleId}/members/${user.uid}`),
        fields: {
          role: str("owner"),
          joinedAt: ts(nowIso),
          displayName: str(displayName),
        },
      },
      currentDocument: { exists: false },
    },
    {
      update: {
        name: docName(env, `users/${user.uid}/circleIndex/${circleId}`),
        fields: {
          name: str(name),
          joinedAt: ts(nowIso),
          role: str("owner"),
        },
      },
      currentDocument: { exists: false },
    },
  ]);

  if (!result.ok) return fail(500, "circle_create_failed");

  await rtdbPut(env, `access/${circleId}/${user.uid}`, {
    role: "owner",
    joinedAt: Date.now(),
  });
  await enableForcedSharing(env, circleId, user.uid);

  return json({ circleId, name, role: "owner" }, 201);
}

// POST /v1/circles/{circleId}/invites
// A PIN is fixed policy: six digits, one use, ten minutes.
async function createInvite(request, env, user, circleId) {
  if (!CIRCLE_ID.test(circleId)) return fail(400, "invalid_circle");

  const member = await memberDoc(env, circleId, user.uid);
  if (!member) return fail(403, "not_member");
  if (readString(member, "role") !== "owner") return fail(403, "not_owner");

  const body = await readJson(request);
  if (!body) return fail(400, "invalid_json");

  const maxUses = 1;
  const now = new Date();
  const expiresAt = new Date(now.getTime() + INVITE_WINDOW_MS).toISOString();

  let code = "";
  let hash = "";
  for (let attempt = 0; attempt < 8; attempt += 1) {
    code = randomPin();
    hash = await sha256Hex(code);
    if (!(await fsGet(env, `invites/${hash}`))) break;
    code = "";
  }
  if (!code) return fail(500, "invite_create_failed");

  const result = await fsCommit(env, [
    {
      update: {
        name: docName(env, `invites/${hash}`),
        fields: {
          circleId: str(circleId),
          createdBy: str(user.uid),
          createdAt: ts(now.toISOString()),
          expiresAt: ts(expiresAt),
          maxUses: int(maxUses),
          usedCount: int(0),
          revoked: bool(false),
        },
      },
      currentDocument: { exists: false },
    },
  ]);

  if (!result.ok) return fail(500, "invite_create_failed");

  return json({ code, circleId, expiresAt, maxUses }, 201);
}

// POST /v1/invites/redeem  { code }
async function redeemInvite(request, env, user) {
  const body = await readJson(request);
  if (!body || typeof body.code !== "string") return fail(400, "invalid_code");

  if (await inviteRateLimited(env, user.uid)) return fail(429, "rate_limited");

  const code = body.code.replace(/\s+/g, "");
  const failAttempt = async (status, error) => {
    await recordInviteFailure(env, user.uid);
    return fail(status, error);
  };

  if (!INVITE_CODE.test(code)) return await failAttempt(400, "invalid_code");

  const hash = await sha256Hex(code);
  const invite = await fsGet(env, `invites/${hash}`);
  if (!invite) return await failAttempt(404, "invite_not_found");
  if (readBool(invite, "revoked")) return await failAttempt(409, "invite_revoked");

  const expiresAt = readTimestamp(invite, "expiresAt");
  if (!expiresAt || Date.parse(expiresAt) <= Date.now()) {
    return await failAttempt(409, "invite_expired");
  }
  const maxUses = readInt(invite, "maxUses");
  const usedCount = readInt(invite, "usedCount");
  if (usedCount >= maxUses) return await failAttempt(409, "invite_used");

  const circleId = readString(invite, "circleId");
  if (!circleId || !CIRCLE_ID.test(circleId)) {
    return await failAttempt(409, "invite_invalid");
  }

  const circle = await fsGet(env, `circles/${circleId}`);
  if (!circle || readString(circle, "status") !== "active") {
    return await failAttempt(409, "circle_unavailable");
  }

  const displayName = await displayNameFor(env, user);
  const nowIso = new Date().toISOString();
  const circleName = readString(circle, "name") || "Circle";

  const result = await fsCommit(env, [
    {
      update: {
        name: docName(env, `circles/${circleId}/members/${user.uid}`),
        fields: {
          role: str("member"),
          joinedAt: ts(nowIso),
          displayName: str(displayName),
        },
      },
      currentDocument: { exists: false },
    },
    {
      update: {
        name: docName(env, `users/${user.uid}/circleIndex/${circleId}`),
        fields: {
          name: str(circleName),
          joinedAt: ts(nowIso),
          role: str("member"),
        },
      },
    },
    {
      update: {
        name: docName(env, `invites/${hash}`),
        fields: { usedCount: int(usedCount + 1) },
      },
      updateMask: { fieldPaths: ["usedCount"] },
      currentDocument: { updateTime: invite.updateTime },
    },
  ]);

  if (!result.ok) {
    const existing = await memberDoc(env, circleId, user.uid);
    if (existing) {
      await clearInviteFailures(env, user.uid);
      await enableForcedSharing(env, circleId, user.uid);
      return json({ circleId, circleName, role: "member", alreadyMember: true });
    }
    if (result.status === 400 || result.status === 409) {
      return await failAttempt(409, "invite_conflict");
    }
    return fail(500, "join_failed");
  }

  await rtdbPut(env, `access/${circleId}/${user.uid}`, {
    role: "member",
    joinedAt: Date.now(),
  });
  await clearInviteFailures(env, user.uid);
  await enableForcedSharing(env, circleId, user.uid);

  return json({ circleId, circleName, role: "member" }, 201);
}

// POST /v1/circles/{circleId}/leave
async function leaveCircle(env, user, circleId) {
  if (!CIRCLE_ID.test(circleId)) return fail(400, "invalid_circle");

  const member = await memberDoc(env, circleId, user.uid);
  if (!member) return json({ left: true });

  if (readString(member, "role") === "owner") {
    const listed = await fsList(env, `circles/${circleId}/members`, 2);
    const count = (listed.documents || []).length;
    if (count > 1) return fail(409, "owner_transfer_required");
  }

  await rtdbDelete(env, `access/${circleId}/${user.uid}`);

  const result = await fsCommit(env, [
    { delete: docName(env, `circles/${circleId}/members/${user.uid}`) },
    { delete: docName(env, `users/${user.uid}/circleIndex/${circleId}`) },
  ]);
  if (!result.ok) return fail(500, "leave_failed");

  return json({ left: true });
}

// POST /v1/circles/{circleId}/members/{uid}/remove
async function removeMember(env, user, circleId, targetUid) {  if (!CIRCLE_ID.test(circleId) || !UID.test(targetUid)) {
    return fail(400, "invalid_request");
  }
  if (targetUid === user.uid) return fail(400, "use_leave");

  const caller = await memberDoc(env, circleId, user.uid);
  if (!caller) return fail(403, "not_member");
  if (readString(caller, "role") !== "owner") return fail(403, "not_owner");

  const target = await memberDoc(env, circleId, targetUid);
  if (!target) return json({ removed: true });
  if (readString(target, "role") === "owner") return fail(403, "cannot_remove_owner");

  await rtdbDelete(env, `access/${circleId}/${targetUid}`);

  const result = await fsCommit(env, [
    { delete: docName(env, `circles/${circleId}/members/${targetUid}`) },
    { delete: docName(env, `users/${targetUid}/circleIndex/${circleId}`) },
  ]);
  if (!result.ok) return fail(500, "remove_failed");

  return json({ removed: true });
}

// POST /v1/notifications/test
async function sendTestNotification(env, user) {
  const devices = await fsList(env, `users/${user.uid}/devices`, 10);
  const tokens = (devices.documents || [])
    .map((doc) => readString(doc, "token"))
    .filter((token) => typeof token === "string" && token.length > 0);

  if (tokens.length === 0) return fail(404, "no_devices");

  let sent = 0;
  for (const token of tokens) {
    const result = await fcmSend(env, token, {
      type: "test",
      title: "Looks test",
      body: "Push notifications are working.",
    });
    if (result.ok) sent += 1;
  }

  return json({ sent, total: tokens.length });
}

// POST /v1/circles/{circleId}/places
async function upsertPlace(request, env, user, circleId) {  if (!CIRCLE_ID.test(circleId)) return fail(400, "invalid_circle");

  const member = await memberDoc(env, circleId, user.uid);
  if (!member) return fail(403, "not_member");

  const body = await readJson(request);
  if (!body) return fail(400, "invalid_json");

  const name = typeof body.name === "string" ? body.name.trim() : "";
  const lat = Number(body.lat);
  const lng = Number(body.lng);
  const radiusM = Number(body.radiusM);
  const dwellSeconds = 0;
  const alertOnEnter = true;
  const alertOnExit = true;

  if (name.length < 1 || name.length > 40) return fail(400, "invalid_name");
  if (!Number.isFinite(lat) || lat < -90 || lat > 90) return fail(400, "invalid_lat");
  if (!Number.isFinite(lng) || lng < -180 || lng > 180) return fail(400, "invalid_lng");
  if (!Number.isFinite(radiusM) || radiusM < 50 || radiusM > 1000) {
    return fail(400, "invalid_radius");
  }

  const requestedId = typeof body.placeId === "string" ? body.placeId : null;
  if (requestedId && !CIRCLE_ID.test(requestedId)) return fail(400, "invalid_place");

  const placeId = requestedId || crypto.randomUUID();
  const path = `circles/${circleId}/places/${placeId}`;
  const existing = requestedId ? await fsGet(env, path) : null;
  if (requestedId && !existing) return fail(404, "place_not_found");

  const nowIso = new Date().toISOString();
  const fields = {
    name: str(name),
    lat: dbl(lat),
    lng: dbl(lng),
    radiusM: dbl(radiusM),
    alertOnEnter: bool(alertOnEnter),
    alertOnExit: bool(alertOnExit),
    dwellSeconds: int(dwellSeconds),
    updatedAt: ts(nowIso),
  };

  const write = existing
    ? {
        update: { name: docName(env, path), fields },
        updateMask: {
          fieldPaths: [
            "name",
            "lat",
            "lng",
            "radiusM",
            "alertOnEnter",
            "alertOnExit",
            "dwellSeconds",
            "updatedAt",
          ],
        },
        currentDocument: { exists: true },
      }
    : {
        update: {
          name: docName(env, path),
          fields: { ...fields, ownerUid: str(user.uid), createdAt: ts(nowIso) },
        },
        currentDocument: { exists: false },
      };

  const result = await fsCommit(env, [write]);
  if (!result.ok) return fail(500, "place_write_failed");

  return json(
    { placeId, name, lat, lng, radiusM, alertOnEnter, alertOnExit, dwellSeconds },
    existing ? 200 : 201,
  );
}

// POST /v1/circles/{circleId}/places/{placeId}/delete
async function deletePlace(env, user, circleId, placeId) {
  if (!CIRCLE_ID.test(circleId) || !CIRCLE_ID.test(placeId)) {
    return fail(400, "invalid_place");
  }
  const member = await memberDoc(env, circleId, user.uid);
  if (!member) return fail(403, "not_member");

  const path = `circles/${circleId}/places/${placeId}`;
  const existing = await fsGet(env, path);
  if (!existing) return json({ deleted: true });

  const result = await fsCommit(env, [{ delete: docName(env, path) }]);
  if (!result.ok) return fail(500, "place_delete_failed");
  return json({ deleted: true });
}

// POST /v1/events/geofence
async function createGeofenceEvent(request, env, user) {
  const body = await readJson(request);
  if (!body) return fail(400, "invalid_json");

  const eventId = typeof body.eventId === "string" ? body.eventId : "";
  const circleId = typeof body.circleId === "string" ? body.circleId : "";
  const placeId = typeof body.placeId === "string" ? body.placeId : "";
  const type = body.type === "exit" ? "exit" : body.type === "enter" ? "enter" : null;
  const atMs = Number(body.atMs);
  const lat = Number(body.lat);
  const lng = Number(body.lng);
  const accuracyM = Number(body.accuracyM);

  if (!EVENT_ID.test(eventId)) return fail(400, "invalid_event");
  if (!CIRCLE_ID.test(circleId)) return fail(400, "invalid_circle");
  if (!CIRCLE_ID.test(placeId)) return fail(400, "invalid_place");
  if (!type) return fail(400, "invalid_type");
  if (!Number.isFinite(atMs) || Math.abs(Date.now() - atMs) > 10 * 60_000) {
    return fail(400, "stale_event");
  }
  if (!Number.isFinite(lat) || lat < -90 || lat > 90) return fail(400, "invalid_lat");
  if (!Number.isFinite(lng) || lng < -180 || lng > 180) return fail(400, "invalid_lng");
  if (!Number.isFinite(accuracyM) || accuracyM < 0 || accuracyM > 10000) {
    return fail(400, "invalid_accuracy");
  }

  const member = await memberDoc(env, circleId, user.uid);
  if (!member) return fail(403, "not_member");

  const place = await fsGet(env, `circles/${circleId}/places/${placeId}`);
  if (!place) return fail(404, "place_not_found");

  const placeLat = readDouble(place, "lat");
  const placeLng = readDouble(place, "lng");
  const radiusM = readDouble(place, "radiusM");
  if (placeLat === null || placeLng === null || radiusM === null) {
    return fail(500, "place_invalid");
  }

  const distance = distanceMeters(lat, lng, placeLat, placeLng);
  const tolerance = Math.min(accuracyM, 100) + 40;
  if (type === "enter" && distance > radiusM + tolerance) {
    return fail(400, "implausible_event");
  }
  if (type === "exit" && distance < Math.max(0, radiusM - tolerance)) {
    return fail(400, "implausible_event");
  }

  const existing = await rtdbGet(env, `events/${circleId}/${eventId}`);
  if (existing) return json({ eventId, duplicate: true });

  const placeName = readString(place, "name") || "a place";
  const actorName = readString(member, "displayName") || "Someone";
  const now = Date.now();

  await rtdbPut(env, `events/${circleId}/${eventId}`, {
    type,
    actorUid: user.uid,
    subjectUid: user.uid,
    placeId,
    placeName,
    createdAtMs: atMs,
    eventState: "sent",
    expiresAtMs: now + 7 * 24 * 3600_000,
    lat,
    lng,
  });

  const title = `${actorName} ${type === "enter" ? "arrived at" : "left"} ${placeName}`;
  let sent = 0;

  try {
    const members = await fsList(env, `circles/${circleId}/members`, 50);
    for (const doc of members.documents || []) {
      const memberUid = doc.name.split("/").pop();
      if (!memberUid || memberUid === user.uid) continue;

      const devices = await fsList(env, `users/${memberUid}/devices`, 10);
      for (const device of devices.documents || []) {
        if (device.fields?.notificationsOptIn?.booleanValue === false) continue;
        const token = readString(device, "token");
        if (!token) continue;
        const result = await fcmSend(env, token, {
          type: "geofence",
          title,
          body: title,
          circleId,
          placeId,
          eventId,
          eventType: type,
        });
        if (result.ok) sent += 1;
      }
    }
  } catch (error) {
    console.error("fcm_fanout_failed", String(error));
  }

  return json({ eventId, sent }, 201);
}

function distanceMeters(lat1, lng1, lat2, lng2) {
  const earthRadius = 6371000;
  const toRad = (degrees) => (degrees * Math.PI) / 180;
  const dLat = toRad(lat2 - lat1);
  const dLng = toRad(lng2 - lng1);
  const a =
    Math.sin(dLat / 2) ** 2 +
    Math.cos(toRad(lat1)) * Math.cos(toRad(lat2)) * Math.sin(dLng / 2) ** 2;
  return earthRadius * 2 * Math.asin(Math.min(1, Math.sqrt(a)));
}

// POST /v1/events/sos
async function createSos(request, env, user) {
  const body = await readJson(request);
  if (!body) return fail(400, "invalid_json");

  const eventId = typeof body.eventId === "string" ? body.eventId : "";
  const circleId = typeof body.circleId === "string" ? body.circleId : "";
  const atMs = Number(body.atMs);
  const lat = Number(body.lat);
  const lng = Number(body.lng);
  const accuracyM = Number(body.accuracyM);

  if (!EVENT_ID.test(eventId)) return fail(400, "invalid_event");
  if (!CIRCLE_ID.test(circleId)) return fail(400, "invalid_circle");
  if (!Number.isFinite(atMs) || Math.abs(Date.now() - atMs) > 10 * 60_000) {
    return fail(400, "stale_event");
  }
  if (!Number.isFinite(lat) || lat < -90 || lat > 90) return fail(400, "invalid_lat");
  if (!Number.isFinite(lng) || lng < -180 || lng > 180) return fail(400, "invalid_lng");
  if (!Number.isFinite(accuracyM) || accuracyM < 0 || accuracyM > 10000) {
    return fail(400, "invalid_accuracy");
  }

  const member = await memberDoc(env, circleId, user.uid);
  if (!member) return fail(403, "not_member");

  const now = Date.now();
  const lastSos = await rtdbGet(env, `sosCooldowns/${user.uid}`);
  if (lastSos && now - Number(lastSos.lastAtMs || 0) < 60_000) {
    return fail(429, "cooldown");
  }

  const existing = await rtdbGet(env, `events/${circleId}/${eventId}`);
  if (existing) return json({ eventId, duplicate: true });

  await rtdbPut(env, `sosCooldowns/${user.uid}`, { lastAtMs: now });
  await rtdbPut(env, `events/${circleId}/${eventId}`, {
    type: "sos",
    actorUid: user.uid,
    subjectUid: user.uid,
    createdAtMs: atMs,
    eventState: "sent",
    expiresAtMs: now + 7 * 24 * 3600_000,
    lat,
    lng,
  });

  const actorName = readString(member, "displayName") || "A family member";
  const title = `SOS from ${actorName}`;
  let sent = 0;

  try {
    const members = await fsList(env, `circles/${circleId}/members`, 50);
    for (const doc of members.documents || []) {
      const memberUid = doc.name.split("/").pop();
      if (!memberUid || memberUid === user.uid) continue;
      const devices = await fsList(env, `users/${memberUid}/devices`, 10);
      for (const device of devices.documents || []) {
        if (device.fields?.notificationsOptIn?.booleanValue === false) continue;
        const token = readString(device, "token");
        if (!token) continue;
        const result = await fcmSend(env, token, {
          type: "sos",
          eventId,
          circleId,
          title,
          body: "Open Looks for details. Call them if needed.",
        });
        if (result.ok) sent += 1;
      }
    }
  } catch (error) {
    console.error("sos_fanout_failed", String(error));
  }

  return json({ eventId, sent }, 201);
}

// POST /v1/events/sos/ack
async function ackSos(request, env, user) {
  const body = await readJson(request);
  if (!body) return fail(400, "invalid_json");

  const eventId = typeof body.eventId === "string" ? body.eventId : "";
  const circleId = typeof body.circleId === "string" ? body.circleId : "";
  if (!EVENT_ID.test(eventId) || !CIRCLE_ID.test(circleId)) {
    return fail(400, "invalid_request");
  }

  const member = await memberDoc(env, circleId, user.uid);
  if (!member) return fail(403, "not_member");

  const event = await rtdbGet(env, `events/${circleId}/${eventId}`);
  if (!event || event.type !== "sos") return fail(404, "sos_not_found");

  const ackerName = readString(member, "displayName") || "A family member";
  await rtdbPut(env, `sosAcks/${circleId}/${eventId}/${user.uid}`, {
    atMs: Date.now(),
    name: ackerName,
  });

  let sent = 0;
  if (event.actorUid && event.actorUid !== user.uid) {
    try {
      const devices = await fsList(env, `users/${event.actorUid}/devices`, 10);
      for (const device of devices.documents || []) {
        if (device.fields?.notificationsOptIn?.booleanValue === false) continue;
        const token = readString(device, "token");
        if (!token) continue;
        const result = await fcmSend(env, token, {
          type: "sos_ack",
          eventId,
          circleId,
          title: `${ackerName} acknowledged your SOS`,
          body: "Open Looks to see the event.",
        });
        if (result.ok) sent += 1;
      }
    } catch (error) {
      console.error("sos_ack_fanout_failed", String(error));
    }
  }

  return json({ ack: true, sent });
}

// POST /v1/commands/ring
async function ringTarget(request, env, user) {
  const body = await readJson(request);
  if (!body) return fail(400, "invalid_json");

  const circleId = typeof body.circleId === "string" ? body.circleId : "";
  const targetUid = typeof body.targetUid === "string" ? body.targetUid : "";
  if (!CIRCLE_ID.test(circleId) || !UID.test(targetUid)) {
    return fail(400, "invalid_request");
  }
  if (targetUid === user.uid) return fail(400, "cannot_ring_self");

  const caller = await memberDoc(env, circleId, user.uid);
  if (!caller) return fail(403, "not_member");
  const target = await memberDoc(env, circleId, targetUid);
  if (!target) return fail(404, "target_not_member");

  const now = Date.now();
  const cooldown = await rtdbGet(env, `ringCooldowns/${targetUid}/${user.uid}`);
  if (cooldown && now - Number(cooldown.lastAtMs || 0) < 60_000) {
    return fail(429, "cooldown");
  }

  await rtdbPut(env, `ringCooldowns/${targetUid}/${user.uid}`, { lastAtMs: now });

  const commandId = crypto.randomUUID();
  const expiresAtMs = now + 30_000;
  const callerName = readString(caller, "displayName") || "A family member";

  await rtdbPut(env, `commands/${targetUid}/${commandId}`, {
    type: "ring",
    fromUid: user.uid,
    fromName: callerName,
    circleId,
    createdAtMs: now,
    expiresAtMs,
    state: "pending",
  });

  let sent = 0;
  try {
    const devices = await fsList(env, `users/${targetUid}/devices`, 10);
    for (const device of devices.documents || []) {
      if (device.fields?.notificationsOptIn?.booleanValue === false) continue;
      const token = readString(device, "token");
      if (!token) continue;
      const result = await fcmSend(env, token, {
        type: "ring",
        commandId,
        circleId,
        fromUid: user.uid,
        fromName: callerName,
        expiresAtMs: String(expiresAtMs),
        title: `Ring requested by ${callerName}`,
        body: "Tap Ring to sound this phone for up to 20 seconds.",
      });
      if (result.ok) sent += 1;
    }
  } catch (error) {
    console.error("ring_fanout_failed", String(error));
  }

  return json({ commandId, expiresAtMs, sent }, 201);
}
