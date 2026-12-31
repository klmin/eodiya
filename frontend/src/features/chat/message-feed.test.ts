import { beforeEach, describe, expect, it, vi } from "vitest";

import { listMessages, type MessagePage } from "@/lib/api/messages";

import { MessageFeed } from "./message-feed";

vi.mock("@/lib/api/messages", () => ({ listMessages: vi.fn() }));
const list = vi.mocked(listMessages);

const page = (
  seqs: number[],
  nextCursor: number | null = null,
  deleted: number[] = [],
  deletedMessageCount = deleted.length,
): MessagePage => ({
  messages: seqs.map((seq) => ({
    seq,
    senderId: "a",
    senderNickname: "민",
    blocked: false,
    deleted: deleted.includes(seq),
    text: deleted.includes(seq) ? "" : `${seq}`,
    photo: false,
    sentAt: "2026-12-30T00:00:00Z",
  })),
  nextCursor,
  deletedMessageCount,
});
const texts = (feed: MessageFeed) => feed.getState().messages.map((m) => m.text);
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

  it("지운 수가 늘면 읽어 둔 만큼 다시 읽어 비우고, 그대로면 읽지 않는다", async () => {
    const feed = new MessageFeed("r");
    list.mockResolvedValueOnce(page([3, 4], 3));
    await feed.sync(4, 0);
    list.mockResolvedValueOnce(page([1, 2]));
    await feed.loadOlder();
    list.mockReset();

    list
      .mockResolvedValueOnce(page([3, 4], 3, [], 1))
      .mockResolvedValueOnce(page([1, 2], null, [2]));
    await feed.sync(4, 1);
    await feed.sync(4, 1);

    expect(texts(feed)).toEqual(["1", "", "3", "4"]);
    expect(list.mock.calls.map(([, cursor]) => cursor)).toEqual([{ before: 5 }, { before: 3 }]);
  });

  it("답장이 가리키는 메시지를 지우면, 읽어 둔 것보다 앞에 있어도 비운다", async () => {
    const replyTo = { seq: 1, senderNickname: "민", text: "1", blocked: false, deleted: false };
    const reply = (deleted: boolean, count: number): MessagePage => {
      const read = page([3], 3, [], count);
      const original = { ...replyTo, text: deleted ? "" : "1", deleted };
      return { ...read, messages: read.messages.map((m) => ({ ...m, replyTo: original })) };
    };
    const feed = new MessageFeed("r");
    list.mockResolvedValueOnce(reply(false, 0));
    await feed.sync(3, 0);
    list.mockResolvedValueOnce(reply(true, 1));
    await feed.sync(3, 1);

    expect(texts(feed)).toEqual(["3"]);
    expect(feed.getState().messages[0]?.replyTo).toMatchObject({ text: "", deleted: true });
  });

  it("다시 읽는 사이에 붙은 지난 대화에서도 지운 것을 비운다", async () => {
    const feed = new MessageFeed("r");
    list.mockResolvedValueOnce(page([3, 4], 3));
    await feed.sync(4, 0);

    let respondOlder!: (page: MessagePage) => void;
    list.mockReturnValueOnce(new Promise((resolve) => (respondOlder = resolve)));
    const older = feed.loadOlder();
    list.mockResolvedValueOnce(page([3, 4], 3, [], 1));
    await feed.sync(4, 1);
    // 지우기 전에 읽힌 답이 늦게 왔다
    list.mockResolvedValueOnce(page([3, 4], 3, [], 1));
    list.mockResolvedValueOnce(page([1, 2], null, [1]));
    respondOlder(page([1, 2]));
    await older;

    await vi.waitFor(() => expect(texts(feed)).toEqual(["", "2", "3", "4"]));
  });

  it("지운 것을 다시 읽는 사이에 온 새 메시지도 이어 읽는다", async () => {
    const feed = new MessageFeed("r");
    list.mockResolvedValueOnce(page([1]));
    await feed.sync(1, 0);

    let respond!: (page: MessagePage) => void;
    list.mockReturnValueOnce(new Promise((resolve) => (respond = resolve)));
    list.mockResolvedValueOnce(page([2], null, [], 1));
    const syncing = feed.sync(1, 1);
    await feed.sync(2, 1);
    respond(page([1], null, [1]));
    await syncing;

    expect(texts(feed)).toEqual(["", "2"]);
  });

  it("지운 것을 읽다 실패하면 다음 신호에서 다시 읽는다", async () => {
    const feed = new MessageFeed("r");
    list.mockResolvedValueOnce(page([1]));
    await feed.sync(1, 0);
    list.mockRejectedValueOnce(new Error("끊김"));
    await feed.sync(1, 1);
    expect(feed.getState().error).not.toBeNull();

    list.mockResolvedValueOnce(page([1], null, [1]));
    await feed.sync(1, 1);
    expect(texts(feed)).toEqual([""]);
    expect(feed.getState().error).toBeNull();
  });
});
