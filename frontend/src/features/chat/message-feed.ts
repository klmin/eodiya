import { listMessages, type Message } from "@/lib/api/messages";

export type FeedState = {
  messages: Message[];
  loaded: boolean;
  /** 이 번호보다 앞의 대화가 더 있다 */
  olderCursor: number | null;
  error: unknown;
};

/**
 * 방의 대화를 번호(seq) 순서대로 이어 읽는다. 새 메시지 신호에는 번호만 있고 내용은 여기서 읽으므로,
 * 신호를 놓치거나 겹쳐 받아도 다음 신호에서 빠진 것부터 채워진다.
 */
export class MessageFeed {
  private state: FeedState = { messages: [], loaded: false, olderCursor: null, error: null };
  private listeners = new Set<() => void>();
  private readUpTo = 0;
  private target = 0;
  private syncing = false;
  private loadingOlder = false;

  constructor(private readonly roomId: string) {}

  subscribe = (listener: () => void) => {
    this.listeners.add(listener);
    return () => void this.listeners.delete(listener);
  };

  getState = () => this.state;

  /** latestSeq 까지 읽는다. 이미 읽었으면 아무것도 하지 않는다. */
  async sync(latestSeq = 0) {
    this.target = Math.max(this.target, latestSeq);
    if (this.syncing) return;
    this.syncing = true;
    try {
      while (!this.state.loaded || this.readUpTo < this.target) await this.readNext();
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
    } catch (error) {
      this.set({ error });
    } finally {
      this.loadingOlder = false;
    }
  }

  private async readNext() {
    const { target } = this;
    if (!this.state.loaded) {
      const { messages, nextCursor } = await listMessages(this.roomId);
      this.set({ messages, loaded: true, olderCursor: nextCursor ?? null, error: null });
      this.readUpTo = messages.at(-1)?.seq ?? 0;
      return;
    }
    const page = await listMessages(this.roomId, { after: this.readUpTo });
    this.set({ messages: [...this.state.messages, ...page.messages], error: null });
    // 들어오기 전의 메시지는 오지 않는다. 더 없다고 했으면 비어 있어도 target 까지 읽은 것이다
    this.readUpTo = page.nextCursor ?? Math.max(target, page.messages.at(-1)?.seq ?? 0);
  }

  private set(change: Partial<FeedState>) {
    this.state = { ...this.state, ...change };
    this.listeners.forEach((listener) => listener());
  }
}
