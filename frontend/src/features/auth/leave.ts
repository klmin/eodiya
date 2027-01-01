import { forgetPush } from "@/features/push/browser-push";
import { goTo } from "@/lib/go-to";

const wait = (ms: number) => new Promise((resolve) => setTimeout(resolve, ms));

/** 이 기기를 쓰던 사람을 잊고 화면을 새로 연다. 메모리에 남은 것이 다음에 로그인하는 사람에게 이어지지 않는다. */
export async function leaveTo(url: string) {
  // 화면이 사라지기 전에 끝내되, 오래 붙잡지는 않는다
  await Promise.race([forgetPush().catch(() => {}), wait(2_000)]);
  goTo(url);
}
