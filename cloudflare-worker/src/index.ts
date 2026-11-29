import { Hono, type Context } from 'hono';
import type { ContentfulStatusCode } from 'hono/utils/http-status';
import {
  createRemoteJWKSet,
  importPKCS8,
  jwtVerify,
  SignJWT,
} from 'jose';

type Bindings = {
  FIREBASE_PROJECT_ID: string;
  FIREBASE_DATABASE_URL: string;
  APP_NAME: string;
  GOOGLE_SERVICE_ACCOUNT_JSON?: string;
  FIREBASE_EMULATOR?: string;
  FIRESTORE_EMULATOR_URL?: string;
  RTDB_EMULATOR_URL?: string;
};

type Variables = {
  uid: string;
};

type AppContext = Context<{ Bindings: Bindings; Variables: Variables }>;

type ServiceAccount = {
  client_email: string;
  private_key: string;
  project_id?: string;
};

type GoogleTokenResponse = {
  access_token: string;
  expires_in: number;
};

type FirestoreValue = Record<string, unknown>;
type FirestoreFields = Record<string, FirestoreValue>;

type FirestoreDocument = {
  exists: boolean;
  name: string;
  fields: FirestoreFields;
  updateTime: string;
};

type Circle = {
  id: string;
  name: string;
  ownerUid: string;
  memberUids: string[];
  memberCount: number;
  createdAt: string;
};

type Invite = {
  circleId: string;
  expiresAt: string;
  uses: number;
  maxUses: number;
  revoked: boolean;
};

type Profile = {
  displayName: string;
  avatarEmoji: string;
  avatarColor: string;
};

class HttpError extends Error {
  constructor(
    readonly status: number,
    readonly code: string,
    message: string,
  ) {
    super(message);
  }
}

const JWKS = createRemoteJWKSet(
  new URL(
    'https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com',
  ),
);

const GOOGLE_SCOPES = [
  'https://www.googleapis.com/auth/firebase',
  'https://www.googleapis.com/auth/firebase.messaging',
  'https://www.googleapis.com/auth/datastore',
  'https://www.googleapis.com/auth/firebase.database',
  'https://www.googleapis.com/auth/userinfo.email',
].join(' ');

const MAX_MEMBERS = 10;
const MAX_CIRCLES = 3;
const INVITE_TTL_MS = 10 * 60 * 1000;

const joinAttempts = new Map<string, { windowStart: number; count: number }>();
const commandAttempts = new Map<string, number[]>();
let cachedAccessToken: { value: string; expiresAt: number } | null = null;

const app = new Hono<{ Bindings: Bindings; Variables: Variables }>();

app.use('/v1/*', async (c, next) => {
  const header = c.req.header('Authorization') ?? '';
  const token = header.startsWith('Bearer ') ? header.slice('Bearer '.length) : '';

  if (!token) {
    return c.json({ error: 'UNAUTHENTICATED' }, 401);
  }

  try {
    const uid = await verifyFirebaseIdToken(token, c.env);
    c.set('uid', uid);
  } catch {
    return c.json({ error: 'UNAUTHENTICATED' }, 401);
  }

  await next();
});

app.get('/', (c) =>
  c.json({
    name: c.env.APP_NAME,
    phase: 2,
    health: '/health',
  }),
);

app.get('/health', (c) =>
  c.json({
    ok: true,
    name: c.env.APP_NAME,
    phase: 2,
    projectId: c.env.FIREBASE_PROJECT_ID,
    auth: 'firebase-id-token',
    emulator: isEmulator(c.env),
    serviceAccountConfigured: Boolean(c.env.GOOGLE_SERVICE_ACCOUNT_JSON),
    databaseConfigured: Boolean(c.env.FIREBASE_DATABASE_URL),
  }),
);

app.get('/v1/me', (c) =>
  c.json({
    uid: c.get('uid'),
    anonymous: true,
  }),
);

