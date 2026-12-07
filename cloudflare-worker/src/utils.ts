import type { Env } from "./types";

const FIRESTORE_ID_PATTERN = /^[a-zA-Z0-9_-]{1,128}$/;
const CLOUD_NAME_PATTERN = /^[a-zA-Z0-9_-]{1,64}$/;

export function base64UrlEncode(bytes: Uint8Array): string {
  let binary = "";
  for (let i = 0; i < bytes.length; i++) {
    binary += String.fromCharCode(bytes[i]);
  }
  return btoa(binary).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
}

export function base64UrlEncodeString(input: string): string {
  return base64UrlEncode(new TextEncoder().encode(input));
}

export function base64UrlDecode(input: string): ArrayBuffer {
  const padded = input.replace(/-/g, "+").replace(/_/g, "/");
  const padLength = (4 - (padded.length % 4)) % 4;
  const base64 = padded + "=".repeat(padLength);
  const binary = atob(base64);
  const buffer = new ArrayBuffer(binary.length);
  const bytes = new Uint8Array(buffer);
  for (let i = 0; i < binary.length; i++) {
    bytes[i] = binary.charCodeAt(i);
  }
  return buffer;
}

export function pemToArrayBuffer(pem: string): ArrayBuffer {
  const normalized = pem
    .replace(/\\n/g, "\n")
    .replace(/-----BEGIN [A-Z ]+-----/g, "")
    .replace(/-----END [A-Z ]+-----/g, "")
    .replace(/\s+/g, "");

  const binary = atob(normalized);
  const buffer = new ArrayBuffer(binary.length);
  const view = new Uint8Array(buffer);
  for (let i = 0; i < binary.length; i++) {
    view[i] = binary.charCodeAt(i);
  }
  return buffer;
}

/**
 * Constant-time string comparison by comparing SHA-256 digests byte-by-byte.
 * Prevents leaking secret length or matching prefix via response timing.
 */
export async function timingSafeEqual(a: string, b: string): Promise<boolean> {
  const encoder = new TextEncoder();
  const [hashA, hashB] = await Promise.all([
    crypto.subtle.digest("SHA-256", encoder.encode(a)),
    crypto.subtle.digest("SHA-256", encoder.encode(b)),
  ]);

  const bytesA = new Uint8Array(hashA);
  const bytesB = new Uint8Array(hashB);
  let diff = 0;
  for (let i = 0; i < bytesA.length; i++) {
    diff |= bytesA[i] ^ bytesB[i];
  }
  return diff === 0;
}

/**
 * Computes lowercase hexadecimal SHA-1 digest (used for Cloudinary upload signatures).
 */
export async function sha1Hex(input: string): Promise<string> {
  const digest = await crypto.subtle.digest("SHA-1", new TextEncoder().encode(input));
  const bytes = new Uint8Array(digest);
  let hex = "";
  for (let i = 0; i < bytes.length; i++) {
    hex += bytes[i].toString(16).padStart(2, "0");
  }
  return hex;
}

export function isValidFirestoreId(value: string): boolean {
  return FIRESTORE_ID_PATTERN.test(value);
}

/**
 * Strictly allowlists Cloudinary HTTPS image URLs for the configured cloud name,
 * preventing arbitrary-host background fetches or tracking pixels on the partner's phone.
 */
export function isAllowedCloudinaryUrl(value: string, configuredCloudName?: string): boolean {
  if (value.length === 0 || value.length > 1000) return false;
  try {
    const parsed = new URL(value);
    if (parsed.protocol !== "https:") return false;
    if (parsed.username || parsed.password || parsed.port) return false;
    if (parsed.hostname.toLowerCase() !== "res.cloudinary.com") return false;
    if (parsed.pathname.includes("..")) return false;

    const cleanCloud = configuredCloudName?.trim();
    if (cleanCloud && CLOUD_NAME_PATTERN.test(cleanCloud)) {
      return parsed.pathname.startsWith(`/${cleanCloud}/image/upload/`);
    }
    return /^\/[a-zA-Z0-9_-]{1,64}\/image\/upload\/.+/.test(parsed.pathname);
  } catch {
    return false;
  }
}

export function buildSecurityAndCorsHeaders(
  request: Request,
  env: Env,
): Record<string, string> {
  const headers: Record<string, string> = {
    "Content-Type": "application/json; charset=utf-8",
    "Cache-Control": "no-store",
    "X-Content-Type-Options": "nosniff",
    "X-Frame-Options": "DENY",
    "Referrer-Policy": "no-referrer",
  };

  const origin = request.headers.get("Origin");
  const rawAllowed = [env.ALLOWED_ORIGIN, env.ALLOWED_ORIGINS]
    .filter((item): item is string => typeof item === "string" && item.trim().length > 0)
    .join(",");

  if (origin && rawAllowed) {
    const allowed = rawAllowed
      .split(",")
      .map((item) => item.trim().replace(/\/+$/, ""))
      .filter((item) => item.length > 0);

    const normalizedOrigin = origin.replace(/\/+$/, "");
    if (allowed.includes("*") || allowed.includes(normalizedOrigin)) {
      headers["Access-Control-Allow-Origin"] = allowed.includes("*") ? "*" : origin;
      headers["Access-Control-Allow-Methods"] = "GET, POST, OPTIONS";
      headers["Access-Control-Allow-Headers"] = "Authorization, Content-Type, X-Widget-Secret";
      headers["Access-Control-Max-Age"] = "86400";
      headers["Vary"] = "Origin";
    }
  }

  return headers;
}

export function jsonResponse(
  body: unknown,
  status: number,
  headers: Record<string, string>,
): Response {
  return new Response(JSON.stringify(body), { status, headers });
}
