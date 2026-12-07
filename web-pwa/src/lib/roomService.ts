import {
  arrayRemove,
  arrayUnion,
  collection,
  deleteDoc,
  doc,
  getDoc,
  limit,
  onSnapshot,
  orderBy,
  query,
  runTransaction,
  setDoc,
  Timestamp,
  updateDoc,
  writeBatch,
  type DocumentData,
  type DocumentSnapshot,
  type Unsubscribe,
} from "firebase/firestore";
import { updateProfile, type User } from "firebase/auth";
import type {
  InviteInfo,
  LatestMoment,
  MemberMood,
  MomentHistoryItem,
  MomentType,
  RoomData,
  UserProfile,
  WebPushSubscriptionDoc,
} from "../types";
import { auth, db } from "./firebase";
import { notifyPartner, uploadMomentImage } from "./workerApi";

const INVITE_TTL_SECONDS = 24 * 60 * 60;
const INVITE_CODE_REGEX = /^[A-Z0-9]{6}$/;

function requireDb() {
  if (!db) throw new Error("Firebase belum dikonfigurasi di file .env");
  return db;
}

function randomString(alphabet: string, length: number): string {
  const bytes = new Uint8Array(length);
  crypto.getRandomValues(bytes);
  let result = "";
  for (let i = 0; i < length; i++) {
    result += alphabet[bytes[i] % alphabet.length];
  }
  return result;
}

function generateInviteCode(): string {
  return randomString("ABCDEFGHJKLMNPQRSTUVWXYZ23456789", 6);
}

function generateWidgetSecret(): string {
  return randomString("abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789", 32);
}

function tsToMillis(raw: unknown): number {
  if (raw instanceof Timestamp) return raw.toMillis();
  if (raw && typeof raw === "object" && "toMillis" in raw && typeof (raw as { toMillis: unknown }).toMillis === "function") {
    return (raw as { toMillis: () => number }).toMillis();
  }
  return 0;
}

function parseUserProfile(snap: DocumentSnapshot<DocumentData>): UserProfile | null {
  if (!snap.exists()) return null;
  const d = snap.data();
  const rawSub = d.webPushSubscription as Record<string, unknown> | undefined;
  const subKeys = rawSub?.keys as Record<string, unknown> | undefined;
  const webPushSubscription: WebPushSubscriptionDoc | null =
    rawSub &&
    typeof rawSub.endpoint === "string" &&
    subKeys &&
    typeof subKeys.p256dh === "string" &&
    typeof subKeys.auth === "string"
      ? {
          endpoint: rawSub.endpoint,
          keys: { p256dh: subKeys.p256dh, auth: subKeys.auth },
        }
      : null;

  return {
    uid: snap.id,
    displayName: typeof d.displayName === "string" && d.displayName.trim() ? d.displayName : "Pengguna",
    photoUrl: typeof d.photoUrl === "string" ? d.photoUrl : null,
    fcmToken: typeof d.fcmToken === "string" ? d.fcmToken : "",
    roomId: typeof d.roomId === "string" ? d.roomId : null,
    updatedAtMillis: tsToMillis(d.updatedAt),
    webPushSubscription,
  };
}

function parseRoomData(snap: DocumentSnapshot<DocumentData>): RoomData | null {
  if (!snap.exists()) return null;
  const d = snap.data();

  const memberUids = Array.isArray(d.memberUids)
    ? d.memberUids.filter((u): u is string => typeof u === "string")
    : [];

  const rawMoment = d.latestMoment as Record<string, unknown> | null | undefined;
  let latestMoment: LatestMoment | null = null;
  if (rawMoment && typeof rawMoment.imageUrl === "string" && rawMoment.imageUrl) {
    latestMoment = {
      senderUid: typeof rawMoment.senderUid === "string" ? rawMoment.senderUid : "",
      type: rawMoment.type === "DOODLE" ? "DOODLE" : "PHOTO",
      imageUrl: rawMoment.imageUrl,
      caption: typeof rawMoment.caption === "string" ? rawMoment.caption : null,
      createdAtMillis: tsToMillis(rawMoment.createdAt),
    };
  }

  const rawMoods = d.memberMoods as Record<string, unknown> | undefined;
  const memberMoods: Record<string, MemberMood> = {};
  if (rawMoods && typeof rawMoods === "object") {
    for (const [uid, val] of Object.entries(rawMoods)) {
      if (val && typeof val === "object") {
        const entry = val as Record<string, unknown>;
        if (typeof entry.mood === "string" && entry.mood) {
          memberMoods[uid] = {
            mood: entry.mood,
            updatedAtMillis: tsToMillis(entry.updatedAt),
          };
        }
      }
    }
  }

  return {
    roomId: snap.id,
    memberUids,
    widgetSecret: typeof d.widgetSecret === "string" ? d.widgetSecret : "",
    activeInviteCode: typeof d.activeInviteCode === "string" ? d.activeInviteCode : null,
    createdAtMillis: tsToMillis(d.createdAt),
    latestMoment,
    memberMoods,
  };
}

