import type { Env } from "./types";
import { base64UrlEncode, base64UrlEncodeString, pemToArrayBuffer } from "./utils";

const GOOGLE_TOKEN_URI = "https://oauth2.googleapis.com/token";
const GOOGLE_SCOPES = [
  "https://www.googleapis.com/auth/datastore",
  "https://www.googleapis.com/auth/firebase.messaging",
].join(" ");

interface TokenResponse {
  access_token: string;
  expires_in: number;
  token_type: string;
}

interface CachedToken {
  cacheKey: string;
  accessToken: string;
  expiresAtMs: number;
}

let cachedToken: CachedToken | null = null;
let cachedPrivateKey: { pemHash: string; key: CryptoKey } | null = null;

async function importServiceAccountKey(pem: string): Promise<CryptoKey> {
  const hashBytes = new Uint8Array(
    await crypto.subtle.digest("SHA-256", new TextEncoder().encode(pem)),
  );
  const pemHash = base64UrlEncode(hashBytes);

  if (cachedPrivateKey && cachedPrivateKey.pemHash === pemHash) {
    return cachedPrivateKey.key;
  }

  const keyData = pemToArrayBuffer(pem);
  const key = await crypto.subtle.importKey(
    "pkcs8",
    keyData,
    { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
    false,
    ["sign"],
  );

  cachedPrivateKey = { pemHash, key };
  return key;
}

/**
 * Generates and caches a Google OAuth2 Access Token signed with the Firebase
 * Service Account private key (JWT RS256 bearer assertion).
 */
export async function getGoogleAccessToken(env: Env): Promise<string> {
  const nowMs = Date.now();
  const cacheKey = `${env.FIREBASE_PROJECT_ID}:${env.FIREBASE_SERVICE_ACCOUNT_EMAIL}`;

  if (
    cachedToken &&
    cachedToken.cacheKey === cacheKey &&
    nowMs < cachedToken.expiresAtMs - 120_000
  ) {
    return cachedToken.accessToken;
  }

  const nowSec = Math.floor(nowMs / 1000);
  const header = base64UrlEncodeString(JSON.stringify({ alg: "RS256", typ: "JWT" }));
  const claimSet = base64UrlEncodeString(
    JSON.stringify({
      iss: env.FIREBASE_SERVICE_ACCOUNT_EMAIL,
      scope: GOOGLE_SCOPES,
      aud: GOOGLE_TOKEN_URI,
      iat: nowSec,
      exp: nowSec + 3600,
    }),
  );

  const signingInput = `${header}.${claimSet}`;
  const privateKey = await importServiceAccountKey(env.FIREBASE_PRIVATE_KEY);
  const signatureBuffer = await crypto.subtle.sign(
    "RSASSA-PKCS1-v1_5",
    privateKey,
    new TextEncoder().encode(signingInput),
  );
  const assertion = `${signingInput}.${base64UrlEncode(new Uint8Array(signatureBuffer))}`;

  const body = new URLSearchParams({
    grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer",
    assertion,
  });

  const response = await fetch(GOOGLE_TOKEN_URI, {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: body.toString(),
  });

  if (!response.ok) {
    throw new Error(`Google OAuth2 token exchange failed (HTTP ${response.status})`);
  }

  const tokenData = (await response.json()) as TokenResponse;
  if (!tokenData.access_token) {
    throw new Error("Google OAuth2 response missing access_token");
  }

  cachedToken = {
    cacheKey,
    accessToken: tokenData.access_token,
    expiresAtMs: nowMs + (tokenData.expires_in ?? 3600) * 1000,
  };

  return tokenData.access_token;
}
