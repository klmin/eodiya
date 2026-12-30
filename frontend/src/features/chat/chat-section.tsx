import { useEffect, useState, useSyncExternalStore } from "react";

import { Button } from "@/components/ui/button";
import { errorMessage } from "@/lib/api/client";
import type { LiveRoom } from "@/lib/api/live";
import type { Message } from "@/lib/api/messages";

import { MessageFeed } from "./message-feed";
import { MessageForm } from "./message-form";
import { useMarkRead } from "./use-mark-read";

const timeFormat = new Intl.DateTimeFormat("ko", {
  month: "numeric",
  day: "numeric",
  hour: "numeric",
  minute: "2-digit",
});

/** 방이 바뀌면 새로 만들어야 한다 (key 로 방 id 를 준다). */
export function ChatSection({
  roomId,
  myId,
  live,
}: {
  roomId: string;
  myId: string;
  live: LiveRoom | null;
}) {
  const [feed] = useState(() => new MessageFeed(roomId));
  const { messages, loaded, olderCursor, error } = useSyncExternalStore(
    feed.subscribe,
    feed.getState,
  );

  useMarkRead(roomId, messages.at(-1)?.seq);

  useEffect(() => {
    // 번호가 그대로여도 부른다. 앞에서 읽기에 실패했으면 다음 소식에서 다시 읽는다
    void feed.sync(live?.latestMessageSeq);
  }, [feed, live]);

  return (
    <section className="flex flex-col gap-3">
      <h2 className="font-semibold">대화</h2>
      {/* 뒤집힌 flex 는 스크롤이 맨 아래에서 시작하고, 위에 지난 대화를 붙여도 보던 자리에 머문다 */}
      <div className="flex h-80 flex-col-reverse overflow-y-auto rounded-lg border p-3">
        <div className="mb-auto flex flex-col gap-3">
          {olderCursor !== null && (
            <Button variant="ghost" size="sm" onClick={() => void feed.loadOlder()}>
              지난 대화 보기
            </Button>
          )}
          {loaded && messages.length === 0 && (
            <p className="text-sm text-muted-foreground">
              아직 대화가 없어요. 먼저 말을 걸어 보세요.
            </p>
          )}
          <ol role="log" aria-label="대화" className="flex flex-col gap-3">
            {messages.map((message) => (
              <MessageItem key={message.seq} message={message} isMine={message.senderId === myId} />
            ))}
          </ol>
        </div>
      </div>
      {error !== null && (
        <div role="alert" className="flex items-center justify-between gap-3 text-sm">
          <span className="text-destructive">
            {errorMessage(error, "대화를 불러오지 못했습니다.")}
          </span>
          <Button variant="outline" size="sm" onClick={() => void feed.retry()}>
            다시 불러오기
          </Button>
        </div>
      )}
      <MessageForm roomId={roomId} onSent={(message) => void feed.sync(message.seq)} />
    </section>
  );
}

function MessageItem({ message, isMine }: { message: Message; isMine: boolean }) {
  return (
    <li className={`flex flex-col gap-1 ${isMine ? "items-end" : "items-start"}`}>
      <span className="text-xs text-muted-foreground">
        {isMine ? "나" : message.senderNickname} · {timeFormat.format(new Date(message.sentAt))}
      </span>
      <p
        className={`max-w-[85%] rounded-lg px-3 py-2 text-sm wrap-anywhere whitespace-pre-wrap ${
          isMine ? "bg-primary text-primary-foreground" : "bg-muted"
        } ${message.blocked ? "text-muted-foreground italic" : ""}`}
      >
        {message.blocked ? "차단한 사람의 메시지예요." : message.text}
      </p>
    </li>
  );
}