export async function ensureUserProfile(user: User, fallbackName?: string): Promise<void> {
  const firestore = requireDb();
  const userRef = doc(firestore, "users", user.uid);
  const snap = await getDoc(userRef);
  const now = Timestamp.now();

  if (!snap.exists()) {
    const resolvedName = (
      fallbackName ||
      user.displayName ||
      user.email?.split("@")[0] ||
      "Pengguna"
    )
      .trim()
      .slice(0, 50) || "Pengguna";

    await setDoc(userRef, {
      displayName: resolvedName,
      photoUrl: user.photoURL && user.photoURL.startsWith("https://") ? user.photoURL : null,
      fcmToken: "",
      roomId: null,
      updatedAt: now,
    });
  } else if (fallbackName && fallbackName.trim()) {
    await updateDoc(userRef, {
      displayName: fallbackName.trim().slice(0, 50),
      updatedAt: now,
    });
  }
}

export async function updateUserDisplayName(user: User, newName: string): Promise<void> {
  const cleanName = newName.trim().slice(0, 50);
  if (!cleanName) throw new Error("Nama panggilan tidak boleh kosong");

  const firestore = requireDb();
  await updateProfile(user, { displayName: cleanName });
  await updateDoc(doc(firestore, "users", user.uid), {
    displayName: cleanName,
    updatedAt: Timestamp.now(),
  });
}

export async function saveWebPushSubscription(
  uid: string,
  subscription: WebPushSubscriptionDoc | null,
): Promise<void> {
  const firestore = requireDb();
  await updateDoc(doc(firestore, "users", uid), {
    webPushSubscription: subscription,
    updatedAt: Timestamp.now(),
  });
}

export function observeUser(
  uid: string,
  onChange: (profile: UserProfile | null) => void,
): Unsubscribe {
  const firestore = requireDb();
  return onSnapshot(
    doc(firestore, "users", uid),
    (snap) => onChange(parseUserProfile(snap)),
    () => onChange(null),
  );
}

export function observeRoom(
  roomId: string,
  onChange: (room: RoomData | null) => void,
): Unsubscribe {
  const firestore = requireDb();
  return onSnapshot(
    doc(firestore, "rooms", roomId),
    (snap) => onChange(parseRoomData(snap)),
    () => onChange(null),
  );
}

export function observeRecentMoments(
  roomId: string,
  onChange: (items: MomentHistoryItem[]) => void,
  maxItems = 30,
): Unsubscribe {
  const firestore = requireDb();
  const q = query(
    collection(firestore, "rooms", roomId, "moments"),
    orderBy("createdAt", "desc"),
    limit(maxItems),
  );
  return onSnapshot(
    q,
    (snap) => {
      const items: MomentHistoryItem[] = [];
      for (const d of snap.docs) {
        const data = d.data();
        if (typeof data.imageUrl !== "string" || !data.imageUrl) continue;
        items.push({
          id: d.id,
          senderUid: typeof data.senderUid === "string" ? data.senderUid : "",
          type: data.type === "DOODLE" ? "DOODLE" : "PHOTO",
          imageUrl: data.imageUrl,
          caption: typeof data.caption === "string" ? data.caption : null,
          createdAtMillis: tsToMillis(data.createdAt),
        });
      }
      onChange(items);
    },
    () => onChange([]),
  );
}

/**
 * Mirrors RoomRepository.createOrReuseInviteCode strictly obeying firestore.rules:
 * - Reuses existing solo room ONLY if never paired (`activeInviteCode != null && latestMoment == null`).
 * - Deletes ex-paired solo room before creating a new room with a fresh `widgetSecret`.
 */
