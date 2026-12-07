import { verifyFirebaseIdToken } from "./auth";
import { sendFcmDataMessage } from "./fcm";
import { getRoomDocument, getUserDocument } from "./firestore";
import { getGoogleAccessToken } from "./google";
import type { Env, NotifyRequestBody, NotifyType, WebPushSendResult, WidgetFeedResponse } from "./types";
import { sendWebPushNotification } from "./webpush";
import {
  buildSecurityAndCorsHeaders,
  isAllowedCloudinaryUrl,
  isValidFirestoreId,
  jsonResponse,
  sha1Hex,
  timingSafeEqual,
} from "./utils";

const VALID_NOTIFY_TYPES: ReadonlySet<string> = new Set<NotifyType>(["MOMENT", "MOOD", "POKE"]);

// Per-isolate sliding-window rate limiter (defense-in-depth alongside Cloudflare WAF rules)
const rateWindows = new Map<string, number[]>();
const NOTIFY_LIMIT_PER_MIN = 20;
const POKE_COOLDOWN_MS = 5_000;
const FEED_LIMIT_PER_MIN = 30;
const SIGN_LIMIT_PER_MIN = 15;
const RATE_WINDOW_MS = 60_000;

function checkRateLimit(key: string, maxRequests: number, windowMs: number): number | null {
  const now = Date.now();
  const timestamps = (rateWindows.get(key) ?? []).filter((ts) => now - ts < windowMs);
  if (timestamps.length >= maxRequests) {
    const oldest = timestamps[0] ?? now;
    const retryAfterSec = Math.max(1, Math.ceil((windowMs - (now - oldest)) / 1000));
    rateWindows.set(key, timestamps);
    return retryAfterSec;
  }
  timestamps.push(now);
  rateWindows.set(key, timestamps);
  // Keep map bounded inside isolate memory
  if (rateWindows.size > 500) {
    const firstKey = rateWindows.keys().next().value;
    if (firstKey) rateWindows.delete(firstKey);
  }
  return null;
}

function assertRequiredSecrets(env: Env): string | null {
  if (!env.FIREBASE_PROJECT_ID) return "FIREBASE_PROJECT_ID";
  if (!env.FIREBASE_SERVICE_ACCOUNT_EMAIL) return "FIREBASE_SERVICE_ACCOUNT_EMAIL";
  if (!env.FIREBASE_PRIVATE_KEY) return "FIREBASE_PRIVATE_KEY";
  return null;
}

function validateNotifyBody(
  raw: unknown,
): { ok: true; value: NotifyRequestBody } | { ok: false; error: string } {
  if (!raw || typeof raw !== "object") {
    return { ok: false, error: "Request body must be a JSON object" };
  }

  const obj = raw as Record<string, unknown>;
  if (typeof obj.roomId !== "string" || !isValidFirestoreId(obj.roomId)) {
    return { ok: false, error: "Invalid roomId" };
  }

  if (typeof obj.type !== "string" || !VALID_NOTIFY_TYPES.has(obj.type)) {
    return { ok: false, error: "Invalid type; expected MOMENT, MOOD, or POKE" };
  }

  return {
    ok: true,
    value: {
      roomId: obj.roomId,
      type: obj.type as NotifyType,
    },
  };
}

