import type { Position } from "@/lib/api/live";

import type { PositionError, PositionSource } from "./position-source";

const MIN_GAP_MS = 5_000;
// 백엔드는 5분 동안 소식이 없으면 위치를 지운다
const STILL_THERE_MS = 60_000;

type Options = {
  source: PositionSource;
  send: (position: Position) => Promise<void>;
  onStatus: (error: PositionError | null) => void;
};

/** 위치를 최대 5초에 한 번 보내고, 움직이지 않아도 1분마다 다시 읽어 보낸다. 돌려준 함수를 부르면 멈춘다. */
export function reportPosition({ source, send, onStatus }: Options): () => void {
  let waiting: Position | null = null;
  let sending = false;
  let lastSentAt = -Infinity;
  let stopped = false;

  async function flush() {
    if (stopped || sending || !waiting || Date.now() - lastSentAt < MIN_GAP_MS) return;
    const position = waiting;
    waiting = null;
    sending = true;
    lastSentAt = Date.now();
    try {
      await send(position);
    } catch {
      // 못 보낸 옛 위치는 버린다. 다음 위치를 보내면 된다
    } finally {
      sending = false;
    }
  }

  function onPosition(position: Position) {
    if (stopped) return;
    waiting = position;
    onStatus(null);
    void flush();
  }

  function onError(error: PositionError) {
    if (!stopped) onStatus(error);
  }

  const stopWatching = source.watch(onPosition, onError);
  const flushTimer = setInterval(() => void flush(), MIN_GAP_MS);
  const stillThereTimer = setInterval(() => {
    if (Date.now() - lastSentAt >= STILL_THERE_MS) source.readOnce(onPosition, onError);
  }, STILL_THERE_MS / 2);

  return () => {
    stopped = true;
    stopWatching();
    clearInterval(flushTimer);
    clearInterval(stillThereTimer);
  };
}
