import { listBlocked } from "@/lib/api/blocks";
import { getMe, getRecord } from "@/lib/api/members";
import { listSentMessages } from "@/lib/api/messages";
import { getReadReceipts, listRooms } from "@/lib/api/rooms";

/** 서버에 있는 내 정보를 사람이 읽을 수 있는 JSON 으로 모은다. 다른 사람이 쓴 것은 넣지 않는다. */
export async function collectMyData(): Promise<string> {
  const [me, record, readReceipts, rooms, blocked, messages] = await Promise.all([
    getMe(),
    getRecord(),
    getReadReceipts(),
    readAll(listRooms, (page) => page.rooms),
    readAll(listBlocked, (page) => page.members),
    readAll(listSentMessages, (page) => page.messages),
  ]);
  const roomNames = new Map(rooms.map(({ id, name }) => [id, name]));
  return JSON.stringify(
    {
      "내려받은 때": new Date().toISOString(),
      계정: {
        닉네임: me?.nickname,
        "회원 번호": me?.id,
        "로그인 서버의 계정 번호": record.account,
        "가입한 때": record.joinedAt,
        "읽음 표시": readReceipts,
        "약관 동의": record.agreements.map(({ version, agreedAt }) => ({
          판: version,
          "동의한 때": agreedAt,
        })),
      },
      "들어가 있는 방": rooms.map(({ id, name, muted }) => ({
        "방 번호": id,
        이름: name,
        "알림 끔": muted,
      })),
      "차단한 사람": blocked.map(({ nickname }) => nickname),
      "보낸 메시지": messages.map(({ roomId, text, photo, sentAt }) => ({
        방: roomNames.get(roomId) ?? "나간 방",
        "방 번호": roomId,
        "보낸 때": sentAt,
        사진: photo || undefined,
        내용: text,
      })),
    },
    null,
    2,
  );
}

async function readAll<Page extends { nextCursor?: string | null }, Item>(
  read: (cursor: string | null) => Promise<Page>,
  itemsOf: (page: Page) => Item[],
): Promise<Item[]> {
  const items: Item[] = [];
  let cursor: string | null = null;
  do {
    const page: Page = await read(cursor);
    items.push(...itemsOf(page));
    cursor = page.nextCursor ?? null;
  } while (cursor !== null);
  return items;
}
