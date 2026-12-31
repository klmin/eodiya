import { Button } from "@/components/ui/button";
import type { Message } from "@/lib/api/messages";

/** 대화 위에 걸어 둔 메시지. 누르면 그 자리로 간다. */
export function NoticeBar({
  notice,
  busy,
  onOpen,
  onUnpin,
}: {
  notice: Message;
  busy: boolean;
  onOpen: (seq: number) => void;
  onUnpin: (seq: number) => void;
}) {
  return (
    <section
      aria-label="공지"
      className="flex items-center justify-between gap-3 rounded-lg border bg-muted px-3 py-2 text-sm"
    >
      <button
        type="button"
        title="대화에서 보기"
        className="min-w-0 text-left hover:underline"
        onClick={() => onOpen(notice.seq)}
      >
        <span className="line-clamp-2 wrap-anywhere">📌 {notice.text}</span>
      </button>
      <Button variant="ghost" size="sm" disabled={busy} onClick={() => onUnpin(notice.seq)}>
        공지 내리기
      </Button>
    </section>
  );
}
