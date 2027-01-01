import { useActionState, useState } from "react";

import { Button } from "@/components/ui/button";
import { Textarea } from "@/components/ui/textarea";
import type { ActionState } from "@/lib/action-state";
import type { ReportReason, ReportTarget } from "@/lib/api/reports";

import { submitReport } from "./actions";

const REASONS: Record<ReportReason, string> = {
  ABUSE: "욕설·괴롭힘",
  STALKING: "스토킹·협박",
  SEXUAL: "음란물·성희롱",
  SPAM: "광고·도배",
  OTHER: "기타",
};

export function ReportForm({
  roomId,
  target,
  nickname,
  onClose,
}: {
  roomId: string;
  target: ReportTarget;
  nickname: string;
  onClose: () => void;
}) {
  const [reason, setReason] = useState<ReportReason | null>(null);
  const [detail, setDetail] = useState("");
  const [state, formAction, pending] = useActionState(
    async (prev: ActionState): Promise<ActionState> =>
      reason ? submitReport(roomId, target, { reason, detail: detail.trim() }) : prev,
    {},
  );
  const ready = reason !== null && (reason !== "OTHER" || detail.trim() !== "");

  if (state.done)
    return (
      <div className="flex items-center justify-between gap-3 rounded-lg border p-3 text-sm">
        <p role="status">신고를 보냈어요. 더 보고 싶지 않으면 차단할 수 있어요.</p>
        <Button size="sm" variant="outline" onClick={onClose}>
          닫기
        </Button>
      </div>
    );

  return (
    <form
      aria-label={`${nickname} 신고`}
      action={formAction}
      className="flex w-full flex-col gap-3 rounded-lg border p-3 text-sm"
    >
      <p>
        {"seq" in target ? `${nickname}님의 이 메시지를` : `${nickname}님을`} 신고해요. 내 닉네임과
        함께 운영자에게만 가고, 상대에게 알리지 않아요.
        {"seq" in target && " 메시지 내용도 같이 보내요."}
      </p>
      <div role="group" aria-label="신고하는 이유" className="flex flex-wrap gap-2">
        {(Object.keys(REASONS) as ReportReason[]).map((each) => (
          <Button
            key={each}
            type="button"
            size="sm"
            variant={reason === each ? "default" : "outline"}
            aria-pressed={reason === each}
            onClick={() => setReason(each)}
          >
            {REASONS[each]}
          </Button>
        ))}
      </div>
      <Textarea
        aria-label="무슨 일인지"
        placeholder={
          reason === "OTHER" ? "무슨 일인지 적어 주세요" : "더 알려 줄 것이 있으면 적어 주세요"
        }
        maxLength={500}
        value={detail}
        onChange={(event) => setDetail(event.target.value)}
      />
      <div className="flex gap-2">
        <Button type="submit" size="sm" disabled={pending || !ready}>
          신고하기
        </Button>
        <Button type="button" size="sm" variant="outline" disabled={pending} onClick={onClose}>
          그만두기
        </Button>
      </div>
      {state.error && (
        <p role="alert" className="text-destructive">
          {state.error}
        </p>
      )}
    </form>
  );
}
