const tokenCache = { token: null, expiresAt: 0 };
let signingKey = null;

function pemToDer(pem) {
  const b64 = pem.replace(/-----[^-]+-----/g, "").replace(/\s+/g, "");
  const binary = atob(b64);
  const bytes = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i++) bytes[i] = binary.charCodeAt(i);
  return bytes;
}

function bytesToB64url(bytes) {
  let s = "";
  for (const b of bytes) s += String.fromCharCode(b);
  return btoa(s).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
}

async function importSigningKey(sa) {
  if (signingKey && signingKey.email === sa.client_email) return signingKey.key;
  const key = await crypto.subtle.importKey(
    "pkcs8",
    pemToDer(sa.private_key),
    { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
    false,
    ["sign"],
  );
  signingKey = { email: sa.client_email, key };
  return key;
}

/** Mints and caches a Google OAuth access token for Firestore + RTDB admin calls. */
export async function getAccessToken(env) {
  const now = Date.now();
  if (tokenCache.token && now < tokenCache.expiresAt) return tokenCache.token;

  const sa = JSON.parse(env.GOOGLE_SERVICE_ACCOUNT_JSON);
  const key = await importSigningKey(sa);
  const iat = Math.floor(now / 1000);
  const header = bytesToB64url(
    new TextEncoder().encode(JSON.stringify({ alg: "RS256", typ: "JWT" })),
  );
  const payload = bytesToB64url(
    new TextEncoder().encode(
      JSON.stringify({
        iss: sa.client_email,
        scope:
          "https://www.googleapis.com/auth/userinfo.email https://www.googleapis.com/auth/datastore https://www.googleapis.com/auth/firebase.database https://www.googleapis.com/auth/firebase.messaging",
        aud: sa.token_uri,
        iat,
        exp: iat + 3600,
      }),
    ),
  );
  const signature = await crypto.subtle.sign(
    "RSASSA-PKCS1-v1_5",
    key,
    new TextEncoder().encode(`${header}.${payload}`),
  );
  const assertion = `${header}.${payload}.${bytesToB64url(new Uint8Array(signature))}`;

  const response = await fetch(sa.token_uri, {
    method: "POST",
    headers: { "content-type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({
      grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer",
      assertion,
    }),
  });
  if (!response.ok) throw new Error("oauth_failed");

  const data = await response.json();
  tokenCache.token = data.access_token;
  tokenCache.expiresAt = now + Math.max(60, (data.expires_in || 3600) - 60) * 1000;
  return tokenCache.token;
}

export function docName(env, path) {
  return `projects/${env.FIREBASE_PROJECT_ID}/databases/(default)/documents/${path}`;
}

export async function fsGet(env, path) {
  const token = await getAccessToken(env);
  const response = await fetch(`https://firestore.googleapis.com/v1/${docName(env, path)}`, {
    headers: { authorization: `Bearer ${token}` },
  });
  if (response.status === 404) return null;
  if (!response.ok) throw new Error(`firestore_get_${response.status}`);
  return response.json();
}

export async function fsList(env, path, pageSize = 2) {
  const token = await getAccessToken(env);
  const response = await fetch(
    `https://firestore.googleapis.com/v1/${docName(env, path)}?pageSize=${pageSize}`,
    { headers: { authorization: `Bearer ${token}` } },
  );
  if (!response.ok) throw new Error(`firestore_list_${response.status}`);
  return response.json();
}

export async function fsCommit(env, writes) {
  const token = await getAccessToken(env);
  const response = await fetch(
    `https://firestore.googleapis.com/v1/projects/${env.FIREBASE_PROJECT_ID}/databases/(default)/documents:commit`,
    {
      method: "POST",
      headers: {
        authorization: `Bearer ${token}`,
        "content-type": "application/json",
      },
      body: JSON.stringify({ writes }),
    },
  );
  const body = await response.json().catch(() => ({}));
  return { ok: response.ok, status: response.status, body };
}

export async function rtdbPut(env, path, value) {  const token = await getAccessToken(env);
  const response = await fetch(`${env.RTDB_URL}/${path}.json`, {
    method: "PUT",
    headers: {
      authorization: `Bearer ${token}`,
      "content-type": "application/json",
    },
    body: JSON.stringify(value),
  });
  if (!response.ok) throw new Error(`rtdb_put_${response.status}`);
}

export async function rtdbDelete(env, path) {
  const token = await getAccessToken(env);
  const response = await fetch(`${env.RTDB_URL}/${path}.json`, {
    method: "DELETE",
    headers: { authorization: `Bearer ${token}` },
  });
  if (!response.ok && response.status !== 404) {
    throw new Error(`rtdb_delete_${response.status}`);
  }
}

export async function rtdbGet(env, path) {
  const token = await getAccessToken(env);
  const response = await fetch(`${env.RTDB_URL}/${path}.json`, {
    headers: { authorization: `Bearer ${token}` },
  });
  if (response.status === 404) return null;
  if (!response.ok) throw new Error(`rtdb_get_${response.status}`);
  return response.json();
}

export async function fcmSend(env, token, data) {
  const access = await getAccessToken(env);
  const response = await fetch(
    `https://fcm.googleapis.com/v1/projects/${env.FIREBASE_PROJECT_ID}/messages:send`,
    {
      method: "POST",
      headers: {
        authorization: `Bearer ${access}`,
        "content-type": "application/json",
      },
      body: JSON.stringify({
        message: {
          token,
          data,
          android: { priority: "high" },
        },
      }),
    },
  );
  return { ok: response.ok, status: response.status };
}

export const str = (value) => ({ stringValue: value });
export const int = (value) => ({ integerValue: String(value) });
export const dbl = (value) => ({ doubleValue: value });
export const bool = (value) => ({ booleanValue: value });
export const ts = (value) => ({ timestampValue: value });

export const readString = (doc, field) => doc?.fields?.[field]?.stringValue ?? null;
export const readInt = (doc, field) => {
  const value = doc?.fields?.[field]?.integerValue;
  return value === undefined ? 0 : Number(value);
};
export const readDouble = (doc, field) => {
  const value = doc?.fields?.[field];
  if (value?.doubleValue !== undefined) return value.doubleValue;
  if (value?.integerValue !== undefined) return Number(value.integerValue);
  return null;
};
export const readBool = (doc, field) => doc?.fields?.[field]?.booleanValue === true;
export const readTimestamp = (doc, field) => doc?.fields?.[field]?.timestampValue ?? null;
