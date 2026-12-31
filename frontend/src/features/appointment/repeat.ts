import type { Appointment } from "@/lib/api/rooms";

export type Repeat = NonNullable<Appointment["repeat"]>;

export const REPEAT_LABELS: Record<Repeat, string> = {
  DAILY: "매일",
  WEEKDAYS: "평일마다",
  WEEKLY: "매주",
};
