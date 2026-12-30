import { render } from "@testing-library/react";
import { afterEach, beforeEach, expect, it, vi } from "vitest";

import { keepPush } from "./browser-push";
import { PushKeeper } from "./push-keeper";

vi.mock("./browser-push", () => ({ keepPush: vi.fn() }));

const HOUR = 60 * 60 * 1000;

beforeEach(() => {
  vi.useFakeTimers();
  vi.mocked(keepPush).mockReset().mockResolvedValue();
});
afterEach(() => {
  vi.useRealTimers();
});

it("화면을 닫지 않아도 하루에 한 번 알림을 잇는다", async () => {
  const view = render(<PushKeeper memberId="a" />);
  await vi.advanceTimersByTimeAsync(23 * HOUR);
  document.dispatchEvent(new Event("visibilitychange"));
  expect(keepPush).toHaveBeenCalledTimes(1);

  await vi.advanceTimersByTimeAsync(HOUR);
  expect(keepPush).toHaveBeenCalledTimes(2);

  view.unmount();
  await vi.advanceTimersByTimeAsync(48 * HOUR);
  expect(keepPush).toHaveBeenCalledTimes(2);
});

it("잇지 못하면 다음 확인 때 다시 한다", async () => {
  vi.mocked(keepPush).mockRejectedValueOnce(new Error("offline"));
  render(<PushKeeper memberId="a" />);
  await vi.advanceTimersByTimeAsync(HOUR);
  expect(keepPush).toHaveBeenCalledTimes(2);
});
