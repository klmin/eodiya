import { request } from "./client";
import { isRoomId } from "./rooms";
import type { components } from "./schema/room";

export type Message = components["schemas"]["MessageResponse"];
export type MessagePage = components["schemas"]["MessageListResponse"];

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

export function deleteMessage(roomId: string, seq: number): Promise<void> {
  return request<void>(`${messagesPath(roomId)}/${seq}`, { method: "DELETE" });
}

export function markRead(roomId: string, seq: number): Promise<void> {
  return request<void>(`${messagesPath(roomId)}/read`, {
    method: "PUT",
    body: JSON.stringify({ seq }),
  });
}

export function sendMessage(roomId: string, text: string, replyToSeq?: number): Promise<Message> {
  return request<Message>(messagesPath(roomId), {
    method: "POST",
    body: JSON.stringify({ text, replyToSeq }),
  });
}

/** photo 는 shrinkPhoto 로 줄인 JPEG. 느린 회선에서도 올라가게 오래 기다린다. */
export function sendPhoto(roomId: string, photo: Blob): Promise<Message> {
  if (!isRoomId(roomId)) throw new Error("invalid room id");
  return request<Message>(
    `/api/rooms/${roomId}/photos`,
    { method: "POST", body: photo, headers: { "Content-Type": "image/jpeg" } },
    60_000,
  );
}

export function photoUrl(roomId: string, seq: number): string {
  return `${messagesPath(roomId)}/${seq}/photo`;
}
