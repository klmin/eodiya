import { useEffect, useState } from "react";

/** 만료된 위치를 지우고 "몇 초 전"을 새로 그리기 위한 현재 시각. */
export function useNow(intervalMs = 1_000): number {
  const [now, setNow] = useState(() => Date.now());
  useEffect(() => {
    const timer = setInterval(() => setNow(Date.now()), intervalMs);
    return () => clearInterval(timer);
  }, [intervalMs]);
  return now;
}
