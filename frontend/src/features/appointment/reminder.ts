import type { Reminder } from "@/lib/api/rooms";

export const REMINDERS: { value: Reminder; label: string; minutes: number }[] = [
  { value: "MINUTES_10", label: "10분 전", minutes: 10 },
  { value: "MINUTES_30", label: "30분 전", minutes: 30 },
  { value: "HOUR_1", label: "1시간 전", minutes: 60 },
  { value: "HOURS_2", label: "2시간 전", minutes: 120 },
];
