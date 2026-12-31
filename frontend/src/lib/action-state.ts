import { errorMessage } from "@/lib/api/client";

/** 변경 하나의 결과. 아직 하지 않았으면 비어 있다. */
export type ActionState = { done?: boolean; error?: string };

/** 실패를 던지지 않고 화면에 보일 상태로 바꾼다. */
export async function toState(change: Promise<unknown>, fallback?: string): Promise<ActionState> {
  try {
    await change;
    return { done: true };
  } catch (e) {
    return { error: errorMessage(e, fallback) };
  }
}
