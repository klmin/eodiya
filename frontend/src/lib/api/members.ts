import { ApiError, request } from "./client";
import type { components } from "./schema";

export type Me = components["schemas"]["MemberResponse"];
export type SignUpInput = components["schemas"]["SignUpRequest"];
export type LoginInput = components["schemas"]["LoginRequest"];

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

export function signUp(input: SignUpInput): Promise<Me> {
  return request<Me>("/api/members", { method: "POST", body: JSON.stringify(input) });
}

export function login(input: LoginInput): Promise<Me> {
  return request<Me>("/api/session", { method: "POST", body: JSON.stringify(input) });
}

export function logout(): Promise<void> {
  return request<void>("/api/session", { method: "DELETE" });
}