export async function createOrReuseInviteCode(uid: string): Promise<InviteInfo> {
  const firestore = requireDb();
  const userRef = doc(firestore, "users", uid);
  const userSnap = await getDoc(userRef);

  if (!userSnap.exists() && auth?.currentUser) {
    await ensureUserProfile(auth.currentUser);
  }

  const existingRoomId = userSnap.data()?.roomId as string | null | undefined;
  const now = Timestamp.now();
  const expiresAt = new Timestamp(now.seconds + INVITE_TTL_SECONDS, now.nanoseconds);
  const newCode = generateInviteCode();
  const newInviteRef = doc(firestore, "invites", newCode);

  if (existingRoomId) {
    const existingRoomRef = doc(firestore, "rooms", existingRoomId);
    const existingRoomSnap = await getDoc(existingRoomRef).catch(() => null);
    const existingRoom = existingRoomSnap ? parseRoomData(existingRoomSnap) : null;

    if (
      existingRoom &&
      existingRoom.memberUids.length === 1 &&
      existingRoom.memberUids[0] === uid
    ) {
      const canSafelyReuse =
        Boolean(existingRoom.activeInviteCode) && existingRoom.latestMoment === null;

      if (canSafelyReuse) {
        const oldCode = existingRoom.activeInviteCode;
        let oldInviteExists = false;
        if (oldCode && oldCode !== newCode) {
          oldInviteExists = await getDoc(doc(firestore, "invites", oldCode))
            .then((s) => s.exists())
            .catch(() => false);
        }

        const batch = writeBatch(firestore);
        if (oldInviteExists && oldCode) {
          batch.delete(doc(firestore, "invites", oldCode));
        }
        batch.update(existingRoomRef, { activeInviteCode: newCode });
        batch.set(newInviteRef, {
          creatorUid: uid,
          roomId: existingRoomId,
          createdAt: now,
          expiresAt,
        });
        await batch.commit();

        return {
          code: newCode,
          creatorUid: uid,
          roomId: existingRoomId,
          createdAtMillis: now.toMillis(),
          expiresAtMillis: expiresAt.toMillis(),
        };
      } else {
        await deleteDoc(existingRoomRef).catch(() => {});
      }
    }
  }

  // Create fresh room + invite + link users/{uid}.roomId in ONE WriteBatch
  const roomRef = doc(collection(firestore, "rooms"));
  const widgetSecret = generateWidgetSecret();

  const batch = writeBatch(firestore);
  batch.set(roomRef, {
    memberUids: [uid],
    widgetSecret,
    activeInviteCode: newCode,
    createdAt: now,
    latestMoment: null,
    memberMoods: {},
  });
  batch.set(newInviteRef, {
    creatorUid: uid,
    roomId: roomRef.id,
    createdAt: now,
    expiresAt,
  });
  batch.update(userRef, {
    roomId: roomRef.id,
    updatedAt: now,
  });
  await batch.commit();

  return {
    code: newCode,
    creatorUid: uid,
    roomId: roomRef.id,
    createdAtMillis: now.toMillis(),
    expiresAtMillis: expiresAt.toMillis(),
  };
}

/**
 * Mirrors RoomRepository.joinWithInviteCode strictly obeying firestore.rules:
 * Atomic Firestore Transaction reading ONLY `invites/{code}`, updating `rooms/{roomId}`
 * and ONLY caller's `users/{uid}`, and deleting `invites/{code}`.
 */
