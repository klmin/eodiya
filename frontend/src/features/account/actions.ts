import { errorMessage } from "@/lib/api/client";
import { changePassword, type Me, rename, withdraw } from "@/lib/api/members";

export type NicknameState = { me?: Me; error?: string; nickname?: string };

export async function submitNickname(formData: FormData): Promise<NicknameState> {
  const nickname = String(formData.get("nickname") ?? "").trim();
  try {
    return { me: await rename(nickname) };
  } catch (e) {
    return { error: errorMessage(e), nickname };
  }
}

export type PasswordState = { done?: boolean; error?: string };

export async function submitPassword(formData: FormData): Promise<PasswordState> {
  try {
    await changePassword({
      currentPassword: String(formData.get("currentPassword") ?? ""),
      newPassword: String(formData.get("newPassword") ?? ""),
    });
    return { done: true };
  } catch (e) {
    return { error: errorMessage(e) };
  }
}

export type WithdrawState = { done?: boolean; error?: string };

export async function submitWithdraw(formData: FormData): Promise<WithdrawState> {
  try {
    await withdraw(String(formData.get("password") ?? ""));
    return { done: true };
  } catch (e) {
    return { error: errorMessage(e) };
  }
}
