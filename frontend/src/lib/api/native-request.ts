import { CapacitorHttp } from "@capacitor/core";

import { ApiError, csrfToken } from "./client";

const TIMEOUT_MS = 10_000;

/**
 * 웹뷰를 거치지 않고 보낸다. Android 는 화면이 꺼지고 5분이 지나면 웹뷰의 요청을 늦춘다.
 * 쿠키는 웹뷰와 같은 저장소를 써서 로그인이 그대로 이어진다.
 */
export async function nativePut(path: string, data: object): Promise<void> {
  const { status } = await CapacitorHttp.put({
    url: new URL(path, window.location.origin).href,
    headers: { "Content-Type": "application/json", "X-XSRF-TOKEN": await csrfToken() },
    data,
    connectTimeout: TIMEOUT_MS,
    readTimeout: TIMEOUT_MS,
  });
  if (status >= 400) throw new ApiError(status, `요청에 실패했습니다 (${status})`);
}
