import type { Appointment } from "@/lib/api/rooms";

export type Repeat = NonNullable<Appointment["repeat"]>;

export const REPEAT_LABELS: Record<Repeat, string> = {
  DAILY: "매일",
  WEEKDAYS: "평일마다",
  WEEKLY: "매주",
};

/** 예) "매주, 3월 5일까지" */
export function repeatText({ repeat, until }: Appointment): string {
  if (!repeat) return "";
  if (!until) return REPEAT_LABELS[repeat];
  // 날짜만 있는 값이라 시간대로 밀리지 않게 그대로 읽는다
  const [, month, day] = until.split("-").map(Number);
  return `${REPEAT_LABELS[repeat]}, ${month}월 ${day}일까지`;
}
