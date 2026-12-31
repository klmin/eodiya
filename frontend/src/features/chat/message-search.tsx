import { useInfiniteQuery } from "@tanstack/react-query";
import { useState } from "react";

import { LoadError, Loading } from "@/components/query-state";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { searchMessages } from "@/lib/api/messages";

import type { Nicknames } from "./mention";
import { MessageText } from "./message-text";
import { sentAtLabel } from "./sent-at-label";

const TEXT_MAX_LENGTH = 50;

export function MessageSearch(props: {
  roomId: string;
  myId: string;
  nicknames: Nicknames;
  /** 늘어나면 다시 찾는다. 지운 메시지가 찾은 목록에 남으면 안 된다 */
  deletedMessageCount: number;
  /** 찾은 메시지를 대화의 그 자리에서 본다 */
  onOpen: (seq: number) => void;
}) {
  const [text, setText] = useState("");
  // 같은 말로 다시 찾아도 새로 읽게 번호를 붙인다
  const [search, setSearch] = useState({ text: "", id: 0 });
  return (
    <div className="flex flex-col gap-3">
      <form
        role="search"
        className="flex gap-2"
        onSubmit={(event) => {
          event.preventDefault();
          if (text.trim()) setSearch({ text: text.trim(), id: search.id + 1 });
        }}
      >
        <Input
          type="search"
          aria-label="찾을 말"
          placeholder="찾을 말"
          autoFocus
          maxLength={TEXT_MAX_LENGTH}
          value={text}
          onChange={(event) => setText(event.target.value)}
        />
        <Button type="submit" variant="outline" disabled={!text.trim()}>
          찾기
        </Button>
      </form>
      {search.text && <Found {...props} search={search} />}
    </div>
  );
}

function Found({
  roomId,
  myId,
  nicknames,
  deletedMessageCount,
  onOpen,
  search,
}: {
  roomId: string;
  myId: string;
  nicknames: Nicknames;
  deletedMessageCount: number;
  onOpen: (seq: number) => void;
  search: { text: string; id: number };
}) {
  const query = useInfiniteQuery({
    queryKey: ["messages", "search", roomId, search, deletedMessageCount],
    queryFn: ({ pageParam, signal }) => searchMessages(roomId, search.text, pageParam, signal),
    initialPageParam: null as number | null,
    getNextPageParam: (page) => page.nextCursor,
    staleTime: Infinity,
    // 대화 내용이라 닫으면 바로 잊는다
    gcTime: 0,
  });
  if (query.isPending) return <Loading />;
  if (query.error) return <LoadError error={query.error} onRetry={() => void query.refetch()} />;

  const messages = query.data.pages.flatMap((page) => page.messages.toReversed());
  if (messages.length === 0) {
    return (
      <p role="status" className="text-sm text-muted-foreground">
        찾는 말이 있는 대화가 없어요.
      </p>
    );
  }
  return (
    <div className="flex max-h-80 flex-col gap-3 overflow-y-auto rounded-lg border p-3">
      <ul aria-label="찾은 대화" className="flex flex-col gap-3">
        {messages.map((message) => (
          <li key={message.seq} className="flex flex-col gap-1 text-sm">
            <span className="text-xs text-muted-foreground">
              {message.senderId === myId ? "나" : message.senderNickname} · {sentAtLabel(message)}
            </span>
            <p className="wrap-anywhere whitespace-pre-wrap">
              <MessageText text={message.text} nicknames={nicknames} />
            </p>
            <button
              type="button"
              className="self-start text-xs text-muted-foreground underline-offset-2 hover:underline"
              onClick={() => onOpen(message.seq)}
            >
              대화에서 보기
            </button>
          </li>
        ))}
      </ul>
      {query.hasNextPage && (
        <Button
          variant="outline"
          size="sm"
          disabled={query.isFetchingNextPage}
          onClick={() => void query.fetchNextPage()}
        >
          더 보기
        </Button>
      )}
    </div>
  );
}
