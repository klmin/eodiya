import { listMessages, type Message, type MessagePage } from "@/lib/api/messages";

/** 가운데에서 읽기 시작할 때 그 뒤로 같이 읽는 수. 나머지는 앞의 것이다 */
const NEWER_COUNT = 20;

export type FeedState = {
  messages: Message[];
  loaded: boolean;
  /** 이 번호보다 앞의 대화가 더 있다 */
  olderCursor: number | null;
  /** 읽어 둔 것보다 뒤의 대화가 더 있을 수 있다. loadNewer 로만 이어 읽는다 */
  hasNewer: boolean;
  error: unknown;
};

/**
 * 방의 대화를 번호(seq) 순서대로 이어 읽는다. 새 메시지 신호에는 번호만 있고 내용은 여기서 읽으므로,
 * 신호를 놓치거나 겹쳐 받아도 다음 신호에서 빠진 것부터 채워진다.
 * 지운 메시지는 번호가 그대로라, 방에서 지운 수가 읽어 둔 것보다 크면 읽어 둔 만큼 다시 읽는다.
 *
 * middleSeq 를 주면 최근이 아니라 그 메시지의 앞뒤부터 읽는다. 사이에 있는 대화는 읽지 않고,
 * 뒤를 끝까지 이어 읽은 다음부터 새 메시지를 따라간다.
 */
export class MessageFeed {
  private state: FeedState = {
    messages: [],
    loaded: false,
    olderCursor: null,
    hasNewer: false,
    error: null,
  };
  private listeners = new Set<() => void>();
  private readUpTo = 0;
  private target = 0;
  /** 읽어 둔 대화가 모두 반영한, 방에서 지운 메시지의 수 */
  private deletedSeen = 0;
  private deletedTarget = 0;
  private newerWanted = false;
  private syncing = false;
  private loadingOlder = false;

  constructor(
    private readonly roomId: string,
    private readonly middleSeq?: number,
  ) {}

  subscribe = (listener: () => void) => {
    this.listeners.add(listener);
    return () => void this.listeners.delete(listener);
  };

  getState = () => this.state;

  /** latestSeq 까지, 그리고 deletedCount 번째 지운 것까지 읽는다. 이미 읽었으면 아무것도 하지 않는다. */
  async sync(latestSeq = 0, deletedCount = 0) {
    this.target = Math.max(this.target, latestSeq);
    this.deletedTarget = Math.max(this.deletedTarget, deletedCount);
    if (this.syncing) return;
    this.syncing = true;
    try {
      // 하나를 읽는 사이에 다른 신호가 올 수 있어, 둘 다 따라잡을 때까지 돈다
      while (true) {
        if (!this.state.loaded) await this.readFirst();
        else if (this.state.hasNewer ? this.newerWanted : this.readUpTo < this.target)
          await this.readNext();
        else if (this.deletedSeen < this.deletedTarget) await this.readDeleted();
        else break;
      }
    } catch (error) {
      this.set({ error });
    } finally {
      this.syncing = false;
    }
  }

  /** 오류를 지우고, 덜 읽은 새 메시지가 있으면 마저 읽는다. 지난 대화는 버튼이 남아 있어 다시 누르면 된다. */
  retry() {
    this.set({ error: null });
    return this.sync();
  }

  /** 내가 지운 것은 신호를 기다리지 않고 바로 비운다. */
  erase(seq: number) {
    this.eraseAll(new Set([seq]));
  }

  /** 뒤를 한 번 더 이어 읽는다. */
  loadNewer() {
    this.newerWanted = true;
    return this.sync();
  }

  async loadOlder() {
    const before = this.state.olderCursor;
    if (before === null || this.loadingOlder) return;
    this.loadingOlder = true;
    try {
      const page = await listMessages(this.roomId, { before });
      this.set({
        messages: [...page.messages, ...this.state.messages],
        olderCursor: page.nextCursor ?? null,
        error: null,
      });
      this.deletedSeen = Math.min(this.deletedSeen, page.deletedMessageCount);
      // 이 답이 오는 사이에 지운 것이 있으면 마저 읽는다
      void this.sync();
    } catch (error) {
      this.set({ error });
    } finally {
      this.loadingOlder = false;
    }
  }

  private async readFirst() {
    const { middleSeq } = this;
    const before = middleSeq === undefined ? undefined : middleSeq + NEWER_COUNT + 1;
    const page = await (before === undefined
      ? listMessages(this.roomId)
      : listMessages(this.roomId, { before }));
    this.deletedSeen = page.deletedMessageCount;
    this.readUpTo = page.messages.at(-1)?.seq ?? 0;
    this.set({
      messages: page.messages,
      loaded: true,
      olderCursor: page.nextCursor ?? null,
      // 번호는 빠짐없이 이어지므로, 읽은 범위의 끝까지 차 있지 않으면 그것이 마지막이다
      hasNewer: before !== undefined && this.readUpTo === before - 1,
      error: null,
    });
  }

  private async readNext() {
    const { target } = this;
    const { hasNewer } = this.state;
    const page = await listMessages(this.roomId, { after: this.readUpTo });
    this.newerWanted = false;
    // 들어오기 전의 메시지는 오지 않는다. 더 없다고 했으면 비어 있어도 target 까지 읽은 것이다
    this.readUpTo = page.nextCursor ?? Math.max(target, page.messages.at(-1)?.seq ?? 0);
    this.set({
      messages: [...this.state.messages, ...page.messages],
      hasNewer: hasNewer && typeof page.nextCursor === "number",
      error: null,
    });
  }

  /** 읽어 둔 가장 앞의 메시지까지 거슬러 읽어 지운 것을 비운다. 읽는 사이에 앞에 붙은 지난 대화도 포함한다. */
  private async readDeleted() {
    const target = this.deletedTarget;
    const deleted = new Set<number>();
    let before: number | null = (this.state.messages.at(-1)?.seq ?? 0) + 1;
    while (before !== null && before > (this.state.messages[0]?.seq ?? before)) {
      const page: MessagePage = await listMessages(this.roomId, { before });
      // 답장의 원래 메시지는 읽어 둔 것보다 앞에 있을 수 있어 따로 본다
      for (const { seq, deleted: gone, replyTo } of page.messages) {
        if (gone) deleted.add(seq);
        if (replyTo?.deleted) deleted.add(replyTo.seq);
      }
      before = page.nextCursor ?? null;
    }
    this.eraseAll(deleted);
    this.set({ error: null });
    this.deletedSeen = target;
  }

  private eraseAll(seqs: Set<number>) {
    this.set({
      messages: this.state.messages.map((m) => {
        if (seqs.has(m.seq))
          return { ...m, text: "", photo: false, deleted: true, replyTo: undefined };
        if (m.replyTo && seqs.has(m.replyTo.seq))
          return { ...m, replyTo: { ...m.replyTo, text: "", deleted: true } };
        return m;
      }),
    });
  }

  private set(change: Partial<FeedState>) {
    this.state = { ...this.state, ...change };
    this.listeners.forEach((listener) => listener());
  }
}