app.post('/v1/circles', async (c) => {
  const uid = c.get('uid');
  const body = await readJson<Record<string, unknown>>(c);
  const name = readRequiredString(body, 'name', 1, 40);
  const userDoc = await getDocument(c.env, `users/${uid}`);
  if (!userDoc.exists) {
    throw new HttpError(428, 'PROFILE_REQUIRED', 'Create a profile first.');
  }

  const user = parseProfile(userDoc.fields);
  const circleIds = readStringArray(userDoc.fields, 'circleIds');
  if (circleIds.length >= MAX_CIRCLES) {
    throw new HttpError(409, 'CIRCLE_LIMIT', `You can be in at most ${MAX_CIRCLES} circles.`);
  }

  const cid = randomId();
  const now = new Date().toISOString();
  const nextCircleIds = [...circleIds, cid];
  const writes: unknown[] = [
    writeDocument(
      c.env,
      `circles/${cid}`,
      {
        name: stringValue(name),
        ownerUid: stringValue(uid),
        createdAt: timestampValue(now),
        memberUids: stringArrayValue([uid]),
        memberCount: integerValue(1),
        settings: mapValue({
          historyRetentionDays: integerValue(7),
          maxMembers: integerValue(MAX_MEMBERS),
          liveWatchMaxMinutes: integerValue(30),
        }),
      },
      { exists: false },
    ),
    writeDocument(
      c.env,
      `circles/${cid}/members/${uid}`,
      {
        uid: stringValue(uid),
        displayName: stringValue(user.displayName),
        avatarEmoji: stringValue(user.avatarEmoji),
        avatarColor: stringValue(user.avatarColor),
        role: stringValue('owner'),
        joinedAt: timestampValue(now),
        shareLocation: booleanValue(true),
        shareHistory: booleanValue(true),
        liveWatchAllowed: booleanValue(true),
      },
      { exists: false },
    ),
    updateDocumentFields(
      c.env,
      `users/${uid}`,
      { circleIds: stringArrayValue(nextCircleIds) },
      userDoc.updateTime,
      ['circleIds'],
    ),
  ];

  await commitWrites(c.env, writes);
  await setAcl(c.env, cid, uid, true);

  return c.json({
    circle: {
      id: cid,
      name,
      ownerUid: uid,
      memberCount: 1,
      createdAt: now,
      role: 'owner',
    },
  });
});

app.post('/v1/invites', async (c) => {
  const uid = c.get('uid');
  const body = await readJson<Record<string, unknown>>(c);
  const cid = readRequiredString(body, 'cid', 1, 80);
  const circle = await requireCircle(c.env, cid);

  if (circle.ownerUid !== uid) {
    throw new HttpError(403, 'OWNER_ONLY', 'Only the circle owner can create an invite.');
  }

  const now = Date.now();
  const expiresAt = new Date(now + INVITE_TTL_MS).toISOString();

  for (let attempt = 0; attempt < 20; attempt += 1) {
    const code = randomPin();
    const existing = await getDocument(c.env, `invites/${code}`);
    if (existing.exists) continue;

    await writeDocumentNow(c.env, `invites/${code}`, {
      code: stringValue(code),
      circleId: stringValue(cid),
      createdBy: stringValue(uid),
      createdAt: timestampValue(new Date(now).toISOString()),
      expiresAt: timestampValue(expiresAt),
      maxUses: integerValue(1),
      uses: integerValue(0),
      revoked: booleanValue(false),
    });

    return c.json({
      code,
      expiresAt,
      expiresInSeconds: Math.floor(INVITE_TTL_MS / 1000),
    });
  }

  throw new HttpError(503, 'PIN_GENERATION_FAILED', 'Could not allocate a PIN. Try again.');
});

