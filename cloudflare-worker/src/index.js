import { verifyFirebaseIdToken } from "./auth.js";
import {
  bool,
  docName,
  fsCommit,
  fsGet,
  fsList,
  int,
  readBool,
  readInt,
  readString,
  readTimestamp,
  rtdbDelete,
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
const INVITE_CODE = /^[A-Za-z0-9_-]{20,64}$/;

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

      let match = url.pathname.match(/^\/v1\/circles\/([^/]+)\/invites$/);
      if (match) return await createInvite(request, env, user, match[1]);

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

function randomCode() {
  const bytes = crypto.getRandomValues(new Uint8Array(24));
  let s = "";
  for (const b of bytes) s += String.fromCharCode(b);
  return btoa(s).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
}

async function memberDoc(env, circleId, uid) {
  return fsGet(env, `circles/${circleId}/members/${uid}`);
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

  return json({ circleId, name, role: "owner" }, 201);
}

// POST /v1/circles/{circleId}/invites  { maxUses?, expiresHours? }
async function createInvite(request, env, user, circleId) {
  if (!CIRCLE_ID.test(circleId)) return fail(400, "invalid_circle");

  const member = await memberDoc(env, circleId, user.uid);
  if (!member) return fail(403, "not_member");
  if (readString(member, "role") !== "owner") return fail(403, "not_owner");

  const body = await readJson(request);
  if (!body) return fail(400, "invalid_json");

  const maxUses = Number.isInteger(body.maxUses) ? body.maxUses : 5;
  const expiresHours = Number.isInteger(body.expiresHours) ? body.expiresHours : 24;
  if (maxUses < 1 || maxUses > 10) return fail(400, "invalid_max_uses");
  if (expiresHours < 1 || expiresHours > 168) return fail(400, "invalid_expiry");

  const code = randomCode();
  const hash = await sha256Hex(code);
  const now = new Date();
  const expiresAt = new Date(now.getTime() + expiresHours * 3600_000).toISOString();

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

  const code = body.code.trim();
  if (!INVITE_CODE.test(code)) return fail(400, "invalid_code");

  const hash = await sha256Hex(code);
  const invite = await fsGet(env, `invites/${hash}`);
  if (!invite) return fail(404, "invite_not_found");
  if (readBool(invite, "revoked")) return fail(409, "invite_revoked");

  const expiresAt = readTimestamp(invite, "expiresAt");
  if (!expiresAt || Date.parse(expiresAt) <= Date.now()) {
    return fail(409, "invite_expired");
  }
  const maxUses = readInt(invite, "maxUses");
  const usedCount = readInt(invite, "usedCount");
  if (usedCount >= maxUses) return fail(409, "invite_used");

  const circleId = readString(invite, "circleId");
  if (!circleId || !CIRCLE_ID.test(circleId)) return fail(409, "invite_invalid");

  const circle = await fsGet(env, `circles/${circleId}`);
  if (!circle || readString(circle, "status") !== "active") {
    return fail(409, "circle_unavailable");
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
      return json({ circleId, circleName, role: "member", alreadyMember: true });
    }
    if (result.status === 400 || result.status === 409) {
      return fail(409, "invite_conflict");
    }
    return fail(500, "join_failed");
  }

  await rtdbPut(env, `access/${circleId}/${user.uid}`, {
    role: "member",
    joinedAt: Date.now(),
  });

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
async function removeMember(env, user, circleId, targetUid) {
  if (!CIRCLE_ID.test(circleId) || !UID.test(targetUid)) {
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
