import { useEffect } from "react";

import { keepPush } from "./browser-push";

export function PushKeeper() {
  useEffect(() => {
    // 실패하면 다음에 앱을 열 때 다시 잇는다
    keepPush().catch(() => {});
  }, []);
  return null;
}
