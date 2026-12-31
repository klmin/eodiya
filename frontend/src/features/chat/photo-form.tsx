import { useMutation } from "@tanstack/react-query";
import { useEffect, useRef, useState } from "react";

import { Button } from "@/components/ui/button";
import { errorMessage } from "@/lib/api/client";
import { type Message, sendPhoto } from "@/lib/api/messages";

import { shrinkPhoto } from "./shrink-photo";

type Picked = { photo: Blob; url: string };

/** 사진을 고르면 먼저 보여 주고, 확인한 뒤에 보낸다. */
export function PhotoForm({
  roomId,
  onSent,
}: {
  roomId: string;
  onSent: (message: Message) => void;
}) {
  const input = useRef<HTMLInputElement>(null);
  const [picked, setPicked] = useState<Picked | null>(null);
  const url = picked?.url;
  useEffect(() => () => void (url && URL.revokeObjectURL(url)), [url]);

  const pick = useMutation({
    mutationFn: shrinkPhoto,
    onSuccess: (photo) => setPicked({ photo, url: URL.createObjectURL(photo) }),
  });
  const send = useMutation({
    mutationFn: (photo: Blob) => sendPhoto(roomId, photo),
    onSuccess: (message) => {
      setPicked(null);
      onSent(message);
    },
  });

  return (
    <div className="flex flex-col gap-2 text-sm">
      <input
        ref={input}
        type="file"
        accept="image/*"
        aria-label="보낼 사진"
        className="hidden"
        onChange={(event) => {
          const file = event.target.files?.[0];
          // 같은 사진을 다시 골라도 알 수 있게 비운다
          event.target.value = "";
          send.reset();
          if (file) pick.mutate(file);
        }}
      />
      {picked ? (
        <div className="flex items-end gap-3">
          <img src={picked.url} alt="보낼 사진" className="max-h-32 rounded-lg" />
          <Button size="sm" disabled={send.isPending} onClick={() => send.mutate(picked.photo)}>
            {send.isPending ? "보내는 중..." : "사진 보내기"}
          </Button>
          <Button
            size="sm"
            variant="outline"
            disabled={send.isPending}
            onClick={() => setPicked(null)}
          >
            취소
          </Button>
        </div>
      ) : (
        <Button
          size="sm"
          variant="outline"
          className="self-start"
          disabled={pick.isPending}
          onClick={() => input.current?.click()}
        >
          📷 사진 고르기
        </Button>
      )}
      {picked && (
        <p className="text-xs text-muted-foreground">
          사진에 들어 있는 찍은 곳과 시각은 지우고 보내요.
        </p>
      )}
      {pick.isError && (
        <p role="alert" className="text-destructive">
          이 사진은 열 수 없어요. 다른 사진을 골라 주세요.
        </p>
      )}
      {picked && send.isError && (
        <p role="alert" className="text-destructive">
          {errorMessage(send.error, "사진을 보내지 못했습니다. 다시 시도해 주세요.")}
        </p>
      )}
    </div>
  );
}