async function handleNotify(
  request: Request,
  env: Env,
  headers: Record<string, string>,
): Promise<Response> {
  const authHeader = request.headers.get("Authorization") ?? "";
  if (!authHeader.startsWith("Bearer ")) {
    return jsonResponse({ ok: false, error: "Missing Bearer token" }, 401, headers);
  }
  const idToken = authHeader.slice("Bearer ".length).trim();
  if (!idToken) {
    return jsonResponse({ ok: false, error: "Empty Bearer token" }, 401, headers);
  }

  let senderUid: string;
  try {
    const verified = await verifyFirebaseIdToken(idToken, env.FIREBASE_PROJECT_ID);
    senderUid = verified.uid;
  } catch {
    return jsonResponse({ ok: false, error: "Invalid or expired Firebase ID token" }, 401, headers);
  }

  // Per-user rate limiting
  const notifyRetry = checkRateLimit(`notify:${senderUid}`, NOTIFY_LIMIT_PER_MIN, RATE_WINDOW_MS);
  if (notifyRetry !== null) {
    return jsonResponse(
      { ok: false, error: "Too many requests" },
      429,
      { ...headers, "Retry-After": String(notifyRetry) },
    );
  }

  let rawBody: unknown;
  try {
    rawBody = await request.json();
  } catch {
    return jsonResponse({ ok: false, error: "Malformed JSON body" }, 400, headers);
  }

  const parsed = validateNotifyBody(rawBody);
  if (!parsed.ok) {
    return jsonResponse({ ok: false, error: parsed.error }, 422, headers);
  }

  const { roomId, type } = parsed.value;

  if (type === "POKE") {
    const pokeRetry = checkRateLimit(`poke:${senderUid}`, 1, POKE_COOLDOWN_MS);
    if (pokeRetry !== null) {
      return jsonResponse(
        { ok: false, error: "Please wait a few seconds before poking again" },
        429,
        { ...headers, "Retry-After": String(pokeRetry) },
      );
    }
  }

  const googleToken = await getGoogleAccessToken(env);
  const room = await getRoomDocument(env.FIREBASE_PROJECT_ID, googleToken, roomId);

  // Uniform 403 for both missing room and non-member to eliminate roomId existence oracle
  if (!room || !room.memberUids.includes(senderUid)) {
    return jsonResponse({ ok: false, error: "Forbidden" }, 403, headers);
  }

  const partnerUid = room.memberUids.find((uid) => uid !== senderUid);
  if (!partnerUid) {
    return jsonResponse(
      { ok: true, delivered: false, reason: "NO_PARTNER" },
      200,
      headers,
    );
  }

  const [senderDoc, partnerDoc] = await Promise.all([
    getUserDocument(env.FIREBASE_PROJECT_ID, googleToken, senderUid),
    getUserDocument(env.FIREBASE_PROJECT_ID, googleToken, partnerUid),
  ]);

  // Always source notification content authoritatively from Firestore (never trust client payload)
  const senderName = senderDoc?.displayName ?? "Pasanganmu";
  const rawImageUrl = room.latestMoment?.imageUrl ?? "";
  const imageUrl = isAllowedCloudinaryUrl(rawImageUrl, env.CLOUDINARY_CLOUD_NAME) ? rawImageUrl : "";
  const caption = (room.latestMoment?.caption ?? "").slice(0, 40);
  const mood = (room.memberMoods[senderUid]?.mood ?? "").slice(0, 30);
  const momentType = room.latestMoment?.type ?? "PHOTO";

  // Build strict string-only FCM data payload
  const fcmData: Record<string, string> = {
    type,
    roomId,
    senderUid,
    senderName,
    momentType,
    imageUrl,
    caption,
    mood,
    sentAt: String(Date.now()),
  };

  let fcmResult: { sent: boolean; messageId?: string; errorCode?: string } = {
    sent: false,
    errorCode: "NO_PARTNER_FCM_TOKEN",
  };

  if (partnerDoc?.fcmToken) {
    fcmResult = await sendFcmDataMessage(
      env.FIREBASE_PROJECT_ID,
      googleToken,
      partnerDoc.fcmToken,
      fcmData,
    );
  }

  // Phase 2: Send encrypted RFC 8291 Web Push (VAPID ES256) to iPhone PWA companion if subscribed
  let webPushResult: WebPushSendResult | undefined;
  if (partnerDoc?.webPushSubscription) {
    webPushResult = await sendWebPushNotification(env, {
      subscription: partnerDoc.webPushSubscription,
      type,
      roomId,
      senderName,
      caption: caption || undefined,
      mood: mood || undefined,
      imageUrl: imageUrl || undefined,
    });
  }

  return jsonResponse(
    {
      ok: true,
      delivered: fcmResult.sent || Boolean(webPushResult?.sent),
      fcm: fcmResult,
      ...(webPushResult ? { webPush: webPushResult } : {}),
    },
    200,
    headers,
  );
}

async function handleCloudinarySign(
  request: Request,
  env: Env,
  headers: Record<string, string>,
): Promise<Response> {
  const cloudName = env.CLOUDINARY_CLOUD_NAME?.trim() ?? "";
  const apiKey = env.CLOUDINARY_API_KEY?.trim() ?? "";
  const apiSecret = env.CLOUDINARY_API_SECRET?.trim() ?? "";

  if (!cloudName || !apiKey || !apiSecret) {
    console.error("Missing Cloudinary signing configuration");
    return jsonResponse({ ok: false, error: "Upload signing not configured" }, 500, headers);
  }

  const authHeader = request.headers.get("Authorization") ?? "";
  if (!authHeader.startsWith("Bearer ")) {
    return jsonResponse({ ok: false, error: "Missing Bearer token" }, 401, headers);
  }
  const idToken = authHeader.slice("Bearer ".length).trim();
  if (!idToken) {
    return jsonResponse({ ok: false, error: "Empty Bearer token" }, 401, headers);
  }

  let senderUid: string;
  try {
    const verified = await verifyFirebaseIdToken(idToken, env.FIREBASE_PROJECT_ID);
    senderUid = verified.uid;
  } catch {
    return jsonResponse({ ok: false, error: "Invalid or expired Firebase ID token" }, 401, headers);
  }

  const signRetry = checkRateLimit(`sign:${senderUid}`, SIGN_LIMIT_PER_MIN, RATE_WINDOW_MS);
  if (signRetry !== null) {
    return jsonResponse(
      { ok: false, error: "Too many upload requests" },
      429,
      { ...headers, "Retry-After": String(signRetry) },
    );
  }

  let rawBody: unknown;
  try {
    rawBody = await request.json();
  } catch {
    return jsonResponse({ ok: false, error: "Malformed JSON body" }, 400, headers);
  }

  const roomId =
    rawBody && typeof rawBody === "object" && typeof (rawBody as Record<string, unknown>).roomId === "string"
      ? ((rawBody as Record<string, unknown>).roomId as string).trim()
      : "";

  if (!isValidFirestoreId(roomId)) {
    return jsonResponse({ ok: false, error: "Invalid roomId" }, 422, headers);
  }

  const googleToken = await getGoogleAccessToken(env);
  const room = await getRoomDocument(env.FIREBASE_PROJECT_ID, googleToken, roomId);

  if (!room || !room.memberUids.includes(senderUid)) {
    return jsonResponse({ ok: false, error: "Forbidden" }, 403, headers);
  }

  // Cloudinary signature: alphabetically sorted params (`folder`, `timestamp`) + api_secret, SHA-1 hex
  const timestamp = Math.floor(Date.now() / 1000);
  const folder = `ldr-moments/${roomId}`;
  const signature = await sha1Hex(`folder=${folder}&timestamp=${timestamp}${apiSecret}`);

  return jsonResponse(
    {
      ok: true,
      cloudName,
      apiKey,
      timestamp,
      folder,
      signature,
    },
    200,
    headers,
  );
}

