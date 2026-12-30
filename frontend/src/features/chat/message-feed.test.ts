import { beforeEach, describe, expect, it, vi } from "vitest";

import { listMessages, type MessagePage } from "@/lib/api/messages";

import { MessageFeed } from "./message-feed";

vi.mock("@/lib/api/messages", () => ({ listMessages: vi.fn() }));
const list = vi.mocked(listMessages);

const page = (seqs: number[], nextCursor: number | null = null): MessagePage => ({
  messages: seqs.map((seq) => ({
    seq,
    senderId: "a",
    senderNickname: "민",
    blocked: false,
    text: `${seq}`,
    sentAt: "2026-12-30T00:00:00Z",
  })),
  nextCursor,
});
const seqs = (feed: MessageFeed) => feed.getState().messages.map((m) => m.seq);

beforeEach(() => {
  list.mockReset();
});

describe("MessageFeed", () => {
  it("최근 대화를 읽고, 신호가 오면 뒤를 끝까지 이어 읽고, 지난 대화는 앞에 붙인다", async () => {
    const feed = new MessageFeed("r");
    list.mockResolvedValueOnce(page([3, 4], 3));
    await feed.sync(4);
    list.mockResolvedValueOnce(page([5, 6], 6)).mockResolvedValueOnce(page([7]));
    await feed.sync(7);
    list.mockResolvedValueOnce(page([1, 2]));
    await feed.loadOlder();

    expect(seqs(feed)).toEqual([1, 2, 3, 4, 5, 6, 7]);
    expect(feed.getState().olderCursor).toBeNull();
    expect(list.mock.calls.map(([, cursor]) => cursor)).toEqual([
      undefined,
      { after: 4 },
      { after: 6 },
      { before: 3 },
    ]);
  });

  it("읽는 중에 신호가 또 와도 겹쳐 읽지 않고 이어서 읽는다", async () => {
    const feed = new MessageFeed("r");
    list.mockResolvedValueOnce(page([1]));
    await feed.sync(1);

    let respond!: (page: MessagePage) => void;
    list.mockReturnValueOnce(new Promise((resolve) => (respond = resolve)));
    list.mockResolvedValueOnce(page([3]));
    const syncing = feed.sync(2);
    await feed.sync(3);
    respond(page([2]));
    await syncing;

    expect(seqs(feed)).toEqual([1, 2, 3]);
  });

  it("들어오기 전 메시지만 있으면 한 번만 확인하고 멈춘다", async () => {
    const feed = new MessageFeed("r");
    list.mockResolvedValue(page([]));
    await feed.sync(9);
    await feed.sync(9);

    expect(list).toHaveBeenCalledTimes(2);
  });

  it("읽기에 실패하면 알리고, 다음 신호에서 빠진 것부터 읽는다", async () => {
    const feed = new MessageFeed("r");
    list.mockResolvedValueOnce(page([1]));
    await feed.sync(1);
    list.mockRejectedValueOnce(new Error("끊김"));
    await feed.sync(2);
    expect(feed.getState().error).not.toBeNull();

    list.mockResolvedValueOnce(page([2, 3]));
    await feed.sync(3);
    expect(seqs(feed)).toEqual([1, 2, 3]);
    expect(feed.getState().error).toBeNull();
  });
});
