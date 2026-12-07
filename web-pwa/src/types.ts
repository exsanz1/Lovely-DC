export type MomentType = "PHOTO" | "DOODLE";

export interface WebPushSubscriptionDoc {
  endpoint: string;
  keys: {
    p256dh: string;
    auth: string;
  };
}

export interface UserProfile {
  uid: string;
  displayName: string;
  photoUrl: string | null;
  fcmToken: string;
  roomId: string | null;
  updatedAtMillis: number;
  webPushSubscription: WebPushSubscriptionDoc | null;
}

export interface InviteInfo {
  code: string;
  creatorUid: string;
  roomId: string;
  createdAtMillis: number;
  expiresAtMillis: number;
}

export interface LatestMoment {
  senderUid: string;
  type: MomentType;
  imageUrl: string;
  caption: string | null;
  createdAtMillis: number;
}

export interface MomentHistoryItem {
  id: string;
  senderUid: string;
  type: MomentType;
  imageUrl: string;
  caption: string | null;
  createdAtMillis: number;
}

export interface MemberMood {
  mood: string;
  updatedAtMillis: number;
}

export interface RoomData {
  roomId: string;
  memberUids: string[];
  widgetSecret: string;
  activeInviteCode: string | null;
  createdAtMillis: number;
  latestMoment: LatestMoment | null;
  memberMoods: Record<string, MemberMood>;
}

export type MoodIconKey = "MISS_YOU" | "WORK" | "MEAL" | "FREE_CALL" | "SLEEP" | "HUG";

export interface MoodPreset {
  label: string;
  iconKey: MoodIconKey;
}

export const MOOD_PRESETS: readonly MoodPreset[] = [
  { label: "Kangen", iconKey: "MISS_YOU" },
  { label: "Lagi kerja", iconKey: "WORK" },
  { label: "Makan", iconKey: "MEAL" },
  { label: "Siap telepon", iconKey: "FREE_CALL" },
  { label: "Ngantuk", iconKey: "SLEEP" },
  { label: "Butuh peluk", iconKey: "HUG" },
];

export function moodIconKeyFor(moodLabel: string): MoodIconKey {
  const exact = MOOD_PRESETS.find((m) => m.label.toLowerCase() === moodLabel.toLowerCase());
  if (exact) return exact.iconKey;
  const lower = moodLabel.toLowerCase();
  if (lower.includes("call") || lower.includes("telepon")) return "FREE_CALL";
  if (lower.includes("tidur") || lower.includes("ngantuk")) return "SLEEP";
  if (lower.includes("kerja")) return "WORK";
  if (lower.includes("makan")) return "MEAL";
  if (lower.includes("peluk")) return "HUG";
  return "MISS_YOU";
}
