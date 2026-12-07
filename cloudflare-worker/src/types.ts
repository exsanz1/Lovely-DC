export interface Env {
  FIREBASE_PROJECT_ID: string;
  FIREBASE_SERVICE_ACCOUNT_EMAIL: string;
  FIREBASE_PRIVATE_KEY: string;
  CLOUDINARY_CLOUD_NAME?: string;
  CLOUDINARY_API_KEY?: string;
  CLOUDINARY_API_SECRET?: string;
  ALLOWED_ORIGIN?: string;
  ALLOWED_ORIGINS?: string;

  // Phase 2: Web Push (iPhone PWA / Safari 16.4+) VAPID secrets
  VAPID_PUBLIC_KEY?: string;
  VAPID_PRIVATE_KEY?: string;
  VAPID_SUBJECT?: string;
}

export type NotifyType = "MOMENT" | "MOOD" | "POKE";

export interface NotifyPayload {
  imageUrl?: string;
  caption?: string;
  mood?: string;
  momentType?: "PHOTO" | "DOODLE";
}

export interface NotifyRequestBody {
  roomId: string;
  type: NotifyType;
  payload?: NotifyPayload;
}

export interface LatestMomentDoc {
  senderUid: string;
  type: "PHOTO" | "DOODLE";
  imageUrl: string;
  caption: string | null;
  createdAt: string;
}

export interface MemberMoodDoc {
  mood: string;
  updatedAt: string;
}

export interface RoomDocument {
  memberUids: string[];
  widgetSecret: string;
  activeInviteCode: string | null;
  createdAt: string | null;
  latestMoment: LatestMomentDoc | null;
  memberMoods: Record<string, MemberMoodDoc>;
}

/**
 * Phase 2 Web Push subscription stored on `users/{uid}.webPushSubscription`
 * when the partner installs the Web Companion PWA on iPhone.
 */
export interface WebPushSubscriptionDoc {
  endpoint: string;
  keys: {
    p256dh: string;
    auth: string;
  };
}

export interface UserDocument {
  displayName: string;
  photoUrl: string | null;
  fcmToken: string | null;
  roomId: string | null;
  updatedAt: string | null;
  webPushSubscription?: WebPushSubscriptionDoc | null;
}

export interface VerifiedFirebaseUser {
  uid: string;
  email?: string;
}

export interface FcmSendResult {
  sent: boolean;
  messageId?: string;
  errorCode?: string;
}

export interface WebPushSendResult {
  sent: boolean;
  status?: number;
  errorCode?: string;
}

export interface WidgetFeedResponse {
  roomId: string;
  members: Record<string, { displayName: string }>;
  latestMoment: LatestMomentDoc | null;
  memberMoods: Record<string, MemberMoodDoc>;
  fetchedAt: string;
}
