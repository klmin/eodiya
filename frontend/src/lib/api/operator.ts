import { request } from "./client";
import { isRoomId } from "./rooms";
import type { components as MemberApi } from "./schema/member";
import type { components as RoomApi } from "./schema/room";

export type ReportEntry = RoomApi["schemas"]["ReportResponse"];

export const operatorKeys = {
  reports: ["operator", "reports"] as const,
  /** 막거나 풀면 바뀌는 것 */
  members: ["operator", "members"] as const,
  suspended: ["operator", "members", "suspended"] as const,
  stats: ["operator", "members", "stats"] as const,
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

/** 회원과 대화의 수. 서비스가 나뉘어 있어 둘을 따로 읽는다. 둘 다 같은 날들을 최근 날부터 준다. */
export async function getStats(signal?: AbortSignal) {
  const [members, chat] = await Promise.all([
    request<MemberApi["schemas"]["MemberStatsResponse"]>("/api/operator/member-stats", { signal }),
    request<RoomApi["schemas"]["ChatStatsResponse"]>("/api/operator/chat-stats", { signal }),
  ]);
  const joined = new Map(members.joined.map(({ date, count }) => [date, count]));
  return {
    members: members.members,
    suspended: members.suspended,
    days: chat.days.map((day) => ({ ...day, joined: joined.get(day.date) ?? 0 })),
  };
}
