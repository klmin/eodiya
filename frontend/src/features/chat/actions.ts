import { setReadReceipts } from "@/lib/api/rooms";
import { type ActionState, toState } from "@/lib/action-state";
import { editMessage } from "@/lib/api/messages";

import type { MessageFeed } from "./message-feed";

/** 고친 글을 신호보다 먼저 feeds 에 보여 준다. */
export function submitEdit(
  roomId: string,
  seq: number,
  text: string,
  feeds: (MessageFeed | null)[],
): Promise<ActionState> {
  const response = editMessage(roomId, seq, text);
  return toState(
    Promise.all(feeds.map((feed) => feed?.show(response))),
    "고치지 못했습니다. 다시 시도해 주세요.",
  );
}

export function submitReadReceipts(enabled: boolean): Promise<ActionState> {
  return toState(setReadReceipts(enabled));
}
