/* CloseBy LDR Service Worker — Web Push (iOS 16.4+ Safari PWA & Desktop/Android) */

self.addEventListener("install", () => {
  self.skipWaiting();
});

self.addEventListener("activate", (event) => {
  event.waitUntil(self.clients.claim());
});

self.addEventListener("push", (event) => {
  let payload = {
    type: "MOMENT",
    title: "CloseBy LDR",
    body: "Ada pembaruan baru dari pasangan",
    roomId: "",
  };

  if (event.data) {
    try {
      const parsed = event.data.json();
      payload = { ...payload, ...parsed };
    } catch {
      const text = event.data.text();
      if (text) payload.body = text;
    }
  }

  const type = String(payload.type || "MOMENT").toUpperCase();
  const options = {
    body: payload.body,
    icon: "/icons/icon-192.png",
    badge: "/icons/icon-192.png",
    tag: `closeby-${type.toLowerCase()}`,
    renotify: true,
    vibrate: type === "POKE" ? [120, 100, 180, 400, 120, 100, 180] : [100],
    data: {
      url: "/",
      type,
      roomId: payload.roomId || "",
    },
  };

  event.waitUntil(self.registration.showNotification(payload.title || "CloseBy LDR", options));
});

self.addEventListener("notificationclick", (event) => {
  event.notification.close();
  const targetUrl = (event.notification.data && event.notification.data.url) || "/";

  event.waitUntil(
    self.clients.matchAll({ type: "window", includeUncontrolled: true }).then((clientList) => {
      for (const client of clientList) {
        if ("focus" in client) {
          client.focus();
          return;
        }
      }
      if (self.clients.openWindow) {
        return self.clients.openWindow(targetUrl);
      }
    }),
  );
});
