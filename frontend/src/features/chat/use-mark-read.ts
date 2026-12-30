import { useQueryClient } from "@tanstack/react-query";
import { useEffect, useRef } from "react";

import { markRead } from "@/lib/api/messages";
import { roomKeys } from "@/lib/api/rooms";

/** 화면이 보이는 동안 읽은 곳을 서버에 남긴다. 실패하면 다음 메시지나 화면을 다시 볼 때 보낸다. */
export function useMarkRead(roomId: string, lastSeq: number | undefined) {
  const queryClient = useQueryClient();
  const saved = useRef(0);

  useEffect(() => {
    const save = async () => {
      if (!lastSeq || lastSeq <= saved.current || document.visibilityState !== "visible") return;
      try {
        await markRead(roomId, lastSeq);
        saved.current = Math.max(saved.current, lastSeq);
        await queryClient.invalidateQueries({ queryKey: roomKeys.list });
      } catch {
        // 안 읽은 수가 잠시 남을 뿐이라 알리지 않는다
      }
    };
    void save();
    document.addEventListener("visibilitychange", save);
    return () => document.removeEventListener("visibilitychange", save);
  }, [queryClient, roomId, lastSeq]);
}
