import type {
  LatestMomentDoc,
  MemberMoodDoc,
  RoomDocument,
  UserDocument,
  WebPushSubscriptionDoc,
} from "./types";
import { isValidFirestoreId } from "./utils";

interface FirestoreValue {
  nullValue?: null;
  booleanValue?: boolean;
  integerValue?: string;
  doubleValue?: number;
  timestampValue?: string;
  stringValue?: string;
  arrayValue?: { values?: FirestoreValue[] };
  mapValue?: { fields?: Record<string, FirestoreValue> };
}

interface FirestoreRestDocument {
  name?: string;
  fields?: Record<string, FirestoreValue>;
}

function decodeFirestoreValue(value: FirestoreValue | undefined): unknown {
  if (!value) return null;
  if ("nullValue" in value) return null;
  if ("stringValue" in value) return value.stringValue ?? "";
  if ("booleanValue" in value) return Boolean(value.booleanValue);
  if ("integerValue" in value) return Number(value.integerValue);
  if ("doubleValue" in value) return Number(value.doubleValue);
  if ("timestampValue" in value) return value.timestampValue ?? null;
  if ("arrayValue" in value) {
    return (value.arrayValue?.values ?? []).map((item) => decodeFirestoreValue(item));
  }
  if ("mapValue" in value) {
    return decodeFirestoreFields(value.mapValue?.fields);
  }
  return null;
}

function decodeFirestoreFields(
  fields: Record<string, FirestoreValue> | undefined,
): Record<string, unknown> {
  const result: Record<string, unknown> = {};
  if (!fields) return result;
  for (const [key, val] of Object.entries(fields)) {
    result[key] = decodeFirestoreValue(val);
  }
  return result;
}

async function fetchDocumentFields(
  projectId: string,
  accessToken: string,
  collection: "rooms" | "users",
  docId: string,
): Promise<Record<string, unknown> | null> {
  if (!isValidFirestoreId(docId)) {
    throw new Error(`Invalid Firestore document id for ${collection}`);
  }

  const url = `https://firestore.googleapis.com/v1/projects/${encodeURIComponent(projectId)}/databases/(default)/documents/${collection}/${encodeURIComponent(docId)}`;

  const response = await fetch(url, {
    method: "GET",
    headers: {
      Authorization: `Bearer ${accessToken}`,
      Accept: "application/json",
    },
  });

  if (response.status === 404) {
    return null;
  }

  if (!response.ok) {
    throw new Error(`Firestore REST error on ${collection} (HTTP ${response.status})`);
  }

  const doc = (await response.json()) as FirestoreRestDocument;
  return decodeFirestoreFields(doc.fields);
}

function parseLatestMoment(raw: unknown): LatestMomentDoc | null {
  if (!raw || typeof raw !== "object") return null;
  const obj = raw as Record<string, unknown>;
  const senderUid = typeof obj.senderUid === "string" ? obj.senderUid : "";
  const type = obj.type === "DOODLE" ? "DOODLE" : obj.type === "PHOTO" ? "PHOTO" : null;
  const imageUrl = typeof obj.imageUrl === "string" ? obj.imageUrl : "";
  const caption = typeof obj.caption === "string" ? obj.caption : null;
  const createdAt = typeof obj.createdAt === "string" ? obj.createdAt : "";

  if (!senderUid || !type || !imageUrl) return null;
  return { senderUid, type, imageUrl, caption, createdAt };
}

function parseMemberMoods(raw: unknown): Record<string, MemberMoodDoc> {
  const moods: Record<string, MemberMoodDoc> = {};
  if (!raw || typeof raw !== "object") return moods;

  for (const [uid, value] of Object.entries(raw as Record<string, unknown>)) {
    if (!value || typeof value !== "object") continue;
    const entry = value as Record<string, unknown>;
    if (typeof entry.mood === "string" && entry.mood.length > 0) {
      moods[uid] = {
        mood: entry.mood,
        updatedAt: typeof entry.updatedAt === "string" ? entry.updatedAt : "",
      };
    }
  }
  return moods;
}

function parseWebPushSubscription(raw: unknown): WebPushSubscriptionDoc | null {
  if (!raw || typeof raw !== "object") return null;
  const obj = raw as Record<string, unknown>;
  const keys = obj.keys as Record<string, unknown> | undefined;
  if (
    typeof obj.endpoint === "string" &&
    keys &&
    typeof keys.p256dh === "string" &&
    typeof keys.auth === "string"
  ) {
    return {
      endpoint: obj.endpoint,
      keys: { p256dh: keys.p256dh, auth: keys.auth },
    };
  }
  return null;
}

export async function getRoomDocument(
  projectId: string,
  accessToken: string,
  roomId: string,
): Promise<RoomDocument | null> {
  const fields = await fetchDocumentFields(projectId, accessToken, "rooms", roomId);
  if (!fields) return null;

  const memberUids = Array.isArray(fields.memberUids)
    ? fields.memberUids.filter((item): item is string => typeof item === "string")
    : [];

  return {
    memberUids,
    widgetSecret: typeof fields.widgetSecret === "string" ? fields.widgetSecret : "",
    activeInviteCode:
      typeof fields.activeInviteCode === "string" ? fields.activeInviteCode : null,
    createdAt: typeof fields.createdAt === "string" ? fields.createdAt : null,
    latestMoment: parseLatestMoment(fields.latestMoment),
    memberMoods: parseMemberMoods(fields.memberMoods),
  };
}

export async function getUserDocument(
  projectId: string,
  accessToken: string,
  uid: string,
): Promise<UserDocument | null> {
  const fields = await fetchDocumentFields(projectId, accessToken, "users", uid);
  if (!fields) return null;

  return {
    displayName: typeof fields.displayName === "string" ? fields.displayName : "Pasangan",
    photoUrl: typeof fields.photoUrl === "string" ? fields.photoUrl : null,
    fcmToken: typeof fields.fcmToken === "string" ? fields.fcmToken : null,
    roomId: typeof fields.roomId === "string" ? fields.roomId : null,
    updatedAt: typeof fields.updatedAt === "string" ? fields.updatedAt : null,
    webPushSubscription: parseWebPushSubscription(fields.webPushSubscription),
  };
}
