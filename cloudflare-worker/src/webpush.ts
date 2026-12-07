import type { Env, NotifyType, WebPushSendResult, WebPushSubscriptionDoc } from "./types";
import { base64UrlDecode, base64UrlEncode, base64UrlEncodeString } from "./utils";

const ALLOWED_WEB_PUSH_HOSTS = [
  "web.push.apple.com",
  "fcm.googleapis.com",
  "updates.push.services.mozilla.com",
];

const ALLOWED_WEB_PUSH_SUFFIXES = [
  ".push.apple.com",
  ".push.services.mozilla.com",
  ".notify.windows.com",
];

export interface WebPushNotificationInput {
  subscription: WebPushSubscriptionDoc;
  type: NotifyType;
  roomId: string;
  senderName: string;
  caption?: string;
  mood?: string;
  imageUrl?: string;
}

function isAllowedWebPushEndpoint(endpoint: string): boolean {
  try {
    const parsed = new URL(endpoint);
    if (parsed.protocol !== "https:") return false;
    if (parsed.username || parsed.password || parsed.port) return false;
    const host = parsed.hostname.toLowerCase();
    return (
      ALLOWED_WEB_PUSH_HOSTS.includes(host) ||
      ALLOWED_WEB_PUSH_SUFFIXES.some((suffix) => host.endsWith(suffix))
    );
  } catch {
    return false;
  }
}

function concatBytes(...arrays: Uint8Array[]): Uint8Array<ArrayBuffer> {
  let total = 0;
  for (const arr of arrays) total += arr.length;
  const result = new Uint8Array(new ArrayBuffer(total));
  let offset = 0;
  for (const arr of arrays) {
    result.set(arr, offset);
    offset += arr.length;
  }
  return result;
}

async function hmacSha256(keyBytes: Uint8Array, data: Uint8Array): Promise<Uint8Array<ArrayBuffer>> {
  const keyBuf = new Uint8Array(new ArrayBuffer(keyBytes.length));
  keyBuf.set(keyBytes);
  const dataBuf = new Uint8Array(new ArrayBuffer(data.length));
  dataBuf.set(data);

  const cryptoKey = await crypto.subtle.importKey(
    "raw",
    keyBuf,
    { name: "HMAC", hash: "SHA-256" },
    false,
    ["sign"],
  );
  const sig = await crypto.subtle.sign("HMAC", cryptoKey, dataBuf);
  return new Uint8Array(sig);
}

async function hkdfExtract(salt: Uint8Array, ikm: Uint8Array): Promise<Uint8Array<ArrayBuffer>> {
  return hmacSha256(salt, ikm);
}

async function hkdfExpand(
  prk: Uint8Array,
  info: Uint8Array,
  length: number,
): Promise<Uint8Array<ArrayBuffer>> {
  // Valid for all RFC 8291 outputs (length <= 32 bytes: 32, 16, 12)
  const t1 = await hmacSha256(prk, concatBytes(info, Uint8Array.of(0x01)));
  const out = new Uint8Array(new ArrayBuffer(length));
  out.set(t1.subarray(0, length));
  return out;
}

/**
 * Generates an RFC 8292 VAPID ES256 JWT using pure Cloudflare Workers Web Crypto.
 * `publicKeyB64Url`: 65-byte uncompressed P-256 key (`0x04 || x || y`).
 * `privateKeyB64Url`: 32-byte raw P-256 private scalar `d`.
 */