app.post('/v1/join', async (c) => {
  const uid = c.get('uid');
  const body = await readJson<Record<string, unknown>>(c);
  const code = readRequiredString(body, 'code', 6, 6);

  if (!/^\d{6}$/.test(code)) {
    throw new HttpError(400, 'INVALID_PIN', 'Enter a 6-digit PIN.');
  }

  const ip = c.req.header('CF-Connecting-IP') ?? 'local';
  assertJoinRateLimit(`uid:${uid}`, 5);
  assertJoinRateLimit(`ip:${ip}`, 20);

  const invite = await getDocument(c.env, `invites/${code}`);
  if (!invite.exists) {
    throw new HttpError(404, 'INVALID_PIN', 'That PIN does not exist.');
  }

  const parsedInvite = parseInvite(invite.fields);
  if (parsedInvite.revoked) {
    throw new HttpError(410, 'PIN_REVOKED', 'That PIN has been revoked.');
  }
  if (new Date(parsedInvite.expiresAt).getTime() <= Date.now()) {
    throw new HttpError(410, 'PIN_EXPIRED', 'That PIN has expired. Ask the owner for a new one.');
  }
  if (parsedInvite.uses >= parsedInvite.maxUses) {
    throw new HttpError(410, 'PIN_USED', 'That PIN has already been used.');
  }

  const circleDoc = await getDocument(c.env, `circles/${parsedInvite.circleId}`);
  if (!circleDoc.exists) {
    throw new HttpError(410, 'CIRCLE_MISSING', 'That circle no longer exists.');
  }

  const circle = parseCircle(parsedInvite.circleId, circleDoc.fields);
  if (circle.memberUids.includes(uid)) {
    throw new HttpError(409, 'ALREADY_MEMBER', 'You are already in this circle.');
  }
  if (circle.memberCount >= MAX_MEMBERS) {
    throw new HttpError(409, 'CIRCLE_FULL', 'That circle is full.');
  }

  const userDoc = await getDocument(c.env, `users/${uid}`);
  if (!userDoc.exists) {
    throw new HttpError(428, 'PROFILE_REQUIRED', 'Create a profile first.');
  }
  const profile = parseProfile(userDoc.fields);
  const userCircleIds = readStringArray(userDoc.fields, 'circleIds');
  if (userCircleIds.includes(circle.id)) {
    throw new HttpError(409, 'ALREADY_MEMBER', 'You are already in this circle.');
  }
  const nextCircleIds = [...userCircleIds, circle.id];
  const nextMemberUids = [...circle.memberUids, uid];
  const nextCircleFields = {
    ...circleDoc.fields,
    memberUids: stringArrayValue(nextMemberUids),
    memberCount: integerValue(circle.memberCount + 1),
  };
  const now = new Date().toISOString();

  const writes: unknown[] = [
    writeDocument(
      c.env,
      `circles/${circle.id}/members/${uid}`,
      {
        uid: stringValue(uid),
        displayName: stringValue(profile.displayName),
        avatarEmoji: stringValue(profile.avatarEmoji),
        avatarColor: stringValue(profile.avatarColor),
        role: stringValue('member'),
        joinedAt: timestampValue(now),
        shareLocation: booleanValue(true),
        shareHistory: booleanValue(true),
        liveWatchAllowed: booleanValue(true),
      },
      { exists: false },
    ),
    writeDocument(
      c.env,
      `circles/${circle.id}`,
      nextCircleFields,
      { updateTime: circleDoc.updateTime },
    ),
    updateDocumentFields(
      c.env,
      `users/${uid}`,
      { circleIds: stringArrayValue(nextCircleIds) },
      userDoc.updateTime,
      ['circleIds'],
    ),
    updateDocumentFields(
      c.env,
      `invites/${code}`,
      { uses: integerValue(parsedInvite.uses + 1) },
      invite.updateTime,
      ['uses'],
    ),
  ];

  await commitWrites(c.env, writes);
  await setAcl(c.env, circle.id, uid, true);

  return c.json({
    circle: {
      id: circle.id,
      name: circle.name,
      ownerUid: circle.ownerUid,
      memberCount: circle.memberCount + 1,
      createdAt: circle.createdAt,
      role: 'member',
    },
  });
});

app.post('/v1/leave', async (c) => {
  const uid = c.get('uid');
  const body = await readJson<Record<string, unknown>>(c);
  const cid = readRequiredString(body, 'cid', 1, 80);
  const circleDoc = await getDocument(c.env, `circles/${cid}`);
  if (!circleDoc.exists) {
    throw new HttpError(404, 'CIRCLE_NOT_FOUND', 'That circle does not exist.');
  }
  const circle = parseCircle(cid, circleDoc.fields);

  if (!circle.memberUids.includes(uid)) {
    throw new HttpError(403, 'NOT_A_MEMBER', 'You are not a member of this circle.');
  }

  if (circle.ownerUid === uid && circle.memberCount > 1) {
    throw new HttpError(
      409,
      'OWNER_MUST_REMOVE_MEMBERS',
      'Remove the other members before leaving, or keep the circle.',
    );
  }

  const userDoc = await getDocument(c.env, `users/${uid}`);
  if (!userDoc.exists) {
    throw new HttpError(428, 'PROFILE_REQUIRED', 'Create a profile first.');
  }
  const nextCircleIds = readStringArray(userDoc.fields, 'circleIds')
    .filter((id) => id !== cid);
  const userUpdate = updateDocumentFields(
    c.env,
    `users/${uid}`,
    { circleIds: stringArrayValue(nextCircleIds) },
    userDoc.updateTime,
    ['circleIds'],
  );

  const writes: unknown[] = [];
  if (circle.ownerUid === uid && circle.memberCount === 1) {
    writes.push(
      deleteDocument(c.env, `circles/${cid}`, {
        updateTime: circleDoc.updateTime,
      }),
    );
    writes.push(deleteDocument(c.env, `circles/${cid}/members/${uid}`));
  } else {
    const nextMemberUids = circle.memberUids.filter((id) => id !== uid);
    writes.push(deleteDocument(c.env, `circles/${cid}/members/${uid}`));
    writes.push(
      writeDocument(
        c.env,
        `circles/${cid}`,
        {
          ...circleDoc.fields,
          memberUids: stringArrayValue(nextMemberUids),
          memberCount: integerValue(Math.max(0, circle.memberCount - 1)),
        },
        { updateTime: circleDoc.updateTime },
      ),
    );
  }
  writes.push(userUpdate);

  await commitWrites(c.env, writes);
  await setAcl(c.env, cid, uid, false);

  return c.json({ left: true });
});

