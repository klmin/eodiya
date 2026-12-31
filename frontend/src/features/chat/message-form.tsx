import { useMutation } from "@tanstack/react-query";
import { useState } from "react";

import { Button } from "@/components/ui/button";
import { Textarea } from "@/components/ui/textarea";
import { errorMessage } from "@/lib/api/client";
import { type Message, sendMessage } from "@/lib/api/messages";

const TEXT_MAX_LENGTH = 1000;
// 이동하면서 한 손으로 묻고 답하는 말
const QUICK_TEXTS = ["어디야?", "가는 중이에요", "조금 늦어요", "도착했어요"];

export function MessageForm({
  roomId,
  onSent,
}: {
  roomId: string;
  onSent: (message: Message) => void;
}) {
  const [text, setText] = useState("");
  const send = useMutation({
    mutationFn: ({ sent }: { sent: string; quick?: boolean }) => sendMessage(roomId, sent),
    onSuccess: (message, { sent, quick }) => {
      // 보내는 사이에 새로 쓴 글은 지우지 않는다. 바로 보내기는 쓰던 글과 상관없다
      if (!quick) setText((current) => (current === sent ? "" : current));
      onSent(message);
    },
  });

  function submit() {
    if (text.trim() && !send.isPending) send.mutate({ sent: text });
  }

  return (
    <form
      className="flex flex-col gap-2"
      onSubmit={(event) => {
        event.preventDefault();
        submit();
      }}
    >
      <div role="group" aria-label="바로 보내기" className="flex flex-wrap gap-2">
        {QUICK_TEXTS.map((quick) => (
          <Button
            key={quick}
            type="button"
            size="sm"
            variant="outline"
            disabled={send.isPending}
            onClick={() => send.mutate({ sent: quick, quick: true })}
          >
            {quick}
          </Button>
        ))}
      </div>
      <div className="flex items-end gap-2">
        <Textarea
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
