import { useMutation } from "@tanstack/react-query";
import { useEffect, useRef, useState, useSyncExternalStore } from "react";

import { Button } from "@/components/ui/button";
import { useNow } from "@/features/location/use-now";
import { ReportForm } from "@/features/report/report-form";
import type { ActionState } from "@/lib/action-state";
import { errorMessage } from "@/lib/api/client";
import type { LiveRoom } from "@/lib/api/live";
import {
  deleteMessage,
  type Message,
  photoUrl,
  type ReactionType,
  setReaction,
} from "@/lib/api/messages";

import { submitEdit } from "./actions";
import { hiddenNotice } from "./hidden-notice";
import type { Nicknames } from "./mention";
import { EDITABLE_MS, MessageEditForm } from "./message-edit-form";
import { MessageFeed } from "./message-feed";
import { MessageForm } from "./message-form";
import { MessageReactions } from "./message-reactions";
import { MessageSearch } from "./message-search";
import { MessageText } from "./message-text";
import { NoticeBar } from "./notice-bar";
import { PhotoAlbum } from "./photo-album";
import { PhotoForm } from "./photo-form";
import { readLabel } from "./read-label";
import { sentAtLabel } from "./sent-at-label";
import { useMarkRead } from "./use-mark-read";
import { useNotice } from "./use-notice";

const ACTION_STYLE =
  "text-xs text-muted-foreground underline-offset-2 hover:underline disabled:opacity-50";

/** 옮겨 갈 자리. 같은 곳으로 다시 가도 알 수 있게 매번 새로 만든다 */
type Spot = { feed: MessageFeed; seq: number };

