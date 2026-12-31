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
    edited: false,
    reactions: [],
    sentAt: "2026-12-30T00:00:00Z",
  })),
  nextCursor,
  deletedMessageCount,
  reactionChangeCount: 0,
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
    await feed.sync(4);
    list.mockResolvedValueOnce(page([1, 2]));
    await feed.loadOlder();
    list.mockReset();

    list
      .mockResolvedValueOnce(page([3, 4], 3, [], 1))
      .mockResolvedValueOnce(page([1, 2], null, [2]));
    await feed.sync(4, { deletedMessageCount: 1 });
    await feed.sync(4, { deletedMessageCount: 1 });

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
    await feed.sync(3);
    list.mockResolvedValueOnce(reply(true, 1));
    await feed.sync(3, { deletedMessageCount: 1 });

    expect(texts(feed)).toEqual(["3"]);
    expect(feed.getState().messages[0]?.replyTo).toMatchObject({ text: "", deleted: true });
  });

  it("다시 읽는 사이에 붙은 지난 대화에서도 지운 것을 비운다", async () => {
    const feed = new MessageFeed("r");
    list.mockResolvedValueOnce(page([3, 4], 3));
    await feed.sync(4);

    let respondOlder!: (page: MessagePage) => void;
    list.mockReturnValueOnce(new Promise((resolve) => (respondOlder = resolve)));
    const older = feed.loadOlder();
    list.mockResolvedValueOnce(page([3, 4], 3, [], 1));
    await feed.sync(4, { deletedMessageCount: 1 });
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
    await feed.sync(1);

    let respond!: (page: MessagePage) => void;
    list.mockReturnValueOnce(new Promise((resolve) => (respond = resolve)));
    list.mockResolvedValueOnce(page([2], null, [], 1));
    const syncing = feed.sync(1, { deletedMessageCount: 1 });
    await feed.sync(2, { deletedMessageCount: 1 });
    respond(page([1], null, [1]));
    await syncing;

    expect(texts(feed)).toEqual(["", "2"]);
  });

  it("반응이 바뀌면 다시 읽어 바꾸되, 늦게 온 답이 지운 내용을 되살리지는 않는다", async () => {
    const feed = new MessageFeed("r");
    const first = page([1, 2]);
    list.mockResolvedValueOnce(first);
    await feed.sync(2);

    let respond!: (page: MessagePage) => void;
    list.mockReturnValueOnce(new Promise((resolve) => (respond = resolve)));
    const syncing = feed.sync(2, { reactionChangeCount: 1 });
    feed.erase(1);
    const reactions = [{ reaction: "OK" as const, nicknames: ["민"], mine: false }];
    respond({ ...first, messages: first.messages.map((m) => ({ ...m, reactions })) });
    await syncing;

    expect(texts(feed)).toEqual(["", "2"]);
    expect(feed.getState().messages.map((m) => m.reactions)).toEqual([[], reactions]);
  });

  it("신호에 반응 수가 없어도 지운 것을 알아챈다", async () => {
    const feed = new MessageFeed("r");
    list.mockResolvedValueOnce({ ...page([1]), reactionChangeCount: 5 });
    await feed.sync(1);
    list.mockResolvedValueOnce(page([1], null, [1]));
    await feed.sync(1, { deletedMessageCount: 1 });
    expect(texts(feed)).toEqual([""]);
  });

  it("내가 바꾼 답을 바로 보이되, 그사이 다시 읽은 것을 덮지 않는다", async () => {
    const feed = new MessageFeed("r");
    list.mockResolvedValueOnce(page([1]));
    await feed.sync(1);
    const mine = { ...page([1]).messages[0]!, text: "내 답" };
    await feed.show(Promise.resolve(mine));
    expect(texts(feed)).toEqual(["내 답"]);

    let respond!: (message: typeof mine) => void;
    const showing = feed.show(new Promise((resolve) => (respond = resolve)));
    list.mockResolvedValueOnce(page([1]));
    await feed.sync(1, { reactionChangeCount: 2 });
    respond(mine);
    await showing;
    expect(texts(feed)).toEqual(["1"]);
  });

  it("지운 것을 읽다 실패하면 다음 신호에서 다시 읽는다", async () => {
    const feed = new MessageFeed("r");
    list.mockResolvedValueOnce(page([1]));
    await feed.sync(1);
    list.mockRejectedValueOnce(new Error("끊김"));
    await feed.sync(1, { deletedMessageCount: 1 });
    expect(feed.getState().error).not.toBeNull();

    list.mockResolvedValueOnce(page([1], null, [1]));
    await feed.sync(1, { deletedMessageCount: 1 });
    expect(texts(feed)).toEqual([""]);
    expect(feed.getState().error).toBeNull();
  });
});

describe("가운데에서 읽기 시작한 MessageFeed", () => {
  const range = (from: number, to: number) =>
    Array.from({ length: to - from + 1 }, (_, i) => from + i);

  it("앞뒤만 읽고, 뒤는 달라고 할 때만 이어 읽다가 끝에 닿으면 새 메시지를 따라간다", async () => {
    const feed = new MessageFeed("r", 100);
    list.mockResolvedValueOnce(page(range(71, 120), 71));
    await feed.sync(200);
    await feed.sync(201);
    expect(list.mock.calls.map(([, cursor]) => cursor)).toEqual([{ before: 121 }]);
    expect(feed.getState()).toMatchObject({ olderCursor: 71, hasNewer: true });

    list.mockResolvedValueOnce(page(range(121, 170), 170));
    await feed.loadNewer();
    expect(list).toHaveBeenLastCalledWith("r", { after: 120 });
    expect(feed.getState().hasNewer).toBe(true);
    expect(list).toHaveBeenCalledTimes(2);

    list.mockResolvedValueOnce(page(range(171, 201)));
    await feed.loadNewer();
    expect(feed.getState().hasNewer).toBe(false);
    list.mockResolvedValueOnce(page([202]));
    await feed.sync(202);
    expect(seqs(feed)).toEqual(range(71, 202));
  });

  it("마지막 대화까지 읽혔으면 바로 새 메시지를 따라간다", async () => {
    const feed = new MessageFeed("r", 5);
    list.mockResolvedValueOnce(page(range(1, 8)));
    await feed.sync(8);
    expect(feed.getState().hasNewer).toBe(false);
    list.mockResolvedValueOnce(page([9]));
    await feed.sync(9);
    expect(seqs(feed)).toEqual(range(1, 9));
  });

  it("뒤를 읽다 실패하면 다시 불러올 때 마저 읽는다", async () => {
    const feed = new MessageFeed("r", 1);
    list.mockResolvedValueOnce(page(range(1, 21)));
    await feed.sync(30);
    list.mockRejectedValueOnce(new Error("끊김"));
    await feed.loadNewer();
    expect(feed.getState().error).not.toBeNull();

    list.mockResolvedValueOnce(page(range(22, 30)));
    await feed.retry();
    expect(seqs(feed)).toEqual(range(1, 30));
  });

  it("지운 것은 읽어 둔 범위에서만 다시 읽어 비운다", async () => {
    const feed = new MessageFeed("r", 100);
    list.mockResolvedValueOnce(page(range(71, 120), 71));
    await feed.sync(200);
    list.mockResolvedValueOnce(page(range(71, 120), 71, [100]));
    await feed.sync(200, { deletedMessageCount: 1 });

    expect(list).toHaveBeenLastCalledWith("r", { before: 121 });
    expect(list).toHaveBeenCalledTimes(2);
    expect(feed.getState().messages.find((m) => m.seq === 100)?.deleted).toBe(true);
  });
});
