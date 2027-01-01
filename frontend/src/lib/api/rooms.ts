import { request } from "./client";
import type { components } from "./schema/room";

export type Room = components["schemas"]["RoomResponse"];
export type RoomPage = components["schemas"]["RoomListResponse"];
export type Appointment = components["schemas"]["AppointmentResponse"];
export type Poll = components["schemas"]["PollResponse"];
export type Invitation = components["schemas"]["InvitationResponse"];

export const roomKeys = {
  all: ["rooms"] as const,
  list: ["rooms", "list"] as const,
  detail: (id: string) => ["rooms", "detail", id] as const,
  appointment: (id: string) => ["rooms", "appointment", id] as const,
  poll: (id: string) => ["rooms", "poll", id] as const,
  readReceipts: ["read-receipts"] as const,
  invitation: (code: string) => ["rooms", "invitation", code] as const,
};

// id 와 초대 코드는 주소창에서 오므로 형태를 확인한 뒤에만 경로에 넣는다
export function isRoomId(value: unknown): value is string {
  return typeof value === "string" && /^[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}$/i.test(value);
}

export function isInviteCode(value: unknown): value is string {
  return typeof value === "string" && /^[A-Za-z0-9_-]{22}$/.test(value);
}

function roomPath(id: string): string {
  if (!isRoomId(id)) throw new Error("invalid room id");
  return `/api/rooms/${id}`;
}

function invitationPath(code: string): string {
  if (!isInviteCode(code)) throw new Error("invalid invite code");
  return `/api/invitations/${code}`;
}

export function listRooms(cursor: string | null, signal?: AbortSignal): Promise<RoomPage> {
  const query = cursor ? `?${new URLSearchParams({ cursor })}` : "";
  return request<RoomPage>(`/api/rooms${query}`, { signal });
}

export function getRoom(id: string, signal?: AbortSignal): Promise<Room> {
  return request<Room>(roomPath(id), { signal });
}

export function openRoom(name: string): Promise<Room> {
  return request<Room>("/api/rooms", { method: "POST", body: JSON.stringify({ name }) });
}

export function renameRoom(id: string, name: string): Promise<Room> {
  return request<Room>(roomPath(id), { method: "PATCH", body: JSON.stringify({ name }) });
}

export type Reminder = Room["reminder"];

export function setReminder(id: string, reminder: Reminder): Promise<void> {
  return request<void>(`${roomPath(id)}/reminder`, {
    method: "PUT",
    body: JSON.stringify({ reminder }),
  });
}

export function setRoomMuted(id: string, muted: boolean): Promise<void> {
  return request<void>(`${roomPath(id)}/notifications`, {
    method: "PUT",
    body: JSON.stringify({ muted }),
  });
}

export async function getAppointment(
  id: string,
  signal?: AbortSignal,
): Promise<Appointment | null> {
  type Body = components["schemas"]["RoomAppointmentResponse"];
  return (await request<Body>(`${roomPath(id)}/appointment`, { signal })).appointment ?? null;
}

export async function getReadReceipts(signal?: AbortSignal): Promise<boolean> {
  type Body = components["schemas"]["ReadReceiptsResponse"];
  return (await request<Body>("/api/me/read-receipts", { signal })).enabled;
}

export function setReadReceipts(enabled: boolean): Promise<void> {
  return request<void>("/api/me/read-receipts", {
    method: "PUT",
    body: JSON.stringify({ enabled }),
  });
}

/** null 이면 취소한다. */
export function saveAppointment(
  id: string,
  appointment: Pick<Appointment, "place" | "startsAt" | "repeat" | "until"> | null,
): Promise<void> {
  const { timeZone } = Intl.DateTimeFormat().resolvedOptions();
  return request<void>(
    `${roomPath(id)}/appointment`,
    appointment
      ? { method: "PUT", body: JSON.stringify({ ...appointment, timeZone }) }
      : { method: "DELETE" },
  );
}

/** 열면 기기의 캘린더가 받는 파일(.ics). */
export function calendarUrl(id: string): string {
  return `${roomPath(id)}/appointment/calendar.ics`;
}

/** 되풀이하는 약속의 이번 것만 건너뛴다. 그사이 바뀌었으면 409 로 실패한다. */
export function skipAppointment(id: string, { startsAt }: Appointment): Promise<void> {
  return request<void>(`${roomPath(id)}/appointment/skip`, {
    method: "POST",
    body: JSON.stringify({ startsAt }),
  });
}

/** 되풀이하는 약속의 이번 것만 시각을 옮긴다. 그사이 바뀌었으면 409 로 실패한다. */
export function moveAppointment(id: string, { startsAt }: Appointment, to: Date): Promise<void> {
  return request<void>(`${roomPath(id)}/appointment/move`, {
    method: "POST",
    body: JSON.stringify({ startsAt, to: to.toISOString() }),
  });
}

/** 보고 있는 약속에 답한다. 그사이 바뀌었으면 409 로 실패한다. */
export function answerAppointment(
  id: string,
  { place, startsAt }: Appointment,
  going: boolean,
): Promise<void> {
  return request<void>(`${roomPath(id)}/appointment/answer`, {
    method: "PUT",
    body: JSON.stringify({ place, startsAt, going }),
  });
}

export async function getPoll(id: string, signal?: AbortSignal): Promise<Poll | null> {
  type Body = components["schemas"]["RoomPollResponse"];
  return (await request<Body>(`${roomPath(id)}/poll`, { signal })).poll ?? null;
}

export function openPoll(
  id: string,
  poll: components["schemas"]["OpenPollRequest"],
): Promise<void> {
  return request<void>(`${roomPath(id)}/poll`, { method: "POST", body: JSON.stringify(poll) });
}

/** 앞서 고른 것을 모두 바꾼다. choices 는 고른 것의 자리다. 그사이 마쳤으면 409 로 실패한다. */
export function vote(id: string, pollId: string, choices: number[]): Promise<void> {
  return request<void>(`${roomPath(id)}/poll/${pollId}/vote`, {
    method: "PUT",
    body: JSON.stringify({ choices }),
  });
}

/** 마치고 결과를 방에 남긴다. */
export function closePoll(id: string, pollId: string): Promise<void> {
  return request<void>(`${roomPath(id)}/poll/${pollId}`, { method: "DELETE" });
}

export function deleteRoom(id: string): Promise<void> {
  return request<void>(roomPath(id), { method: "DELETE" });
}

export function leaveRoom(id: string): Promise<void> {
  return request<void>(`${roomPath(id)}/participants/me`, { method: "DELETE" });
}

export function handOverRoom(id: string, memberId: string): Promise<Room> {
  return request<Room>(`${roomPath(id)}/owner`, {
    method: "PUT",
    body: JSON.stringify({ memberId }),
  });
}

export function removeParticipant(id: string, memberId: string): Promise<Room> {
  if (!isRoomId(memberId)) throw new Error("invalid member id");
  return request<Room>(`${roomPath(id)}/participants/${memberId}`, { method: "DELETE" });
}

export function renewInviteCode(id: string): Promise<Room> {
  return request<Room>(`${roomPath(id)}/invite-code`, { method: "POST" });
}

export function getInvitation(code: string, signal?: AbortSignal): Promise<Invitation> {
  return request<Invitation>(invitationPath(code), { signal });
}

export function joinRoom(code: string): Promise<Room> {
  return request<Room>(`${invitationPath(code)}/participants`, { method: "POST" });
}
