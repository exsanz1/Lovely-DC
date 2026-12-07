import type { WebPushSubscriptionDoc } from "../types";

export function isIosDevice(): boolean {
  if (typeof navigator === "undefined") return false;
  const ua = navigator.userAgent || "";
  const isClassicIos = /iPad|iPhone|iPod/.test(ua);
  const isIpadOs = navigator.platform === "MacIntel" && navigator.maxTouchPoints > 1;
  return isClassicIos || isIpadOs;
}

export function isStandalonePwa(): boolean {
  if (typeof window === "undefined") return false;
  const mediaMatch = window.matchMedia?.("(display-mode: standalone)").matches ?? false;
  const iosStandalone = (navigator as Navigator & { standalone?: boolean }).standalone === true;
  return mediaMatch || iosStandalone;
}

export function isWebPushSupported(): boolean {
  return (
    typeof window !== "undefined" &&
    "serviceWorker" in navigator &&
    "PushManager" in window &&
    "Notification" in window
  );
}

export async function registerServiceWorker(): Promise<ServiceWorkerRegistration | null> {
  if (typeof navigator === "undefined" || !("serviceWorker" in navigator)) {
    return null;
  }
  try {
    return await navigator.serviceWorker.register("/sw.js", { scope: "/" });
  } catch (err) {
    console.error("Service Worker registration failed:", err);
    return null;
  }
}

function urlBase64ToUint8Array(base64String: string): Uint8Array<ArrayBuffer> {
  const padding = "=".repeat((4 - (base64String.length % 4)) % 4);
  const base64 = (base64String + padding).replace(/-/g, "+").replace(/_/g, "/");
  const raw = atob(base64);
  const buffer = new ArrayBuffer(raw.length);
  const output = new Uint8Array(buffer);
  for (let i = 0; i < raw.length; i++) {
    output[i] = raw.charCodeAt(i);
  }
  return output;
}

function toSubscriptionDoc(sub: PushSubscription): WebPushSubscriptionDoc {
  const json = sub.toJSON();
  const p256dh = json.keys?.p256dh ?? "";
  const auth = json.keys?.auth ?? "";
  if (!sub.endpoint || !p256dh || !auth) {
    throw new Error("Data Web Push subscription tidak lengkap");
  }
  return {
    endpoint: sub.endpoint,
    keys: { p256dh, auth },
  };
}

export async function getExistingPushSubscription(): Promise<WebPushSubscriptionDoc | null> {
  if (!isWebPushSupported()) return null;
  try {
    const reg = await navigator.serviceWorker.ready;
    const sub = await reg.pushManager.getSubscription();
    return sub ? toSubscriptionDoc(sub) : null;
  } catch {
    return null;
  }
}

/**
 * Must be invoked directly from a user click/tap gesture (required by iOS Safari 16.4+).
 */
export async function subscribeToWebPush(): Promise<WebPushSubscriptionDoc> {
  if (!isWebPushSupported()) {
    throw new Error(
      isIosDevice() && !isStandalonePwa()
        ? "Di iPhone, tambahkan halaman ini ke Home Screen dulu (Share → Add to Home Screen), lalu buka dari ikon Home Screen."
        : "Browser ini belum mendukung Web Push Notification.",
    );
  }

  const vapidPublicKey = import.meta.env.VITE_VAPID_PUBLIC_KEY?.trim() ?? "";
  if (!vapidPublicKey) {
    throw new Error("VITE_VAPID_PUBLIC_KEY belum diisi di environment variable.");
  }

  const permission = await Notification.requestPermission();
  if (permission !== "granted") {
    throw new Error("Izin notifikasi ditolak. Aktifkan di Pengaturan notifikasi iPhone.");
  }

  const registration = (await registerServiceWorker()) ?? (await navigator.serviceWorker.ready);
  await navigator.serviceWorker.ready;

  const existing = await registration.pushManager.getSubscription();
  if (existing) {
    return toSubscriptionDoc(existing);
  }

  const subscription = await registration.pushManager.subscribe({
    userVisibleOnly: true,
    applicationServerKey: urlBase64ToUint8Array(vapidPublicKey),
  });

  return toSubscriptionDoc(subscription);
}

export async function unsubscribeFromWebPush(): Promise<void> {
  if (!isWebPushSupported()) return;
  try {
    const reg = await navigator.serviceWorker.ready;
    const sub = await reg.pushManager.getSubscription();
    if (sub) await sub.unsubscribe();
  } catch {
    // Ignore browser cleanup errors
  }
}
