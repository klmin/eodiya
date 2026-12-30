import { useQueryClient } from "@tanstack/react-query";
import { useEffect, useState } from "react";

import { type LiveRoom, liveRoomSocketUrl } from "@/lib/api/live";
import { meKey } from "@/lib/api/members";
import { roomKeys } from "@/lib/api/rooms";

const MAX_RETRY_MS = 30_000;
const NOT_ALLOWED = 1008;

/** 방의 현재 상태를 WebSocket 으로 받는다. 끊기면 다시 연결한다. */
export function useLiveRoom(roomId: string): { live: LiveRoom | null; connected: boolean } {
  const queryClient = useQueryClient();
  const [live, setLive] = useState<LiveRoom | null>(null);
  const [connected, setConnected] = useState(false);

  useEffect(() => {
    let socket: WebSocket;
    let retry: ReturnType<typeof setTimeout>;
    let retryMs = 1_000;

    function connect() {
      socket = new WebSocket(liveRoomSocketUrl(roomId));
      socket.onmessage = (event) => {
        retryMs = 1_000;
        setConnected(true);
        setLive(JSON.parse(String(event.data)) as LiveRoom);
      };
      socket.onclose = (event) => {
        setConnected(false);
        if (event.code === NOT_ALLOWED) {
          // 방에서 빠졌거나 로그아웃됐다. 다시 물어봐서 맞는 화면으로 보낸다
          setLive(null);
          void queryClient.invalidateQueries({ queryKey: meKey });
          void queryClient.invalidateQueries({ queryKey: roomKeys.detail(roomId) });
        }
        retry = setTimeout(connect, retryMs);
        retryMs = Math.min(retryMs * 2, MAX_RETRY_MS);
      };
    }
    connect();

    return () => {
      clearTimeout(retry);
      socket.onmessage = null;
      socket.onclose = null;
      socket.close();
    };
  }, [roomId, queryClient]);

  return { live, connected };
}
