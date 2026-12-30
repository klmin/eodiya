import { afterEach, beforeEach, expect, it, vi } from "vitest";

import type { Position } from "@/lib/api/live";

import { reportPosition } from "./report-position";

const at = (latitude: number): Position => ({ latitude, longitude: 127, accuracy: 5 });

function setUp(send = vi.fn().mockResolvedValue(undefined)) {
  let move: (p: Position) => void = () => {};
  const stopWatching = vi.fn();
  const readOnce = vi.fn((onPosition: (p: Position) => void) => onPosition(at(99)));
  const stop = reportPosition({
    source: {
      watch: (onPosition) => {
        move = onPosition;
        return stopWatching;
      },
      readOnce,
    },
    send,
    onStatus: () => {},
  });
  return { move: (p: Position) => move(p), send, stop, stopWatching, readOnce };
}

beforeEach(() => {
  vi.useFakeTimers();
});
afterEach(() => {
  vi.useRealTimers();
});

it("첫 위치는 바로 보내고, 5초 안에 온 것은 마지막 하나만 보낸다", async () => {
  const { move, send } = setUp();

  move(at(1));
  move(at(2));
  move(at(3));
  expect(send.mock.calls).toEqual([[at(1)]]);
  await vi.advanceTimersByTimeAsync(5_000);

  expect(send.mock.calls).toEqual([[at(1)], [at(3)]]);
});

it("움직이지 않으면 1분쯤 뒤 새로 읽어서 보낸다", async () => {
  const { move, send, readOnce } = setUp();
  move(at(1));

  await vi.advanceTimersByTimeAsync(60_000);

  expect(readOnce).toHaveBeenCalledTimes(1);
  expect(send).toHaveBeenLastCalledWith(at(99));
});

it("멈춘 뒤에는 기다리던 위치도, 늦게 온 위치도 보내지 않는다", async () => {
  const { move, send, stop, stopWatching } = setUp();
  move(at(1));
  move(at(2));

  stop();
  move(at(3));
  await vi.advanceTimersByTimeAsync(120_000);

  expect(send).toHaveBeenCalledTimes(1);
  expect(stopWatching).toHaveBeenCalled();
});

it("전송이 실패해도 다음 위치를 보낸다", async () => {
  const { move, send } = setUp(
    vi.fn().mockRejectedValueOnce(new Error()).mockResolvedValue(undefined),
  );
  move(at(1));
  await vi.advanceTimersByTimeAsync(5_000);

  move(at(2));
  await vi.advanceTimersByTimeAsync(0);

  expect(send).toHaveBeenLastCalledWith(at(2));
});
