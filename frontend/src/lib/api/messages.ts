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

export function sendMessage(roomId: string, text: string): Promise<Message> {
  return request<Message>(messagesPath(roomId), { method: "POST", body: JSON.stringify({ text }) });
}
