// 푸시 알림만 다룬다. 화면이나 API 응답을 저장하지 않는다 (위치와 대화가 기기에 남지 않게)
self.addEventListener("install", () => self.skipWaiting());
self.addEventListener("activate", (event) => event.waitUntil(self.clients.claim()));

self.addEventListener("push", (event) => event.waitUntil(notify(event.data.json())));

async function notify({ title, body, roomId, tag }) {
  const path = `/rooms/${roomId}`;
  const windows = await self.clients.matchAll({ type: "window" });
  // 그 방을 보고 있으면 화면에 이미 나온다
  const seen = windows.some(
    (w) => w.visibilityState === "visible" && new URL(w.url).pathname === path,
  );
  if (seen && !mustAlwaysShow()) return;
  await self.registration.showNotification(title, {
    body,
    icon: "/icons/icon-192.png",
    // 같은 방의 메시지 알림은 하나로 합치되, 새로 올 때마다 다시 알린다
    tag: tag ?? roomId,
    renotify: !seen,
    silent: seen,
    data: { path },
  });
}

// 사파리는 푸시를 받고 알림을 띄우지 않으면 권한을 거둬 간다. 아이폰의 브라우저는 모두 사파리와 같은 엔진이다
function mustAlwaysShow() {
  const { userAgent } = self.navigator;
  return /AppleWebKit/.test(userAgent) && !/Chrome|Chromium/.test(userAgent);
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
