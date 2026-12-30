import { request } from "./client";
import { isRoomId } from "./rooms";
import type { components } from "./schema/location";

export type Nearby = components["schemas"]["NearbyResponse"];
export type Place = components["schemas"]["PlaceResponse"];
export type Weather = components["schemas"]["WeatherResponse"];
export type PlaceCategory = "FOOD" | "CAFE" | "SUBWAY";

export function getNearby(
  roomId: string,
  category: PlaceCategory,
  signal?: AbortSignal,
): Promise<Nearby> {
  if (!isRoomId(roomId)) throw new Error("invalid room id");
  return request<Nearby>(`/api/rooms/${roomId}/nearby?category=${category}`, { signal });
}
