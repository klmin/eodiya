import type { LiveRoom } from "@/lib/api/live";

/** 내가 보낸 메시지를 몇 명이 읽었는지. 그 뒤에 들어온 사람은 볼 수 없으므로 세지 않는다. */
export function readLabel(seq: number, reads: LiveRoom["reads"]): string | null {
  const audience = reads.filter(({ after }) => after < seq);
  const count = audience.filter(({ upTo }) => seq <= upTo).length;
  if (count === 0) return null;
  if (count < audience.length) return `${count}명 읽음`;
  return count === 1 ? "읽음" : "모두 읽음";
}
