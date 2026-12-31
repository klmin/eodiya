import { useState } from "react";

import type { Reaction, ReactionType } from "@/lib/api/messages";

const LABELS: Record<ReactionType, [emoji: string, name: string]> = {
  THUMBS_UP: ["👍", "좋아요"],
  OK: ["👌", "확인"],
  HEART: ["❤️", "하트"],
  LAUGH: ["😂", "웃겨요"],
  SAD: ["😢", "슬퍼요"],
};
const TYPES = Object.keys(LABELS) as ReactionType[];

/** 메시지에 한 반응. 평소에는 누가 한 것만, 펼치면 고를 수 있는 것을 모두 보여 준다. */
export function MessageReactions({
  reactions,
  busy,
  onReact,
}: {
  reactions: Reaction[];
  busy: boolean;
  /** 내가 한 것을 다시 누르면 null */
  onReact: (type: ReactionType | null) => void;
}) {
  const [open, setOpen] = useState(false);
  const found = (type: ReactionType) => reactions.find(({ reaction }) => reaction === type);
  return (
    <div className="flex flex-wrap items-center gap-1 text-xs text-muted-foreground">
      {TYPES.filter((type) => open || found(type)).map((type) => {
        const [emoji, name] = LABELS[type];
        const { nicknames = [], mine = false } = found(type) ?? {};
        const label = [name, nicknames.join(", ")].filter(Boolean).join(": ");
        return (
          <button
            key={type}
            type="button"
            title={label}
            aria-label={label}
            aria-pressed={mine}
            disabled={busy}
            className="rounded-full border px-2 py-0.5 hover:bg-muted disabled:opacity-50 aria-pressed:border-primary aria-pressed:bg-muted"
            onClick={() => {
              setOpen(false);
              onReact(mine ? null : type);
            }}
          >
            {emoji} {nicknames.length || ""}
          </button>
        );
      })}
      <button
        type="button"
        aria-expanded={open}
        className="px-1 underline-offset-2 hover:underline"
        onClick={() => setOpen(!open)}
      >
        {open ? "반응 닫기" : "반응"}
      </button>
    </div>
  );
}