app.post('/v1/members/remove', async (c) => {
  const uid = c.get('uid');
  const body = await readJson<Record<string, unknown>>(c);
  const cid = readRequiredString(body, 'cid', 1, 80);
  const targetUid = readRequiredString(body, 'uid', 1, 128);
  const circleDoc = await getDocument(c.env, `circles/${cid}`);
  if (!circleDoc.exists) {
    throw new HttpError(404, 'CIRCLE_NOT_FOUND', 'That circle does not exist.');
  }
  const circle = parseCircle(cid, circleDoc.fields);

  if (circle.ownerUid !== uid) {
    throw new HttpError(403, 'OWNER_ONLY', 'Only the circle owner can remove members.');
  }
  if (targetUid === circle.ownerUid) {
    throw new HttpError(409, 'CANNOT_REMOVE_OWNER', 'The owner cannot be removed.');
  }
  if (!circle.memberUids.includes(targetUid)) {
    throw new HttpError(404, 'NOT_A_MEMBER', 'That member is not in this circle.');
  }

  const nextMemberUids = circle.memberUids.filter((id) => id !== targetUid);
  const writes: unknown[] = [
    deleteDocument(c.env, `circles/${cid}/members/${targetUid}`),
    writeDocument(
      c.env,
      `circles/${cid}`,
      {
        ...circleDoc.fields,
        memberUids: stringArrayValue(nextMemberUids),
        memberCount: integerValue(Math.max(0, circle.memberCount - 1)),
      },
      { updateTime: circleDoc.updateTime },
    ),
  ];

  const targetUserDoc = await getDocument(c.env, `users/${targetUid}`);
  if (targetUserDoc.exists) {
    const nextTargetCircles = readStringArray(targetUserDoc.fields, 'circleIds')
      .filter((id) => id !== cid);
    writes.push(
      updateDocumentFields(
        c.env,
        `users/${targetUid}`,
        { circleIds: stringArrayValue(nextTargetCircles) },
        targetUserDoc.updateTime,
        ['circleIds'],
      ),
    );
  }

  await commitWrites(c.env, writes);
  await setAcl(c.env, cid, targetUid, false);

  return c.json({ removed: true });
});

const notImplemented = (c: AppContext) =>
  c.json(
    {
      error: 'NOT_IMPLEMENTED',
      message: 'This endpoint is implemented in a later phase.',
      phase: 3,
    },
    501,
  );

app.post('/v1/notify', notImplemented);
app.post('/v1/ring', (c) => handleCommand(c, 'ring'));
app.post('/v1/locate', (c) => handleCommand(c, 'locate_now'));
app.post('/v1/delete-account', notImplemented);

app.notFound((c) => c.json({ error: 'NOT_FOUND', path: c.req.path }, 404));

app.onError((error, c) => {
  if (error instanceof HttpError) {
    return c.json(
      { error: error.code, message: error.message },
      error.status as ContentfulStatusCode,
    );
  }
  console.error('Unhandled Worker error', error);
  return c.json({ error: 'INTERNAL', message: 'Unexpected server error.' }, 500);
});

async function verifyFirebaseIdToken(
  token: string,
  env: Bindings,
): Promise<string> {
  if (isEmulator(env)) {
    const payload = decodeJwtPayload(token);
    if (
      typeof payload.sub !== 'string' ||
      payload.sub.length === 0 ||
      (typeof payload.exp === 'number' && payload.exp * 1000 <= Date.now())
    ) {
      throw new Error('Invalid emulator ID token');
    }
    return payload.sub;
  }

  const { payload } = await jwtVerify(token, JWKS, {
    issuer: `https://securetoken.google.com/${env.FIREBASE_PROJECT_ID}`,
    audience: env.FIREBASE_PROJECT_ID,
    algorithms: ['RS256'],
  });

  if (typeof payload.sub !== 'string' || payload.sub.length === 0) {
    throw new Error('Firebase ID token has no subject');
  }

  return payload.sub;
}

function decodeJwtPayload(token: string): Record<string, unknown> {
  const part = token.split('.')[1];
  if (!part) throw new Error('Malformed token');
  const base64 = part.replaceAll('-', '+').replaceAll('_', '/');
  const padded = base64.padEnd(Math.ceil(base64.length / 4) * 4, '=');
  return JSON.parse(atob(padded)) as Record<string, unknown>;
}

