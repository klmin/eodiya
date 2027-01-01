import { request } from "./client";
import { isRoomId } from "./rooms";
import type { components } from "./schema/location";

export type Nearby = components["schemas"]["NearbyResponse"];
export type Place = components["schemas"]["PlaceResponse"];
export type Weather = components["schemas"]["WeatherResponse"];
export type PlaceCategory = "FOOD" | "CAFE" | "SUBWAY";

/** 이름이 맞는 곳. 지금 찾을 수 없으면 null. */
export async function searchPlaces(roomId: string, name: string): Promise<Place[] | null> {
  if (!isRoomId(roomId)) throw new Error("invalid room id");
  type Body = components["schemas"]["PlaceListResponse"];
  const { places } = await request<Body>(`/api/rooms/${roomId}/places/search`, {
    method: "POST",
    body: JSON.stringify({ name }),
  });
  return places ?? null;
}

export function getNearby(
  roomId: string,
  category: PlaceCategory,
  signal?: AbortSignal,
): Promise<Nearby> {
  if (!isRoomId(roomId)) throw new Error("invalid room id");
  return request<Nearby>(`/api/rooms/${roomId}/nearby?category=${category}`, { signal });
}
