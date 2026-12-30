import { useEffect } from "react";

import { keepPush } from "./browser-push";

const HOUR = 60 * 60 * 1000;
const DAY = 24 * HOUR;

/** 서버는 마지막으로 이은 뒤 14일까지만 알림을 보낸다. 화면을 닫지 않고 오래 쓰는 동안에도 하루에 한 번 잇는다. */
export function PushKeeper({ memberId }: { memberId: string }) {
  useEffect(() => {
    let keptAt = -Infinity;
    function keep() {
      if (Date.now() - keptAt < DAY) return;
      keptAt = Date.now();
      keepPush(memberId).catch(() => {
        // 다음 확인 때 다시 잇는다
        keptAt = -Infinity;
      });
    }
    keep();
    const timer = setInterval(keep, HOUR);
    // 휴대폰이 잠든 동안에는 타이머가 멈추므로 돌아왔을 때도 본다
    document.addEventListener("visibilitychange", keep);
    return () => {
      clearInterval(timer);
      document.removeEventListener("visibilitychange", keep);
    };
  }, [memberId]);
  return null;
}
