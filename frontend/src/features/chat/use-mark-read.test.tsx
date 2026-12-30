import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { act, renderHook } from "@testing-library/react";
import type { ReactNode } from "react";
import { beforeEach, expect, it, vi } from "vitest";

import { markRead } from "@/lib/api/messages";

import { useMarkRead } from "./use-mark-read";

vi.mock("@/lib/api/messages", () => ({ markRead: vi.fn() }));
const mark = vi.mocked(markRead);

const wrapper = ({ children }: { children: ReactNode }) => (
  <QueryClientProvider client={new QueryClient()}>{children}</QueryClientProvider>
);
const render = (seq?: number) =>
  renderHook(({ lastSeq }) => useMarkRead("room", lastSeq), {
    wrapper,
    initialProps: { lastSeq: seq },
  });
const show = (state: DocumentVisibilityState) =>
  act(async () => {
    vi.spyOn(document, "visibilityState", "get").mockReturnValue(state);
    document.dispatchEvent(new Event("visibilitychange"));
    await Promise.resolve();
  });

beforeEach(() => {
  vi.restoreAllMocks();
  mark.mockReset().mockResolvedValue();
});

it("화면이 보일 때만, 새로 읽은 것이 있을 때만 보낸다", async () => {
  await show("hidden");
  const { rerender } = render();
  rerender({ lastSeq: 3 });
  expect(mark).not.toHaveBeenCalled();

  await show("visible");
  expect(mark.mock.calls).toEqual([["room", 3]]);
  await show("visible");
  expect(mark).toHaveBeenCalledTimes(1);
});

it("실패하면 화면을 다시 볼 때 보낸다", async () => {
  mark.mockRejectedValueOnce(new Error());
  render(3);
  await show("visible");
  await show("visible");

  expect(mark).toHaveBeenCalledTimes(2);
});
