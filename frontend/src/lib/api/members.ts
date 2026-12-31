import { ApiError, request } from "./client";
import type { components } from "./schema/member";

export type Me = components["schemas"]["MemberResponse"];
export type SignUpInput = components["schemas"]["SignUpRequest"];
export type ResetPasswordInput = components["schemas"]["ResetPasswordRequest"];
export type ChangePasswordInput = components["schemas"]["ChangePasswordRequest"];
export type EmailCodePurpose = components["schemas"]["EmailCodeRequest"]["purpose"];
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

/** 가입했는지와 상관없이 성공한다. 안내는 메일로 간다. */
export function requestEmailCode(email: string, purpose: EmailCodePurpose): Promise<void> {
  return request<void>("/api/email-codes", {
    method: "POST",
    body: JSON.stringify({ email, purpose }),
  });
}

export function resetPassword(input: ResetPasswordInput): Promise<void> {
  return request<void>("/api/password-resets", { method: "POST", body: JSON.stringify(input) });
}

export function login(input: LoginInput): Promise<Me> {
  return request<Me>("/api/session", { method: "POST", body: JSON.stringify(input) });
}

export function rename(nickname: string): Promise<Me> {
  return request<Me>("/api/me/nickname", { method: "PUT", body: JSON.stringify({ nickname }) });
}

/** 지금 기기만 남기고 모두 로그아웃된다. */
export function changePassword(input: ChangePasswordInput): Promise<void> {
  return request<void>("/api/me/password", { method: "PUT", body: JSON.stringify(input) });
}

export function logoutOthers(): Promise<void> {
  return request<void>("/api/me/other-sessions", { method: "DELETE" });
}

export function withdraw(password: string): Promise<void> {
  return request<void>("/api/me/withdrawal", {
    method: "POST",
    body: JSON.stringify({ password }),
  });
}

export function logout(): Promise<void> {
  return request<void>("/api/session", { method: "DELETE" });
}
