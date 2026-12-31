import { type ActionState, toState } from "@/lib/action-state";
import { type Report, type ReportTarget, sendReport } from "@/lib/api/reports";

export function submitReport(
  roomId: string,
  target: ReportTarget,
  report: Report,
): Promise<ActionState> {
  return toState(
    sendReport(roomId, target, report),
    "신고를 보내지 못했습니다. 다시 시도해 주세요.",
  );
}