async function handleWidgetFeed(
  request: Request,
  url: URL,
  env: Env,
  headers: Record<string, string>,
): Promise<Response> {
  const clientIp = request.headers.get("CF-Connecting-IP") ?? "unknown";
  const feedRetry = checkRateLimit(`feed:${clientIp}`, FEED_LIMIT_PER_MIN, RATE_WINDOW_MS);
  if (feedRetry !== null) {
    return jsonResponse(
      { ok: false, error: "Too many requests" },
      429,
      { ...headers, "Retry-After": String(feedRetry) },
    );
  }

  const roomId = url.searchParams.get("roomId")?.trim() ?? "";

  // Require widget secret in header (never URL query string) so it never leaks into URL logs
  if (url.searchParams.has("secret")) {
    return jsonResponse(
      { ok: false, error: "Pass widget secret in X-Widget-Secret header, not URL query" },
      400,
      headers,
    );
  }

  const secret = request.headers.get("X-Widget-Secret")?.trim() ?? "";
  if (!isValidFirestoreId(roomId) || secret.length < 16 || secret.length > 128) {
    return jsonResponse({ ok: false, error: "Unauthorized" }, 401, headers);
  }

  const googleToken = await getGoogleAccessToken(env);
  const room = await getRoomDocument(env.FIREBASE_PROJECT_ID, googleToken, roomId);

  // Immediately revoke widget feed access once either partner unpairs (requires exactly 2 members)
  if (!room || !room.widgetSecret || room.memberUids.length !== 2) {
    return jsonResponse({ ok: false, error: "Unauthorized" }, 401, headers);
  }

  const secretMatches = await timingSafeEqual(secret, room.widgetSecret);
  if (!secretMatches) {
    return jsonResponse({ ok: false, error: "Unauthorized" }, 401, headers);
  }

  const sanitizedMoment =
    room.latestMoment && isAllowedCloudinaryUrl(room.latestMoment.imageUrl, env.CLOUDINARY_CLOUD_NAME)
      ? room.latestMoment
      : null;

  // Fetch only public displayName for room members (never leak fcmToken or widgetSecret)
  const memberEntries = await Promise.all(
    room.memberUids.map(async (uid) => {
      const userDoc = await getUserDocument(env.FIREBASE_PROJECT_ID, googleToken, uid);
      return [uid, { displayName: userDoc?.displayName ?? "Pasangan" }] as const;
    }),
  );

  const feed: WidgetFeedResponse = {
    roomId,
    members: Object.fromEntries(memberEntries),
    latestMoment: sanitizedMoment,
    memberMoods: room.memberMoods,
    fetchedAt: new Date().toISOString(),
  };

  return jsonResponse(feed, 200, headers);
}

export default {
  async fetch(request: Request, env: Env): Promise<Response> {
    const headers = buildSecurityAndCorsHeaders(request, env);

    if (request.method === "OPTIONS") {
      return new Response(null, { status: 204, headers });
    }

    const url = new URL(request.url);

    if (request.method === "GET" && url.pathname === "/health") {
      return jsonResponse({ ok: true, service: "ldr-widget-relay" }, 200, headers);
    }

    const missingSecret = assertRequiredSecrets(env);
    if (missingSecret) {
      console.error(`Missing required worker secret: ${missingSecret}`);
      return jsonResponse({ ok: false, error: "Server configuration incomplete" }, 500, headers);
    }

    try {
      if (request.method === "POST" && url.pathname === "/notify") {
        return await handleNotify(request, env, headers);
      }

      if (request.method === "POST" && url.pathname === "/cloudinary-sign") {
        return await handleCloudinarySign(request, env, headers);
      }

      if (request.method === "GET" && url.pathname === "/widget-feed") {
        return await handleWidgetFeed(request, url, env, headers);
      }

      return jsonResponse({ ok: false, error: "Not found" }, 404, headers);
    } catch (error) {
      console.error("Unhandled worker error:", error instanceof Error ? error.message : String(error));
      return jsonResponse({ ok: false, error: "Internal server error" }, 500, headers);
    }
  },
} satisfies ExportedHandler<Env>;
