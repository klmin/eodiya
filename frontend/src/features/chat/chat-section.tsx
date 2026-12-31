import { useMutation } from "@tanstack/react-query";
import { useEffect, useState, useSyncExternalStore } from "react";

import { Button } from "@/components/ui/button";
import { errorMessage } from "@/lib/api/client";
import type { LiveRoom } from "@/lib/api/live";
import { deleteMessage, type Message, photoUrl } from "@/lib/api/messages";

import { hiddenNotice } from "./hidden-notice";
import { LinkedText } from "./linked-text";
import { MessageFeed } from "./message-feed";
import { MessageForm } from "./message-form";
import { MessageSearch } from "./message-search";
import { PhotoForm } from "./photo-form";
import { readLabel } from "./read-label";
import { sentAtLabel } from "./sent-at-label";
import { useMarkRead } from "./use-mark-read";

const ACTION_STYLE =
  "text-xs text-muted-foreground underline-offset-2 hover:underline disabled:opacity-50";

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

  const [searching, setSearching] = useState(false);

  // 답장을 쓰는 사이에 원래 메시지를 지우면 보통 메시지로 돌아간다
  const [replySeq, setReplySeq] = useState<number | null>(null);
  const replyTo = messages.find((m) => m.seq === replySeq && hiddenNotice(m) === null);

  useMarkRead(roomId, messages.at(-1)?.seq);

  useEffect(() => {
    // 번호가 그대로여도 부른다. 앞에서 읽기에 실패했으면 다음 소식에서 다시 읽는다
    void feed.sync(live?.latestMessageSeq, live?.deletedMessageCount);
  }, [feed, live]);

  const remove = useMutation({
    mutationFn: (seq: number) => deleteMessage(roomId, seq),
    onSuccess: (_, seq) => feed.erase(seq),
  });

  function confirmRemove(seq: number) {
    if (
      window.confirm(
        "이 메시지를 모두에게서 지울까요? 되돌릴 수 없고, 이미 간 알림은 남을 수 있어요.",
      )
    )
      remove.mutate(seq);
  }

  return (
    <section className="flex flex-col gap-3">
      <div className="flex items-center justify-between gap-3">
        <h2 className="font-semibold">대화</h2>
        <Button
          variant="ghost"
          size="sm"
          aria-expanded={searching}
          onClick={() => setSearching(!searching)}
        >
          {searching ? "찾기 닫기" : "대화 찾기"}
        </Button>
      </div>
      {searching && (
        <MessageSearch
          roomId={roomId}
          myId={myId}
          deletedMessageCount={live?.deletedMessageCount ?? 0}
        />
      )}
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
              <MessageItem
                key={message.seq}
                roomId={roomId}
                message={message}
                isMine={message.senderId === myId}
                readLabel={
                  message.senderId === myId ? readLabel(message.seq, live?.reads ?? []) : null
                }
                deleting={remove.isPending}
                onReply={() => setReplySeq(message.seq)}
                onDelete={() => confirmRemove(message.seq)}
              />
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
      {remove.isError && (
        <p role="alert" className="text-sm text-destructive">
          {errorMessage(remove.error, "지우지 못했습니다. 다시 시도해 주세요.")}
        </p>
      )}
      <MessageForm
        roomId={roomId}
        replyTo={replyTo}
        onCancelReply={() => setReplySeq(null)}
        onSent={(message, replied) => {
          // 보내는 사이에 다른 메시지를 골랐으면 그대로 둔다
          setReplySeq((current) => (current === replied ? null : current));
          void feed.sync(message.seq);
        }}
      />
      <PhotoForm roomId={roomId} onSent={(message) => void feed.sync(message.seq)} />
    </section>
  );
}

function MessageItem({
  roomId,
  message,
  isMine,
  readLabel,
  deleting,
  onReply,
  onDelete,
}: {
  roomId: string;
  message: Message;
  isMine: boolean;
  readLabel: string | null;
  deleting: boolean;
  onReply: () => void;
  onDelete: () => void;
}) {
  const notice = hiddenNotice(message);
  const { replyTo } = message;
  return (
    <li className={`flex flex-col gap-1 ${isMine ? "items-end" : "items-start"}`}>
      <span className="text-xs text-muted-foreground">
        {isMine ? "나" : message.senderNickname} · {sentAtLabel(message)}
      </span>
      {replyTo && (
        <p className="line-clamp-2 max-w-[85%] border-l-2 pl-2 text-xs wrap-anywhere text-muted-foreground">
          {replyTo.senderNickname}: {hiddenNotice(replyTo) ?? replyTo.text}
        </p>
      )}
      {message.photo && !notice ? (
        // 높이를 미리 잡아 두어, 사진이 늦게 와도 보던 자리가 밀리지 않는다
        <a href={photoUrl(roomId, message.seq)} target="_blank" rel="noreferrer" className="h-48">
          <img
            src={photoUrl(roomId, message.seq)}
            alt={`${isMine ? "내" : message.senderNickname} 사진`}
            loading="lazy"
            className="h-full max-w-full rounded-lg bg-muted object-contain"
          />
        </a>
      ) : (
        <p
          className={`max-w-[85%] rounded-lg px-3 py-2 text-sm wrap-anywhere whitespace-pre-wrap ${
            isMine ? "bg-primary text-primary-foreground" : "bg-muted"
          } ${notice ? "italic opacity-70" : ""}`}
        >
          {notice ?? <LinkedText text={message.text} />}
        </p>
      )}
      {!notice && (
        <div className="flex gap-3 text-xs text-muted-foreground">
          {readLabel && <span>{readLabel}</span>}
          <button type="button" className={ACTION_STYLE} onClick={onReply}>
            답장
          </button>
          {isMine && (
            <button type="button" className={ACTION_STYLE} disabled={deleting} onClick={onDelete}>
              지우기
            </button>
          )}
        </div>
      )}
    </li>
  );
}
