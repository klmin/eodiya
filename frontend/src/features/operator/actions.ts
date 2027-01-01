import { toState } from "@/lib/action-state";
import { closeReport, removeReportedMessage, setSuspended } from "@/lib/api/operator";

export const submitRemoval = (reportId: string) => toState(removeReportedMessage(reportId));

export const submitClose = (reportId: string) => toState(closeReport(reportId));

export const submitSuspension = (memberId: string, suspended: boolean) =>
  toState(setSuspended(memberId, suspended));