/** 방이 바뀌면 새로 만들어야 한다 (key 로 방 id 를 준다). */
export function ChatSection({
  roomId,
  myId,
  mentionable,
  nicknames,
  live,
}: {
  roomId: string;
  myId: string;
  mentionable: string[];
  nicknames: Nicknames;
  live: LiveRoom | null;
}) {
  const [latest] = useState(() => new MessageFeed(roomId));
  // 멀리 떨어진 메시지로 가면 그 앞뒤를 따로 읽는다. 최근 대화는 그동안에도 계속 따라간다
  const [past, setPast] = useState<MessageFeed | null>(null);
  const feed = past ?? latest;
  const latestMessages = useSyncExternalStore(latest.subscribe, latest.getState).messages;
  const { messages, loaded, olderCursor, hasNewer, error } = useSyncExternalStore(
    feed.subscribe,
    feed.getState,
  );
  const [spot, setSpot] = useState<Spot | null>(null);

  function openMessage(seq: number) {
    const found = [feed, latest].find((f) => f.getState().messages.some((m) => m.seq === seq));
    const next = found ?? new MessageFeed(roomId, seq);
    setPast(next === latest ? null : next);
    setSpot({ feed: next, seq });
  }

  function openLatest() {
    setPast(null);
    setSpot(null);
  }

  // 이어 붙인 대화의 처음부터 읽게, 보던 마지막 메시지에 머문다
  async function openNewer() {
    const last = messages.at(-1);
    await feed.loadNewer();
    if (last) setSpot({ feed, seq: last.seq });
  }

  const [panel, setPanel] = useState<"search" | "photos" | null>(null);
  const toggle = (next: "search" | "photos") => setPanel(panel === next ? null : next);

  // 답장을 쓰는 사이에 원래 메시지를 지우면 보통 메시지로 돌아간다.
  // 다른 자리로 가서 지금 읽어 둔 대화에 없으면, 그 뒤로 지운 것이 없을 때만 고른 때의 것을 쓴다
  const deletedMessageCount = live?.deletedMessageCount ?? 0;
  const [reply, setReply] = useState<{ message: Message; deletedMessageCount: number } | null>(
    null,
  );
  const replyTo =
    reply &&
    ([...messages, ...latestMessages].find((m) => m.seq === reply.message.seq) ??
      (reply.deletedMessageCount === deletedMessageCount ? reply.message : null));

  const now = useNow(30_000);
  useMarkRead(roomId, latestMessages.at(-1)?.seq);

  useEffect(() => {
    // 번호가 그대로여도 부른다. 앞에서 읽기에 실패했으면 다음 소식에서 다시 읽는다
    for (const each of [latest, past]) void each?.sync(live?.latestMessageSeq, live ?? {});
  }, [latest, past, live]);

  const { notice: pinned, change: changeNotice } = useNotice(roomId, live);
  // 내가 지운 것은 공지에서도 신호를 기다리지 않고 바로 감춘다
  const [erasedSeq, setErasedSeq] = useState<number | null>(null);
  const notice = pinned?.seq === erasedSeq ? null : pinned;

  const remove = useMutation({
    mutationFn: (seq: number) => deleteMessage(roomId, seq),
    onSuccess: (_, seq) => {
      [latest, past].forEach((each) => each?.erase(seq));
      setErasedSeq(seq);
    },
  });

  const react = useMutation({
    mutationFn: ({ seq, type }: { seq: number; type: ReactionType | null }) => {
      const response = setReaction(roomId, seq, type);
      return Promise.all([latest, past].map((each) => each?.show(response)));
    },
  });

  function confirmRemove(seq: number) {
    if (
      window.confirm(
        "이 메시지를 모두에게서 지울까요? 되돌릴 수 없고, 이미 간 알림은 남을 수 있어요.",
      )
    )
      remove.mutate(seq);
  }

  function showSent({ seq }: Message) {
    openLatest();
    void latest.sync(seq);
  }

  return (
    <section className="flex flex-col gap-3">
      <div className="flex items-center justify-between gap-3">
        <h2 className="font-semibold">대화</h2>
        <div className="flex">
          <Button
            variant="ghost"
            size="sm"
            aria-expanded={panel === "photos"}
            onClick={() => toggle("photos")}
          >
            {panel === "photos" ? "사진 닫기" : "사진 모아 보기"}
          </Button>
          <Button
            variant="ghost"
            size="sm"
            aria-expanded={panel === "search"}
            onClick={() => toggle("search")}
          >
            {panel === "search" ? "찾기 닫기" : "대화 찾기"}
          </Button>
        </div>
      </div>
      {panel === "search" && (
        <MessageSearch
          roomId={roomId}
          myId={myId}
          nicknames={nicknames}
          deletedMessageCount={deletedMessageCount}
          onOpen={openMessage}
        />
      )}
      {panel === "photos" && (
        <PhotoAlbum
          roomId={roomId}
          myId={myId}
          version={`${deletedMessageCount}-${latestMessages.findLast((m) => m.photo)?.seq}`}
          onOpen={openMessage}
        />
      )}
      {notice && (
        <NoticeBar
          notice={notice}
          busy={changeNotice.isPending}
          onOpen={openMessage}
          onUnpin={(seq) => changeNotice.mutate({ seq, pinned: false })}
        />
      )}
      {/* 뒤집힌 flex 는 스크롤이 맨 아래에서 시작하고, 위에 지난 대화를 붙여도 보던 자리에 머문다 */}
      <div
        key={past ? "past" : "latest"}
        className="flex h-80 flex-col-reverse overflow-y-auto rounded-lg border p-3 lg:h-[60dvh]"
      >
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
                nicknames={nicknames}
                isMine={message.senderId === myId}
                readLabel={
                  message.senderId === myId ? readLabel(message.seq, live?.reads ?? []) : null
                }
                deleting={remove.isPending}
                reacting={react.isPending}
                spot={spot?.feed === feed && spot.seq === message.seq ? spot : null}
                onOpen={openMessage}
                onReact={(type) => react.mutate({ seq: message.seq, type })}
                onReply={() => setReply({ message, deletedMessageCount })}
                onPin={
                  message.seq === notice?.seq
                    ? null
                    : () => changeNotice.mutate({ seq: message.seq, pinned: true })
                }
                onEdit={
                  message.senderId === myId &&
                  !message.photo &&
                  now < Date.parse(message.sentAt) + EDITABLE_MS
                    ? (text) => submitEdit(roomId, message.seq, text, [latest, past])
                    : null
                }
                onDelete={() => confirmRemove(message.seq)}
              />
            ))}
          </ol>
          {hasNewer && (
            <Button variant="ghost" size="sm" onClick={() => void openNewer()}>
              다음 대화 보기
            </Button>
          )}
        </div>
      </div>
      {past && (
        <Button variant="outline" size="sm" className="self-center" onClick={openLatest}>
          최근 대화로
        </Button>
      )}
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
      {changeNotice.isError && (
        <p role="alert" className="text-sm text-destructive">
          {errorMessage(changeNotice.error, "공지를 바꾸지 못했습니다. 다시 시도해 주세요.")}
        </p>
      )}
      {react.isError && (
        <p role="alert" className="text-sm text-destructive">
          {errorMessage(react.error, "반응하지 못했습니다. 다시 시도해 주세요.")}
        </p>
      )}
      {remove.isError && (
        <p role="alert" className="text-sm text-destructive">
          {errorMessage(remove.error, "지우지 못했습니다. 다시 시도해 주세요.")}
        </p>
      )}
      <MessageForm
        roomId={roomId}
        messages={latestMessages}
        mentionable={mentionable}
        replyTo={replyTo && hiddenNotice(replyTo) === null ? replyTo : undefined}
        onCancelReply={() => setReply(null)}
        onSent={(message, replied) => {
          // 보내는 사이에 다른 메시지를 골랐으면 그대로 둔다
          setReply((current) => (current?.message.seq === replied ? null : current));
          showSent(message);
        }}
      />
      <PhotoForm roomId={roomId} messages={latestMessages} onSent={showSent} />
    </section>
  );
}

