// 푸시 알림만 다룬다. 화면이나 API 응답을 저장하지 않는다 (위치와 대화가 기기에 남지 않게)
self.addEventListener("install", () => self.skipWaiting());
self.addEventListener("activate", (event) => event.waitUntil(self.clients.claim()));

self.addEventListener("push", (event) => event.waitUntil(notify(event.data.json())));

async function notify({ title, body, roomId }) {
  const path = `/rooms/${roomId}`;
  const windows = await self.clients.matchAll({ type: "window" });
  // 그 방을 보고 있으면 화면에 이미 나온다
  if (windows.some((w) => w.visibilityState === "visible" && new URL(w.url).pathname === path)) {
    return;
  }
  await self.registration.showNotification(title, {
    body,
    icon: "/icons/icon-192.png",
    // 같은 방의 알림은 하나로 합치되, 새로 올 때마다 다시 알린다
    tag: roomId,
    renotify: true,
    data: { path },
  });
}

self.addEventListener("notificationclick", (event) => {
  event.notification.close();
  event.waitUntil(open(event.notification.data.path));
});

async function open(path) {
  const windows = await self.clients.matchAll({ type: "window" });
  const there = windows.find((w) => new URL(w.url).pathname === path);
  await (there ? there.focus() : self.clients.openWindow(path));
}
