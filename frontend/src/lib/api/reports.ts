import { request } from "./client";
import { isRoomId } from "./rooms";
import type { components } from "./schema/room";

export type Report = components["schemas"]["ReportRequest"];
export type ReportReason = Report["reason"];
/** 메시지 하나나 방에 있는 사람 */
export type ReportTarget = { seq: number } | { memberId: string };

/** 운영자에게 메일로 간다. 상대에게는 알리지 않는다. */
export function sendReport(roomId: string, target: ReportTarget, report: Report): Promise<void> {
  if (!isRoomId(roomId)) throw new Error("invalid room id");
  if ("memberId" in target && !isRoomId(target.memberId)) throw new Error("invalid member id");
  const path = "seq" in target ? `messages/${target.seq}` : `participants/${target.memberId}`;
  return request<void>(`/api/rooms/${roomId}/${path}/report`, {
    method: "POST",
    body: JSON.stringify(report),
  });
}