function MessageItem({
  roomId,
  message,
  nicknames,
  isMine,
  readLabel,
  deleting,
  reacting,
  spot,
  onOpen,
  onReact,
  onReply,
  onPin,
  onEdit,
  onDelete,
}: {
  roomId: string;
  message: Message;
  nicknames: Nicknames;
  isMine: boolean;
  readLabel: string | null;
  deleting: boolean;
  reacting: boolean;
  /** 있으면 이 메시지가 보이게 옮겨 간다 */
  spot: Spot | null;
  onOpen: (seq: number) => void;
  onReact: (type: ReactionType | null) => void;
  onReply: () => void;
  /** 이미 걸려 있으면 null */
  onPin: (() => void) | null;
  /** 고칠 수 없으면 null */
  onEdit: ((text: string) => Promise<ActionState>) | null;
  onDelete: () => void;
}) {
  const notice = hiddenNotice(message);
  const { replyTo } = message;
  // 쓰는 사이에 고칠 수 있는 시간이 지나도 쓴 글은 남긴다. 저장은 서버가 거절한다
  const [save, setSave] = useState<typeof onEdit>(null);
  const [reporting, setReporting] = useState(false);
  const item = useRef<HTMLLIElement>(null);
  useEffect(() => {
    if (!spot) return;
    // 포커스가 있는 동안 테두리로 표시된다. 화면을 읽어 주는 도구도 여기부터 읽는다
    item.current?.focus({ preventScroll: true });
    item.current?.scrollIntoView({ block: "nearest" });
  }, [spot]);
  return (
    <li
      ref={item}
      tabIndex={-1}
      className={`flex scroll-my-12 flex-col gap-1 rounded-lg outline-none focus:ring-2 focus:ring-ring ${isMine ? "items-end" : "items-start"}`}
    >
      <span className="text-xs text-muted-foreground">
        {isMine ? "나" : message.senderNickname} · {sentAtLabel(message)}
        {message.edited && " · 고침"}
      </span>
      {replyTo && (
        <button
          type="button"
          title="원래 메시지 보기"
          className="line-clamp-2 max-w-[85%] border-l-2 pl-2 text-left text-xs wrap-anywhere text-muted-foreground hover:underline"
          onClick={() => onOpen(replyTo.seq)}
        >
          {replyTo.senderNickname}: {hiddenNotice(replyTo) ?? replyTo.text}
        </button>
      )}
      {save && !notice ? (
        <MessageEditForm text={message.text} onSave={save} onClose={() => setSave(null)} />
      ) : message.photo && !notice ? (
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
          {notice ?? <MessageText text={message.text} nicknames={nicknames} />}
        </p>
      )}
      {!notice && (
        <div
          className={`flex flex-wrap items-center gap-x-3 gap-y-1 text-xs text-muted-foreground ${isMine ? "justify-end" : ""}`}
        >
          {readLabel && <span>{readLabel}</span>}
          <button type="button" className={ACTION_STYLE} onClick={onReply}>
            답장
          </button>
          {onPin && (
            <button type="button" className={ACTION_STYLE} onClick={onPin}>
              공지
            </button>
          )}
          {!isMine && !reporting && (
            <button type="button" className={ACTION_STYLE} onClick={() => setReporting(true)}>
              신고
            </button>
          )}
          {onEdit && !save && (
            <button type="button" className={ACTION_STYLE} onClick={() => setSave(() => onEdit)}>
              고치기
            </button>
          )}
          {isMine && (
            <button type="button" className={ACTION_STYLE} disabled={deleting} onClick={onDelete}>
              지우기
            </button>
          )}
          <MessageReactions reactions={message.reactions ?? []} busy={reacting} onReact={onReact} />
        </div>
      )}
      {reporting && !notice && (
        <ReportForm
          roomId={roomId}
          target={{ seq: message.seq }}
          nickname={message.senderNickname}
          onClose={() => setReporting(false)}
        />
      )}
    </li>
  );
}