export async function getGoogleAccessToken(env: Bindings): Promise<string> {
  if (cachedAccessToken && cachedAccessToken.expiresAt > Date.now() + 60_000) {
    return cachedAccessToken.value;
  }

  if (!env.GOOGLE_SERVICE_ACCOUNT_JSON) {
    throw new Error('GOOGLE_SERVICE_ACCOUNT_JSON is not configured');
  }

  const account = JSON.parse(env.GOOGLE_SERVICE_ACCOUNT_JSON) as ServiceAccount;
  const privateKey = await importPKCS8(account.private_key, 'RS256');
  const assertion = await new SignJWT({ scope: GOOGLE_SCOPES })
    .setProtectedHeader({ alg: 'RS256', typ: 'JWT' })
    .setIssuer(account.client_email)
    .setAudience('https://oauth2.googleapis.com/token')
    .setIssuedAt()
    .setExpirationTime('1h')
    .sign(privateKey);

  const response = await fetch('https://oauth2.googleapis.com/token', {
    method: 'POST',
    headers: { 'content-type': 'application/x-www-form-urlencoded' },
    body: new URLSearchParams({
      grant_type: 'urn:ietf:params:oauth:grant-type:jwt-bearer',
      assertion,
    }),
  });

  if (!response.ok) {
    throw new Error(`Google OAuth token exchange failed: ${response.status}`);
  }

  const data = (await response.json()) as GoogleTokenResponse;
  cachedAccessToken = {
    value: data.access_token,
    expiresAt: Date.now() + data.expires_in * 1000,
  };
  return data.access_token;
}

function isEmulator(env: Bindings): boolean {
  return env.FIREBASE_EMULATOR === 'true';
}

function firestoreBase(env: Bindings): string {
  const root = isEmulator(env)
    ? `${env.FIRESTORE_EMULATOR_URL ?? 'http://127.0.0.1:8080'}/v1`
    : 'https://firestore.googleapis.com/v1';
  return `${root}/projects/${env.FIREBASE_PROJECT_ID}/databases/(default)/documents`;
}

function documentName(env: Bindings, path: string): string {
  return `projects/${env.FIREBASE_PROJECT_ID}/databases/(default)/documents/${path}`;
}

async function firestoreFetch(
  env: Bindings,
  path: string,
  init: RequestInit = {},
): Promise<Response> {
  const headers = new Headers(init.headers);
  if (isEmulator(env)) {
    headers.set('Authorization', 'Bearer owner');
  } else {
    headers.set('Authorization', `Bearer ${await getGoogleAccessToken(env)}`);
  }
  if (init.body && !headers.has('content-type')) {
    headers.set('content-type', 'application/json');
  }
  return fetch(`${firestoreBase(env)}${path}`, { ...init, headers });
}

async function getDocument(
  env: Bindings,
  path: string,
  transaction?: string,
): Promise<FirestoreDocument> {
  const suffix = transaction
    ? `?transaction=${encodeURIComponent(transaction)}`
    : '';
  const response = await firestoreFetch(env, `/${path}${suffix}`);
  if (response.status === 404) {
    return {
      exists: false,
      name: documentName(env, path),
      fields: {},
      updateTime: '',
    };
  }
  if (!response.ok) {
    throw await firestoreError(response);
  }
  const data = (await response.json()) as {
    name: string;
    fields?: FirestoreFields;
    updateTime?: string;
  };
  return {
    exists: true,
    name: data.name,
    fields: data.fields ?? {},
    updateTime: data.updateTime ?? '',
  };
}

async function commitWrites(env: Bindings, writes: unknown[]): Promise<void> {
  const response = await firestoreFetch(env, ':commit', {
    method: 'POST',
    body: JSON.stringify({ writes }),
  });
  if (!response.ok) throw await firestoreError(response);
}

async function writeDocumentNow(
  env: Bindings,
  path: string,
  fields: FirestoreFields,
): Promise<void> {
  await commitWrites(env, [writeDocument(env, path, fields)]);
}

function writeDocument(
  env: Bindings,
  path: string,
  fields: FirestoreFields,
  precondition?: { exists?: boolean; updateTime?: string },
): unknown {
  return {
    update: {
      name: documentName(env, path),
      fields,
    },
    ...(precondition ? { currentDocument: precondition } : {}),
  };
}

function updateDocumentFields(
  env: Bindings,
  path: string,
  fields: FirestoreFields,
  updateTime: string,
  fieldPaths: string[],
): unknown {
  return {
    update: {
      name: documentName(env, path),
      fields,
    },
    updateMask: { fieldPaths },
    currentDocument: { updateTime },
  };
}

function deleteDocument(
  env: Bindings,
  path: string,
  precondition?: { exists?: boolean; updateTime?: string },
): unknown {
  return {
    delete: documentName(env, path),
    ...(precondition ? { currentDocument: precondition } : {}),
  };
}

