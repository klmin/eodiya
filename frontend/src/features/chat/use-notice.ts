import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useEffect, useId } from "react";

import type { LiveRoom } from "@/lib/api/live";
import { getNotice, setNotice } from "@/lib/api/messages";

const RETRY_MS = 10_000;

/** 방의 공지. 걸거나 내리면 방에 메시지가 남고, 지우거나 고치면 바뀐 수가 늘어나므로 그때 다시 읽는다. */
export function useNotice(roomId: string, live: LiveRoom | null) {
  const queryClient = useQueryClient();
  // 차단이 바뀌면 화면을 새로 만든다. 앞에서 읽어 둔, 이제 가려야 할 공지가 잠깐이라도 보이지 않게 따로 담는다
  const id = useId();
  const { data, isError } = useQuery({
    queryKey: ["messages", "notice", roomId, id],
    queryFn: ({ signal }) => getNotice(roomId, signal),
    gcTime: 0,
    refetchInterval: ({ state }) => (state.status === "error" ? RETRY_MS : false),
  });

  const latestMessageSeq = live?.latestMessageSeq;
  const deletedMessageCount = live?.deletedMessageCount;
  const reactionChangeCount = live?.reactionChangeCount;
  useEffect(() => {
    if (latestMessageSeq === undefined) return;
    void queryClient.invalidateQueries({ queryKey: ["messages", "notice", roomId] });
  }, [queryClient, roomId, latestMessageSeq, deletedMessageCount, reactionChangeCount]);

  const change = useMutation({
    mutationFn: ({ seq, pinned }: { seq: number; pinned: boolean }) =>
      setNotice(roomId, seq, pinned),
    onSettled: () => queryClient.invalidateQueries({ queryKey: ["messages", "notice", roomId] }),
  });
  // 다시 읽지 못하면 그사이 지운 것일 수 있어 보이지 않게 한다
  return { notice: (!isError && data) || null, change };
}