async function createVapidJwt(
  audience: string,
  subject: string,
  publicKeyB64Url: string,
  privateKeyB64Url: string,
): Promise<string> {
  const pubBytes = new Uint8Array(base64UrlDecode(publicKeyB64Url.trim()));
  const privBytes = new Uint8Array(base64UrlDecode(privateKeyB64Url.trim()));

  if (pubBytes.length !== 65 || pubBytes[0] !== 0x04 || privBytes.length !== 32) {
    throw new Error("Invalid VAPID P-256 key format");
  }

  const jwk: JsonWebKey = {
    kty: "EC",
    crv: "P-256",
    x: base64UrlEncode(pubBytes.subarray(1, 33)),
    y: base64UrlEncode(pubBytes.subarray(33, 65)),
    d: base64UrlEncode(privBytes),
    ext: false,
  };

  const signingKey = await crypto.subtle.importKey(
    "jwk",
    jwk,
    { name: "ECDSA", namedCurve: "P-256" },
    false,
    ["sign"],
  );

  const nowSec = Math.floor(Date.now() / 1000);
  const header = base64UrlEncodeString(JSON.stringify({ typ: "JWT", alg: "ES256" }));
  const payload = base64UrlEncodeString(
    JSON.stringify({
      aud: audience,
      exp: nowSec + 12 * 3600,
      sub: subject.trim(),
    }),
  );

  const signingInput = `${header}.${payload}`;
  const sigBuffer = await crypto.subtle.sign(
    { name: "ECDSA", hash: "SHA-256" },
    signingKey,
    new TextEncoder().encode(signingInput),
  );

  // Web Crypto ECDSA P-256 outputs IEEE P1363 (r || s, 64 bytes), matching JWS ES256 directly
  return `${signingInput}.${base64UrlEncode(new Uint8Array(sigBuffer))}`;
}

/**
 * Encrypts a JSON notification payload according to RFC 8291 + RFC 8188 (`aes128gcm`)
 * using pure Web Crypto API (ECDH P-256 + HKDF-SHA-256 + AES-128-GCM).
 */
async function encryptAes128GcmPayload(
  p256dhB64Url: string,
  authB64Url: string,
  plaintextJson: string,
): Promise<Uint8Array<ArrayBuffer>> {
  const uaPublicBytes = new Uint8Array(base64UrlDecode(p256dhB64Url.trim()));
  const authSecretBytes = new Uint8Array(base64UrlDecode(authB64Url.trim()));

  if (uaPublicBytes.length !== 65 || uaPublicBytes[0] !== 0x04) {
    throw new Error("Invalid subscriber p256dh key");
  }
  if (authSecretBytes.length !== 16) {
    throw new Error("Invalid subscriber auth secret");
  }

  // 1. Ephemeral sender ECDH P-256 keypair
  const asKeyPair = (await crypto.subtle.generateKey(
    { name: "ECDH", namedCurve: "P-256" },
    true,
    ["deriveBits"],
  )) as CryptoKeyPair;

  const asPublicBytes = new Uint8Array(
    (await crypto.subtle.exportKey("raw", asKeyPair.publicKey)) as ArrayBuffer,
  );

  const uaPublicKey = await crypto.subtle.importKey(
    "raw",
    uaPublicBytes,
    { name: "ECDH", namedCurve: "P-256" },
    false,
    [],
  );

  // 2. Shared ECDH secret (32 bytes)
  // Cast required because @cloudflare/workers-types declares `$public` while workerd runtime expects standard `public`
  const deriveParams = { name: "ECDH", public: uaPublicKey } as unknown as SubtleCryptoDeriveKeyAlgorithm;
  const ecdhSecret = new Uint8Array(
    await crypto.subtle.deriveBits(deriveParams, asKeyPair.privateKey, 256),
  );

  const encoder = new TextEncoder();

  // 3. RFC 8291 Section 3.3: IKM derivation
  const prkKey = await hkdfExtract(authSecretBytes, ecdhSecret);
  const keyInfo = concatBytes(
    encoder.encode("WebPush: info\0"),
    uaPublicBytes,
    asPublicBytes,
  );
  const ikm = await hkdfExpand(prkKey, keyInfo, 32);

  // 4. RFC 8188: random 16-byte salt -> CEK (16 bytes) & Nonce (12 bytes)
  const salt = crypto.getRandomValues(new Uint8Array(new ArrayBuffer(16)));
  const prk = await hkdfExtract(salt, ikm);
  const cek = await hkdfExpand(prk, encoder.encode("Content-Encoding: aes128gcm\0"), 16);
  const nonce = await hkdfExpand(prk, encoder.encode("Content-Encoding: nonce\0"), 12);

  // 5. Pad plaintext with final-record delimiter 0x02 and encrypt with AES-128-GCM
  const plaintextBytes = encoder.encode(plaintextJson);
  const paddedRecord = concatBytes(plaintextBytes, Uint8Array.of(0x02));

  const aesKey = await crypto.subtle.importKey(
    "raw",
    cek,
    { name: "AES-GCM" },
    false,
    ["encrypt"],
  );
  const ciphertext = new Uint8Array(
    await crypto.subtle.encrypt(
      { name: "AES-GCM", iv: nonce, tagLength: 128 },
      aesKey,
      paddedRecord,
    ),
  );

  // 6. RFC 8188 header: salt(16) || rs(4, 4096 BE) || idlen(1, 65) || keyid(65) || ciphertext
  const rsBytes = new Uint8Array([0x00, 0x00, 0x10, 0x00]); // 4096
  return concatBytes(
    salt,
    rsBytes,
    Uint8Array.of(asPublicBytes.length),
    asPublicBytes,
    ciphertext,
  );
}