async function firestoreError(response: Response): Promise<HttpError> {
  const body = await response.text();
  console.error('Firestore error', response.status, body);
  return new HttpError(502, 'FIRESTORE_ERROR', 'The database request failed.');
}

async function handleCommand(
  c: AppContext,
  type: 'ring' | 'locate_now',
): Promise<Response> {
  const uid = c.get('uid');
  const body = await readJson<Record<string, unknown>>(c);
  const cid = readRequiredString(body, 'cid', 1, 80);
  const targetUid = readRequiredString(body, 'uid', 1, 128);
  const cmdId = readRequiredString(body, 'cmdId', 1, 200);
  if (targetUid === uid) {
    throw new HttpError(400, 'SELF_COMMAND', 'Choose another circle member.');
  }

  const circle = await requireCircle(c.env, cid);
  if (!circle.memberUids.includes(uid) || !circle.memberUids.includes(targetUid)) {
    throw new HttpError(403, 'NOT_A_MEMBER', 'Both devices must be in this circle.');
  }
  checkCommandLimit(uid, targetUid, type);

  const profile = await getDocument(c.env, `users/${uid}`);
  const fromName = profile.exists
    ? parseProfile(profile.fields).displayName
    : 'A circle member';
  const pushed = await sendCommandPush(c.env, {
    targetUid,
    fromUid: uid,
    fromName,
    cid,
    cmdId,
    type,
  });

  return c.json({
    ok: true,
    pushed,
    pushConfigured: Boolean(c.env.GOOGLE_SERVICE_ACCOUNT_JSON),
  });
}

function checkCommandLimit(
  uid: string,
  targetUid: string,
  type: 'ring' | 'locate_now',
): void {
  const now = Date.now();
  const windowMs = type === 'ring' ? 60 * 60 * 1000 : 10 * 60 * 1000;
  const key = `${type}:${uid}:${targetUid}`;
  const recent = (commandAttempts.get(key) ?? []).filter((ts) => now - ts < windowMs);

  if (type === 'ring') {
    if (recent.some((ts) => now - ts < 60_000)) {
      throw new HttpError(429, 'RING_COOLDOWN', 'Wait a minute before ringing again.');
    }
    if (recent.length >= 3) {
      throw new HttpError(429, 'RING_LIMIT', 'Ring limit reached for this hour.');
    }
  } else if (recent.length >= 1) {
    throw new HttpError(
      429,
      'LOCATE_COOLDOWN',
      'Locate now was requested from this member recently.',
    );
  }

  recent.push(now);
  commandAttempts.set(key, recent);
}

async function sendCommandPush(
  env: Bindings,
  command: {
    targetUid: string;
    fromUid: string;
    fromName: string;
    cid: string;
    cmdId: string;
    type: 'ring' | 'locate_now';
  },
): Promise<number> {
  if (!env.GOOGLE_SERVICE_ACCOUNT_JSON) return 0;
  const tokens = await readTokens(env, command.targetUid);
  if (tokens.length === 0) return 0;

  const accessToken = await getGoogleAccessToken(env);
  let pushed = 0;
  const data: Record<string, string> = {
    type: command.type,
    fromUid: command.fromUid,
    fromName: command.fromName,
    cid: command.cid,
    cmdId: command.cmdId,
    ts: String(Date.now()),
  };

  for (const token of tokens.slice(0, 10)) {
    const response = await fetch(
      `https://fcm.googleapis.com/v1/projects/${env.FIREBASE_PROJECT_ID}/messages:send`,
      {
        method: 'POST',
        headers: {
          Authorization: `Bearer ${accessToken}`,
          'content-type': 'application/json',
        },
        body: JSON.stringify({
          message: {
            token,
            data,
            android: {
              priority: 'high',
              ttl: command.type === 'ring' ? '45s' : '120s',
            },
          },
        }),
      },
    );
    if (response.ok) pushed += 1;
  }
  return pushed;
}

async function readTokens(env: Bindings, uid: string): Promise<string[]> {
  const base = (isEmulator(env)
    ? env.RTDB_EMULATOR_URL ?? 'http://127.0.0.1:9000'
    : env.FIREBASE_DATABASE_URL
  ).replace(/\/$/, '');
  const url = new URL(`${base}/tokens/${encodeURIComponent(uid)}.json`);
  if (isEmulator(env)) {
    url.searchParams.set('ns', `${env.FIREBASE_PROJECT_ID}-default-rtdb`);
    url.searchParams.set('access_token', 'owner');
  }
  const headers = new Headers();
  headers.set(
    'Authorization',
    isEmulator(env) ? 'Bearer owner' : `Bearer ${await getGoogleAccessToken(env)}`,
  );
  const response = await fetch(url, { headers });
  if (response.status === 404) return [];
  if (!response.ok) return [];
  const data = (await response.json()) as Record<string, { token?: unknown }> | null;
  return Object.values(data ?? {})
    .map((entry) => entry?.token)
    .filter((token): token is string => typeof token === 'string' && token.length > 0);
}

