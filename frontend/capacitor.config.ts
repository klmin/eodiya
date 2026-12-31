import type { CapacitorConfig } from "@capacitor/cli";

// 앱은 배포한 웹을 그대로 연다 (ADR 0010). 앱을 만들 때 주소를 정한다
const url = process.env.APP_URL;
if (!url) throw new Error("APP_URL 을 정해 주세요. 예) APP_URL=https://example.com npx cap sync");

const ssoHost = process.env.SSO_HOST ?? "auth.klmin.dev";

const config: CapacitorConfig = {
  appId: "com.klmin.eodiya",
  appName: "어디야?",
  webDir: "dist",
  // 플러그인으로 오가는 좌표가 기기 로그(logcat)에 찍히지 않게 한다
  loggingBehavior: "none",
  // 로그인 서버에 다녀오는 동안에도 앱 안에 있어야 세션 쿠키가 이어진다
  server: { url, cleartext: url.startsWith("http://"), allowNavigation: [ssoHost] },
  // 이것이 없으면 백그라운드에서 5분 뒤 위치가 멈춘다 (background-geolocation README)
  android: { useLegacyBridge: true },
};

export default config;