function buildNotificationMessage(input: WebPushNotificationInput): {
  title: string;
  body: string;
} {
  switch (input.type) {
    case "POKE":
      return {
        title: `${input.senderName} mengirim detak jantung`,
        body: "Sedang memikirkanmu sekarang",
      };
    case "MOOD":
      return {
        title: `${input.senderName} mengganti status`,
        body: input.mood ? `Status sekarang: ${input.mood}` : "Status pasangan diperbarui",
      };
    case "MOMENT":
    default:
      return {
        title: `Kiriman baru dari ${input.senderName}`,
        body: input.caption ? input.caption : "Ketuk untuk melihat foto atau coretan terbaru",
      };
  }
}

/**
 * Sends an encrypted RFC 8291 Web Push notification with RFC 8292 VAPID ES256 auth.
 * Fully compatible with Safari iOS 16.4+ PWA (`web.push.apple.com`) and Chromium/Firefox.
 */
export async function sendWebPushNotification(
  env: Env,
  input: WebPushNotificationInput,
): Promise<WebPushSendResult> {
  const publicKey = env.VAPID_PUBLIC_KEY?.trim() ?? "";
  const privateKey = env.VAPID_PRIVATE_KEY?.trim() ?? "";
  const subject = env.VAPID_SUBJECT?.trim() ?? "";

  if (!publicKey || !privateKey || !subject) {
    return { sent: false, errorCode: "WEB_PUSH_NOT_CONFIGURED" };
  }

  if (!isAllowedWebPushEndpoint(input.subscription.endpoint)) {
    return { sent: false, errorCode: "UNSUPPORTED_PUSH_ENDPOINT" };
  }

  try {
    const endpointUrl = new URL(input.subscription.endpoint);
    const jwt = await createVapidJwt(endpointUrl.origin, subject, publicKey, privateKey);

    const { title, body } = buildNotificationMessage(input);
    const payloadJson = JSON.stringify({
      type: input.type,
      roomId: input.roomId,
      senderName: input.senderName,
      title,
      body,
      caption: input.caption ?? "",
      mood: input.mood ?? "",
      imageUrl: input.imageUrl ?? "",
      sentAt: Date.now(),
    });

    const encryptedBody = await encryptAes128GcmPayload(
      input.subscription.keys.p256dh,
      input.subscription.keys.auth,
      payloadJson,
    );

    const response = await fetch(input.subscription.endpoint, {
      method: "POST",
      headers: {
        Authorization: `vapid t=${jwt}, k=${publicKey}`,
        "Content-Type": "application/octet-stream",
        "Content-Encoding": "aes128gcm",
        TTL: "86400",
        Urgency: "high",
      },
      body: encryptedBody,
    });

    if (response.status >= 200 && response.status < 300) {
      return { sent: true, status: response.status };
    }

    const errorCode =
      response.status === 404 || response.status === 410
        ? "SUBSCRIPTION_EXPIRED"
        : `HTTP_${response.status}`;

    return { sent: false, status: response.status, errorCode };
  } catch (err) {
    console.error("Web Push error:", err instanceof Error ? err.message : String(err));
    return { sent: false, errorCode: "WEB_PUSH_SEND_ERROR" };
  }
}