async function requireCircle(env: Bindings, cid: string): Promise<Circle> {
  const document = await getDocument(env, `circles/${cid}`);
  if (!document.exists) {
    throw new HttpError(404, 'CIRCLE_NOT_FOUND', 'That circle does not exist.');
  }
  return parseCircle(cid, document.fields);
}

function parseCircle(cid: string, fields: FirestoreFields): Circle {
  return {
    id: cid,
    name: readString(fields, 'name'),
    ownerUid: readString(fields, 'ownerUid'),
    memberUids: readStringArray(fields, 'memberUids'),
    memberCount: readInteger(fields, 'memberCount'),
    createdAt: readTimestamp(fields, 'createdAt'),
  };
}

function parseInvite(fields: FirestoreFields): Invite {
  return {
    circleId: readString(fields, 'circleId'),
    expiresAt: readTimestamp(fields, 'expiresAt'),
    uses: readInteger(fields, 'uses'),
    maxUses: readInteger(fields, 'maxUses'),
    revoked: readBoolean(fields, 'revoked'),
  };
}

function parseProfile(fields: FirestoreFields): Profile {
  return {
    displayName: readString(fields, 'displayName') || 'Member',
    avatarEmoji: readString(fields, 'avatarEmoji') || '🦊',
    avatarColor: readString(fields, 'avatarColor') || '#F79009',
  };
}

function readString(fields: FirestoreFields, key: string): string {
  const value = fields[key] as { stringValue?: unknown } | undefined;
  return typeof value?.stringValue === 'string' ? value.stringValue : '';
}

function readInteger(fields: FirestoreFields, key: string): number {
  const value = fields[key] as { integerValue?: unknown } | undefined;
  const parsed = Number(value?.integerValue);
  return Number.isFinite(parsed) ? parsed : 0;
}

function readBoolean(fields: FirestoreFields, key: string): boolean {
  const value = fields[key] as { booleanValue?: unknown } | undefined;
  return value?.booleanValue === true;
}

function readTimestamp(fields: FirestoreFields, key: string): string {
  const value = fields[key] as { timestampValue?: unknown } | undefined;
  return typeof value?.timestampValue === 'string' ? value.timestampValue : '';
}

function readStringArray(fields: FirestoreFields, key: string): string[] {
  const value = fields[key] as {
    arrayValue?: { values?: Array<{ stringValue?: unknown }> };
  } | undefined;
  return (value?.arrayValue?.values ?? [])
    .map((entry) => entry.stringValue)
    .filter((entry): entry is string => typeof entry === 'string');
}

function stringValue(value: string): FirestoreValue {
  return { stringValue: value };
}

function integerValue(value: number): FirestoreValue {
  return { integerValue: String(value) };
}

function booleanValue(value: boolean): FirestoreValue {
  return { booleanValue: value };
}

function timestampValue(value: string): FirestoreValue {
  return { timestampValue: value };
}

function stringArrayValue(values: string[]): FirestoreValue {
  return {
    arrayValue: {
      values: values.map(stringValue),
    },
  };
}

function mapValue(fields: FirestoreFields): FirestoreValue {
  return { mapValue: { fields } };
}

async function readJson<T>(c: AppContext): Promise<T> {
  try {
    return (await c.req.json()) as T;
  } catch {
    throw new HttpError(400, 'INVALID_JSON', 'Request body must be JSON.');
  }
}

function readRequiredString(
  body: Record<string, unknown>,
  key: string,
  min: number,
  max: number,
): string {
  const value = body[key];
  if (typeof value !== 'string') {
    throw new HttpError(400, 'INVALID_BODY', `${key} is required.`);
  }
  const trimmed = value.trim();
  if (trimmed.length < min || trimmed.length > max) {
    throw new HttpError(
      400,
      'INVALID_BODY',
      `${key} must be between ${min} and ${max} characters.`,
    );
  }
  return trimmed;
}

function randomId(): string {
  return crypto.randomUUID().replaceAll('-', '');
}

function randomPin(): string {
  return Math.floor(Math.random() * 1_000_000)
    .toString()
    .padStart(6, '0');
}

function assertJoinRateLimit(key: string, limit: number): void {
  const now = Date.now();
  const existing = joinAttempts.get(key);
  if (!existing || now - existing.windowStart > INVITE_TTL_MS) {
    joinAttempts.set(key, { windowStart: now, count: 1 });
    return;
  }
  if (existing.count >= limit) {
    throw new HttpError(429, 'RATE_LIMITED', 'Too many PIN attempts. Try again later.');
  }
  existing.count += 1;
}

