import { registerPlugin } from "@capacitor/core";
import type { BackgroundGeolocationPlugin } from "@capacitor-community/background-geolocation";
import { LocalNotifications } from "@capacitor/local-notifications";

import type { Position } from "@/lib/api/live";
import { isAndroidApp, isApp } from "@/lib/platform";

import type { PositionSource } from "./position-source";

const BackgroundGeolocation = registerPlugin<BackgroundGeolocationPlugin>("BackgroundGeolocation");

const WATCHER_KEY = "position-watcher-id";
const MOVED_METERS = 10;
const STILL_THERE_MS = 60_000;

/** 화면이 꺼져도 위치를 읽는다. 읽는 동안 Android 는 알림으로, iOS 는 상태 표시줄로 그 사실을 보여 준다. */
export const appPositionSource: PositionSource = {
  watch(onPosition, onError) {
    let stopped = false;
    let last: { position: Position; at: number } | null = null;

    const watcher = askNotification().then(() =>
      stopped
        ? null
        : BackgroundGeolocation.addWatcher(
            {
              backgroundTitle: "위치 공유 중",
              backgroundMessage: "공유를 켠 방의 사람들에게 내 위치가 보여요.",
              // 0 이 아니면 가만히 있을 때 소식이 없어 서버가 위치를 지운다. 대신 아래에서 거른다
              distanceFilter: 0,
            },
            (location, error) => {
              if (stopped) return;
              if (!location) {
                onError(error?.code === "NOT_AUTHORIZED" ? "denied" : "unavailable");
                return;
              }
              const { latitude, longitude, accuracy } = location;
              const position = { latitude, longitude, accuracy: Math.min(accuracy, 100_000) };
              const now = Date.now();
              if (last && now - last.at < STILL_THERE_MS && !hasMoved(last.position, position)) {
                return;
              }
              last = { position, at: now };
              onPosition(position);
            },
          ),
    );
    watcher.then((id) => id && localStorage.setItem(WATCHER_KEY, id)).catch(() => {});
    watcher.catch(() => {
      if (!stopped) onError("unavailable");
    });

    return () => {
      stopped = true;
      // 켜지는 중에 멈췄어도 켜진 뒤에 꼭 끈다
      watcher.then((id) => (id ? remove(id) : undefined)).catch(() => {});
    };
  },
  // 가만히 있어도 watch 가 계속 알려 준다
  readOnce() {},
};

/**
 * 앞 페이지가 켜 둔 위치 읽기를 끈다. 앱이 시작할 때 부른다.
 * iOS 는 메모리가 부족하면 페이지를 다시 여는데, 네이티브의 위치 읽기는 그대로 남아 공유를 꺼도 끝나지 않는다.
 * Android 는 그럴 때 앱이 함께 끝난다. 위치 서비스가 뜨기 전에 부르면 플러그인이 죽으므로 부르지 않는다.
 */
export function stopLeftoverWatcher() {
  const id = localStorage.getItem(WATCHER_KEY);
  if (id && isApp() && !isAndroidApp()) remove(id).catch(() => {});
}

async function remove(id: string) {
  await BackgroundGeolocation.removeWatcher({ id });
  if (localStorage.getItem(WATCHER_KEY) === id) localStorage.removeItem(WATCHER_KEY);
}

// Android 13 부터는 허락이 있어야 "위치 공유 중" 알림이 보인다. 거절해도 공유는 된다
async function askNotification() {
  if (isAndroidApp()) await LocalNotifications.requestPermissions().catch(() => {});
}

// 가까운 거리라 평면으로 계산해도 충분하다
function hasMoved(a: Position, b: Position): boolean {
  const metersPerDegree = 111_000;
  const north = (b.latitude - a.latitude) * metersPerDegree;
  const east =
    (b.longitude - a.longitude) * metersPerDegree * Math.cos((a.latitude * Math.PI) / 180);
  return Math.hypot(north, east) >= MOVED_METERS;
}
