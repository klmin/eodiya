import { request } from "./client";
import { isRoomId } from "./rooms";
import type { components } from "./schema/room";

export type Message = components["schemas"]["MessageResponse"];
export type MessagePage = components["schemas"]["MessageListResponse"];
export type Reaction = components["schemas"]["ReactionResponse"];
export type ReactionType = Reaction["reaction"];

function messagesPath(roomId: string): string {
  if (!isRoomId(roomId)) throw new Error("invalid room id");
  return `/api/rooms/${roomId}/messages`;
}

export function listMessages(
  roomId: string,
  cursor: { before?: number; after?: number } = {},
): Promise<MessagePage> {
  const query = Object.entries(cursor).map(([key, seq]) => `${key}=${seq}`);
  return request<MessagePage>([messagesPath(roomId), ...query].join("?"));
}

/** 최근 것부터 찾는다. 찾는 말이 주소에 남지 않게 본문으로 보낸다. */
export function searchMessages(
  roomId: string,
  text: string,
  before: number | null,
  signal?: AbortSignal,
): Promise<MessagePage> {
  return request<MessagePage>(`${messagesPath(roomId)}/search`, {
    method: "POST",
    body: JSON.stringify({ text, before }),
    signal,
  });
}

/** 방의 사진을 최근 것부터. */
export function listPhotos(
  roomId: string,
  before: number | null,
  signal?: AbortSignal,
): Promise<MessagePage> {
  if (!isRoomId(roomId)) throw new Error("invalid room id");
  const query = before === null ? "" : `?${new URLSearchParams({ before: String(before) })}`;
  return request<MessagePage>(`/api/rooms/${roomId}/photos${query}`, { signal });
}

/** 내가 보낸 지 얼마 되지 않은 글만. 고친 메시지를 돌려받는다. 늦었으면 409 로 실패한다. */
export function editMessage(roomId: string, seq: number, text: string): Promise<Message> {
  return request<Message>(`${messagesPath(roomId)}/${seq}`, {
    method: "PUT",
    body: JSON.stringify({ text }),
  });
}

export function deleteMessage(roomId: string, seq: number): Promise<void> {
  return request<void>(`${messagesPath(roomId)}/${seq}`, { method: "DELETE" });
}

/** 메시지마다 하나다. null 이면 거둔다. 바뀐 메시지를 돌려받는다. */
export function setReaction(
  roomId: string,
  seq: number,
  reaction: ReactionType | null,
): Promise<Message> {
  return request<Message>(
    `${messagesPath(roomId)}/${seq}/reaction`,
    reaction ? { method: "PUT", body: JSON.stringify({ reaction }) } : { method: "DELETE" },
  );
}

/** 없거나 나에게 보이지 않는 메시지면 null. */
export async function getNotice(roomId: string, signal?: AbortSignal): Promise<Message | null> {
  if (!isRoomId(roomId)) throw new Error("invalid room id");
  type Body = components["schemas"]["RoomNoticeResponse"];
  return (await request<Body>(`/api/rooms/${roomId}/notice`, { signal })).notice ?? null;
}

export function setNotice(roomId: string, seq: number, pinned: boolean): Promise<void> {
  return request<void>(`${messagesPath(roomId)}/${seq}/notice`, {
    method: pinned ? "PUT" : "DELETE",
  });
}

export function markRead(roomId: string, seq: number): Promise<void> {
  return request<void>(`${messagesPath(roomId)}/read`, {
    method: "PUT",
    body: JSON.stringify({ seq }),
  });
}

/** 응답을 받지 못해 다시 보낼 때는 같은 requestId 를 준다. 앞의 것이 저장됐으면 그것을 돌려받는다. */
export function sendMessage(
  roomId: string,
  message: { text: string; replyToSeq?: number; requestId: string },
): Promise<Message> {
  return request<Message>(messagesPath(roomId), {
    method: "POST",
    body: JSON.stringify(message),
  });
}

/** photo 는 shrinkPhoto 로 줄인 JPEG. 느린 회선에서도 올라가게 오래 기다린다. requestId 는 sendMessage 와 같다. */
export function sendPhoto(roomId: string, photo: Blob, requestId: string): Promise<Message> {
  if (!isRoomId(roomId)) throw new Error("invalid room id");
  return request<Message>(
    `/api/rooms/${roomId}/photos?${new URLSearchParams({ requestId })}`,
    { method: "POST", body: photo, headers: { "Content-Type": "image/jpeg" } },
    60_000,
  );
}

export function photoUrl(roomId: string, seq: number): string {
  return `${messagesPath(roomId)}/${seq}/photo`;
}

/** 나간 방의 것까지, 내가 보낸 것을 오래된 것부터. */
export function listSentMessages(
  cursor: string | null,
): Promise<components["schemas"]["SentMessageListResponse"]> {
  const query = cursor ? `?${new URLSearchParams({ cursor })}` : "";
  return request(`/api/me/messages${query}`);
}