async function setAcl(
  env: Bindings,
  cid: string,
  uid: string,
  enabled: boolean,
): Promise<void> {
  let lastError: unknown;
  for (let attempt = 0; attempt < 3; attempt += 1) {
    try {
      const base = (isEmulator(env)
        ? env.RTDB_EMULATOR_URL ?? 'http://127.0.0.1:9000'
        : env.FIREBASE_DATABASE_URL
      ).replace(/\/$/, '');
      const url = new URL(`${base}/acl/${encodeURIComponent(cid)}/${encodeURIComponent(uid)}.json`);
      if (isEmulator(env)) {
        url.searchParams.set('ns', `${env.FIREBASE_PROJECT_ID}-default-rtdb`);
        url.searchParams.set('access_token', 'owner');
      }
      const headers = new Headers();
      if (isEmulator(env)) {
        headers.set('Authorization', 'Bearer owner');
      } else {
        headers.set('Authorization', `Bearer ${await getGoogleAccessToken(env)}`);
      }
      if (enabled) headers.set('content-type', 'application/json');
      const response = await fetch(url, {
        method: enabled ? 'PUT' : 'DELETE',
        headers,
        body: enabled ? 'true' : undefined,
      });
      if (response.ok) return;
      lastError = new Error(`RTDB ACL ${response.status}`);
    } catch (error) {
      lastError = error;
    }
    await new Promise((resolve) => setTimeout(resolve, 150 * (attempt + 1)));
  }

  console.error('ACL mirror failed', { cid, uid, enabled, lastError });
  throw new HttpError(
    502,
    'ACL_SYNC_FAILED',
    'The circle was updated but live access could not be mirrored. Try again.',
  );
}

export default {
  fetch: app.fetch,
  async scheduled(
    _event: ScheduledEvent,
    env: Bindings,
    ctx: ExecutionContext,
  ): Promise<void> {
    ctx.waitUntil(reconcileAcl(env));
  },
};

async function reconcileAcl(env: Bindings): Promise<void> {
  try {
    const circles = await runQuery(env, null, 'circles');
    for (const cid of circles) {
      const members = await runQuery(env, `circles/${cid}`, 'members');
      const current = await readAcl(env, cid);
      const expected = new Set(members);

      for (const uid of expected) {
        if (current[uid] !== true) {
          await setAcl(env, cid, uid, true);
        }
      }
      for (const uid of Object.keys(current)) {
        if (!expected.has(uid)) {
          await setAcl(env, cid, uid, false);
        }
      }
    }
  } catch (error) {
    console.error('ACL reconcile failed', error);
  }
}

async function runQuery(
  env: Bindings,
  parent: string | null,
  collectionId: string,
): Promise<string[]> {
  const body: Record<string, unknown> = {
    structuredQuery: {
      from: [{ collectionId }],
    },
  };
  if (parent) {
    body.structuredQuery = {
      ...(body.structuredQuery as Record<string, unknown>),
      parent: documentName(env, parent),
    };
  }
  const response = await firestoreFetch(env, ':runQuery', {
    method: 'POST',
    body: JSON.stringify(body),
  });
  if (!response.ok) throw await firestoreError(response);
  const rows = (await response.json()) as Array<{
    document?: { name?: string };
  }>;
  return rows
    .map((row) => row.document?.name?.split('/').pop())
    .filter((value): value is string => Boolean(value));
}

async function readAcl(
  env: Bindings,
  cid: string,
): Promise<Record<string, boolean>> {
  const base = (isEmulator(env)
    ? env.RTDB_EMULATOR_URL ?? 'http://127.0.0.1:9000'
    : env.FIREBASE_DATABASE_URL
  ).replace(/\/$/, '');
  const url = new URL(`${base}/acl/${encodeURIComponent(cid)}.json`);
  if (isEmulator(env)) {
    url.searchParams.set('ns', `${env.FIREBASE_PROJECT_ID}-default-rtdb`);
    url.searchParams.set('access_token', 'owner');
  }
  const headers = new Headers();
  if (isEmulator(env)) {
    headers.set('Authorization', 'Bearer owner');
  } else {
    headers.set('Authorization', `Bearer ${await getGoogleAccessToken(env)}`);
  }
  const response = await fetch(url, { headers });
  if (response.status === 404) return {};
  if (!response.ok) throw new Error(`RTDB ACL read ${response.status}`);
  const data = (await response.json()) as Record<string, unknown> | null;
  return Object.fromEntries(
    Object.entries(data ?? {}).filter(([, value]) => value === true),
  ) as Record<string, boolean>;
}