export async function joinWithInviteCode(uid: string, rawCode: string): Promise<string> {
  const code = rawCode.trim().toUpperCase();
  if (!INVITE_CODE_REGEX.test(code)) {
    throw new Error("Kode ruang harus 6 karakter huruf besar atau angka");
  }

  const firestore = requireDb();
  const userRef = doc(firestore, "users", uid);
  const userSnap = await getDoc(userRef);

  if (!userSnap.exists() && auth?.currentUser) {
    await ensureUserProfile(auth.currentUser);
  }

  // Clean up any leftover solo room owned by caller before joining partner's room
  const prevRoomId = userSnap.data()?.roomId as string | null | undefined;
  if (prevRoomId) {
    const prevRoomSnap = await getDoc(doc(firestore, "rooms", prevRoomId)).catch(() => null);
    const prevRoom = prevRoomSnap ? parseRoomData(prevRoomSnap) : null;
    if (prevRoom && prevRoom.memberUids.length === 1 && prevRoom.memberUids[0] === uid) {
      let oldInviteExists = false;
      if (prevRoom.activeInviteCode) {
        oldInviteExists = await getDoc(doc(firestore, "invites", prevRoom.activeInviteCode))
          .then((s) => s.exists())
          .catch(() => false);
      }
      const cleanupBatch = writeBatch(firestore);
      if (oldInviteExists && prevRoom.activeInviteCode) {
        cleanupBatch.delete(doc(firestore, "invites", prevRoom.activeInviteCode));
      }
      cleanupBatch.delete(doc(firestore, "rooms", prevRoomId));
      cleanupBatch.update(userRef, { roomId: null, updatedAt: Timestamp.now() });
      await cleanupBatch.commit().catch(() => {});
    }
  }

  const inviteRef = doc(firestore, "invites", code);

  return runTransaction(firestore, async (tx) => {
    const inviteSnap = await tx.get(inviteRef);
    if (!inviteSnap.exists()) {
      throw new Error("Kode tidak ditemukan atau sudah digunakan");
    }

    const data = inviteSnap.data();
    if (data.creatorUid === uid) {
      throw new Error("Kamu tidak bisa memakai kode milikmu sendiri");
    }

    const expiresMs = tsToMillis(data.expiresAt);
    if (expiresMs <= Date.now()) {
      throw new Error("Kode sudah kedaluwarsa, minta pasangan buat kode baru");
    }

    const roomId = typeof data.roomId === "string" ? data.roomId : "";
    if (!roomId) throw new Error("Data kode tidak valid");

    const roomRef = doc(firestore, "rooms", roomId);

    tx.update(roomRef, {
      memberUids: arrayUnion(uid),
      activeInviteCode: null,
    });
    tx.update(userRef, {
      roomId,
      updatedAt: Timestamp.now(),
    });
    tx.delete(inviteRef);

    return roomId;
  });
}

export async function unpairRoom(uid: string, roomId: string): Promise<void> {
  const firestore = requireDb();
  const batch = writeBatch(firestore);
  batch.update(doc(firestore, "rooms", roomId), {
    memberUids: arrayRemove(uid),
  });
  batch.update(doc(firestore, "users", uid), {
    roomId: null,
    updatedAt: Timestamp.now(),
  });
  await batch.commit();
}

export async function cleanupAfterPartnerLeft(uid: string, roomId: string): Promise<void> {
  const firestore = requireDb();
  const batch = writeBatch(firestore);
  batch.delete(doc(firestore, "rooms", roomId));
  batch.update(doc(firestore, "users", uid), {
    roomId: null,
    updatedAt: Timestamp.now(),
  });
  await batch.commit().catch(() => {});
}

export async function sendMoment(
  uid: string,
  roomId: string,
  type: MomentType,
  jpegBlob: Blob,
  caption?: string,
): Promise<string> {
  const user = auth?.currentUser;
  if (!user) throw new Error("Sesi login tidak valid");

  const idToken = await user.getIdToken();
  const imageUrl = await uploadMomentImage(idToken, roomId, jpegBlob);

  const cleanCaption = caption?.trim().slice(0, 40) || null;
  const now = Timestamp.now();

  const momentMap = {
    senderUid: uid,
    type,
    imageUrl,
    caption: cleanCaption,
    createdAt: now,
  };

  const firestore = requireDb();
  const roomRef = doc(firestore, "rooms", roomId);
  const historyRef = doc(collection(firestore, "rooms", roomId, "moments"));

  const batch = writeBatch(firestore);
  batch.update(roomRef, { latestMoment: momentMap });
  batch.set(historyRef, momentMap);
  await batch.commit();

  // Best-effort push notification to partner (Android FCM + iPhone Web Push)
  await notifyPartner(idToken, roomId, "MOMENT").catch(() => {});
  return imageUrl;
}

export async function updateMood(uid: string, roomId: string, moodLabel: string): Promise<void> {
  const cleanMood = moodLabel.trim().slice(0, 30);
  if (!cleanMood) throw new Error("Mood tidak boleh kosong");

  const firestore = requireDb();
  await updateDoc(doc(firestore, "rooms", roomId), {
    [`memberMoods.${uid}`]: {
      mood: cleanMood,
      updatedAt: Timestamp.now(),
    },
  });

  const user = auth?.currentUser;
  if (user) {
    const idToken = await user.getIdToken();
    await notifyPartner(idToken, roomId, "MOOD").catch(() => {});
  }
}

export async function sendPoke(roomId: string): Promise<boolean> {
  const user = auth?.currentUser;
  if (!user) throw new Error("Sesi login tidak valid");
  const idToken = await user.getIdToken();
  const res = await notifyPartner(idToken, roomId, "POKE");
  return res.delivered;
}
