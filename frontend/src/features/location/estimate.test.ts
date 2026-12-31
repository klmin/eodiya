import { expect, it } from "vitest";

import { distanceKm, distanceText, minutesText, travelMinutes } from "./estimate";

const GANGNAM = { latitude: 37.4979, longitude: 127.0276 };
const SEOUL_STATION = { latitude: 37.5547, longitude: 126.9707 };
const BUSAN_STATION = { latitude: 35.1152, longitude: 129.0422 };

it("직선거리를 구한다", () => {
  expect(distanceKm(GANGNAM, GANGNAM)).toBe(0);
  expect(distanceKm(GANGNAM, SEOUL_STATION)).toBeCloseTo(8.1, 1);
  expect(distanceKm(SEOUL_STATION, BUSAN_STATION)).toBeGreaterThan(300);
  // 날짜 변경선을 넘어도 가까운 쪽으로 잰다
  const near = distanceKm({ latitude: 0, longitude: 179.9 }, { latitude: 0, longitude: -179.9 });
  expect(near).toBeCloseTo(22.2, 1);
});

it("시간은 5분 단위로 올려 어림잡는다", () => {
  expect(travelMinutes(0, "WALK")).toBe(5);
  expect(travelMinutes(1, "WALK")).toBe(20);
  expect(travelMinutes(1, "CAR")).toBe(5);
  expect(travelMinutes(8.1, "CAR")).toBe(35);
  // 멀면 큰길로 간다고 본다
  expect(travelMinutes(100, "CAR")).toBe(150);
});

it("거리와 시간을 읽기 쉽게 쓴다", () => {
  expect([0.02, 0.44, 0.99, 2.34, 12.6].map(distanceText)).toEqual([
    "100m",
    "400m",
    "1.0km",
    "2.3km",
    "13km",
  ]);
  expect([5, 60, 150].map(minutesText)).toEqual(["5분", "1시간", "2시간 30분"]);
});
