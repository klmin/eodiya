import { isAndroidApp } from "@/lib/platform";

import { request } from "./client";
import { nativePut } from "./native-request";
import { isRoomId } from "./rooms";
import type { components } from "./schema/location";

export type LiveRoom = components["schemas"]["LiveRoomResponse"];
export type LiveParticipant = components["schemas"]["LiveParticipantResponse"];
export type Sharing = components["schemas"]["SharingResponse"];
export type SharingPeriod = components["schemas"]["StartSharingRequest"]["period"];
export type Position = components["schemas"]["UpdateLocationRequest"];

export type Destination = components["schemas"]["DestinationRequest"];

export const sharingKey = ["sharings"] as const;

function roomPath(roomId: string): string {
  if (!isRoomId(roomId)) throw new Error("invalid room id");
  return `rooms/${roomId}`;
}

export async function getMySharings(signal?: AbortSignal): Promise<Sharing[]> {
  type Body = components["schemas"]["SharingListResponse"];
  return (await request<Body>("/api/me/sharings", { signal })).sharings;
}

export function startSharing(roomId: string, period: SharingPeriod): Promise<Sharing> {
  const { timeZone } = Intl.DateTimeFormat().resolvedOptions();
  return request<Sharing>(`/api/${roomPath(roomId)}/sharing`, {
    method: "PUT",
    body: JSON.stringify({ period, timeZone }),
  });
}

export function stopSharing(roomId: string): Promise<void> {
  return request<void>(`/api/${roomPath(roomId)}/sharing`, { method: "DELETE" });
}

/** null 이면 지운다. */
export function saveDestination(roomId: string, destination: Destination | null): Promise<void> {
  return request<void>(
    `/api/${roomPath(roomId)}/sharing/destination`,
    destination ? { method: "PUT", body: JSON.stringify(destination) } : { method: "DELETE" },
  );
}

export function sendPosition(position: Position): Promise<void> {
  const path = "/api/me/location";
  if (isAndroidApp()) return nativePut(path, position);
  return request<void>(path, { method: "PUT", body: JSON.stringify(position) });
}

export function liveRoomSocketUrl(roomId: string): string {
  const url = new URL(`/api/ws/${roomPath(roomId)}`, window.location.origin);
  url.protocol = url.protocol === "https:" ? "wss:" : "ws:";
  return url.href;
}
