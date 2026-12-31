import { useMutation } from "@tanstack/react-query";
import { useEffect, useEffectEvent, useRef, useState } from "react";

import { Button } from "@/components/ui/button";
import { Textarea } from "@/components/ui/textarea";
import { errorMessage } from "@/lib/api/client";
import { type Message, sendMessage } from "@/lib/api/messages";

import { completeMention, mentionCandidates } from "./mention";

const TEXT_MAX_LENGTH = 1000;
// 이동하면서 한 손으로 묻고 답하는 말
const QUICK_TEXTS = ["어디야?", "가는 중이에요", "조금 늦어요", "도착했어요"];

type Outgoing = { text: string; replyToSeq?: number; requestId: string; quick?: boolean };

export function MessageForm({
  roomId,
  messages,
  mentionable,
  replyTo,
  onCancelReply,
  onSent,
}: {
  roomId: string;
  /** 최근 대화. 실패한 줄 알았는데 보내진 것을 알아본다 */
  messages: Message[];
  /** 부를 수 있는 사람들의 닉네임 */
  mentionable: string[];
  replyTo: Message | undefined;
  onCancelReply: () => void;
  onSent: (message: Message, repliedSeq: number | null) => void;
}) {
  const input = useRef<HTMLTextAreaElement>(null);
  const replySeq = replyTo?.seq;
  useEffect(() => {
    if (replySeq !== undefined) input.current?.focus();
  }, [replySeq]);

  const [text, setText] = useState("");
  const send = useMutation({
    mutationFn: ({ text, replyToSeq, requestId }: Outgoing) =>
      sendMessage(roomId, { text, replyToSeq, requestId }),
    onSuccess: finish,
  });

  function finish(message: Message, sent: Outgoing) {
    // 보내는 사이에 새로 쓴 글은 지우지 않는다. 바로 보내기는 쓰던 글과 상관없다
    if (!sent.quick) setText((current) => (current === sent.text ? "" : current));
    onSent(message, sent.replyToSeq ?? null);
  }

  // 응답만 받지 못하고 보내졌을 수 있다. 대화에 와 있으면 보낸 것이고, 같은 것을 다시 보내면 같은 id 를 쓴다
  const failed = send.isError ? send.variables : undefined;
  const arrived = failed && messages.find((m) => m.requestId === failed.requestId);
  const settle = useEffectEvent((message: Message) => {
    if (!failed) return;
    send.reset();
    finish(message, failed);
  });
  useEffect(() => {
    if (arrived) settle(arrived);
  }, [arrived]);

  function mutate(text: string, quick = false) {
    const same = failed?.text === text && failed.replyToSeq === replySeq;
    const requestId = same ? failed.requestId : crypto.randomUUID();
    send.mutate({ text, replyToSeq: replySeq, requestId, quick });
  }

  function submit() {
    if (text.trim() && !send.isPending) mutate(text);
  }

  const candidates = mentionCandidates(text, mentionable).filter(
    (nickname) => completeMention(text, nickname).length <= TEXT_MAX_LENGTH,
  );

  return (
    <form
      className="flex flex-col gap-2"
      onSubmit={(event) => {
        event.preventDefault();
        submit();
      }}
    >
      {replyTo && (
        <div className="flex items-center justify-between gap-3 rounded-md bg-muted px-3 py-2 text-sm">
          <span className="min-w-0 truncate">
            {replyTo.senderNickname}에게 답장: {replyTo.text}
          </span>
          <Button type="button" variant="ghost" size="sm" onClick={onCancelReply}>
            답장 취소
          </Button>
        </div>
      )}
      <div role="group" aria-label="바로 보내기" className="flex flex-wrap gap-2">
        {QUICK_TEXTS.map((quick) => (
          <Button
            key={quick}
            type="button"
            size="sm"
            variant="outline"
            disabled={send.isPending}
            onClick={() => mutate(quick, true)}
          >
            {quick}
          </Button>
        ))}
      </div>
      {candidates.length > 0 && (
        <div role="group" aria-label="부를 사람" className="flex flex-wrap gap-2">
          {candidates.map((nickname) => (
            <Button
              key={nickname}
              type="button"
              size="sm"
              variant="secondary"
              onClick={() => {
                setText(completeMention(text, nickname));
                input.current?.focus();
              }}
            >
              @{nickname}
            </Button>
          ))}
        </div>
      )}
      <div className="flex items-end gap-2">
        <Textarea
          ref={input}
          aria-label="메시지"
          placeholder="메시지 보내기"
          rows={1}
          maxLength={TEXT_MAX_LENGTH}
          className="min-h-9"
          value={text}
          onChange={(event) => setText(event.target.value)}
          onKeyDown={(event) => {
            // 한글을 조합하는 중의 Enter 는 글자를 확정하는 키다. 보내면 마지막 글자가 한 번 더 들어간다
            if (event.key !== "Enter" || event.shiftKey || event.nativeEvent.isComposing) return;
            event.preventDefault();
            submit();
          }}
        />
        <Button type="submit" disabled={send.isPending || !text.trim()}>
          보내기
        </Button>
      </div>
      {send.isError && (
        <p role="alert" className="text-sm text-destructive">
          {errorMessage(send.error, "보내지 못했습니다. 다시 시도해 주세요.")}
        </p>
      )}
    </form>
  );
}
