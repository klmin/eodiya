import { request } from "./client";
import { isRoomId } from "./rooms";
import type { components as MemberApi } from "./schema/member";
import type { components as RoomApi } from "./schema/room";

export type ReportEntry = RoomApi["schemas"]["ReportResponse"];

export const operatorKeys = {
  reports: ["operator", "reports"] as const,
  suspended: ["operator", "suspended"] as const,
};

const page = (path: string, cursor: string | null) =>
  cursor ? `${path}?${new URLSearchParams({ cursor })}` : path;

export function listReports(
  cursor: string | null,
  signal?: AbortSignal,
): Promise<RoomApi["schemas"]["ReportListResponse"]> {
  return request(page("/api/operator/reports", cursor), { signal });
}

export const reportPhotoUrl = (reportId: string) => `/api/operator/reports/${reportId}/photo`;

export function removeReportedMessage(reportId: string): Promise<void> {
  return request<void>(`/api/operator/reports/${reportId}/message`, { method: "DELETE" });
}

export function closeReport(reportId: string): Promise<void> {
  return request<void>(`/api/operator/reports/${reportId}`, { method: "DELETE" });
}

export function listSuspended(
  cursor: string | null,
  signal?: AbortSignal,
): Promise<MemberApi["schemas"]["SuspendedListResponse"]> {
  return request(page("/api/operator/suspended-members", cursor), { signal });
}

export function setSuspended(memberId: string, suspended: boolean): Promise<void> {
  if (!isRoomId(memberId)) throw new Error("invalid member id");
  return request<void>(`/api/operator/suspended-members/${memberId}`, {
    method: suspended ? "PUT" : "DELETE",
  });
}
