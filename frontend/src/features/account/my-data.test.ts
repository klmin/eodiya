import { afterEach, expect, it, vi } from "vitest";

import { collectMyData } from "./my-data";

const ROOM = "0199f0a0-0000-7000-8000-000000000001";
const LEFT = "0199f0a0-0000-7000-8000-000000000002";

afterEach(() => vi.unstubAllGlobals());

it("끝까지 읽어 한 파일로 모으고, 나간 방은 이름을 적지 않는다", async () => {
  const sent = (roomId: string, text: string) => ({
    roomId,
    text,
    photo: false,
    sentAt: "2027-01-01T00:00:00Z",
  });
  const bodies: Record<string, object> = {
    "/api/me": { id: "me", nickname: "민" },
    "/api/me/record": { account: "a-1", joinedAt: "2026-12-31T00:00:00Z", agreements: [] },
    "/api/me/read-receipts": { enabled: true },
    "/api/rooms": { rooms: [{ id: ROOM, name: "가족", muted: false }], nextCursor: null },
    "/api/me/blocks": { members: [{ memberId: "x", nickname: "남" }], nextCursor: null },
    "/api/me/messages": { messages: [sent(LEFT, "하나")], nextCursor: "c1" },
    "/api/me/messages?cursor=c1": { messages: [sent(ROOM, "둘")], nextCursor: null },
  };
  vi.stubGlobal("fetch", (url: string) => Promise.resolve(Response.json(bodies[url])));

  const data = JSON.parse(await collectMyData());

  expect(data["계정"]).toMatchObject({ 닉네임: "민", "로그인 서버의 계정 번호": "a-1" });
  expect(data["차단한 사람"]).toEqual(["남"]);
  expect(data["보낸 메시지"]).toMatchObject([
    { 방: "나간 방", 내용: "하나" },
    { 방: "가족", 내용: "둘" },
  ]);
});
