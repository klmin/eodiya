type Point = { latitude: number; longitude: number };

export type TravelMode = "WALK" | "CAR";

const EARTH_RADIUS_KM = 6_371;
// 길은 곧게 나 있지 않다. 길찾기 없이 어림잡는 값이다
const DETOUR = 1.3;
const WALK_KMH = 4;
// 가까운 곳은 시내를, 먼 곳은 나머지를 큰길로 간다고 본다
const CITY_KM = 10;
const CITY_KMH = 20;
const HIGHWAY_KMH = 60;
const STEP_MINUTES = 5;

/** 두 곳의 직선거리(km). */
export function distanceKm(from: Point, to: Point): number {
  const lat = Math.sin(radians(to.latitude - from.latitude) / 2);
  const lng = Math.sin(radians(to.longitude - from.longitude) / 2);
  const a = lat ** 2 + Math.cos(radians(from.latitude)) * Math.cos(radians(to.latitude)) * lng ** 2;
  return 2 * EARTH_RADIUS_KM * Math.asin(Math.sqrt(Math.min(a, 1)));
}

/** 직선거리로 어림잡은 시간(분). 정확한 것처럼 보이지 않게 5분 단위로 올린다. */
export function travelMinutes(km: number, mode: TravelMode): number {
  const road = km * DETOUR;
  const hours =
    mode === "WALK"
      ? road / WALK_KMH
      : Math.min(road, CITY_KM) / CITY_KMH + Math.max(road - CITY_KM, 0) / HIGHWAY_KMH;
  return Math.max(Math.ceil((hours * 60) / STEP_MINUTES), 1) * STEP_MINUTES;
}

export function distanceText(km: number): string {
  const meters = Math.max(Math.round(km * 10), 1) * 100;
  return meters < 1_000 ? `${meters}m` : `${km < 10 ? km.toFixed(1) : Math.round(km)}km`;
}

export function minutesText(minutes: number): string {
  const hours = Math.floor(minutes / 60);
  const rest = minutes % 60;
  return [hours && `${hours}시간`, rest && `${rest}분`].filter(Boolean).join(" ");
}

function radians(degrees: number): number {
  return (degrees * Math.PI) / 180;
}
