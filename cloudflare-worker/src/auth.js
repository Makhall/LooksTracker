const JWKS_URL =
  "https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com";

const keyCache = { keys: new Map(), expiresAt: 0 };

function b64urlToBytes(value) {
  let s = value.replace(/-/g, "+").replace(/_/g, "/");
  const pad = s.length % 4;
  if (pad) s += "=".repeat(4 - pad);
  const binary = atob(s);
  const bytes = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i++) bytes[i] = binary.charCodeAt(i);
  return bytes;
}

function decodeJson(value) {
  return JSON.parse(new TextDecoder().decode(b64urlToBytes(value)));
}

async function loadKeys() {
  const now = Date.now();
  if (keyCache.keys.size > 0 && now < keyCache.expiresAt) return keyCache.keys;

  const response = await fetch(JWKS_URL, {
    cf: { cacheTtl: 3600, cacheEverything: true },
  });
  if (!response.ok) throw new Error("jwks_unavailable");

  const data = await response.json();
  const keys = new Map();
  await Promise.all(
    (data.keys || []).map(async (jwk) => {
      const key = await crypto.subtle.importKey(
        "jwk",
        jwk,
        { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
        false,
        ["verify"],
      );
      keys.set(jwk.kid, key);
    }),
  );

  keyCache.keys = keys;
  keyCache.expiresAt = now + 3600_000;
  return keys;
}

/**
 * Verifies a Firebase ID token (RS256, Google securetoken JWKS).
 * Returns { uid, email } or null.
 */
export async function verifyFirebaseIdToken(token, projectId) {
  const parts = token.split(".");
  if (parts.length !== 3) return null;

  let header;
  let payload;
  try {
    header = decodeJson(parts[0]);
    payload = decodeJson(parts[1]);
  } catch {
    return null;
  }

  if (header.alg !== "RS256" || !header.kid) return null;

  const keys = await loadKeys();
  const key = keys.get(header.kid);
  if (!key) return null;

  const valid = await crypto.subtle.verify(
    "RSASSA-PKCS1-v1_5",
    key,
    b64urlToBytes(parts[2]),
    new TextEncoder().encode(`${parts[0]}.${parts[1]}`),
  );
  if (!valid) return null;

  const now = Math.floor(Date.now() / 1000);
  if (payload.aud !== projectId) return null;
  if (payload.iss !== `https://securetoken.google.com/${projectId}`) return null;
  if (typeof payload.sub !== "string" || payload.sub.length === 0) return null;
  if (typeof payload.exp !== "number" || payload.exp <= now) return null;
  if (typeof payload.iat !== "number" || payload.iat > now + 60) return null;

  return { uid: payload.sub, email: payload.email || null };
}
