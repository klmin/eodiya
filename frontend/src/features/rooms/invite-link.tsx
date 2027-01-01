import { useMutation, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";

import { More } from "@/components/more";
import { Button } from "@/components/ui/button";
import { errorMessage } from "@/lib/api/client";
import { renewInviteCode, type Room, roomKeys } from "@/lib/api/rooms";

export function InviteLink({ room, isOwner }: { room: Room; isOwner: boolean }) {
  const queryClient = useQueryClient();
  const [notice, setNotice] = useState("");
  const link = `${window.location.origin}/join/${room.inviteCode}`;

  const renew = useMutation({
    mutationFn: () => renewInviteCode(room.id),
    onSuccess: (renewed) => {
      queryClient.setQueryData(roomKeys.detail(room.id), renewed);
      setNotice("새 링크를 만들었어요. 예전 링크로는 들어올 수 없어요.");
    },
    onError: (e) => setNotice(errorMessage(e)),
  });

  // 휴대폰에서는 공유 창(카카오톡 등)을 열고, 없으면 복사한다
  async function share() {
    try {
      if (navigator.share) {
        await navigator.share({ title: `어디야? ${room.name}`, url: link });
        return;
      }
      await navigator.clipboard.writeText(link);
      setNotice("링크를 복사했어요.");
    } catch (e) {
      if (e instanceof DOMException && e.name === "AbortError") return; // 공유 창을 닫음
      setNotice("왼쪽 링크를 길게 눌러 직접 복사해 주세요.");
    }
  }

  return (
    <section className="flex flex-col gap-2" aria-label="초대 링크">
      <div className="flex items-center gap-2">
        <p className="min-w-0 flex-1 truncate rounded-md bg-muted px-3 py-2 font-mono text-xs select-all">
          {link}
        </p>
        <Button size="sm" onClick={() => void share()}>
          초대 링크 보내기
        </Button>
      </div>
      {isOwner && (
        <More label="초대 링크 관리">
          <Button
            size="sm"
            variant="outline"
            disabled={renew.isPending}
            onClick={() => renew.mutate()}
          >
            링크 새로 만들기
          </Button>
        </More>
      )}
      <p role="status" className="text-sm text-muted-foreground empty:hidden">
        {notice}
      </p>
    </section>
  );
}
