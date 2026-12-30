import { request } from "./client";
import { isRoomId } from "./rooms";
import type { components } from "./schema/room";

export type BlockedPage = components["schemas"]["BlockedListResponse"];

export const blockKeys = { list: ["blocks"] as const };

export function listBlocked(cursor: string | null, signal?: AbortSignal): Promise<BlockedPage> {
  const query = cursor ? `?${new URLSearchParams({ cursor })}` : "";
  return request<BlockedPage>(`/api/me/blocks${query}`, { signal });
}

export function setBlocked(memberId: string, blocked: boolean): Promise<void> {
  if (!isRoomId(memberId)) throw new Error("invalid member id");
  return request<void>(`/api/me/blocks/${memberId}`, { method: blocked ? "PUT" : "DELETE" });
}
