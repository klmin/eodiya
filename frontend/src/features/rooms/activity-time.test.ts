import { expect, it } from "vitest";

import { activityTime } from "./activity-time";

const now = new Date(2026, 5, 15, 9, 0);

it.each([
  [new Date(2026, 5, 15, 0, 5), "오전 12:05"],
  [new Date(2026, 5, 14, 23, 59), "6월 14일"],
  [new Date(2025, 11, 31, 10, 0), "2025. 12. 31."],
])("%s", (at, expected) => {
  expect(activityTime(at.toISOString(), now)).toBe(expected);
});
