import { errorMessage } from "@/lib/api/client";
import { type Me, rename } from "@/lib/api/members";

export type NicknameState = { me?: Me; error?: string; nickname?: string };

export async function submitNickname(formData: FormData): Promise<NicknameState> {
  const nickname = String(formData.get("nickname") ?? "").trim();
  try {
    return { me: await rename(nickname) };
  } catch (e) {
    return { error: errorMessage(e), nickname };
  }
}
