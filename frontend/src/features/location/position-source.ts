import type { Position } from "@/lib/api/live";

export type PositionError = "denied" | "unavailable";

/** 기기 위치를 읽는 곳. 앱에서는 app-position-source.ts 를 쓴다. */
export type PositionSource = {
  watch(onPosition: (p: Position) => void, onError: (e: PositionError) => void): () => void;
  /** 움직이지 않으면 watch 가 조용하므로, 그 자리에 그대로 있는지 새로 읽는다. */
  readOnce(onPosition: (p: Position) => void, onError: (e: PositionError) => void): void;
};

const OPTIONS: PositionOptions = { enableHighAccuracy: true, maximumAge: 0, timeout: 30_000 };

export const browserPositionSource: PositionSource = {
  watch(onPosition, onError) {
    if (!navigator.geolocation) {
      onError("unavailable");
      return () => {};
    }
    const id = navigator.geolocation.watchPosition(
      (p) => onPosition(toPosition(p)),
      (e) => onError(toError(e)),
      OPTIONS,
    );
    return () => navigator.geolocation.clearWatch(id);
  },
  readOnce(onPosition, onError) {
    navigator.geolocation?.getCurrentPosition(
      (p) => onPosition(toPosition(p)),
      (e) => onError(toError(e)),
      OPTIONS,
    );
  },
};

function toPosition({ coords }: GeolocationPosition): Position {
  const { latitude, longitude, accuracy } = coords;
  // 백엔드가 받는 최대 오차(100km)를 넘는 어림값도 있다
  return { latitude, longitude, accuracy: Math.min(accuracy, 100_000) };
}

function toError(e: GeolocationPositionError): PositionError {
  return e.code === e.PERMISSION_DENIED ? "denied" : "unavailable";
}
