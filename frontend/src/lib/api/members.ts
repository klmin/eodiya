import { ApiError, request } from "./client";
import type { components } from "./schema/member";

export type Me = components["schemas"]["MemberResponse"];
/** 로그인이나 로그아웃을 마치러 갈 로그인 서버의 주소. */
export type NextPage = components["schemas"]["NextPageResponse"];

export const meKey = ["me"] as const;

/** 로그인하지 않았으면 null. 로그인 전은 오류가 아니라 정상 상태라 throw 하지 않는다. */
export async function getMe(signal?: AbortSignal): Promise<Me | null> {
  try {
    return await request<Me>("/api/me", { signal });
  } catch (e) {
    if (e instanceof ApiError && e.status === 401) return null;
    throw e;
  }
}

export function startLogin(): Promise<NextPage> {
  return request<NextPage>("/api/session", { method: "POST" });
}

export function rename(nickname: string): Promise<Me> {
  return request<Me>("/api/me/nickname", { method: "PUT", body: JSON.stringify({ nickname }) });
}

export function getRecord(): Promise<components["schemas"]["AccountRecordResponse"]> {
  return request("/api/me/record");
}

/** version 은 화면이 보여 준 약관의 판. */
export function agreeToTerms(version: string): Promise<void> {
  return request<void>("/api/me/terms-agreement", {
    method: "PUT",
    body: JSON.stringify({ version }),
  });
}

/** 지금 기기만 남기고 모두 로그아웃된다. */
export function logoutOthers(): Promise<void> {
  return request<void>("/api/me/other-sessions", { method: "DELETE" });
}

export function withdraw(): Promise<void> {
  return request<void>("/api/me/withdrawal", { method: "POST" });
}

export function logout(): Promise<NextPage> {
  return request<NextPage>("/api/session", { method: "DELETE" });
}
