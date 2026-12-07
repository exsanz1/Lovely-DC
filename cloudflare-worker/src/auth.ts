import type { VerifiedFirebaseUser } from "./types";
import { base64UrlDecode } from "./utils";

const FIREBASE_JWKS_URL =
  "https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com";

interface GoogleJwk extends JsonWebKey {
  kid: string;
  alg?: string;
  use?: string;
}

interface JwksResponse {
  keys: GoogleJwk[];
}

interface JwtHeader {
  alg?: string;
  kid?: string;
  typ?: string;
}

interface FirebaseJwtPayload {
  aud?: string;
  iss?: string;
  sub?: string;
  exp?: number;
  iat?: number;
  auth_time?: number;
  email?: string;
}

interface CachedJwks {
  keysByKid: Map<string, CryptoKey>;
  expiresAtMs: number;
}

let cachedJwks: CachedJwks | null = null;

function parseMaxAgeSeconds(cacheControl: string | null): number {
  if (!cacheControl) return 300;
  const match = cacheControl.match(/max-age=(\d+)/i);
  if (!match) return 300;
  const parsed = Number.parseInt(match[1], 10);
  if (!Number.isFinite(parsed) || parsed <= 0) return 300;
  return Math.min(parsed, 86_400);
}

async function fetchJwksKeys(forceRefresh = false): Promise<Map<string, CryptoKey>> {
  const now = Date.now();
  if (!forceRefresh && cachedJwks && now < cachedJwks.expiresAtMs) {
    return cachedJwks.keysByKid;
  }

  const response = await fetch(FIREBASE_JWKS_URL, {
    cf: { cacheTtl: 300, cacheEverything: true },
  });

  if (!response.ok) {
    throw new Error(`Failed to fetch Firebase JWKS (HTTP ${response.status})`);
  }

  const data = (await response.json()) as JwksResponse;
  if (!Array.isArray(data.keys) || data.keys.length === 0) {
    throw new Error("Firebase JWKS payload is empty");
  }

  const keysByKid = new Map<string, CryptoKey>();
  for (const jwk of data.keys) {
    if (!jwk.kid || jwk.kty !== "RSA") continue;
    const cryptoKey = await crypto.subtle.importKey(
      "jwk",
      jwk,
      { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
      false,
      ["verify"],
    );
    keysByKid.set(jwk.kid, cryptoKey);
  }

  const maxAgeSec = parseMaxAgeSeconds(response.headers.get("Cache-Control"));
  cachedJwks = {
    keysByKid,
    expiresAtMs: now + maxAgeSec * 1000,
  };
  return keysByKid;
}

function decodeJsonSegment<T>(segment: string): T {
  const bytes = base64UrlDecode(segment);
  const text = new TextDecoder().decode(bytes);
  return JSON.parse(text) as T;
}

/**
 * Verifies a Firebase Auth ID Token according to Firebase Auth specifications:
 * https://firebase.google.com/docs/auth/admin/verify-id-tokens
 */
export async function verifyFirebaseIdToken(
  idToken: string,
  projectId: string,
): Promise<VerifiedFirebaseUser> {
  const segments = idToken.split(".");
  if (segments.length !== 3) {
    throw new Error("Malformed JWT");
  }

  const [headerB64, payloadB64, signatureB64] = segments;

  let header: JwtHeader;
  let payload: FirebaseJwtPayload;
  try {
    header = decodeJsonSegment<JwtHeader>(headerB64);
    payload = decodeJsonSegment<FirebaseJwtPayload>(payloadB64);
  } catch {
    throw new Error("Invalid JWT encoding");
  }

  if (header.alg !== "RS256" || !header.kid) {
    throw new Error("Unsupported JWT algorithm or missing kid");
  }

  const nowSec = Math.floor(Date.now() / 1000);
  const clockSkewSec = 60;
  const expectedIssuer = `https://securetoken.google.com/${projectId}`;

  if (payload.aud !== projectId) {
    throw new Error("Invalid token audience");
  }
  if (payload.iss !== expectedIssuer) {
    throw new Error("Invalid token issuer");
  }
  if (typeof payload.sub !== "string" || payload.sub.length === 0 || payload.sub.length > 128) {
    throw new Error("Invalid token subject");
  }
  if (typeof payload.exp !== "number" || payload.exp <= nowSec) {
    throw new Error("Token expired");
  }
  if (typeof payload.iat !== "number" || payload.iat > nowSec + clockSkewSec) {
    throw new Error("Invalid token issued-at time");
  }
  if (typeof payload.auth_time === "number" && payload.auth_time > nowSec + clockSkewSec) {
    throw new Error("Invalid token auth_time");
  }

  let keys = await fetchJwksKeys(false);
  let publicKey = keys.get(header.kid);
  if (!publicKey) {
    // Key may have rotated recently; retry once with fresh JWKS
    keys = await fetchJwksKeys(true);
    publicKey = keys.get(header.kid);
  }
  if (!publicKey) {
    throw new Error("Unknown signing key id");
  }

  const signingInput = new TextEncoder().encode(`${headerB64}.${payloadB64}`);
  const signatureBytes = base64UrlDecode(signatureB64);

  const valid = await crypto.subtle.verify(
    "RSASSA-PKCS1-v1_5",
    publicKey,
    signatureBytes,
    signingInput,
  );

  if (!valid) {
    throw new Error("Invalid token signature");
  }

  return {
    uid: payload.sub,
    email: typeof payload.email === "string" ? payload.email : undefined,
  };
}
