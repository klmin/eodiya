import { readFileSync } from "node:fs";

import { screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

import { deleteSubscription, getPushKey, saveSubscription } from "@/lib/api/push";
import { renderWithQuery } from "@/test/render";

import { enablePush, keepPush } from "./browser-push";
import { PushToggle } from "./push-toggle";

vi.mock("@/lib/api/push", () => ({
  getPushKey: vi.fn(),
  saveSubscription: vi.fn(),
  deleteSubscription: vi.fn(),
}));

afterEach(() => vi.unstubAllGlobals());

describe("알림 켜고 끄기", () => {
  let subscription: object | null;
  const pushManager = {
    getSubscription: () => Promise.resolve(subscription),
    subscribe: vi.fn(() => {
      subscription = {
        toJSON: () => ({ endpoint: "https://push/a", keys: { p256dh: "p", auth: "a" } }),
        unsubscribe: () => {
          subscription = null;
          return Promise.resolve(true);
        },
      };
      return Promise.resolve(subscription);
    }),
  };

  beforeEach(() => {
    subscription = null;
    const registration = { pushManager };
    vi.stubGlobal("PushManager", class {});
    vi.stubGlobal("Notification", {
      permission: "default",
      requestPermission: () => Promise.resolve("granted"),
    });
    vi.stubGlobal("navigator", {
      userAgent: "test",
      serviceWorker: {
        ready: Promise.resolve(registration),
        register: vi.fn(),
        getRegistration: () => Promise.resolve(registration),
      },
    });
    vi.mocked(getPushKey).mockResolvedValue("key");
    vi.mocked(saveSubscription).mockReset().mockResolvedValue();
    vi.mocked(deleteSubscription).mockReset().mockResolvedValue();
  });

  it("켜면 구독을 서버에 보내고, 끄면 둘 다 지운다", async () => {
    renderWithQuery(<PushToggle memberId="a" />);
    await userEvent.click(await screen.findByRole("button", { name: "켜기" }));

    await userEvent.click(await screen.findByRole("button", { name: "끄기" }));
    expect(saveSubscription).toHaveBeenCalledWith({
      endpoint: "https://push/a",
      p256dh: "p",
      auth: "a",
    });

    expect(await screen.findByRole("button", { name: "켜기" })).toBeInTheDocument();
    expect(deleteSubscription).toHaveBeenCalled();
    expect(subscription).toBeNull();
  });

  it("같은 사람이 다시 로그인하면 잇고, 다른 사람이면 없앤다", async () => {
    await enablePush("key", "a");
    await keepPush("a");
    expect(saveSubscription).toHaveBeenCalledTimes(2);
    expect(subscription).not.toBeNull();

    await keepPush("b");
    expect(saveSubscription).toHaveBeenCalledTimes(2);
    expect(subscription).toBeNull();
  });

  it("서버에 저장하지 못하면 켜진 것으로 보이지 않는다", async () => {
    vi.mocked(saveSubscription).mockRejectedValue(new Error());
    renderWithQuery(<PushToggle memberId="a" />);
    await userEvent.click(await screen.findByRole("button", { name: "켜기" }));

    expect(await screen.findByRole("alert")).toHaveTextContent("알림을 바꾸지 못했습니다");
    expect(await screen.findByRole("button", { name: "켜기" })).toBeInTheDocument();
    expect(subscription).toBeNull();
  });
});

describe("서비스 워커", () => {
  type Listener = (event: object) => void;
  const show = vi.fn(() => Promise.resolve());
  const openWindow = vi.fn(() => Promise.resolve());

  async function dispatch(
    type: string,
    event: object,
    windows: object[] = [],
    userAgent = "Chrome",
  ) {
    const listeners: Record<string, Listener> = {};
    const self = {
      addEventListener: (name: string, listener: Listener) => (listeners[name] = listener),
      navigator: { userAgent },
      clients: { matchAll: () => Promise.resolve(windows), openWindow },
      registration: { showNotification: show },
    };
    new Function("self", readFileSync("public/sw.js", "utf8"))(self);
    let done: Promise<unknown> | undefined;
    listeners[type]({ ...event, waitUntil: (p: Promise<unknown>) => (done = p) });
    await done;
  }
  const push = (windows?: object[], userAgent?: string) =>
    dispatch(
      "push",
      { data: { json: () => ({ title: "가족", body: "민: 안녕", roomId: "1" }) } },
      windows,
      userAgent,
    );

  beforeEach(() => vi.clearAllMocks());

  it("그 방을 보고 있을 때만 알리지 않는다", async () => {
    await push([{ visibilityState: "visible", url: "https://a.b/rooms/1" }]);
    expect(show).not.toHaveBeenCalled();

    await push([{ visibilityState: "hidden", url: "https://a.b/rooms/1" }]);
    await push([{ visibilityState: "visible", url: "https://a.b/rooms/2" }]);
    expect(show).toHaveBeenCalledTimes(2);
    expect(show).toHaveBeenLastCalledWith("가족", expect.objectContaining({ body: "민: 안녕" }));
  });

  it("사파리에서는 그 방을 보고 있어도 조용히 띄운다", async () => {
    const iphone = "Mozilla/5.0 (iPhone) AppleWebKit/605.1.15 Version/18.0 Mobile Safari/604.1";
    await push([{ visibilityState: "visible", url: "https://a.b/rooms/1" }], iphone);

    expect(show).toHaveBeenCalledWith(
      "가족",
      expect.objectContaining({ silent: true, renotify: false }),
    );
  });

  it("누르면 그 방을 연다", async () => {
    const notification = { close: vi.fn(), data: { path: "/rooms/1" } };
    const focus = vi.fn();
    await dispatch("notificationclick", { notification }, [{ url: "https://a.b/rooms/1", focus }]);
    expect(focus).toHaveBeenCalled();
    expect(openWindow).not.toHaveBeenCalled();

    await dispatch("notificationclick", { notification });
    expect(openWindow).toHaveBeenCalledWith("/rooms/1");
  });
});
